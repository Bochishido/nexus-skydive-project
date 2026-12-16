/**
 * NEXUS Core 0.27 — durable browser-local Agent Run repository.
 * IndexedDB checkpoints are local to the app origin; no cloud sync is implied.
 */
import { validateAgentRun, verifyLegacyAgentRun, recoverInterruptedAgentRun } from '../runtime/agent-runtime.mjs';
import { sealSha256Record, verifySha256Record } from '../crypto/integrity.mjs';

export const AGENT_STORE_DB_NAME = 'nexus-agent-runs';
export const AGENT_STORE_DB_VERSION = 1;
export const AGENT_STORE_LIMIT = 30;

function requestResult(request) {
  return new Promise((resolve, reject) => {
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error || new Error('AGENT_STORE_REQUEST_FAILED'));
  });
}
function transactionDone(tx) {
  return new Promise((resolve, reject) => {
    tx.oncomplete = () => resolve();
    tx.onabort = () => reject(tx.error || new Error('AGENT_STORE_TRANSACTION_ABORTED'));
    tx.onerror = () => reject(tx.error || new Error('AGENT_STORE_TRANSACTION_FAILED'));
  });
}

function createIndexedDbBackend(indexedDBImpl) {
  let dbPromise = null;
  function open() {
    if (dbPromise) return dbPromise;
    const pending = new Promise((resolve, reject) => {
      if (!indexedDBImpl?.open) { reject(new Error('INDEXEDDB_UNAVAILABLE')); return; }
      let settled = false;
      const request = indexedDBImpl.open(AGENT_STORE_DB_NAME, AGENT_STORE_DB_VERSION);
      request.onupgradeneeded = () => {
        const db = request.result;
        if (!db.objectStoreNames.contains('runs')) {
          const store = db.createObjectStore('runs', { keyPath: 'id' });
          store.createIndex('updatedAt', 'updatedAt', { unique: false });
        }
      };
      request.onsuccess = () => {
        if (settled) { request.result.close?.(); return; }
        settled = true;
        request.result.onversionchange = () => request.result.close();
        resolve(request.result);
      };
      request.onerror = () => { if (!settled) { settled = true; reject(request.error || new Error('AGENT_STORE_OPEN_FAILED')); } };
      request.onblocked = () => { if (!settled) { settled = true; reject(new Error('AGENT_STORE_OPEN_BLOCKED_CLOSE_OLD_TABS')); } };
    });
    dbPromise = pending;
    pending.catch(() => { if (dbPromise === pending) dbPromise = null; });
    return pending;
  }
  return {
    async get(id) {
      const db = await open(); const tx = db.transaction('runs', 'readonly'); const done = transactionDone(tx);
      const value = await requestResult(tx.objectStore('runs').get(id)); await done; return value || null;
    },
    async getAll() {
      const db = await open(); const tx = db.transaction('runs', 'readonly'); const done = transactionDone(tx);
      const values = await requestResult(tx.objectStore('runs').getAll()); await done; return values;
    },
    async put(record) {
      const db = await open(); const tx = db.transaction('runs', 'readwrite'); const done = transactionDone(tx);
      tx.objectStore('runs').put(record); await done; return true;
    },
    async delete(id) {
      const db = await open(); const tx = db.transaction('runs', 'readwrite'); const done = transactionDone(tx);
      tx.objectStore('runs').delete(id); await done; return true;
    }
  };
}

export function createAgentRunRepository({ backend, indexedDBImpl = globalThis.indexedDB, locksImpl = globalThis.navigator?.locks, now = () => new Date(), limit = AGENT_STORE_LIMIT } = {}) {
  const db = backend || createIndexedDbBackend(indexedDBImpl);
  if (!Number.isInteger(limit) || limit < 1 || limit > 100) throw new Error('INVALID_AGENT_STORE_LIMIT');
  // Serialize mutations in this page and across tabs where Web Locks exists.
  // IndexedDB remains the source of truth; locks only prevent last-writer races.
  let writeQueue = Promise.resolve();
  function withWriteLock(task) {
    const execute = async () => locksImpl?.request
      ? locksImpl.request('nexus-agent-run-store-write', { mode: 'exclusive' }, task)
      : task();
    const pending = writeQueue.then(execute, execute);
    writeQueue = pending.catch(() => {});
    return pending;
  }
  async function saveUnlocked(run) {
    if (!validateAgentRun(run)) throw new Error('INVALID_AGENT_RUN_CHECKPOINT');
    const integrity = await sealSha256Record('agent-run', run.id, run);
    await db.put({ id: run.id, updatedAt: run.updatedAt, savedAt: now().toISOString(), run, integrity });
    const all = (await db.getAll()).sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt)));
    for (const stale of all.slice(limit)) await db.delete(stale.id);
    return run;
  }
  async function save(run) { return withWriteLock(() => saveUnlocked(run)); }
  async function load(id) {
    const record = await db.get(id);
    if (!record || record.id !== id || record.run?.id !== id || !validateAgentRun(record.run)) return null;
    if (!record.integrity) { if (!verifyLegacyAgentRun(record.run)) return null; await saveUnlocked(record.run); return record.run; }
    return await verifySha256Record(record.integrity, 'agent-run', id, record.run) ? record.run : null;
  }
  async function list() {
    const all = await db.getAll();
    const runs = [];
    for (const record of all) {
      if (!record || record.id !== record.run?.id || !validateAgentRun(record.run)) continue;
      if (!record.integrity) { if (verifyLegacyAgentRun(record.run)) { await saveUnlocked(record.run); runs.push(record.run); } continue; }
      if (await verifySha256Record(record.integrity, 'agent-run', record.id, record.run)) runs.push(record.run);
    }
    return runs.sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt))).slice(0, limit);
  }
  async function remove(id) { return withWriteLock(async () => { await db.delete(id); return true; }); }
  async function recover() {
    return withWriteLock(async () => {
      const all = await db.getAll();
      const records = [];
      for (const record of all) {
        if (!record || record.id !== record.run?.id || !validateAgentRun(record.run)) continue;
        if (!record.integrity) { if (verifyLegacyAgentRun(record.run)) records.push(record); continue; }
        if (await verifySha256Record(record.integrity, 'agent-run', record.id, record.run)) records.push(record);
      }
      const recovered = [];
      for (const record of records) {
        const next = recoverInterruptedAgentRun(record.run, { now: now() });
        if (next !== record.run && next.revision !== record.run.revision) {
          await saveUnlocked(next);
          recovered.push(next);
        }
      }
      return recovered;
    });
  }
  return Object.freeze({ save, load, list, remove, recover });
}
