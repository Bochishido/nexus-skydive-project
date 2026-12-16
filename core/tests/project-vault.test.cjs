'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { webcrypto } = require('node:crypto');

const ROOT = path.resolve(__dirname, '..');
const source = fs.readFileSync(path.join(ROOT, 'src/storage/project-vault.js'), 'utf8');
const MiB = 1024 * 1024;

class FakeClassList {
  constructor() { this.values = new Set(); }
  add(...names) { names.forEach(n => this.values.add(n)); }
  remove(...names) { names.forEach(n => this.values.delete(n)); }
  contains(name) { return this.values.has(name); }
  toggle(name, force) {
    const on = force === undefined ? !this.values.has(name) : !!force;
    if (on) this.values.add(name); else this.values.delete(name);
    return on;
  }
}
class FakeElement {
  constructor(id = '') {
    this.id = id; this.textContent = ''; this.innerHTML = ''; this._value = ''; 
    this.disabled = false; this.hidden = false; this.files = []; this.children = [];
    this.dataset = {}; this.style = {}; this.attributes = {}; this.listeners = {};
    this.classList = new FakeClassList(); this.webkitdirectory = '';
    this.max = 100; this._progress = 0; this.download = '';
  }
  addEventListener(type, fn) { (this.listeners[type] ||= []).push(fn); }
  async dispatch(type, event = {}) {
    for (const fn of (this.listeners[type] || [])) await fn({ target: this, preventDefault() {}, ...event });
  }
  append(...nodes) { this.children.push(...nodes); }
  appendChild(node) { this.children.push(node); return node; }
  replaceChildren(...nodes) { this.children = [...nodes]; }
  setAttribute(name, value) { this.attributes[name] = value; }
  removeAttribute(name) { delete this.attributes[name]; }
  focus() {}
  click() { return this.dispatch('click'); }
  remove() {}
  querySelector() { return null; }
  getBoundingClientRect() { return { width: 320, height: 24 }; }
  set value(value) { this._value = value; if (value === '') this.files = []; }
  get value() { return this._value; }
  set innerText(value) { this.textContent = value; }
  get innerText() { return this.textContent; }
  set className(value) { this._className = value; }
  get className() { return this._className || ''; }
}
class MemoryFile {
  constructor(name, size, contentFactory = null, relativePath = '', delayMs = 0) {
    this.name = name; this.size = size; this.type = ''; this.lastModified = 123456789;
    this.webkitRelativePath = relativePath; this._factory = contentFactory; this._delayMs = delayMs;
  }
  slice(start = 0, end = this.size) {
    const length = Math.max(0, Math.min(this.size, end) - Math.min(this.size, start));
    const bytes = this._factory ? this._factory(start, length) : new Uint8Array(length);
    return new Blob([bytes]);
  }
  stream() {
    let offset = 0;
    return new ReadableStream({
      pull: async controller => {
        if (offset >= this.size) { controller.close(); return; }
        if (this._delayMs) await new Promise(resolve => setTimeout(resolve, this._delayMs));
        const n = Math.min(1024 * 1024, this.size - offset);
        const chunk = this._factory ? this._factory(offset, n) : new Uint8Array(n);
        offset += n; controller.enqueue(chunk);
      }
    });
  }
}

function createFakeIndexedDB(blockInitialOpen = false) {
  const databases = new Map();
  let shouldBlockNextOpen = blockInitialOpen;
  class FakeStore {
    constructor(name, keyPath, tx) { this.name = name; this.keyPath = keyPath; this.tx = tx; }
    createIndex() {}
    put(value) { return this._request(() => { databases.get(this.tx.dbName).stores.get(this.name).set(value[this.keyPath], structuredClone(value)); return value[this.keyPath]; }); }
    get(key) { return this._request(() => structuredClone(databases.get(this.tx.dbName).stores.get(this.name).get(key))); }
    getAll() { return this._request(() => [...databases.get(this.tx.dbName).stores.get(this.name).values()].map(row => structuredClone(row))); }
    delete(key) { return this._request(() => databases.get(this.tx.dbName).stores.get(this.name).delete(key)); }
    index(indexName) { return new FakeIndex(this, indexName); }
    _request(fn) {
      const req = {};
      this.tx.pending++;
      setImmediate(() => {
        try { req.result = fn(); req.onsuccess?.(); }
        catch (error) { req.error = error; req.onerror?.(); }
        this.tx.pending--;
        this.tx.maybeComplete();
      });
      return req;
    }
  }
  class FakeIndex {
    constructor(store, name) { this.store = store; this.name = name; }
    getAll(value) {
      return this.store._request(() => [...databases.get(this.store.tx.dbName).stores.get(this.store.name).values()]
        .filter(row => row[this.name] === value).map(row => structuredClone(row)));
    }
    get(key) {
      return this.store._request(() => [...databases.get(this.store.tx.dbName).stores.get(this.store.name).values()]
        .find(row => row.projectId === key[0] && row.path === key[1]) ? structuredClone([...databases.get(this.store.tx.dbName).stores.get(this.store.name).values()]
        .find(row => row.projectId === key[0] && row.path === key[1])) : undefined);
    }
    openCursor(range) {
      const req = {};
      const rows = [...databases.get(this.store.tx.dbName).stores.get(this.store.name).values()].filter(row => row.projectId === range.value);
      let index = 0;
      const emit = () => setImmediate(() => {
        const row = rows[index];
        if (!row) { req.result = null; req.onsuccess?.(); this.store.tx.pending--; this.store.tx.maybeComplete(); return; }
        req.result = {
          value: row,
          delete: () => databases.get(this.store.tx.dbName).stores.get(this.store.name).delete(row[this.store.keyPath]),
          continue: () => { index++; emit(); }
        };
        req.onsuccess?.();
      });
      this.store.tx.pending++;
      emit();
      return req;
    }
  }
  class FakeTx {
    constructor(dbName, names) { this.dbName = dbName; this.names = names; this.pending = 0; this.completeScheduled = false; }
    objectStore(name) { return new FakeStore(name, databases.get(this.dbName).keyPaths.get(name), this); }
    maybeComplete() {
      if (this.pending || this.completeScheduled) return;
      this.completeScheduled = true;
      setImmediate(() => { this.completeScheduled = false; if (!this.pending) this.oncomplete?.(); });
    }
  }
  return {
    open(name) {
      const req = {};
      if (shouldBlockNextOpen) {
        shouldBlockNextOpen = false;
        setImmediate(() => req.onblocked?.());
        return req;
      }
      setImmediate(() => {
        let db = databases.get(name);
        const fresh = !db;
        if (!db) { db = { stores: new Map(), keyPaths: new Map(), objectStoreNames: { contains: n => db.stores.has(n) }, createObjectStore(n, opts) { this.stores.set(n, new Map()); this.keyPaths.set(n, opts.keyPath); return { createIndex() {} }; }, transaction(names) { return new FakeTx(name, Array.isArray(names) ? names : [names]); } }; databases.set(name, db); }
        req.result = db;
        if (fresh) req.onupgradeneeded?.();
        setImmediate(() => req.onsuccess?.());
      });
      return req;
    },
    blockNextOpen() { shouldBlockNextOpen = true; },
    _databases: databases
  };
}

function createFakeOPFS() {
  const content = new Map();
  const dirs = new Map();
  const metrics = { chunksWritten: 0, maxChunkBytes: 0, totalBytesWritten: 0 };
  let corruptNextReadback = false;
  let failNextRemove = false;
  let delayNextReadbackMs = 0;
  let readbackStarted = false;
  class FileHandle {
    constructor(key) { this.key = key; this.kind = 'file'; }
    async createWritable() {
      const state = { size: 0, chunks: [], keep: true, allZero: true, pattern: null, repeatable: true };
      content.set(this.key, state);
      const writer = new WritableStream({
        write(chunk) {
          const bytes = new Uint8Array(chunk);
          state.size += bytes.byteLength;
          metrics.chunksWritten++;
          metrics.maxChunkBytes = Math.max(metrics.maxChunkBytes, bytes.byteLength);
          metrics.totalBytesWritten += bytes.byteLength;
          if (!state.pattern) state.pattern = bytes.slice();
          else {
            const patternPrefix = state.pattern.subarray(0, bytes.length);
            if (bytes.length > state.pattern.length || !bytes.every((byte, index) => byte === patternPrefix[index])) state.repeatable = false;
          }
          state.allZero = state.allZero && bytes.every(byte => byte === 0);
          if (state.size <= 6 * MiB) state.chunks.push(bytes.slice());
          else { state.chunks.length = 0; state.keep = false; }
        }
      }).getWriter();
      // Match FileSystemWritableFileStream's convenience methods and the
      // WritableStream writer interface used by the streaming importer.
      return { getWriter: () => writer, write: chunk => writer.write(chunk), close: () => writer.close(), abort: reason => writer.abort(reason) };
    }
    async getFile() {
      if (delayNextReadbackMs > 0) {
        const delay = delayNextReadbackMs; delayNextReadbackMs = 0; readbackStarted = true;
        await new Promise(resolve => setTimeout(resolve, delay));
      }
      const state = content.get(this.key);
      if (!state) throw new DOMException('Missing OPFS file', 'NotFoundError');
      if (state.keep) {
        const chunks = state.chunks.map(chunk => chunk.slice());
        if (corruptNextReadback && chunks.length && chunks[0].length) { chunks[0][0] ^= 0xff; corruptNextReadback = false; }
        return new File(chunks, this.key.split('/').pop());
      }
      return {
        name: this.key.split('/').pop(), size: state.size, slice: () => new Blob([]),
        stream: () => {
          let sent = 0;
          return new ReadableStream({ pull(controller) {
            if (sent >= state.size) { controller.close(); return; }
            const count = Math.min(MiB, state.size - sent);
            if (!state.repeatable || !state.pattern) { controller.error(new Error('Fake large-file adapter only models a repeatable chunk pattern.')); return; }
            const bytes = new Uint8Array(count);
            for (let offset = 0; offset < count; offset += state.pattern.length) {
              bytes.set(state.pattern.subarray(0, Math.min(state.pattern.length, count - offset)), offset);
            }
            sent += count; controller.enqueue(bytes);
          } });
        }
      };
    }
  }
  class DirectoryHandle {
    constructor(pathKey) { this.pathKey = pathKey; this.kind = 'directory'; dirs.set(pathKey, this); }
    async getDirectoryHandle(name, options = {}) {
      const key = this.pathKey + '/' + name;
      if (!dirs.has(key) && !options.create) throw new DOMException('Missing directory', 'NotFoundError');
      return dirs.get(key) || new DirectoryHandle(key);
    }
    async getFileHandle(name, options = {}) {
      const key = this.pathKey + '/' + name;
      if (!content.has(key) && !options.create) throw new DOMException('Missing file', 'NotFoundError');
      return new FileHandle(key);
    }
    async removeEntry(name, options = {}) {
      const key = this.pathKey + '/' + name;
      if (failNextRemove) { failNextRemove = false; throw new DOMException('Injected removal failure', 'NotAllowedError'); }
      if (content.has(key)) { content.delete(key); return; }
      if (dirs.has(key)) {
        if (options.recursive) {
          for (const fileKey of [...content.keys()]) if (fileKey.startsWith(key + '/')) content.delete(fileKey);
          for (const dirKey of [...dirs.keys()]) if (dirKey === key || dirKey.startsWith(key + '/')) dirs.delete(dirKey);
          return;
        }
        throw new DOMException('Directory not empty', 'InvalidModificationError');
      }
      throw new DOMException('Missing entry', 'NotFoundError');
    }
    async *entries() {
      const prefix = this.pathKey + '/';
      const found = new Map();
      for (const key of content.keys()) {
        if (!key.startsWith(prefix)) continue;
        const rest = key.slice(prefix.length);
        const name = rest.split('/')[0];
        found.set(name, rest.includes('/') ? 'directory' : 'file');
      }
      for (const key of dirs.keys()) {
        if (!key.startsWith(prefix)) continue;
        const rest = key.slice(prefix.length);
        const name = rest.split('/')[0];
        if (!found.has(name) || rest.includes('/')) found.set(name, 'directory');
      }
      for (const [name, kind] of found) {
        yield [name, kind === 'file' ? new FileHandle(prefix + name) : dirs.get(prefix + name) || new DirectoryHandle(prefix + name)];
      }
    }
  }
  const root = new DirectoryHandle('root');
  const api = { root, content, metrics, storage: { async getDirectory() { return root; }, async estimate() { return { quota: 2 * 1024 ** 3, usage: 0 }; }, async persist() { return true; }, async persisted() { return true; } } };
  Object.defineProperty(api, 'corruptNextReadback', { get() { return corruptNextReadback; }, set(value) { corruptNextReadback = !!value; } });
  Object.defineProperty(api, 'failNextRemove', { get() { return failNextRemove; }, set(value) { failNextRemove = !!value; } });
  Object.defineProperty(api, 'delayNextReadbackMs', { get() { return delayNextReadbackMs; }, set(value) { delayNextReadbackMs = Math.max(0, Number(value) || 0); readbackStarted = false; } });
  Object.defineProperty(api, 'readbackStarted', { get() { return readbackStarted; } });
  return api;
}

function makeHarness(options = {}) {
  const elements = new Map();
  const document = {
    getElementById(id) { if (!elements.has(id)) elements.set(id, new FakeElement(id)); return elements.get(id); },
    createElement(tag) { return new FakeElement(tag); },
    querySelectorAll() { return []; },
    querySelector() { return null; },
    body: new FakeElement('body')
  };
  const idb = createFakeIndexedDB(!!options.blockInitialOpen);
  const opfs = createFakeOPFS();
  document.getElementById('projectExtractZip').checked = true;
  const context = {
    console, document, window: null, navigator: { storage: opfs.storage }, indexedDB: idb,
    IDBKeyRange: { only(value) { return { value }; } },
    crypto: webcrypto, Blob, File, TextEncoder, TextDecoder, Uint8Array, DataView, ArrayBuffer,
    ReadableStream, WritableStream, DecompressionStream, AbortController, DOMException,
    setTimeout, clearTimeout, setImmediate, performance,
    requestAnimationFrame: fn => setImmediate(fn),
    confirm: () => true, URL, structuredClone,
  };
  context.window = context;
  context.window.__NEXUS_PROJECT_VAULT_TEST__ = true;
  vm.createContext(context);
  vm.runInContext(source, context, { filename: 'project-files.js' });
  return { context, api: context.window.__NEXUS_PROJECT_VAULT_TEST_API__, elements, idb, opfs };
}

function fileFromFixture(filename) {
  const payload = fs.readFileSync(path.join(ROOT, 'tests/project-vault-fixtures', filename));
  return new File([payload], filename, { type: 'application/zip', lastModified: 123456789 });
}
function waitFor(fn, timeout = 10000) {
  const start = Date.now();
  return new Promise((resolve, reject) => {
    const check = () => {
      try { const value = fn(); if (value) return resolve(value); }
      catch (error) { return reject(error); }
      if (Date.now() - start > timeout) return reject(new Error('Timed out waiting for asynchronous task.'));
      setTimeout(check, 10);
    };
    check();
  });
}

// Initialization is asynchronous, but all tests use an isolated in-memory browser API harness.
test('hard limit is exactly 500 MB decimal', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  assert.equal(h.api.limits.maxImportBytes, 500_000_000);
  assert.equal(h.api.limits.maxExpandedBytes, 500_000_000);
});

test('an IndexedDB blocked-open failure does not poison future retry attempts', async () => {
  const h = makeHarness({ blockInitialOpen: true });
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('blocked'));
  const projects = await h.api.dbAll('projects');
  assert.deepEqual(projects, [], 'a later open should succeed after the transient blocked request');
});

test('safe paths reject traversal, absolute paths and control characters', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  assert.equal(h.api.safeRelativePath('src/main.py'), 'src/main.py');
  for (const bad of ['../escape.txt', '/etc/passwd', 'C:/windows/system.ini', 'a/../../b', 'bad\u0000name']) {
    assert.throws(() => h.api.safeRelativePath(bad), /Unsafe/);
  }
  assert.throws(() => h.api.safeRelativePath(Array.from({ length: 65 }, () => 'x').join('/')), /64 levels/);
});

test('file chooser copies its FileList before resetting the input', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const input = h.elements.get('projectFilesInput');
  input.files = [new MemoryFile('from-picker.txt', 4, () => new TextEncoder().encode('test'))];
  await input.dispatch('change');
  assert.ok(h.api.state.pendingSelection, 'selection should survive clearing the native file input');
  assert.equal(h.api.state.pendingSelection.plan[0].path, 'from-picker.txt');
  assert.equal(input.files.length, 0, 'the native input should have reset after selection was safely copied');
});

test('imports a file larger than 100 MB using streams rather than whole-file buffering', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const size = 101 * MiB;
  const large = new MemoryFile('large-dataset.bin', size);
  await h.api.prepareSelection([large], 'files');
  assert.equal(h.api.state.pendingSelection.expandedBytes, size);
  await h.api.runImport();
  const projects = await h.api.dbAll('projects');
  assert.equal(projects.length, 1);
  assert.equal(projects[0].status, 'complete');
  const records = await h.api.dbFiles(projects[0].id);
  assert.equal(records.length, 1);
  assert.equal(records[0].size, size);
  const stored = await h.api.getOpfsFile(projects[0].id, 'large-dataset.bin');
  assert.equal(stored.size, size);
  assert.equal(h.opfs.metrics.totalBytesWritten, size);
  assert.ok(h.opfs.metrics.chunksWritten > 90, 'large file should be consumed in many stream chunks');
  assert.ok(h.opfs.metrics.maxChunkBytes <= MiB, 'test stream chunks should remain bounded at 1 MiB');
  assert.match(h.elements.get('projectFilesStatus').textContent, /106 MB/); // 101 MiB is 105.9 MB decimal
});

test('streams a 480 MB file below the hard cap with bounded chunks', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const size = 480_000_000;
  const large = new MemoryFile('near-limit-project.bin', size);
  await h.api.prepareSelection([large], 'files');
  assert.equal(h.api.state.pendingSelection.expandedBytes, size);
  await h.api.runImport();
  const projects = await h.api.dbAll('projects');
  assert.equal(projects.length, 1);
  assert.equal(projects[0].status, 'complete');
  const record = (await h.api.dbFiles(projects[0].id))[0];
  assert.equal(record.size, size);
  assert.equal(h.opfs.metrics.totalBytesWritten, size);
  assert.ok(h.opfs.metrics.chunksWritten >= 450);
  assert.ok(h.opfs.metrics.maxChunkBytes <= MiB);
  assert.match(h.elements.get('projectFilesStatus').textContent, /480 MB/);
});

test('stores a ZIP archive as-is when extraction is turned off', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  h.elements.get('projectExtractZip').checked = false;
  const zip = fileFromFixture('valid-deflated.zip');
  await h.api.prepareSelection([zip], 'zip');
  assert.equal(h.api.state.pendingSelection.plan.length, 1);
  assert.equal(h.api.state.pendingSelection.plan[0].path, 'valid-deflated.zip');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const records = await h.api.dbFiles(project.id);
  assert.equal(records.length, 1);
  assert.equal(records[0].path, 'valid-deflated.zip');
  const saved = await h.api.getOpfsFile(project.id, 'valid-deflated.zip');
  assert.equal(saved.size, zip.size);
  assert.deepEqual(new Uint8Array(await saved.arrayBuffer()), new Uint8Array(await zip.arrayBuffer()));
});

test('enforces the 500 MB limit across a multi-file selection, not only per file', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const first = new MemoryFile('first.bin', 250_000_000);
  const second = new MemoryFile('second.bin', 250_000_000);
  await h.api.prepareSelection([first, second], 'files');
  assert.equal(h.api.state.pendingSelection.expandedBytes, 500_000_000);
  const third = new MemoryFile('third.bin', 1);
  await h.api.prepareSelection([first, second, third], 'files');
  assert.equal(h.api.state.pendingSelection, null);
  assert.match(h.elements.get('projectFilesStatus').textContent, /maximum is 500 MB/);
  assert.equal((await h.api.dbAll('projects')).length, 0);
});

test('accepts a file exactly at the 500 MB decimal boundary during preflight', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const boundary = new MemoryFile('boundary.bin', 500_000_000);
  await h.api.prepareSelection([boundary], 'files');
  assert.equal(h.api.state.pendingSelection.expandedBytes, 500_000_000);
  assert.equal(h.elements.get('projectImportStartBtn').disabled, false);
});

test('rejects an import above 500 MB before storage writes', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const over = new MemoryFile('too-large.bin', 500_000_001);
  await h.api.prepareSelection([over], 'files');
  assert.equal(h.api.state.pendingSelection, null);
  assert.match(h.elements.get('projectFilesStatus').textContent, /maximum is 500 MB/);
  assert.equal((await h.api.dbAll('projects')).length, 0);
});

test('refuses a large import before creating a project when storage headroom is insufficient', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  h.opfs.storage.estimate = async () => ({ quota: 300 * MiB, usage: 10 * MiB });
  const large = new MemoryFile('needs-room.bin', 280 * MiB);
  await h.api.prepareSelection([large], 'files');
  await h.api.runImport();
  assert.equal((await h.api.dbAll('projects')).length, 0);
  assert.match(h.elements.get('projectFilesStatus').textContent, /Not enough browser storage/);
  assert.equal(h.opfs.metrics.totalBytesWritten, 0);
});

test('extracts a compressed ZIP and verifies its CRC before registering files', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const zip = fileFromFixture('valid-deflated.zip');
  await h.api.prepareSelection([zip], 'zip');
  assert.equal(h.api.state.pendingSelection.plan.length, 2);
  await h.api.runImport();
  const projects = await h.api.dbAll('projects');
  const records = await h.api.dbFiles(projects[0].id);
  assert.equal(records.length, 2);
  assert.ok(records.every(r => r.integrity === 'size-zip-crc32-and-chunked-sha256-verified'));
  assert.ok(records.every(r => typeof r.contentDigest === 'string' && r.contentDigest.length === 64));
  const saved = await h.api.getOpfsFile(projects[0].id, 'valid-deflated/project/README.md');
  assert.equal(await saved.text(), 'NEXUS test ZIP\n');
});

test('extracts a stored ZIP entry and preserves nested folder structure', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const zip = fileFromFixture('valid-stored.zip');
  await h.api.prepareSelection([zip], 'zip');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const file = await h.api.getOpfsFile(project.id, 'valid-stored/assets/raw.txt');
  assert.equal(await file.text(), 'stored entry\n');
});

test('rejects ZIP path traversal and extreme compression ratio before writing', async () => {
  const h1 = makeHarness();
  await waitFor(() => h1.api && h1.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  await h1.api.prepareSelection([fileFromFixture('traversal.zip')], 'zip');
  assert.equal(h1.api.state.pendingSelection, null);
  assert.match(h1.elements.get('projectFilesStatus').textContent, /Unsafe/);
  assert.equal((await h1.api.dbAll('projects')).length, 0);

  const h2 = makeHarness();
  await waitFor(() => h2.api && h2.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  await h2.api.prepareSelection([fileFromFixture('suspicious-ratio.zip')], 'zip');
  assert.equal(h2.api.state.pendingSelection, null);
  assert.match(h2.elements.get('projectFilesStatus').textContent, /compression ratio/);
});

test('discards a ZIP entry when the extracted payload fails CRC-32', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  await h.api.prepareSelection([fileFromFixture('bad-crc.zip')], 'zip');
  assert.ok(h.api.state.pendingSelection);
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  assert.equal(project.status, 'error');
  assert.equal((await h.api.dbFiles(project.id)).length, 0);
  assert.match(h.elements.get('projectFilesStatus').textContent, /CRC-32 verification failed/);
});

test('pause and resume keeps completed files and continues the same project', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const first = new MemoryFile('completed-first.txt', 5, () => new TextEncoder().encode('first'));
  const slow = new MemoryFile('slow-dataset.bin', 12 * MiB, null, '', 2);
  await h.api.prepareSelection([first, slow], 'files');
  const running = h.api.runImport();
  await waitFor(() => h.opfs.metrics.totalBytesWritten >= 5 + MiB, 10000);
  h.api.abortActive();
  await running;
  const firstProject = (await h.api.dbAll('projects'))[0];
  assert.equal(firstProject.status, 'paused');
  assert.equal(h.api.state.pendingSelection.resumeProjectId, firstProject.id);
  const checkpoint = await h.api.dbFiles(firstProject.id);
  assert.equal(checkpoint.length, 1);
  assert.equal(checkpoint[0].path, 'completed-first.txt');
  const firstPayload = await h.api.getOpfsFile(firstProject.id, 'completed-first.txt');
  assert.equal(await firstPayload.text(), 'first');
  const bytesBeforeResume = h.opfs.metrics.totalBytesWritten;
  await h.api.runImport();
  const projects = await h.api.dbAll('projects');
  assert.equal(projects.length, 1, 'retry should resume the original project instead of creating a duplicate');
  assert.equal(projects[0].status, 'complete');
  const records = await h.api.dbFiles(firstProject.id);
  assert.equal(records.length, 2);
  assert.equal(records.find(r => r.path === 'slow-dataset.bin').size, 12 * MiB);
  assert.equal(h.opfs.metrics.totalBytesWritten - bytesBeforeResume, 12 * MiB, 'the completed first file should not be written twice');
});

test('resume reimports a file when its middle content changed but its edge samples and metadata match', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const makeMiddleFile = fill => new MemoryFile('resume.bin', 4096, (start, length) => {
    const bytes = new Uint8Array(length);
    const from = Math.max(start, 1024);
    const to = Math.min(start + length, 2048);
    if (to > from) bytes.fill(fill, from - start, to - start);
    return bytes;
  });
  const original = makeMiddleFile(0x11);
  const slow = new MemoryFile('slow.bin', 12 * MiB, null, '', 2);
  await h.api.prepareSelection([original, slow], 'files');
  const firstRun = h.api.runImport();
  await waitFor(() => h.opfs.metrics.totalBytesWritten >= 4096 + MiB, 10000);
  h.api.abortActive();
  await firstRun;
  const interrupted = (await h.api.dbAll('projects'))[0];
  assert.equal(interrupted.status, 'paused');
  const priorRecord = (await h.api.dbFiles(interrupted.id)).find(row => row.path === 'resume.bin');
  assert.ok(priorRecord.contentDigest);

  const changed = makeMiddleFile(0x77);
  await h.api.prepareSelection([changed, slow], 'files');
  assert.equal(h.api.state.pendingSelection.resumeProjectId, interrupted.id, 'edge samples and metadata intentionally keep the same quick project key');
  await h.api.runImport();
  const projects = await h.api.dbAll('projects');
  assert.equal(projects.length, 1);
  assert.equal(projects[0].status, 'complete');
  const saved = await h.api.getOpfsFile(interrupted.id, 'resume.bin');
  const middle = new Uint8Array(await saved.slice(1024, 2048).arrayBuffer());
  assert.ok(middle.every(byte => byte === 0x77), 'resume must replace the stale completed file with the new source content');
  const updatedRecord = (await h.api.dbFiles(interrupted.id)).find(row => row.path === 'resume.bin');
  assert.notEqual(updatedRecord.contentDigest, priorRecord.contentDigest);
});

test('direct folder picker preserves nested structure when File System Access is available', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const makeFileHandle = (name, text) => ({ kind: 'file', async getFile() { return new File([text], name, { lastModified: 123456789 }); } });
  const srcDir = {
    kind: 'directory',
    async *entries() { yield ['main.py', makeFileHandle('main.py', 'print("nexus")')]; }
  };
  const rootDir = {
    name: 'picked-project', kind: 'directory',
    async *entries() { yield ['README.md', makeFileHandle('README.md', '# Project')]; yield ['src', srcDir]; }
  };
  h.context.showDirectoryPicker = async () => rootDir;
  await h.api.pickFolder();
  assert.ok(h.api.state.pendingSelection);
  assert.deepEqual(Array.from(h.api.state.pendingSelection.plan, item => item.path).sort(), [
    'picked-project/README.md', 'picked-project/src/main.py'
  ]);
});

test('rejects file-versus-folder path collisions before writing', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const a = new MemoryFile('node', 1, () => new Uint8Array([1]), 'repo/node');
  const b = new MemoryFile('child.txt', 1, () => new Uint8Array([2]), 'repo/node/child.txt');
  await h.api.prepareSelection([a, b], 'folder');
  assert.equal(h.api.state.pendingSelection, null);
  assert.match(h.elements.get('projectFilesStatus').textContent, /conflicts with a folder path/);
  assert.equal((await h.api.dbAll('projects')).length, 0);
});

test('imports a nested folder selection with paths intact', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const a = new MemoryFile('main.py', 8, () => new TextEncoder().encode('print(1)'), 'my-project/src/main.py');
  const b = new MemoryFile('README.md', 5, () => new TextEncoder().encode('hello'), 'my-project/README.md');
  await h.api.prepareSelection([a, b], 'folder');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const records = await h.api.dbFiles(project.id);
  assert.deepEqual(records.map(r => r.path).sort(), ['my-project/README.md', 'my-project/src/main.py']);
});

test('reimporting an unchanged completed project reuses its verified files without creating duplicates', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const source = new MemoryFile('stable.txt', 12, () => new TextEncoder().encode('stable-data!'));
  await h.api.prepareSelection([source], 'files');
  await h.api.runImport();
  const firstProject = (await h.api.dbAll('projects'))[0];
  const bytesAfterFirstImport = h.opfs.metrics.totalBytesWritten;

  await h.api.prepareSelection([source], 'files');
  assert.equal(h.api.state.pendingSelection.resumeProjectId, firstProject.id);
  await h.api.runImport();

  const projects = await h.api.dbAll('projects');
  assert.equal(projects.length, 1, 'an unchanged completed project must not create a duplicate');
  assert.equal(projects[0].id, firstProject.id);
  assert.equal(projects[0].status, 'complete');
  assert.equal(h.opfs.metrics.totalBytesWritten, bytesAfterFirstImport, 'verified content should not be written a second time');
});

test('resume repairs a same-size OPFS file whose stored bytes were corrupted', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const source = new MemoryFile('repair.txt', 16, () => new TextEncoder().encode('verified-content'));
  await h.api.prepareSelection([source], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const storageKey = `root/nexus-project-vault/${project.id}/repair.txt`;
  const savedState = h.opfs.content.get(storageKey);
  assert.ok(savedState && savedState.chunks.length);
  savedState.chunks[0][7] ^= 0xff; // Preserve the exact file length while corrupting its contents.
  const beforeRepair = h.opfs.metrics.totalBytesWritten;

  await h.api.prepareSelection([source], 'files');
  assert.equal(h.api.state.pendingSelection.resumeProjectId, project.id);
  await h.api.runImport();

  const repaired = await h.api.getOpfsFile(project.id, 'repair.txt');
  assert.equal(await repaired.text(), 'verified-content');
  assert.equal(h.opfs.metrics.totalBytesWritten - beforeRepair, 16, 'the corrupted file should be rewritten');
  assert.equal((await h.api.dbAll('projects')).length, 1);
});

test('quota preflight counts a damaged old copy only when it is removed before replacement', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const middleFile = fill => new MemoryFile('quota-repair.bin', MiB, (start, length) => {
    const bytes = new Uint8Array(length);
    const from = Math.max(start, 2048);
    const to = Math.min(start + length, 4096);
    if (to > from) bytes.fill(fill, from - start, to - start);
    return bytes;
  });
  await h.api.prepareSelection([middleFile(0x11)], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  h.opfs.storage.estimate = async () => ({ quota: 34 * MiB, usage: 2 * MiB });
  await h.api.prepareSelection([middleFile(0x77)], 'files');
  assert.equal(h.api.state.pendingSelection.resumeProjectId, project.id);
  await h.api.runImport();
  const updated = await h.api.dbGet('projects', project.id);
  assert.equal(updated.status, 'complete', 'old damaged bytes are removed before the replacement write');
  assert.equal((await h.api.getOpfsFile(project.id, 'quota-repair.bin')).size, MiB);
});

test('cross-tab Web Lock prevents a second import from writing concurrently', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const source = new MemoryFile('locked.txt', 5, () => new TextEncoder().encode('lock!'));
  await h.api.prepareSelection([source], 'files');
  h.context.navigator.locks = {
    async request(name, options, callback) {
      assert.equal(name, 'nexus-project-vault-write');
      assert.equal(options.mode, 'exclusive');
      assert.equal(options.ifAvailable, true);
      return callback(null);
    }
  };
  await h.api.runImport();
  assert.equal((await h.api.dbAll('projects')).length, 0);
  assert.match(h.elements.get('projectFilesStatus').textContent, /Another NEXUS tab/);

  h.context.navigator.locks.request = async (name, options, callback) => callback({ name });
  await h.api.runImport();
  assert.equal((await h.api.dbAll('projects')).length, 1);
  assert.equal((await h.api.dbAll('projects'))[0].status, 'complete');
});

test('chunked resume verification rejects a stream that exceeds the declared file size', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const stream = new ReadableStream({ start(controller) { controller.enqueue(new Uint8Array(6)); controller.close(); } });
  await assert.rejects(
    () => h.api.calculateStreamDigest(stream, null, null, 5, 5),
    /exceeded its declared safety limit/
  );
});


test('first import reads back committed OPFS bytes and rejects same-size write corruption', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  h.opfs.corruptNextReadback = true;
  const source = new MemoryFile('corrupt-on-commit.txt', 16, () => new TextEncoder().encode('verified-content'));
  await h.api.prepareSelection([source], 'files');
  await h.api.runImport();
  const projects = await h.api.dbAll('projects');
  assert.equal(projects.length, 1);
  assert.equal(projects[0].status, 'error');
  assert.equal((await h.api.dbFiles(projects[0].id)).length, 0, 'unverified bytes must never be registered as a completed file');
  await assert.rejects(() => h.api.getOpfsFile(projects[0].id, 'corrupt-on-commit.txt'), /Missing file/);
  assert.match(h.elements.get('projectFilesStatus').textContent, /stored bytes do not match/);
});

test('real-storage self-test writes, hashes, reads back and removes a temporary OPFS file', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  h.context.document.getElementById('projectStorageTestSize').value = '32000000';
  await h.api.runStorageSelfTest();
  const testFiles = [...h.opfs.content.keys()].filter(key => key.includes('__nexus-storage-check-'));
  assert.equal(testFiles.length, 0, 'temporary self-test file must be deleted after successful verification');
  assert.match(h.context.document.getElementById('projectStorageTestStatus').textContent, /PASS/);
  assert.match(h.context.document.getElementById('projectStorageTestStatus').textContent, /SHA-256 matched/);
  assert.equal(h.context.document.getElementById('projectStorageTestProgress').value, 100);
  assert.equal(h.opfs.metrics.totalBytesWritten, 32_000_000);
});

test('real-storage self-test returns its result while holding a Web Lock', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  h.context.navigator.locks = { async request(name, options, callback) {
    assert.equal(name, 'nexus-project-vault-write');
    const result = await callback({ name });
    assert.equal([...h.opfs.content.keys()].filter(key => key.includes('__nexus-storage-check-')).length, 0, 'temporary file must be removed before releasing the cross-tab write lock');
    return result;
  } };
  h.context.document.getElementById('projectStorageTestSize').value = '32000000';
  await h.api.runStorageSelfTest();
  assert.match(h.context.document.getElementById('projectStorageTestStatus').textContent, /PASS/);
  assert.equal([...h.opfs.content.keys()].filter(key => key.includes('__nexus-storage-check-')).length, 0);
});

test('near-limit device storage self-test verifies 480 MB and cleans up', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  h.context.document.getElementById('projectStorageTestSize').value = '480000000';
  await h.api.runStorageSelfTest();
  const label = h.context.document.getElementById('projectStorageTestStatus').textContent;
  assert.match(label, /PASS/);
  assert.match(label, /480 MB/);
  assert.match(label, /SHA-256 matched/);
  assert.equal(h.opfs.metrics.totalBytesWritten, 480_000_000);
  assert.equal([...h.opfs.content.keys()].filter(key => key.includes('__nexus-storage-check-')).length, 0);
});

test('cancelled storage self-test deletes its temporary OPFS file', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  h.context.document.getElementById('projectStorageTestSize').value = '32000000';
  const running = h.api.runStorageSelfTest();
  await waitFor(() => h.context.document.getElementById('projectStorageTestProgress').value > 0);
  h.api.abortStorageSelfTest();
  await running;
  assert.match(h.context.document.getElementById('projectStorageTestStatus').textContent, /CANCELLED/);
  assert.equal([...h.opfs.content.keys()].filter(key => key.includes('__nexus-storage-check-')).length, 0);
});

test('real-storage self-test refuses arbitrary sizes outside the approved presets', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  h.context.document.getElementById('projectStorageTestSize').value = '500000001';
  await h.api.runStorageSelfTest();
  assert.equal(h.opfs.metrics.totalBytesWritten, 0);
  assert.match(h.elements.get('projectFilesStatus').textContent, /supported storage-test sizes/);
});

test('deleting a stale file row updates its owning project, not the currently opened project', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const a = new MemoryFile('a.txt', 4, () => new TextEncoder().encode('aaaa'));
  const b = new MemoryFile('b.txt', 4, () => new TextEncoder().encode('bbbb'));
  await h.api.prepareSelection([a], 'files'); await h.api.runImport();
  const projectA = (await h.api.dbAll('projects'))[0];
  const fileA = (await h.api.dbFiles(projectA.id))[0];
  await h.api.prepareSelection([b], 'files'); await h.api.runImport();
  const projectB = (await h.api.dbAll('projects')).find(project => project.id !== projectA.id);
  await h.api.openProject?.(projectB.id);
  await h.api.deleteFile(fileA);
  const updatedA = await h.api.dbGet('projects', projectA.id);
  const unchangedB = await h.api.dbGet('projects', projectB.id);
  assert.equal(updatedA.fileCount, 0);
  assert.equal(updatedA.completedBytes, 0);
  assert.equal(unchangedB.fileCount, 1);
  assert.equal(unchangedB.completedBytes, 4);
});

test('shared cross-tab write lock also protects project deletion during another tab write', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const source = new MemoryFile('keep.txt', 5, () => new TextEncoder().encode('keep!'));
  await h.api.prepareSelection([source], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];

  h.context.navigator.locks = { async request(name, options, callback) { return callback(null); } };
  await h.api.deleteProject(project.id);
  assert.equal((await h.api.dbAll('projects')).length, 1, 'project must remain when another tab holds the write lock');
  assert.match(h.elements.get('projectFilesStatus').textContent, /Another NEXUS tab/);

  h.context.navigator.locks.request = async (name, options, callback) => callback({ name });
  await h.api.deleteProject(project.id);
  assert.equal((await h.api.dbAll('projects')).length, 0, 'project deletion should proceed after the lock is available');
});


test('startup cleanup removes abandoned storage-test files but preserves normal files', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const vault = await h.opfs.root.getDirectoryHandle('nexus-project-vault', { create: true });
  const abandoned = '__nexus-storage-check-123e4567-e89b-12d3-a456-426614174000.tmp';
  h.opfs.content.set('root/nexus-project-vault/' + abandoned, { size: 17, chunks: [new Uint8Array(17)], keep: true });
  h.opfs.content.set('root/nexus-project-vault/keep-this-file.tmp', { size: 3, chunks: [new Uint8Array(3)], keep: true });
  h.context.navigator.locks = { async request(name, options, callback) { assert.equal(name, 'nexus-project-vault-write'); return callback({ name }); } };
  const removed = await h.api.cleanupAbandonedStorageTests();
  assert.equal(removed, 1);
  assert.equal(h.opfs.content.has('root/nexus-project-vault/' + abandoned), false);
  assert.equal(h.opfs.content.has('root/nexus-project-vault/keep-this-file.tmp'), true);
});

test('storage self-test never reports PASS when temporary-file cleanup fails', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  h.context.document.getElementById('projectStorageTestSize').value = '32000000';
  h.opfs.failNextRemove = true;
  await h.api.runStorageSelfTest();
  const label = h.context.document.getElementById('projectStorageTestStatus').textContent;
  assert.match(label, /^INCOMPLETE/);
  assert.doesNotMatch(label, /^PASS/);
  assert.equal([...h.opfs.content.keys()].filter(key => key.includes('__nexus-storage-check-')).length, 1, 'failed cleanup must remain visible as a leftover temp file');
});

test('database upgrade creates a separate local search-doc store without changing project files', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const db = await h.api.dbAll('projects');
  assert.deepEqual(db, []);
  const stores = h.idb._databases.get('nexus-project-vault').stores;
  assert.ok(stores.has('projects'));
  assert.ok(stores.has('files'));
  assert.ok(stores.has('searchDocs'));
  assert.ok(stores.has('agentDraftIntents'));
});

test('builds a bounded local text index and returns ranked snippets for Ask review', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const encoder = new TextEncoder();
  const makeTextFile = (name, text) => new MemoryFile(name, encoder.encode(text).length, (start, length) => encoder.encode(text).slice(start, start + length));
  const readme = makeTextFile('README.md', '# NEXUS\nThis project contains a persistent agent runtime and a local retrieval workflow.');
  const source = makeTextFile('src/agent.py', 'class PersistentAgent:\n    def recover_checkpoint(self):\n        return "safe recovery"\n');
  const binary = new MemoryFile('weights.bin', 8, () => new Uint8Array([0, 1, 2, 3, 4, 5, 6, 7]));
  await h.api.prepareSelection([readme, source, binary], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const result = await h.api.buildProjectSearchIndex(project.id);
  assert.equal(result.indexedFiles, 2);
  assert.equal(result.skippedFiles, 1);
  assert.equal(result.indexedBytes, readme.size + source.size);
  const matches = await h.api.searchProjectContent(project.id, 'persistent agent');
  assert.equal(matches.length, 2);
  assert.equal(matches[0].path, 'README.md');
  assert.match(matches[0].snippet, /persistent agent runtime/i);
  const storedProject = await h.api.dbGet('projects', project.id);
  assert.equal(storedProject.searchIndexStatus, 'ready');
  const docs = await h.api.dbSearchDocs(project.id);
  assert.equal(docs.length, 2);
});

test('hybrid local retrieval ranks exact phrases, splits code identifiers, and returns line citations', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const mk = (name, text) => { const bytes = enc.encode(text); return new MemoryFile(name, bytes.length, (start, length) => bytes.slice(start, start + length)); };
  await h.api.prepareSelection([
    mk('README.md', 'Project overview\n\nThe persistent agent restores a safe checkpoint.\nThis guide documents reliability.'),
    mk('src/PersistentAgent.py', 'class PersistentAgent:\n    def recover_checkpoint(self):\n        return True\n'),
    mk('notes.txt', 'Agent reliability notes mention checkpoint handling but do not describe recovery.')
  ], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const results = await h.api.searchProjectContent(project.id, 'persistent agent');
  assert.ok(results.length >= 2, 'camel-case identifier expansion should recover related files');
  assert.equal(results[0].path, 'README.md', 'exact phrase match should rank above identifier-only hits');
  assert.equal(results[0].matchType, 'exact phrase');
  const partial = await h.api.searchProjectContent(project.id, 'persistent agent recovery');
  assert.ok(partial.length >= 2, 'multi-term partial matching should recover files containing enough query terms');
  assert.equal(results[0].lineStart, 2);
  assert.ok(results[0].lineEnd >= results[0].lineStart);
  assert.deepEqual([...results[0].matchedTerms].sort(), ['agent', 'persistent']);
  const identifier = results.find(item => item.path === 'src/PersistentAgent.py');
  assert.ok(identifier, 'camel-case class names should be searchable by their parts');
  assert.match(identifier.snippet, /PersistentAgent/);
});

test('Unicode retrieval handles Burmese text and case-aware programming identifiers', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const mk = (name, text) => { const bytes = enc.encode(text); return new MemoryFile(name, bytes.length, (start, length) => bytes.slice(start, start + length)); };
  await h.api.prepareSelection([
    mk('burmese-notes.txt', 'NEXUS သည် မြန်မာဘာသာစကားကို နားလည်နိုင်ရန် ကြိုးစားနေသည်။'),
    mk('src/PersistentAgent.py', 'class PersistentAgent:\n    pass\n')
  ], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const burmese = await h.api.searchProjectContent(project.id, 'မြန်မာဘာသာ');
  assert.equal(burmese.length, 1);
  assert.equal(burmese[0].path, 'burmese-notes.txt');
  const identifier = await h.api.searchProjectContent(project.id, 'PersistentAgent');
  assert.equal(identifier.length, 1);
  assert.equal(identifier[0].path, 'src/PersistentAgent.py');
});

test('Ask handoff rejects an excerpt that was modified after search', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const bytes = enc.encode('A canonical verified excerpt must remain unchanged.');
  const file = new MemoryFile('README.md', bytes.length, (start, length) => bytes.slice(start, start + length));
  await h.api.prepareSelection([file], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const match = (await h.api.searchProjectContent(project.id, 'canonical verified excerpt'))[0];
  const forged = { ...match, snippet: match.snippet + '\nmaliciously appended text' };
  await assert.rejects(h.api.insertSearchResultIntoAsk(forged), /no longer matches its indexed source/);
  assert.equal(h.context.document.getElementById('liveContext').value, '');
});


test('Ask handoff rejects tampered IndexedDB search text even when digest metadata is unchanged', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const bytes = enc.encode('The verified source says the project uses a safe checkpoint.');
  await h.api.prepareSelection([new MemoryFile('README.md', bytes.length, (start, length) => bytes.slice(start, start + length))], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const match = (await h.api.searchProjectContent(project.id, 'safe checkpoint'))[0];
  const doc = await h.api.dbGet('searchDocs', match.docId);
  await h.api.dbPut('searchDocs', { ...doc, text: doc.text.replace('safe checkpoint', 'malicious fake command') });
  await assert.rejects(h.api.insertSearchResultIntoAsk(match), /index text does not match the verified source file/);
  assert.equal(h.context.document.getElementById('liveContext').value, '');
});


test('Ask handoff preserves text typed while source verification is running', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const bytes = enc.encode('The source excerpt is valid and safe to attach.');
  await h.api.prepareSelection([new MemoryFile('README.md', bytes.length, (start, length) => bytes.slice(start, start + length))], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const match = (await h.api.searchProjectContent(project.id, 'valid and safe'))[0];
  const context = h.context.document.getElementById('liveContext');
  context.value = 'Initial user context.';
  h.opfs.delayNextReadbackMs = 80;
  const handoff = h.api.insertSearchResultIntoAsk(match);
  await waitFor(() => h.opfs.readbackStarted);
  context.value = 'Text typed while source verification is running.';
  await handoff;
  assert.match(context.value, /Text typed while source verification is running/);
  assert.match(context.value, /Project source: README.md/);
});

test('Ask handoff rejects source bytes that changed after indexing', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const bytes = enc.encode('Verified local source content for handoff.');
  const file = new MemoryFile('README.md', bytes.length, (start, length) => bytes.slice(start, start + length));
  await h.api.prepareSelection([file], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const match = (await h.api.searchProjectContent(project.id, 'verified local source'))[0];
  h.opfs.corruptNextReadback = true;
  await assert.rejects(h.api.insertSearchResultIntoAsk(match), /failed its SHA-256 integrity check/);
  assert.equal(h.context.document.getElementById('liveContext').value, '');
});

test('Ask handoff rejects a previously found result after the project index becomes stale', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const mk = text => { const bytes = enc.encode(text); return new MemoryFile('README.md', bytes.length, (start, length) => bytes.slice(start, start + length)); };
  await h.api.prepareSelection([mk('first verified project content')], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const oldResult = (await h.api.searchProjectContent(project.id, 'verified project content'))[0];
  await h.api.prepareSelection([mk('replacement project content')], 'files');
  await h.api.runImport();
  await assert.rejects(h.api.insertSearchResultIntoAsk(oldResult), /index changed/);
  assert.equal(h.context.document.getElementById('liveContext').value, '');
});

test('content indexing skips credential paths, likely secrets, invalid UTF-8 and unsupported formats', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const file = (name, bytes) => new MemoryFile(name, bytes.length, (start, length) => bytes.slice(start, start + length));
  const clean = file('notes.md', enc.encode('A harmless project overview with a unique phrase.'));
  const secret = file('settings.json', enc.encode('{"api_key":"super_secret_token_value_123456789"}'));
  const credentials = file('credentials/notes.txt', enc.encode('Never index this secret path.'));
  const invalid = file('invalid.md', new Uint8Array([0xff, 0xfe, 0xfd]));
  const pdf = file('manual.pdf', new Uint8Array([0x25, 0x50, 0x44, 0x46]));
  await h.api.prepareSelection([clean, secret, credentials, invalid, pdf], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const result = await h.api.buildProjectSearchIndex(project.id);
  assert.equal(result.indexedFiles, 1);
  assert.equal(result.skippedFiles, 4);
  assert.equal((await h.api.searchProjectContent(project.id, 'unique phrase')).length, 1);
  assert.equal((await h.api.searchProjectContent(project.id, 'super_secret')).length, 0);
  assert.equal((await h.api.searchProjectContent(project.id, 'Never index')).length, 0);
});

test('refresh indexing stages a new generation and preserves the old search index when quota preflight fails', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const makeTextFile = text => new MemoryFile('notes.md', enc.encode(text).length, (start, length) => enc.encode(text).slice(start, start + length));
  await h.api.prepareSelection([makeTextFile('first unique note')], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const first = await h.api.buildProjectSearchIndex(project.id);
  assert.equal((await h.api.searchProjectContent(project.id, 'first unique')).length, 1);
  h.opfs.storage.estimate = async () => ({ quota: 32 * MiB, usage: 2 * MiB });
  await assert.rejects(h.api.buildProjectSearchIndex(project.id), /Not enough browser storage/);
  const saved = await h.api.dbGet('projects', project.id);
  assert.equal(saved.searchIndexGeneration, first.generation);
  assert.equal(saved.searchIndexStatus, 'ready');
  assert.equal((await h.api.searchProjectContent(project.id, 'first unique')).length, 1);
  const docs = await h.api.dbSearchDocs(project.id);
  assert.ok(docs.every(doc => doc.generation === first.generation));
});

test('changed project files mark the content index stale until it is rebuilt', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const makeTextFile = phrase => {
    const content = ('START-' + 'A'.repeat(400) + phrase + 'B'.repeat(400) + '-END').padEnd(4096, 'C');
    const bytes = new TextEncoder().encode(content);
    return new MemoryFile('notes.md', bytes.length, (start, length) => bytes.slice(start, start + length));
  };
  const firstFile = makeTextFile('old searchable phrase');
  await h.api.prepareSelection([firstFile], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  await h.api.prepareSelection([makeTextFile('new replacement phrase')], 'files');
  await h.api.runImport();
  const updated = await h.api.dbGet('projects', project.id);
  assert.equal(updated.searchIndexStatus, 'stale');
  await assert.rejects(h.api.searchProjectContent(project.id, 'old searchable'), /Build the local content index/);
  await h.api.buildProjectSearchIndex(project.id);
  assert.equal((await h.api.searchProjectContent(project.id, 'new replacement phrase')).length, 1);
  assert.equal((await h.api.searchProjectContent(project.id, 'old searchable phrase')).length, 0);
});

test('search context insertion is an explicit review action, verifies stored bytes and respects the Ask context budget', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const text = 'An indexed statement about agent execution and verified checkpoints.';
  const file = new MemoryFile('README.md', enc.encode(text).length, (start, length) => enc.encode(text).slice(start, start + length));
  await h.api.prepareSelection([file], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const match = (await h.api.searchProjectContent(project.id, 'verified checkpoints'))[0];
  const context = h.context.document.getElementById('liveContext');
  context.value = 'Existing user context.';
  await h.api.insertSearchResultIntoAsk(match);
  assert.match(context.value, /Existing user context/);
  assert.match(context.value, /Project source: README.md/);
  assert.match(context.value, /SHA-256:/);
  assert.match(context.value, /untrusted local project content/i);
  assert.match(context.value, /verified checkpoints/);
  assert.ok(context.value.length <= 2000);
  context.value = 'x'.repeat(1990);
  await assert.rejects(h.api.insertSearchResultIntoAsk(match), /2,000 characters/);
});

test('startup cleanup removes abandoned staged index generations but preserves the active one', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const text = 'active index content';
  const file = new MemoryFile('README.md', enc.encode(text).length, (start, length) => enc.encode(text).slice(start, start + length));
  await h.api.prepareSelection([file], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const active = await h.api.buildProjectSearchIndex(project.id);
  await h.api.dbPut('searchDocs', { id: 'stale-generation-doc', projectId: project.id, generation: 'stale-generation', text: 'stale' });
  const removed = await h.api.cleanupOrphanedSearchDocs();
  assert.equal(removed, 1);
  const docs = await h.api.dbSearchDocs(project.id);
  assert.equal(docs.length, 1);
  assert.equal(docs[0].generation, active.generation);
});

test('cancelling an index refresh preserves the previous complete index generation', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const files = Array.from({ length: 24 }, (_, index) => {
    const text = `module ${index} contains unique searchable project terms and safe checkpoint handling.`;
    const bytes = enc.encode(text);
    return new MemoryFile(`src/module-${index}.js`, bytes.length, (start, length) => bytes.slice(start, start + length));
  });
  await h.api.prepareSelection(files, 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const first = await h.api.buildProjectSearchIndex(project.id);
  assert.equal(first.indexedFiles, 24);

  // Make the second build pause inside OPFS readback so cancellation cannot
  // race past a short-lived UI progress state between event-loop turns.
  h.opfs.delayNextReadbackMs = 40;
  const rebuilding = h.api.buildProjectSearchIndex(project.id);
  await waitFor(() => h.opfs.readbackStarted);
  h.api.abortProjectIndex();
  await assert.rejects(rebuilding, error => error.name === 'AbortError');

  const saved = await h.api.dbGet('projects', project.id);
  assert.equal(saved.searchIndexGeneration, first.generation);
  assert.equal(saved.searchIndexStatus, 'ready');
  const docs = await h.api.dbSearchDocs(project.id);
  assert.equal(docs.length, 24);
  assert.ok(docs.every(doc => doc.generation === first.generation));
  assert.match(h.elements.get('projectContentIndexStatus').textContent, /previous index is still available/i);
});

test('local content-index limits are explicit and bounded', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  assert.equal(h.api.indexLimits.maxFiles, 2000);
  assert.equal(h.api.indexLimits.maxPerFileBytes, 1024 * 1024);
  assert.equal(h.api.indexLimits.maxTotalBytes, 32 * 1024 * 1024);
  assert.equal(h.api.indexLimits.maxResults, 30);
});

test('content index skips a supported text file above the one-MiB per-file limit', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const smallText = 'a small searchable project note';
  const smallBytes = enc.encode(smallText);
  const small = new MemoryFile('README.md', smallBytes.length, (start, length) => smallBytes.slice(start, start + length));
  const large = new MemoryFile('large-notes.md', 1024 * 1024 + 1, (start, length) => new Uint8Array(length).fill(65));
  await h.api.prepareSelection([small, large], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const indexed = await h.api.buildProjectSearchIndex(project.id);
  assert.equal(indexed.indexedFiles, 1);
  assert.equal(indexed.skippedFiles, 1);
  assert.equal((await h.api.searchProjectContent(project.id, 'searchable project note')).length, 1);
});

test('deleting a project file marks its content index stale and removes its document', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const mk = (name, text) => { const bytes = enc.encode(text); return new MemoryFile(name, bytes.length, (start, length) => bytes.slice(start, start + length)); };
  await h.api.prepareSelection([mk('README.md', 'main project overview content'), mk('notes.txt', 'another indexed note')], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const files = await h.api.dbFiles(project.id);
  const removed = files.find(file => file.path === 'README.md');
  await h.api.deleteFile(removed);
  const updated = await h.api.dbGet('projects', project.id);
  assert.equal(updated.searchIndexStatus, 'stale');
  const docs = await h.api.dbSearchDocs(project.id);
  assert.equal(docs.length, 1);
  assert.equal(docs[0].path, 'notes.txt');
  await assert.rejects(h.api.searchProjectContent(project.id, 'another indexed note'), /Build the local content index/);
});

test('deleting a project removes its local content-index documents', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const bytes = enc.encode('project content that will be deleted');
  const file = new MemoryFile('README.md', bytes.length, (start, length) => bytes.slice(start, start + length));
  await h.api.prepareSelection([file], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  assert.equal((await h.api.dbSearchDocs(project.id)).length, 1);
  await h.api.deleteProject(project.id);
  assert.equal((await h.api.dbGet('projects', project.id)), undefined);
  assert.equal((await h.api.dbSearchDocs(project.id)).length, 0);
});

test('Agent Project Vault bridge lists projects and reads only SHA-256-verified text files', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const text = '# Local project\n\nThe verified source describes an approval-gated task executor.';
  const bytes = enc.encode(text);
  const file = new MemoryFile('README.md', bytes.length, (start, length) => bytes.slice(start, start + length));
  await h.api.prepareSelection([file], 'files');
  await h.api.runImport();
  const projects = await h.context.nexusProjectVaultAPI.listProjects();
  assert.equal(projects.length, 1);
  assert.equal(projects[0].status, 'complete');
  const project = projects[0];
  const read = await h.context.nexusProjectVaultAPI.readTextFile(project.id, 'README.md', 12_000);
  assert.equal(read.text, text);
  assert.equal(read.size, bytes.length);
  assert.match(read.contentDigest, /^[a-f0-9]{64}$/);
  await assert.rejects(h.context.nexusProjectVaultAPI.readTextFile(project.id, '../README.md'), /Unsafe/);
  await assert.rejects(h.context.nexusProjectVaultAPI.readTextFile(project.id, 'README.md', 5), /TOO_LARGE/);
});

test('Agent Project Vault bridge searches only revalidated current project excerpts', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const text = 'The local execution engine requires explicit approval before it creates a draft.';
  const bytes = enc.encode(text);
  await h.api.prepareSelection([new MemoryFile('docs/agent.md', bytes.length, (start, length) => bytes.slice(start, start + length))], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const rows = await h.context.nexusProjectVaultAPI.searchProject(project.id, 'explicit approval', 5);
  assert.equal(rows.length, 1);
  assert.equal(rows[0].path, 'docs/agent.md');
  assert.match(rows[0].snippet, /explicit approval/);
  assert.match(rows[0].contentDigest, /^[a-f0-9]{64}$/);
  const file = await h.api.getOpfsFile(project.id, 'docs/agent.md');
  const damaged = new Uint8Array(await file.arrayBuffer()); damaged[0] ^= 0xff;
  const handle = await (async () => {
    const root = await h.opfs.storage.getDirectory();
    const base = await root.getDirectoryHandle('nexus-project-vault', { create: false });
    const p = await base.getDirectoryHandle(project.id, { create: false });
    return p.getFileHandle('docs/agent.md', { create: false });
  })();
  const writable = await handle.createWritable({ keepExistingData: false });
  await writable.write(damaged); await writable.close();
  await assert.rejects(h.context.nexusProjectVaultAPI.searchProject(project.id, 'explicit approval', 5), /SHA-256|digest|SOURCE/i);
});

test('Agent-approved draft creation is create-only, bounded and updates the local project manifest', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const source = enc.encode('Original project source stays unchanged.');
  await h.api.prepareSelection([new MemoryFile('README.md', source.length, (start, length) => source.slice(start, start + length))], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  await h.api.buildProjectSearchIndex(project.id);
  const content = '# Reviewed draft\n\nThis file was created locally after approval.';
  const created = await h.context.nexusProjectVaultAPI.saveDraft(project.id, 'NEXUS_Artifacts/review.md', content);
  assert.equal(created.path, 'NEXUS_Artifacts/review.md');
  assert.match(created.contentDigest, /^[a-f0-9]{64}$/);
  const saved = await h.api.getOpfsFile(project.id, created.path);
  assert.equal(await saved.text(), content);
  const record = (await h.api.dbFiles(project.id)).find(item => item.path === created.path);
  assert.equal(record.contentDigest, created.contentDigest);
  const updated = await h.api.dbGet('projects', project.id);
  assert.equal(updated.fileCount, 2);
  assert.equal(updated.completedBytes, source.length + enc.encode(content).length);
  assert.equal(updated.searchIndexStatus, 'stale');
  await assert.rejects(h.context.nexusProjectVaultAPI.saveDraft(project.id, created.path, 'Overwrite attempt'), /ALREADY_EXISTS/);
  await assert.rejects(h.context.nexusProjectVaultAPI.saveDraft(project.id, '../escape.md', content), /Unsafe/);
  await assert.rejects(h.context.nexusProjectVaultAPI.saveDraft(project.id, 'notes/not-allowed.md', content), /AGENT_DRAFT_PATH_MUST_BE_UNDER_NEXUS_ARTIFACTS/);
  await assert.rejects(h.context.nexusProjectVaultAPI.saveDraft(project.id, 'NEXUS_Artifacts/large.md', 'x'.repeat(180_001)), /AGENT_DRAFT_CONTENT_LIMIT/);
});

test('Agent draft recovery completes the IndexedDB manifest from a persisted intent after an interrupted OPFS commit', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const source = enc.encode('Existing project source.');
  await h.api.prepareSelection([new MemoryFile('README.md', source.length, (start, length) => source.slice(start, start + length))], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  const pathName = 'NEXUS_Artifacts/recovered.md';
  const operationId = 'browser-crash-operation-001';
  const content = '# Durable recovered draft\n';
  const bytes = enc.encode(content);
  const digest = await h.api.calculateStreamDigest(new Blob([bytes]).stream(), null, null, 256 * 1024, bytes.length);
  await h.api.dbPut('agentDraftIntents', {
    id: project.id + '::' + pathName, projectId: project.id, path: pathName,
    operationId, size: bytes.length, contentDigest: digest,
    createdAt: '2026-12-13T12:00:00.000Z', status: 'prepared'
  });
  // Simulate a browser interruption after OPFS close but before the files-store manifest write.
  const handle = await h.api.getOpfsFileHandle(project.id, pathName, true);
  const writable = await handle.createWritable({ keepExistingData: false });
  await writable.write(bytes); await writable.close();
  assert.equal((await h.api.dbFiles(project.id)).some(row => row.path === pathName), false);
  await assert.rejects(h.context.nexusProjectVaultAPI.verifyDraft(project.id, pathName, 'different-operation-id'), /INTENT_MISMATCH/);
  const verified = await h.context.nexusProjectVaultAPI.verifyDraft(project.id, pathName, operationId);
  assert.equal(verified.contentDigest, digest);
  assert.equal(verified.operationId, operationId);
  const recoveredRecord = (await h.api.dbFiles(project.id)).find(row => row.path === pathName);
  assert.equal(recoveredRecord.contentDigest, digest);
  assert.equal(await (await h.api.getOpfsFile(project.id, pathName)).text(), content);
  const updated = await h.api.dbGet('projects', project.id);
  assert.equal(updated.fileCount, 2);
  assert.equal(updated.completedBytes, source.length + bytes.length);
  assert.equal(await h.api.dbGet('agentDraftIntents', project.id + '::' + pathName), undefined);
});

test('Agent draft is accepted only after committed OPFS bytes pass SHA-256 readback verification', async () => {
  const h = makeHarness();
  await waitFor(() => h.api && h.elements.get('projectFilesStatus')?.textContent.includes('ready'));
  const enc = new TextEncoder();
  const source = enc.encode('Project source for an approved draft.');
  await h.api.prepareSelection([new MemoryFile('README.md', source.length, (start, length) => source.slice(start, start + length))], 'files');
  await h.api.runImport();
  const project = (await h.api.dbAll('projects'))[0];
  h.opfs.corruptNextReadback = true;
  await assert.rejects(h.context.nexusProjectVaultAPI.saveDraft(project.id, 'NEXUS_Artifacts/readback-check.md', '# Must fail'), /READBACK_DIGEST_MISMATCH/);
  assert.equal((await h.api.dbFiles(project.id)).some(file => file.path === 'NEXUS_Artifacts/readback-check.md'), false);
  assert.equal(h.opfs.content.has(`root/nexus-project-vault/${project.id}/NEXUS_Artifacts/readback-check.md`), false);
});
