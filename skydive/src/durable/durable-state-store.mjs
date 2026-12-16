import { createHash, randomBytes, randomUUID, timingSafeEqual } from 'node:crypto';
import { DatabaseSync } from 'node:sqlite';
import { mkdirSync, openSync, closeSync, readFileSync, unlinkSync, writeFileSync, chmodSync, lstatSync, existsSync } from 'node:fs';
import path from 'node:path';

const SCHEMA_VERSION = 1;
const MAX_CHECKPOINT_BYTES = 256 * 1024;
const DEVICE_ID = /^[A-Za-z0-9._:-]{8,128}$/;
const SESSION_ID = /^[A-Za-z0-9._:-]{8,128}$/;
const IDEMPOTENCY_KEY = /^[A-Za-z0-9._:-]{8,128}$/;
const SURFACES = new Set(['browser', 'android', 'desktop']);

export class DurableStateError extends Error {
  constructor(code, message, status = 400) {
    super(message);
    this.name = 'DurableStateError';
    this.code = code;
    this.status = status;
  }
}

function fail(code, message, status) {
  throw new DurableStateError(code, message, status);
}

function isRecord(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function sha256(value) {
  return createHash('sha256').update(value).digest('hex');
}

function safeJson(value, maxBytes = MAX_CHECKPOINT_BYTES) {
  let encoded;
  try { encoded = JSON.stringify(value); } catch { fail('INVALID_STATE', 'State must be JSON serializable.'); }
  if (typeof encoded !== 'string' || Buffer.byteLength(encoded) > maxBytes) {
    fail('STATE_TOO_LARGE', `Serialized state must not exceed ${maxBytes} bytes.`, 413);
  }
  let decoded;
  try { decoded = JSON.parse(encoded); } catch { fail('INVALID_STATE', 'State is not valid JSON.'); }
  if (!isRecord(decoded)) fail('INVALID_STATE', 'State must be a JSON object.');
  return { encoded, decoded, digest: sha256(encoded) };
}

function assertId(value, pattern, field) {
  if (typeof value !== 'string' || !pattern.test(value)) fail('INVALID_ARGUMENT', `${field} is invalid.`);
}

function constantTimeStringEqual(left, right) {
  const a = Buffer.from(String(left));
  const b = Buffer.from(String(right));
  return a.length === b.length && timingSafeEqual(a, b);
}

function nowValue(now) {
  const value = now();
  if (!Number.isSafeInteger(value) || value < 0) fail('CLOCK_ERROR', 'Clock must return a non-negative safe integer.');
  return value;
}

/**
 * A single-writer SQLite store. SQLite WAL + synchronous=FULL make committed
 * transitions durable across process death. A process lock prevents a second
 * Skydive supervisor from incorrectly marking the first one's sessions lost.
 */
export class DurableStateStore {
  #db;
  #databasePath;
  #lockPath;
  #lockToken;
  #now;
  #maxCheckpointsPerSession;
  #faultInjector;
  #closed = false;

  constructor({ databasePath, now = Date.now, maxCheckpointsPerSession = 32, busyTimeoutMs = 5_000, faultInjector = undefined } = {}) {
    if (typeof databasePath !== 'string' || !databasePath.trim() || databasePath === ':memory:') {
      fail('INVALID_CONFIGURATION', 'A persistent databasePath is required; in-memory stores are not supported.');
    }
    if (typeof now !== 'function') fail('INVALID_CONFIGURATION', 'now must be a function.');
    if (!Number.isSafeInteger(maxCheckpointsPerSession) || maxCheckpointsPerSession < 2 || maxCheckpointsPerSession > 256) {
      fail('INVALID_CONFIGURATION', 'maxCheckpointsPerSession must be 2–256.');
    }
    if (!Number.isSafeInteger(busyTimeoutMs) || busyTimeoutMs < 100 || busyTimeoutMs > 30_000) {
      fail('INVALID_CONFIGURATION', 'busyTimeoutMs must be 100–30000.');
    }
    if (faultInjector !== undefined && typeof faultInjector !== 'function') fail('INVALID_CONFIGURATION', 'faultInjector must be a function.');

    this.#databasePath = path.resolve(databasePath);
    this.#lockPath = `${this.#databasePath}.lock`;
    this.#now = now;
    this.#maxCheckpointsPerSession = maxCheckpointsPerSession;
    this.#faultInjector = faultInjector;
    mkdirSync(path.dirname(this.#databasePath), { recursive: true, mode: 0o700 });
    try {
      if (existsSync(this.#databasePath) && lstatSync(this.#databasePath).isSymbolicLink()) fail('DATABASE_PATH_UNSAFE', 'Database path must not be a symbolic link.', 403);
      this.#acquireProcessLock();
      this.#db = new DatabaseSync(this.#databasePath);
      chmodSync(this.#databasePath, 0o600);
      this.#db.exec(`
        PRAGMA journal_mode = WAL;
        PRAGMA synchronous = FULL;
        PRAGMA foreign_keys = ON;
        PRAGMA busy_timeout = ${busyTimeoutMs};
        PRAGMA trusted_schema = OFF;
        PRAGMA secure_delete = ON;
        CREATE TABLE IF NOT EXISTS nexus_meta (
          key TEXT PRIMARY KEY,
          value TEXT NOT NULL
        ) STRICT;
        CREATE TABLE IF NOT EXISTS devices (
          device_id TEXT PRIMARY KEY,
          device_name TEXT NOT NULL,
          public_key_der BLOB NOT NULL,
          created_at INTEGER NOT NULL,
          last_seen_at INTEGER NOT NULL,
          revoked_at INTEGER
        ) STRICT;
        CREATE TABLE IF NOT EXISTS pairing_codes (
          code_hash TEXT PRIMARY KEY,
          created_at INTEGER NOT NULL,
          expires_at INTEGER NOT NULL,
          consumed_at INTEGER
        ) STRICT;
        CREATE TABLE IF NOT EXISTS sessions (
          session_id TEXT PRIMARY KEY,
          device_id TEXT NOT NULL REFERENCES devices(device_id),
          surface TEXT NOT NULL CHECK(surface IN ('browser','android','desktop')),
          state TEXT NOT NULL CHECK(state IN ('active','interrupted','closed','expired')),
          created_at INTEGER NOT NULL,
          expires_at INTEGER NOT NULL,
          last_sequence INTEGER NOT NULL DEFAULT 0 CHECK(last_sequence >= 0),
          updated_at INTEGER NOT NULL
        ) STRICT;
        CREATE INDEX IF NOT EXISTS sessions_device_state ON sessions(device_id, state);
        CREATE TABLE IF NOT EXISTS checkpoints (
          session_id TEXT NOT NULL REFERENCES sessions(session_id) ON DELETE CASCADE,
          sequence INTEGER NOT NULL CHECK(sequence > 0),
          payload_json TEXT NOT NULL,
          payload_sha256 TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          PRIMARY KEY(session_id, sequence)
        ) STRICT;
        CREATE TABLE IF NOT EXISTS actions (
          session_id TEXT NOT NULL REFERENCES sessions(session_id) ON DELETE CASCADE,
          idempotency_key TEXT NOT NULL,
          request_hash TEXT NOT NULL,
          state TEXT NOT NULL CHECK(state IN ('reserved','dispatch_started','completed','failed','recovery_required','cancelled_before_dispatch')),
          result_json TEXT,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          reviewed_by TEXT,
          PRIMARY KEY(session_id, idempotency_key)
        ) STRICT;
        CREATE INDEX IF NOT EXISTS actions_recovery ON actions(session_id, state);
        CREATE TABLE IF NOT EXISTS rpc_nonces (
          device_id TEXT NOT NULL REFERENCES devices(device_id) ON DELETE CASCADE,
          nonce TEXT NOT NULL,
          expires_at INTEGER NOT NULL,
          PRIMARY KEY(device_id, nonce)
        ) STRICT;
      `);
      const version = this.#db.prepare("SELECT value FROM nexus_meta WHERE key = 'schema_version'").get();
      if (!version) {
        this.#db.prepare("INSERT INTO nexus_meta(key,value) VALUES('schema_version',?)").run(String(SCHEMA_VERSION));
      } else if (Number(version.value) !== SCHEMA_VERSION) {
        fail('SCHEMA_VERSION_UNSUPPORTED', `Database schema ${version.value} is not supported by this build.`, 500);
      }
      const integrity = this.#db.prepare('PRAGMA quick_check').all();
      if (integrity.length !== 1 || integrity[0].quick_check !== 'ok') fail('DATABASE_INTEGRITY_FAILED', 'SQLite integrity check failed.', 500);
      this.#reconcileProcessDeath();
    } catch (error) {
      try { this.#db?.close(); } catch { /* preserve initialization error */ }
      this.#releaseProcessLock();
      throw error;
    }
  }

  get databasePath() { return this.#databasePath; }

  #acquireProcessLock() {
    this.#lockToken = `${process.pid}:${randomUUID()}`;
    const owner = JSON.stringify({ token: this.#lockToken, pid: process.pid, createdAt: Date.now() });
    try {
      const fd = openSync(this.#lockPath, 'wx', 0o600);
      try { writeFileSync(fd, owner); } finally { closeSync(fd); }
    } catch (error) {
      if (error.code !== 'EEXIST') throw error;
      let prior;
      try { prior = JSON.parse(readFileSync(this.#lockPath, 'utf8')); } catch { fail('STORE_LOCK_UNCERTAIN', 'Store lock exists and its owner cannot be safely identified.', 503); }
      let alive = false;
      if (Number.isSafeInteger(prior.pid) && prior.pid > 0) {
        try { process.kill(prior.pid, 0); alive = true; } catch (probe) { alive = probe.code === 'EPERM'; }
      }
      if (alive) fail('STORE_ALREADY_OPEN', 'The durable store already has a live writer.', 503);
      try { unlinkSync(this.#lockPath); } catch { fail('STORE_LOCK_UNCERTAIN', 'Stale store lock could not be removed safely.', 503); }
      try {
        const fd = openSync(this.#lockPath, 'wx', 0o600);
        try { writeFileSync(fd, owner); } finally { closeSync(fd); }
      } catch { fail('STORE_ALREADY_OPEN', 'Another process acquired the durable store lock.', 503); }
    }
  }

  #releaseProcessLock() {
    if (!this.#lockToken) return;
    try {
      const owner = JSON.parse(readFileSync(this.#lockPath, 'utf8'));
      if (owner.token === this.#lockToken) unlinkSync(this.#lockPath);
    } catch { /* a process crash may already have removed/replaced the lock */ }
    this.#lockToken = undefined;
  }

  #assertOpen() {
    if (this.#closed || !this.#db) fail('STORE_CLOSED', 'Durable store is closed.', 503);
  }

  #transaction(callback) {
    this.#assertOpen();
    this.#db.exec('BEGIN IMMEDIATE');
    try {
      const result = callback();
      this.#db.exec('COMMIT');
      return result;
    } catch (error) {
      try { this.#db.exec('ROLLBACK'); } catch { /* SQLite may already have rolled back */ }
      throw error;
    }
  }

  #reconcileProcessDeath() {
    const now = nowValue(this.#now);
    this.#transaction(() => {
      this.#db.prepare("UPDATE sessions SET state='interrupted',updated_at=? WHERE state='active'").run(now);
      this.#db.prepare("UPDATE actions SET state='recovery_required',updated_at=? WHERE state='dispatch_started'").run(now);
      this.#db.prepare("UPDATE actions SET state='cancelled_before_dispatch',updated_at=? WHERE state='reserved'").run(now);
      this.#db.prepare("UPDATE sessions SET state='expired',updated_at=? WHERE state IN ('active','interrupted') AND expires_at<=?").run(now, now);
      this.#db.prepare('DELETE FROM pairing_codes WHERE expires_at<=? OR consumed_at IS NOT NULL').run(now);
      this.#db.prepare('DELETE FROM rpc_nonces WHERE expires_at<=?').run(now);
    });
  }

  addPairingCode(codeHash, expiresAt) {
    this.#assertOpen();
    if (typeof codeHash !== 'string' || !/^[a-f0-9]{64}$/.test(codeHash) || !Number.isSafeInteger(expiresAt) || expiresAt <= nowValue(this.#now)) {
      fail('INVALID_PAIRING_CODE', 'Pairing code metadata is invalid.');
    }
    this.#db.prepare('INSERT INTO pairing_codes(code_hash,created_at,expires_at) VALUES(?,?,?)')
      .run(codeHash, nowValue(this.#now), expiresAt);
  }

  pairDevice({ codeHash, deviceId, deviceName, publicKeyDer }) {
    this.#assertOpen();
    assertId(deviceId, DEVICE_ID, 'deviceId');
    if (typeof deviceName !== 'string' || deviceName.trim().length < 1 || deviceName.length > 120) fail('INVALID_DEVICE', 'deviceName must contain 1–120 characters.');
    if (!Buffer.isBuffer(publicKeyDer) || publicKeyDer.length < 32 || publicKeyDer.length > 1_024) fail('INVALID_DEVICE_KEY', 'Device public key is invalid.');
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      const code = this.#db.prepare('SELECT expires_at,consumed_at FROM pairing_codes WHERE code_hash=?').get(codeHash);
      if (!code || code.consumed_at !== null || code.expires_at <= now) fail('PAIRING_CODE_INVALID', 'Pairing code is invalid, expired or already consumed.', 401);
      if (this.#db.prepare('SELECT 1 FROM devices WHERE device_id=?').get(deviceId)) fail('DEVICE_ALREADY_REGISTERED', 'Device identifier is already registered.', 409);
      this.#db.prepare('INSERT INTO devices(device_id,device_name,public_key_der,created_at,last_seen_at) VALUES(?,?,?,?,?)')
        .run(deviceId, deviceName.trim(), publicKeyDer, now, now);
      this.#db.prepare('UPDATE pairing_codes SET consumed_at=? WHERE code_hash=? AND consumed_at IS NULL').run(now, codeHash);
      return Object.freeze({ deviceId, deviceName: deviceName.trim(), pairedAt: now });
    });
  }

  getDevice(deviceId) {
    this.#assertOpen();
    assertId(deviceId, DEVICE_ID, 'deviceId');
    const row = this.#db.prepare('SELECT device_id,device_name,public_key_der,created_at,last_seen_at,revoked_at FROM devices WHERE device_id=?').get(deviceId);
    if (!row) return null;
    return Object.freeze({
      deviceId: row.device_id,
      deviceName: row.device_name,
      publicKeyDer: Buffer.from(row.public_key_der),
      createdAt: row.created_at,
      lastSeenAt: row.last_seen_at,
      revokedAt: row.revoked_at,
    });
  }

  consumeRpcNonce(deviceId, nonce, expiresAt) {
    this.#assertOpen();
    assertId(deviceId, DEVICE_ID, 'deviceId');
    if (typeof nonce !== 'string' || !/^[A-Za-z0-9_-]{16,128}$/.test(nonce)) fail('INVALID_NONCE', 'RPC nonce is invalid.', 401);
    if (!Number.isSafeInteger(expiresAt) || expiresAt <= nowValue(this.#now)) fail('INVALID_NONCE', 'RPC nonce expiry is invalid.', 401);
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      const device = this.#db.prepare('SELECT revoked_at FROM devices WHERE device_id=?').get(deviceId);
      if (!device || device.revoked_at !== null) fail('DEVICE_UNAUTHORIZED', 'Device is not paired or has been revoked.', 401);
      this.#db.prepare('DELETE FROM rpc_nonces WHERE expires_at<=?').run(now);
      try {
        this.#db.prepare('INSERT INTO rpc_nonces(device_id,nonce,expires_at) VALUES(?,?,?)').run(deviceId, nonce, expiresAt);
      } catch (error) {
        if (String(error.message).includes('UNIQUE')) fail('RPC_REPLAY_DETECTED', 'RPC nonce has already been used.', 409);
        throw error;
      }
      this.#db.prepare('UPDATE devices SET last_seen_at=? WHERE device_id=?').run(now, deviceId);
      return true;
    });
  }

  revokeDevice(deviceId) {
    this.#assertOpen();
    assertId(deviceId, DEVICE_ID, 'deviceId');
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      const result = this.#db.prepare('UPDATE devices SET revoked_at=? WHERE device_id=? AND revoked_at IS NULL').run(now, deviceId);
      if (Number(result.changes) !== 1) return false;
      this.#db.prepare("UPDATE sessions SET state='interrupted',updated_at=? WHERE device_id=? AND state='active'").run(now, deviceId);
      this.#db.prepare("UPDATE actions SET state='recovery_required',updated_at=? WHERE session_id IN (SELECT session_id FROM sessions WHERE device_id=?) AND state='dispatch_started'").run(now, deviceId);
      this.#db.prepare("UPDATE actions SET state='cancelled_before_dispatch',updated_at=? WHERE session_id IN (SELECT session_id FROM sessions WHERE device_id=?) AND state='reserved'").run(now, deviceId);
      return true;
    });
  }

  createSession({ deviceId, sessionId = randomUUID(), surface, ttlMs = 30 * 60_000 }) {
    this.#assertOpen();
    assertId(deviceId, DEVICE_ID, 'deviceId');
    assertId(sessionId, SESSION_ID, 'sessionId');
    if (!SURFACES.has(surface)) fail('INVALID_SURFACE', 'surface must be browser, android or desktop.');
    if (!Number.isSafeInteger(ttlMs) || ttlMs < 1_000 || ttlMs > 24 * 60 * 60_000) fail('INVALID_TTL', 'Session TTL must be 1,000–86,400,000 ms.');
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      const device = this.#db.prepare('SELECT revoked_at FROM devices WHERE device_id=?').get(deviceId);
      if (!device || device.revoked_at !== null) fail('DEVICE_UNAUTHORIZED', 'Device is not paired or has been revoked.', 401);
      this.#db.prepare('INSERT INTO sessions(session_id,device_id,surface,state,created_at,expires_at,last_sequence,updated_at) VALUES(?,?,? ,\'active\',?,?,0,?)')
        .run(sessionId, deviceId, surface, now, now + ttlMs, now);
      return Object.freeze({ sessionId, deviceId, surface, state: 'active', createdAt: now, expiresAt: now + ttlMs, lastSequence: 0 });
    });
  }

  getSession(sessionId, deviceId) {
    this.#assertOpen();
    assertId(sessionId, SESSION_ID, 'sessionId');
    if (deviceId !== undefined) assertId(deviceId, DEVICE_ID, 'deviceId');
    const row = deviceId
      ? this.#db.prepare('SELECT * FROM sessions WHERE session_id=? AND device_id=?').get(sessionId, deviceId)
      : this.#db.prepare('SELECT * FROM sessions WHERE session_id=?').get(sessionId);
    return row ? Object.freeze({ sessionId: row.session_id, deviceId: row.device_id, surface: row.surface, state: row.state, createdAt: row.created_at, expiresAt: row.expires_at, lastSequence: row.last_sequence, updatedAt: row.updated_at }) : null;
  }

  #ownedSession(sessionId, deviceId, allowedStates = undefined, { allowExpired = false } = {}) {
    assertId(sessionId, SESSION_ID, 'sessionId');
    assertId(deviceId, DEVICE_ID, 'deviceId');
    const session = this.#db.prepare('SELECT * FROM sessions WHERE session_id=? AND device_id=?').get(sessionId, deviceId);
    if (!session) fail('SESSION_NOT_FOUND', 'Session does not exist for this device.', 404);
    const device = this.#db.prepare('SELECT revoked_at FROM devices WHERE device_id=?').get(deviceId);
    if (!device || device.revoked_at !== null) fail('DEVICE_UNAUTHORIZED', 'Device is not paired or has been revoked.', 401);
    if (!allowExpired && session.expires_at <= nowValue(this.#now)) fail('SESSION_EXPIRED', 'Session lease has expired.', 410);
    if (allowedStates && !allowedStates.includes(session.state)) fail('SESSION_STATE_INVALID', `Session state ${session.state} does not allow this operation.`, 409);
    return session;
  }

  writeCheckpoint({ sessionId, deviceId, sequence, state }) {
    this.#assertOpen();
    if (!Number.isSafeInteger(sequence) || sequence < 1) fail('INVALID_SEQUENCE', 'Checkpoint sequence must be a positive integer.');
    const payload = safeJson(state);
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      const session = this.#ownedSession(sessionId, deviceId, ['active']);
      if (sequence !== session.last_sequence + 1) fail('CHECKPOINT_SEQUENCE_CONFLICT', `Expected sequence ${session.last_sequence + 1}; received ${sequence}.`, 409);
      this.#faultInjector?.('checkpoint_before_insert', { sessionId, sequence });
      this.#db.prepare('INSERT INTO checkpoints(session_id,sequence,payload_json,payload_sha256,created_at) VALUES(?,?,?,?,?)')
        .run(sessionId, sequence, payload.encoded, payload.digest, now);
      this.#db.prepare('UPDATE sessions SET last_sequence=?,updated_at=? WHERE session_id=?').run(sequence, now, sessionId);
      this.#faultInjector?.('checkpoint_before_commit', { sessionId, sequence });
      this.#db.prepare(`DELETE FROM checkpoints WHERE session_id=? AND sequence NOT IN (
        SELECT sequence FROM checkpoints WHERE session_id=? ORDER BY sequence DESC LIMIT ?
      )`).run(sessionId, sessionId, this.#maxCheckpointsPerSession);
      this.#faultInjector?.('checkpoint_after_prune_before_commit', { sessionId, sequence });
      return Object.freeze({ sessionId, sequence, digest: payload.digest, createdAt: now });
    });
  }

  readLatestCheckpoint({ sessionId, deviceId }) {
    this.#assertOpen();
    this.#ownedSession(sessionId, deviceId, ['active', 'interrupted', 'closed', 'expired'], { allowExpired: true });
    const rows = this.#db.prepare('SELECT sequence,payload_json,payload_sha256,created_at FROM checkpoints WHERE session_id=? ORDER BY sequence DESC')
      .all(sessionId);
    let corruptCount = 0;
    for (const row of rows) {
      if (!constantTimeStringEqual(sha256(row.payload_json), row.payload_sha256)) { corruptCount += 1; continue; }
      let state;
      try { state = JSON.parse(row.payload_json); } catch { corruptCount += 1; continue; }
      if (!isRecord(state)) { corruptCount += 1; continue; }
      return Object.freeze({
        sessionId,
        sequence: row.sequence,
        state,
        digest: row.payload_sha256,
        createdAt: row.created_at,
        recoveredFromOlderCheckpoint: corruptCount > 0,
        skippedCorruptCheckpoints: corruptCount,
      });
    }
    if (corruptCount > 0) fail('CHECKPOINTS_CORRUPT', 'No valid checkpoint remains for this session.', 500);
    return null;
  }

  reserveAction({ sessionId, deviceId, idempotencyKey, requestHash }) {
    this.#assertOpen();
    assertId(idempotencyKey, IDEMPOTENCY_KEY, 'idempotencyKey');
    if (typeof requestHash !== 'string' || !/^[a-f0-9]{64}$/.test(requestHash)) fail('INVALID_REQUEST_HASH', 'requestHash must be a SHA-256 hex digest.');
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      this.#ownedSession(sessionId, deviceId, ['active']);
      const existing = this.#db.prepare('SELECT * FROM actions WHERE session_id=? AND idempotency_key=?').get(sessionId, idempotencyKey);
      if (existing) {
        if (!constantTimeStringEqual(existing.request_hash, requestHash)) fail('IDEMPOTENCY_CONFLICT', 'Idempotency key was previously used for a different request.', 409);
        return Object.freeze({ sessionId, idempotencyKey, requestHash, state: existing.state, replay: true, result: existing.result_json ? JSON.parse(existing.result_json) : null });
      }
      this.#db.prepare('INSERT INTO actions(session_id,idempotency_key,request_hash,state,created_at,updated_at) VALUES(?,?,? ,\'reserved\',?,?)')
        .run(sessionId, idempotencyKey, requestHash, now, now);
      return Object.freeze({ sessionId, idempotencyKey, requestHash, state: 'reserved', replay: false, result: null });
    });
  }

  markDispatchStarted({ sessionId, deviceId, idempotencyKey }) {
    this.#assertOpen();
    assertId(idempotencyKey, IDEMPOTENCY_KEY, 'idempotencyKey');
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      this.#ownedSession(sessionId, deviceId, ['active']);
      const result = this.#db.prepare("UPDATE actions SET state='dispatch_started',updated_at=? WHERE session_id=? AND idempotency_key=? AND state='reserved'")
        .run(now, sessionId, idempotencyKey);
      if (Number(result.changes) !== 1) fail('ACTION_STATE_CONFLICT', 'Action is not reserved and cannot begin dispatch.', 409);
      return Object.freeze({ sessionId, idempotencyKey, state: 'dispatch_started', updatedAt: now });
    });
  }

  completeAction({ sessionId, deviceId, idempotencyKey, result: outcome }) {
    this.#assertOpen();
    assertId(idempotencyKey, IDEMPOTENCY_KEY, 'idempotencyKey');
    const serialized = safeJson(outcome, 64 * 1024).encoded;
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      this.#ownedSession(sessionId, deviceId, ['active']);
      const row = this.#db.prepare('SELECT state,result_json FROM actions WHERE session_id=? AND idempotency_key=?').get(sessionId, idempotencyKey);
      if (!row) fail('ACTION_NOT_FOUND', 'Action does not exist.', 404);
      if (row.state === 'completed') {
        if (row.result_json !== serialized) fail('ACTION_RESULT_CONFLICT', 'Completed action has a different durable result.', 409);
        return Object.freeze({ sessionId, idempotencyKey, state: 'completed', replay: true, result: JSON.parse(row.result_json) });
      }
      if (row.state !== 'dispatch_started') fail('ACTION_STATE_CONFLICT', `Cannot complete action in state ${row.state}.`, 409);
      this.#db.prepare("UPDATE actions SET state='completed',result_json=?,updated_at=? WHERE session_id=? AND idempotency_key=?")
        .run(serialized, now, sessionId, idempotencyKey);
      return Object.freeze({ sessionId, idempotencyKey, state: 'completed', replay: false, result: JSON.parse(serialized) });
    });
  }

  failReservedAction({ sessionId, deviceId, idempotencyKey, result }) {
    this.#assertOpen();
    assertId(idempotencyKey, IDEMPOTENCY_KEY, 'idempotencyKey');
    const serialized = safeJson(result, 64 * 1024).encoded;
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      this.#ownedSession(sessionId, deviceId, ['active']);
      const update = this.#db.prepare("UPDATE actions SET state='failed',result_json=?,updated_at=? WHERE session_id=? AND idempotency_key=? AND state='reserved'")
        .run(serialized, now, sessionId, idempotencyKey);
      if (Number(update.changes) !== 1) fail('ACTION_STATE_CONFLICT', 'Only a reserved action can be failed before dispatch.', 409);
      return Object.freeze({ sessionId, idempotencyKey, state: 'failed', result: JSON.parse(serialized) });
    });
  }

  markActionRecoveryRequired({ sessionId, deviceId, idempotencyKey, result }) {
    this.#assertOpen();
    assertId(idempotencyKey, IDEMPOTENCY_KEY, 'idempotencyKey');
    const serialized = safeJson(result, 64 * 1024).encoded;
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      this.#ownedSession(sessionId, deviceId, ['active']);
      const update = this.#db.prepare("UPDATE actions SET state='recovery_required',result_json=?,updated_at=? WHERE session_id=? AND idempotency_key=? AND state='dispatch_started'")
        .run(serialized, now, sessionId, idempotencyKey);
      if (Number(update.changes) !== 1) fail('ACTION_STATE_CONFLICT', 'Only a dispatched action can require recovery.', 409);
      return Object.freeze({ sessionId, idempotencyKey, state: 'recovery_required', result: JSON.parse(serialized) });
    });
  }

  reconcileAction({ sessionId, deviceId, idempotencyKey, outcome, result = {}, reviewedBy }) {
    this.#assertOpen();
    if (!['executed', 'not_executed'].includes(outcome)) fail('INVALID_RECONCILIATION', 'outcome must be executed or not_executed.');
    if (typeof reviewedBy !== 'string' || reviewedBy.trim().length < 2 || reviewedBy.length > 128) fail('REVIEW_REQUIRED', 'A named human reviewer is required.');
    const serialized = safeJson(result, 64 * 1024).encoded;
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      this.#ownedSession(sessionId, deviceId, ['active', 'interrupted', 'expired'], { allowExpired: true });
      const row = this.#db.prepare('SELECT state FROM actions WHERE session_id=? AND idempotency_key=?').get(sessionId, idempotencyKey);
      if (!row) fail('ACTION_NOT_FOUND', 'Action does not exist.', 404);
      if (row.state !== 'recovery_required') fail('ACTION_STATE_CONFLICT', 'Only an action marked recovery_required can be reconciled.', 409);
      const nextState = outcome === 'executed' ? 'completed' : 'failed';
      this.#db.prepare('UPDATE actions SET state=?,result_json=?,reviewed_by=?,updated_at=? WHERE session_id=? AND idempotency_key=?')
        .run(nextState, serialized, reviewedBy.trim(), now, sessionId, idempotencyKey);
      return Object.freeze({ sessionId, idempotencyKey, state: nextState, reviewedBy: reviewedBy.trim(), result: JSON.parse(serialized) });
    });
  }

  getRecoveryState({ sessionId, deviceId }) {
    this.#assertOpen();
    const session = this.#ownedSession(sessionId, deviceId, ['active', 'interrupted', 'closed', 'expired'], { allowExpired: true });
    const actions = this.#db.prepare("SELECT idempotency_key,request_hash,state,result_json,created_at,updated_at,reviewed_by FROM actions WHERE session_id=? AND state IN ('recovery_required','cancelled_before_dispatch','reserved','dispatch_started') ORDER BY created_at")
      .all(sessionId).map((row) => Object.freeze({
        idempotencyKey: row.idempotency_key,
        requestHash: row.request_hash,
        state: row.state,
        result: row.result_json ? JSON.parse(row.result_json) : null,
        createdAt: row.created_at,
        updatedAt: row.updated_at,
        reviewedBy: row.reviewed_by,
      }));
    return Object.freeze({ session: Object.freeze({ sessionId, deviceId, surface: session.surface, state: session.state, expiresAt: session.expires_at, lastSequence: session.last_sequence }), actions: Object.freeze(actions) });
  }

  recoverSession({ sessionId, deviceId }) {
    this.#assertOpen();
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      const session = this.#ownedSession(sessionId, deviceId, ['interrupted']);
      this.#db.prepare("UPDATE sessions SET state='active',updated_at=? WHERE session_id=? AND device_id=? AND state='interrupted'")
        .run(now, sessionId, deviceId);
      const updated = this.#db.prepare('SELECT surface,expires_at,last_sequence FROM sessions WHERE session_id=?').get(sessionId);
      const rows = this.#db.prepare("SELECT idempotency_key,state,request_hash FROM actions WHERE session_id=? AND state IN ('recovery_required','cancelled_before_dispatch') ORDER BY created_at")
        .all(sessionId);
      return Object.freeze({
        sessionId,
        state: 'active',
        surface: updated.surface,
        expiresAt: updated.expires_at,
        lastSequence: updated.last_sequence,
        checkpoint: this.readLatestCheckpoint({ sessionId, deviceId }),
        actions: Object.freeze(rows.map((row) => Object.freeze({ idempotencyKey: row.idempotency_key, state: row.state, requestHash: row.request_hash }))),
      });
    });
  }

  closeSession({ sessionId, deviceId }) {
    this.#assertOpen();
    assertId(sessionId, SESSION_ID, 'sessionId');
    assertId(deviceId, DEVICE_ID, 'deviceId');
    const now = nowValue(this.#now);
    const result = this.#db.prepare("UPDATE sessions SET state='closed',updated_at=? WHERE session_id=? AND device_id=? AND state IN ('active','interrupted')")
      .run(now, sessionId, deviceId);
    if (Number(result.changes) !== 1) fail('SESSION_STATE_CONFLICT', 'Session is missing or already closed.', 409);
    return Object.freeze({ sessionId, state: 'closed', updatedAt: now });
  }

  sweep() {
    this.#assertOpen();
    const now = nowValue(this.#now);
    return this.#transaction(() => {
      const pairing = this.#db.prepare('DELETE FROM pairing_codes WHERE expires_at<=? OR consumed_at IS NOT NULL').run(now);
      const nonces = this.#db.prepare('DELETE FROM rpc_nonces WHERE expires_at<=?').run(now);
      const sessions = this.#db.prepare("UPDATE sessions SET state='expired',updated_at=? WHERE expires_at<=? AND state IN ('active','interrupted')").run(now, now);
      const devices = this.#db.prepare('DELETE FROM devices WHERE revoked_at IS NOT NULL AND revoked_at<? AND NOT EXISTS (SELECT 1 FROM sessions WHERE sessions.device_id=devices.device_id)').run(now - 30 * 24 * 60 * 60_000);
      return Object.freeze({ pairingCodesDeleted: Number(pairing.changes), noncesDeleted: Number(nonces.changes), sessionsExpired: Number(sessions.changes), revokedDevicesDeleted: Number(devices.changes) });
    });
  }

  integrityCheck() {
    this.#assertOpen();
    const rows = this.#db.prepare('PRAGMA integrity_check').all();
    return Object.freeze({ ok: rows.length === 1 && rows[0].integrity_check === 'ok', results: Object.freeze(rows.map((row) => row.integrity_check)) });
  }

  close() {
    if (this.#closed) return;
    this.#closed = true;
    try { this.#db?.close(); } finally { this.#releaseProcessLock(); }
    this.#db = undefined;
  }
}

export function hashPairingCode(code) {
  if (typeof code !== 'string' || code.length < 20 || code.length > 128) fail('INVALID_PAIRING_CODE', 'Pairing code is invalid.');
  return sha256(code);
}

export function canonicalRequest({ method, path: requestPath, timestamp, nonce, body }) {
  if (typeof method !== 'string' || typeof requestPath !== 'string' || !Number.isSafeInteger(timestamp) || typeof nonce !== 'string' || !Buffer.isBuffer(body)) {
    fail('INVALID_RPC_SIGNATURE_INPUT', 'RPC signature fields are invalid.');
  }
  return Buffer.from(`${method.toUpperCase()}\n${requestPath}\n${timestamp}\n${nonce}\n${sha256(body)}`, 'utf8');
}
