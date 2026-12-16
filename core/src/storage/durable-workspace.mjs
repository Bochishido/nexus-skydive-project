/**
 * NEXUS Core 0.21 — durable local workspace mirror and portable backup.
 *
 * The existing synchronous UI stores remain compatible with localStorage. A
 * best-effort IndexedDB mirror is maintained for recovery when individual
 * localStorage entries are missing. Secrets and the Worker URL are excluded.
 * Backups are explicit user downloads; nothing is uploaded or synchronized.
 */
export const WORKSPACE_BACKUP_SCHEMA = 'nexus-workspace-backup-0.21';
export const WORKSPACE_DB_NAME = 'nexus-workspace';
export const WORKSPACE_DB_VERSION = 1;
export const WORKSPACE_BACKUP_MAX_RECORDS = 3;
export const WORKSPACE_BACKUP_MAX_RECORD_BYTES = 5 * 1024 * 1024;
export const WORKSPACE_BACKUP_MAX_TOTAL_BYTES = 12 * 1024 * 1024;

export const WORKSPACE_STORAGE_KEYS = Object.freeze([
  'nexus_core_02_state',
  'nexus_core_08_task_runs',
  'nexus_core_09_simulation'
]);
const ALLOWED_KEYS = new Set(WORKSPACE_STORAGE_KEYS);
const encoder = typeof TextEncoder === 'function' ? new TextEncoder() : null;
function defaultStorage() { try { return globalThis.localStorage || null; } catch { return null; } }
function defaultIndexedDB() { try { return globalThis.indexedDB || null; } catch { return null; } }

function byteLength(value) {
  if (encoder) return encoder.encode(value).byteLength;
  return unescape(encodeURIComponent(value)).length;
}
function isPlainObject(value) {
  return !!value && typeof value === 'object' && !Array.isArray(value) && (Object.getPrototypeOf(value) === Object.prototype || Object.getPrototypeOf(value) === null);
}
function requestResult(request) {
  return new Promise((resolve, reject) => {
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error || new Error('INDEXEDDB_REQUEST_FAILED'));
  });
}
function transactionDone(transaction) {
  return new Promise((resolve, reject) => {
    transaction.oncomplete = () => resolve();
    transaction.onabort = () => reject(transaction.error || new Error('INDEXEDDB_TRANSACTION_ABORTED'));
    transaction.onerror = () => reject(transaction.error || new Error('INDEXEDDB_TRANSACTION_FAILED'));
  });
}
async function sha256(value, cryptoImpl) {
  if (!cryptoImpl?.subtle || !encoder) return null;
  const digest = await cryptoImpl.subtle.digest('SHA-256', encoder.encode(value));
  return [...new Uint8Array(digest)].map(byte => byte.toString(16).padStart(2, '0')).join('');
}
function validateKeyValueShape(key, raw) {
  let parsed;
  try { parsed = JSON.parse(raw); } catch { throw new Error('BACKUP_RECORD_INVALID_JSON'); }
  if (key === 'nexus_core_02_state') {
    if (!isPlainObject(parsed)) throw new Error('BACKUP_APP_STATE_INVALID');
    for (const field of ['missions', 'notes', 'lessons', 'liveRuns', 'memories', 'customTemplates']) {
      if (field in parsed && !Array.isArray(parsed[field])) throw new Error('BACKUP_APP_STATE_INVALID');
    }
  } else if (key === 'nexus_core_08_task_runs') {
    if (!Array.isArray(parsed) || parsed.length > 12) throw new Error('BACKUP_TASK_RUNS_INVALID');
  } else if (key === 'nexus_core_09_simulation') {
    if (!isPlainObject(parsed) || parsed.schema !== 'nexus-simulation-ui-store-0.9') throw new Error('BACKUP_SIMULATION_INVALID');
  } else {
    throw new Error('BACKUP_KEY_NOT_ALLOWED');
  }
  return parsed;
}

export async function inspectWorkspaceBackup(payload, { cryptoImpl = globalThis.crypto } = {}) {
  if (!isPlainObject(payload) || payload.schemaVersion !== WORKSPACE_BACKUP_SCHEMA || !Array.isArray(payload.records)) {
    throw new Error('INVALID_WORKSPACE_BACKUP');
  }
  if (payload.records.length < 1 || payload.records.length > WORKSPACE_BACKUP_MAX_RECORDS) throw new Error('INVALID_WORKSPACE_RECORD_COUNT');
  const seen = new Set();
  let totalBytes = 0;
  const records = [];
  let hashesVerified = true;
  for (const record of payload.records) {
    if (!isPlainObject(record) || typeof record.key !== 'string' || !ALLOWED_KEYS.has(record.key) || seen.has(record.key) || typeof record.value !== 'string') {
      throw new Error('INVALID_WORKSPACE_BACKUP_RECORD');
    }
    seen.add(record.key);
    const size = byteLength(record.value);
    if (size > WORKSPACE_BACKUP_MAX_RECORD_BYTES) throw new Error('WORKSPACE_BACKUP_RECORD_TOO_LARGE');
    totalBytes += size;
    if (totalBytes > WORKSPACE_BACKUP_MAX_TOTAL_BYTES) throw new Error('WORKSPACE_BACKUP_TOO_LARGE');
    validateKeyValueShape(record.key, record.value);
    if (record.byteLength !== undefined && record.byteLength !== size) throw new Error('WORKSPACE_BACKUP_SIZE_MISMATCH');
    if (record.sha256 === undefined) {
      // Missing hashes must never be presented to the user as verified.
      hashesVerified = false;
    } else {
      if (typeof record.sha256 !== 'string' || !/^[a-f0-9]{64}$/i.test(record.sha256)) throw new Error('WORKSPACE_BACKUP_HASH_INVALID');
      const actual = await sha256(record.value, cryptoImpl);
      if (actual && actual !== record.sha256.toLowerCase()) throw new Error('WORKSPACE_BACKUP_HASH_MISMATCH');
      if (!actual) hashesVerified = false;
    }
    records.push({ key: record.key, value: record.value, byteLength: size, sha256: record.sha256 || null });
  }
  return {
    schemaVersion: WORKSPACE_BACKUP_SCHEMA,
    createdAt: typeof payload.createdAt === 'string' && Number.isFinite(Date.parse(payload.createdAt)) ? new Date(payload.createdAt).toISOString() : null,
    appVersion: typeof payload.appVersion === 'string' ? payload.appVersion.slice(0, 40) : 'unknown',
    records,
    totalBytes,
    hashesVerified,
    sections: records.map(record => ({
      key: record.key,
      label: ({
        nexus_core_02_state: 'Projects, drafts, research history and reviewed memory',
        nexus_core_08_task_runs: 'Task Lab runs and checkpoints',
        nexus_core_09_simulation: 'Simulation Lab state and benchmark'
      })[record.key],
      bytes: record.byteLength
    }))
  };
}

export function createWorkspaceStorage({
  indexedDBImpl = defaultIndexedDB(),
  storage = defaultStorage(),
  cryptoImpl = globalThis.crypto,
  now = () => new Date(),
  onStatus = () => {}
} = {}) {
  let db = null;
  let mode = 'not-initialized';
  let lastError = '';
  let suppressBridge = 0;
  let bridgeInstalled = false;
  const pending = new Set();

  function status() {
    return { mode, indexedDbAvailable: !!db, mirroredKeys: WORKSPACE_STORAGE_KEYS.length, pendingWrites: pending.size, lastError };
  }
  function publish() { try { onStatus(status()); } catch { /* UI callbacks must not break persistence. */ } }
  function enqueue(promise) {
    pending.add(promise);
    promise.catch(error => { lastError = String(error?.message || error); publish(); }).finally(() => pending.delete(promise));
    return promise;
  }
  function openDatabase() {
    if (!indexedDBImpl?.open) return Promise.reject(new Error('INDEXEDDB_UNAVAILABLE'));
    return new Promise((resolve, reject) => {
      const request = indexedDBImpl.open(WORKSPACE_DB_NAME, WORKSPACE_DB_VERSION);
      request.onupgradeneeded = () => {
        const database = request.result;
        if (!database.objectStoreNames.contains('items')) database.createObjectStore('items', { keyPath: 'key' });
        if (!database.objectStoreNames.contains('meta')) database.createObjectStore('meta', { keyPath: 'key' });
      };
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error || new Error('INDEXEDDB_OPEN_FAILED'));
      request.onblocked = () => reject(new Error('INDEXEDDB_OPEN_BLOCKED_CLOSE_OLD_TABS'));
    });
  }
  async function listDbRecords() {
    if (!db) return [];
    const tx = db.transaction(['items'], 'readonly');
    const done = transactionDone(tx);
    const records = await requestResult(tx.objectStore('items').getAll());
    await done;
    return records.filter(record => record && ALLOWED_KEYS.has(record.key) && typeof record.value === 'string');
  }
  async function putDbRecord(key, value) {
    if (!db || !ALLOWED_KEYS.has(key)) return false;
    const tx = db.transaction(['items'], 'readwrite');
    const done = transactionDone(tx);
    tx.objectStore('items').put({ key, value, updatedAt: now().toISOString(), byteLength: byteLength(value) });
    await done;
    return true;
  }
  async function deleteDbRecord(key) {
    if (!db || !ALLOWED_KEYS.has(key)) return false;
    const tx = db.transaction(['items'], 'readwrite');
    const done = transactionDone(tx);
    tx.objectStore('items').delete(key);
    await done;
    return true;
  }
  function installBridge() {
    if (bridgeInstalled || !storage) return;
    const prototype = Object.getPrototypeOf(storage);
    const target = prototype && typeof prototype.setItem === 'function' ? prototype : storage;
    const originalSet = target.setItem;
    const originalRemove = target.removeItem;
    if (typeof originalSet !== 'function' || typeof originalRemove !== 'function') return;
    target.setItem = function nexusDurableSetItem(key, value) {
      const result = originalSet.call(this, key, value);
      if (this === storage && suppressBridge === 0 && ALLOWED_KEYS.has(String(key)) && db) enqueue(putDbRecord(String(key), String(value)));
      return result;
    };
    target.removeItem = function nexusDurableRemoveItem(key) {
      const result = originalRemove.call(this, key);
      if (this === storage && suppressBridge === 0 && ALLOWED_KEYS.has(String(key)) && db) enqueue(deleteDbRecord(String(key)));
      return result;
    };
    bridgeInstalled = true;
  }
  async function initialize() {
    if (!storage?.getItem || !storage?.setItem || !storage?.removeItem) {
      mode = 'local-fallback'; lastError = 'LOCAL_STORAGE_UNAVAILABLE'; publish(); return status();
    }
    try {
      db = await openDatabase();
      db.onversionchange = () => { db?.close(); db = null; mode = 'local-fallback'; lastError = 'DATABASE_VERSION_CHANGED_REFRESH_REQUIRED'; publish(); };
      const stored = await listDbRecords();
      const dbKeys = new Set(stored.map(item => item.key));
      suppressBridge += 1;
      try {
        for (const item of stored) {
          if (storage.getItem(item.key) === null) storage.setItem(item.key, item.value);
        }
      } finally { suppressBridge -= 1; }
      // A present localStorage value wins during migration; a missing one is restored from IDB.
      for (const key of WORKSPACE_STORAGE_KEYS) {
        const local = storage.getItem(key);
        if (local !== null) await putDbRecord(key, local);
        else if (!dbKeys.has(key)) await deleteDbRecord(key);
      }
      installBridge();
      mode = 'indexeddb-mirror';
      lastError = '';
    } catch (error) {
      db?.close?.(); db = null;
      mode = 'local-fallback';
      lastError = String(error?.message || error);
    }
    publish();
    return status();
  }
  async function flush() {
    while (pending.size) await Promise.allSettled([...pending]);
    if (db) {
      try {
        for (const key of WORKSPACE_STORAGE_KEYS) {
          const value = storage.getItem(key);
          if (value === null) await deleteDbRecord(key);
          else await putDbRecord(key, value);
        }
      } catch (error) {
        // Keep backup/export available from the synchronous local copy if IDB fails.
        lastError = String(error?.message || error);
        db?.close?.(); db = null; mode = 'local-fallback'; publish();
      }
    }
    return status();
  }
  async function exportBackup({ appVersion = '0.33.2' } = {}) {
    await flush();
    const records = [];
    for (const key of WORKSPACE_STORAGE_KEYS) {
      const value = storage.getItem(key);
      if (value === null) continue;
      validateKeyValueShape(key, value);
      const hash = await sha256(value, cryptoImpl);
      records.push({ key, value, byteLength: byteLength(value), ...(hash ? { sha256: hash } : {}) });
    }
    if (!records.length) throw new Error('WORKSPACE_IS_EMPTY');
    const backup = { schemaVersion: WORKSPACE_BACKUP_SCHEMA, createdAt: now().toISOString(), appVersion, records };
    await inspectWorkspaceBackup(backup, { cryptoImpl });
    return backup;
  }
  async function restoreBackup(payload) {
    const inspected = await inspectWorkspaceBackup(payload, { cryptoImpl });
    const previousLocal = WORKSPACE_STORAGE_KEYS.map(key => ({ key, value: storage.getItem(key) }));
    const previousDb = db ? await listDbRecords() : [];
    const incoming = new Map(inspected.records.map(record => [record.key, record.value]));
    try {
      if (db) {
        const tx = db.transaction(['items'], 'readwrite');
        const done = transactionDone(tx);
        const store = tx.objectStore('items');
        store.clear();
        for (const [key, value] of incoming) store.put({ key, value, updatedAt: now().toISOString(), byteLength: byteLength(value) });
        await done;
      }
      suppressBridge += 1;
      try {
        for (const key of WORKSPACE_STORAGE_KEYS) {
          if (incoming.has(key)) storage.setItem(key, incoming.get(key));
          else storage.removeItem(key);
        }
      } finally { suppressBridge -= 1; }
      mode = db ? 'indexeddb-mirror' : 'local-fallback';
      lastError = '';
      publish();
      return { restored: incoming.size, sections: inspected.sections, mode };
    } catch (error) {
      // Best-effort rollback of both stores; never claim success on a partial restore.
      if (db) {
        const tx = db.transaction(['items'], 'readwrite');
        const done = transactionDone(tx);
        const store = tx.objectStore('items'); store.clear();
        for (const record of previousDb) store.put(record);
        await done.catch(() => {});
      }
      suppressBridge += 1;
      try {
        for (const item of previousLocal) {
          if (item.value === null) storage.removeItem(item.key);
          else storage.setItem(item.key, item.value);
        }
      } catch { /* Rollback is best effort; error is surfaced below. */ }
      finally { suppressBridge -= 1; }
      lastError = String(error?.message || error);
      publish();
      throw new Error('WORKSPACE_RESTORE_ROLLED_BACK: ' + lastError);
    }
  }
  function close() { db?.close?.(); db = null; mode = 'closed'; publish(); }
  return { initialize, status, flush, exportBackup, inspectBackup: payload => inspectWorkspaceBackup(payload, { cryptoImpl }), restoreBackup, close };
}

export function formatWorkspaceStorageStatus(statusValue) {
  if (!statusValue) return 'Checking local storage…';
  if (statusValue.mode === 'indexeddb-mirror' && statusValue.lastError) return 'IndexedDB mirror warning · local browser copy retained: ' + statusValue.lastError;
  if (statusValue.mode === 'indexeddb-mirror') return 'IndexedDB recovery mirror active · local browser copy retained';
  if (statusValue.mode === 'local-fallback') return 'Local browser storage only · IndexedDB backup mirror unavailable';
  if (statusValue.mode === 'closed') return 'Storage connection closed';
  return 'Preparing local storage…';
}
