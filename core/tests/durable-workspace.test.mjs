import test from 'node:test';
import assert from 'node:assert/strict';
import { webcrypto } from 'node:crypto';
import {
  WORKSPACE_BACKUP_SCHEMA,
  WORKSPACE_STORAGE_KEYS,
  createWorkspaceStorage,
  inspectWorkspaceBackup,
  formatWorkspaceStorageStatus
} from '../src/storage/durable-workspace.mjs';

function fakeStorage(initial = {}) {
  const values = new Map(Object.entries(initial));
  return {
    getItem(key) { return values.has(String(key)) ? values.get(String(key)) : null; },
    setItem(key, value) { values.set(String(key), String(value)); },
    removeItem(key) { values.delete(String(key)); },
    dump() { return Object.fromEntries(values); }
  };
}

function fakeIndexedDB() {
  const databases = new Map();
  return {
    open(name, version) {
      const request = {};
      queueMicrotask(() => {
        let data = databases.get(name);
        if (!data) { data = { version: 0, stores: new Map() }; databases.set(name, data); }
        const database = {
          get objectStoreNames() { return { contains: storeName => data.stores.has(storeName) }; },
          createObjectStore(storeName, options = {}) {
            if (!data.stores.has(storeName)) data.stores.set(storeName, new Map());
            return { keyPath: options.keyPath || null };
          },
          transaction(storeNames, mode) {
            const tx = { error: null, mode, pending: 0, objectStore() { return store; } };
            let completionScheduled = false;
            const scheduleCompletion = () => {
              if (tx.pending !== 0 || completionScheduled) return;
              completionScheduled = true;
              setTimeout(() => { completionScheduled = false; if (tx.pending === 0) tx.oncomplete?.(); }, 0);
            };
            function enqueue(req, work) {
              tx.pending += 1;
              queueMicrotask(() => {
                try { req.result = work(); req.onsuccess?.(); }
                catch (error) { req.error = error; tx.error = error; req.onerror?.(); tx.onerror?.(); tx.onabort?.(); }
                finally { tx.pending -= 1; scheduleCompletion(); }
              });
              return req;
            }
            const store = {
              getAll() { return enqueue({}, () => [...data.stores.get('items').values()].map(value => structuredClone(value))); },
              put(record) { return enqueue({}, () => { data.stores.get('items').set(record.key, structuredClone(record)); return record.key; }); },
              delete(key) { return enqueue({}, () => data.stores.get('items').delete(key)); },
              clear() { return enqueue({}, () => data.stores.get('items').clear()); }
            };
            return tx;
          },
          close() {}
        };
        request.result = database;
        if (data.version < version) {
          data.version = version;
          request.onupgradeneeded?.({ target: request });
        }
        queueMicrotask(() => request.onsuccess?.());
      });
      return request;
    },
    _dump(name = 'nexus-workspace') { return [...(databases.get(name)?.stores.get('items')?.values() || [])].map(value => structuredClone(value)); }
  };
}

const baseRecords = [
  { key: 'nexus_core_02_state', value: JSON.stringify({ missions: [], notes: [], lessons: [], liveRuns: [], memories: [], customTemplates: [] }) },
  { key: 'nexus_core_08_task_runs', value: JSON.stringify([]) },
  { key: 'nexus_core_09_simulation', value: JSON.stringify({ schema: 'nexus-simulation-ui-store-0.9', savedAt: '2026-12-12T00:00:00.000Z', world: null, benchmark: null }) }
];

async function makeBackup(records = baseRecords) {
  const withHashes = [];
  for (const record of records) {
    const digest = await webcrypto.subtle.digest('SHA-256', new TextEncoder().encode(record.value));
    const hash = [...new Uint8Array(digest)].map(byte => byte.toString(16).padStart(2, '0')).join('');
    withHashes.push({ ...record, byteLength: new TextEncoder().encode(record.value).length, sha256: hash });
  }
  return { schemaVersion: WORKSPACE_BACKUP_SCHEMA, createdAt: '2026-12-12T00:00:00.000Z', appVersion: '0.27.0', records: withHashes };
}

test('backup inspection accepts the supported app, task and simulation stores', async () => {
  const inspected = await inspectWorkspaceBackup(await makeBackup(), { cryptoImpl: webcrypto });
  assert.equal(inspected.records.length, 3);
  assert.equal(inspected.sections.length, 3);
  assert.equal(inspected.hashesVerified, true);
  assert.deepEqual(inspected.records.map(record => record.key), WORKSPACE_STORAGE_KEYS);
});

test('backup inspection rejects unknown keys, including worker configuration and secrets', async () => {
  const backup = await makeBackup([{ key: 'nexus_worker_url', value: 'https://example.workers.dev' }]);
  await assert.rejects(inspectWorkspaceBackup(backup, { cryptoImpl: webcrypto }), /INVALID_WORKSPACE_BACKUP_RECORD/);
});

test('backup inspection rejects duplicate keys and malformed JSON', async () => {
  const duplicate = await makeBackup([baseRecords[0], baseRecords[0]]);
  await assert.rejects(inspectWorkspaceBackup(duplicate, { cryptoImpl: webcrypto }), /INVALID_WORKSPACE_BACKUP_RECORD/);
  const invalid = await makeBackup([{ key: 'nexus_core_08_task_runs', value: '{broken' }]);
  await assert.rejects(inspectWorkspaceBackup(invalid, { cryptoImpl: webcrypto }), /BACKUP_RECORD_INVALID_JSON/);
});

test('backup inspection validates each store shape and byte length', async () => {
  const badTasks = await makeBackup([{ key: 'nexus_core_08_task_runs', value: JSON.stringify({ not: 'an array' }) }]);
  await assert.rejects(inspectWorkspaceBackup(badTasks, { cryptoImpl: webcrypto }), /BACKUP_TASK_RUNS_INVALID/);
  const mismatch = await makeBackup([baseRecords[0]]);
  mismatch.records[0].byteLength += 1;
  await assert.rejects(inspectWorkspaceBackup(mismatch, { cryptoImpl: webcrypto }), /WORKSPACE_BACKUP_SIZE_MISMATCH/);
});

test('backup inspection detects tampered record hashes', async () => {
  const backup = await makeBackup([baseRecords[0]]);
  backup.records[0].value = backup.records[0].value.replace('notes', 'tasks');
  await assert.rejects(inspectWorkspaceBackup(backup, { cryptoImpl: webcrypto }), /WORKSPACE_BACKUP_HASH_MISMATCH/);
});

test('local fallback exports an explicit portable backup without including worker URL', async () => {
  const storage = fakeStorage({ ...Object.fromEntries(baseRecords.map(item => [item.key, item.value])), nexus_worker_url: 'https://example.workers.dev' });
  const workspace = createWorkspaceStorage({ indexedDBImpl: null, storage, cryptoImpl: webcrypto });
  const initial = await workspace.initialize();
  assert.equal(initial.mode, 'local-fallback');
  const backup = await workspace.exportBackup();
  assert.equal(backup.schemaVersion, WORKSPACE_BACKUP_SCHEMA);
  assert.equal(backup.records.length, 3);
  assert.ok(!backup.records.some(record => record.key === 'nexus_worker_url'));
});

test('restore replaces only the documented workspace stores and leaves worker configuration untouched', async () => {
  const storage = fakeStorage({
    'nexus_core_02_state': JSON.stringify({ missions: [{ id: 'old' }], notes: [], lessons: [] }),
    'nexus_core_08_task_runs': JSON.stringify([]),
    'nexus_worker_url': 'https://private.example.workers.dev'
  });
  const workspace = createWorkspaceStorage({ indexedDBImpl: null, storage, cryptoImpl: webcrypto });
  await workspace.initialize();
  const backup = await makeBackup([baseRecords[0], baseRecords[1]]);
  const result = await workspace.restoreBackup(backup);
  assert.equal(result.restored, 2);
  assert.equal(JSON.parse(storage.getItem('nexus_core_02_state')).missions.length, 0);
  assert.equal(storage.getItem('nexus_core_09_simulation'), null);
  assert.equal(storage.getItem('nexus_worker_url'), 'https://private.example.workers.dev');
});

test('restore rolls local stores back after a local storage failure', async () => {
  const originalState = JSON.stringify({ missions: [{ id: 'before' }], notes: [], lessons: [] });
  const values = new Map([['nexus_core_02_state', originalState]]);
  let fail = false;
  const storage = {
    getItem(key) { return values.has(key) ? values.get(key) : null; },
    setItem(key, value) { if (fail && key === 'nexus_core_08_task_runs') throw new Error('QUOTA_EXCEEDED'); values.set(key, String(value)); },
    removeItem(key) { values.delete(key); }
  };
  const workspace = createWorkspaceStorage({ indexedDBImpl: null, storage, cryptoImpl: webcrypto });
  await workspace.initialize();
  const backup = await makeBackup(baseRecords);
  fail = true;
  await assert.rejects(workspace.restoreBackup(backup), /WORKSPACE_RESTORE_ROLLED_BACK/);
  assert.equal(storage.getItem('nexus_core_02_state'), originalState);
  assert.equal(storage.getItem('nexus_core_08_task_runs'), null);
});

test('storage status explains IndexedDB fallback honestly', () => {
  assert.match(formatWorkspaceStorageStatus({ mode: 'indexeddb-mirror' }), /IndexedDB recovery mirror active/);
  assert.match(formatWorkspaceStorageStatus({ mode: 'local-fallback' }), /IndexedDB backup mirror unavailable/);
});


test('IndexedDB migration mirrors existing localStorage records without replacing them', async () => {
  const idb = fakeIndexedDB();
  const original = JSON.stringify({ missions: [{ id: 'legacy' }], notes: [], lessons: [], memories: [], liveRuns: [], customTemplates: [] });
  const storage = fakeStorage({ 'nexus_core_02_state': original, 'nexus_core_08_task_runs': '[]' });
  const workspace = createWorkspaceStorage({ indexedDBImpl: idb, storage, cryptoImpl: webcrypto });
  const result = await workspace.initialize();
  assert.equal(result.mode, 'indexeddb-mirror');
  const mirrored = idb._dump();
  assert.equal(mirrored.length, 2);
  assert.equal(mirrored.find(item => item.key === 'nexus_core_02_state').value, original);
  assert.equal(storage.getItem('nexus_core_02_state'), original);
});

test('IndexedDB mirror recovers localStorage keys that disappeared between app launches', async () => {
  const idb = fakeIndexedDB();
  const original = JSON.stringify({ missions: [{ id: 'recover-this' }], notes: [], lessons: [], memories: [], liveRuns: [], customTemplates: [] });
  const firstStorage = fakeStorage({ 'nexus_core_02_state': original, 'nexus_core_08_task_runs': '[]' });
  const first = createWorkspaceStorage({ indexedDBImpl: idb, storage: firstStorage, cryptoImpl: webcrypto });
  await first.initialize();
  await first.flush();
  const secondStorage = fakeStorage();
  const second = createWorkspaceStorage({ indexedDBImpl: idb, storage: secondStorage, cryptoImpl: webcrypto });
  const state = await second.initialize();
  assert.equal(state.mode, 'indexeddb-mirror');
  assert.equal(secondStorage.getItem('nexus_core_02_state'), original);
  assert.equal(secondStorage.getItem('nexus_core_08_task_runs'), '[]');
  assert.equal(secondStorage.getItem('nexus_core_09_simulation'), null);
});

test('IndexedDB mirror follows later writes and deletes through the legacy synchronous API', async () => {
  const idb = fakeIndexedDB();
  const storage = fakeStorage();
  const workspace = createWorkspaceStorage({ indexedDBImpl: idb, storage, cryptoImpl: webcrypto });
  await workspace.initialize();
  storage.setItem('nexus_core_08_task_runs', '[]');
  await workspace.flush();
  assert.equal(idb._dump().some(item => item.key === 'nexus_core_08_task_runs'), true);
  storage.removeItem('nexus_core_08_task_runs');
  await workspace.flush();
  assert.equal(idb._dump().some(item => item.key === 'nexus_core_08_task_runs'), false);
});


test('backup preview does not claim hashes are verified when the backup omits them', async () => {
  const backup = await makeBackup([baseRecords[0]]);
  delete backup.records[0].sha256;
  const inspected = await inspectWorkspaceBackup(backup, { cryptoImpl: webcrypto });
  assert.equal(inspected.hashesVerified, false);
});

test('backup preview reports hashes as unchecked when Web Crypto is unavailable', async () => {
  const backup = await makeBackup([baseRecords[0]]);
  const inspected = await inspectWorkspaceBackup(backup, { cryptoImpl: null });
  assert.equal(inspected.hashesVerified, false);
});

test('IndexedDB-backed restore updates the mirror and preserves non-workspace configuration', async () => {
  const idb = fakeIndexedDB();
  const storage = fakeStorage({
    'nexus_core_02_state': JSON.stringify({ missions: [{ id: 'old' }], notes: [], lessons: [] }),
    'nexus_worker_url': 'https://private.example.workers.dev'
  });
  const workspace = createWorkspaceStorage({ indexedDBImpl: idb, storage, cryptoImpl: webcrypto });
  await workspace.initialize();
  const backup = await makeBackup([baseRecords[0], baseRecords[1]]);
  const result = await workspace.restoreBackup(backup);
  await workspace.flush();
  const mirror = idb._dump();
  assert.equal(result.mode, 'indexeddb-mirror');
  assert.equal(JSON.parse(mirror.find(item => item.key === 'nexus_core_02_state').value).missions.length, 0);
  assert.equal(mirror.some(item => item.key === 'nexus_core_09_simulation'), false);
  assert.equal(storage.getItem('nexus_worker_url'), 'https://private.example.workers.dev');
});
