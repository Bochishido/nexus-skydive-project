import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { generateKeyPairSync } from 'node:crypto';
import { DatabaseSync } from 'node:sqlite';
import { DurableStateError, DurableStateStore, hashPairingCode } from '../../src/durable/durable-state-store.mjs';

const storeModule = fileURLToPath(new URL('../../src/durable/durable-state-store.mjs', import.meta.url));

function fixture(t, options = {}) {
  const directory = mkdtempSync(path.join(tmpdir(), 'nexus-durable-test-'));
  const databasePath = path.join(directory, 'state.sqlite');
  let store = new DurableStateStore({ databasePath, ...options });
  t.after(() => {
    try { store?.close(); } catch { /* already closed */ }
    rmSync(directory, { recursive: true, force: true });
  });
  return {
    directory,
    databasePath,
    get store() { return store; },
    close() { store?.close(); store = undefined; },
    reopen(extra = {}) { store?.close(); store = new DurableStateStore({ databasePath, ...options, ...extra }); return store; },
  };
}

function seedDevice(store, deviceId = 'device-store-0001') {
  const { publicKey } = generateKeyPairSync('ed25519');
  const code = `pair-code-${deviceId}-very-long-random-value`;
  store.addPairingCode(hashPairingCode(code), 1_900_000_000_000);
  store.pairDevice({ codeHash: hashPairingCode(code), deviceId, deviceName: 'Store test device', publicKeyDer: publicKey.export({ format: 'der', type: 'spki' }) });
  return deviceId;
}

function childExit(code, args) {
  return new Promise((resolve, reject) => {
    const child = spawn(process.execPath, ['--input-type=module', '-e', code, ...args], { stdio: 'ignore' });
    child.once('error', reject);
    child.once('close', (exitCode, signal) => resolve({ exitCode, signal }));
  });
}

test('creates a persistent SQLite WAL store with a strict process lock', (t) => {
  const f = fixture(t);
  assert.equal(f.store.integrityCheck().ok, true);
  assert.throws(() => new DurableStateStore({ databasePath: f.databasePath }), (error) => error.code === 'STORE_ALREADY_OPEN');
  f.close();
  const reopened = f.reopen();
  assert.equal(reopened.integrityCheck().ok, true);
});

test('persists checkpoint versions across process restart and requires explicit recovery', (t) => {
  const f = fixture(t);
  const deviceId = seedDevice(f.store);
  const session = f.store.createSession({ deviceId, surface: 'desktop' });
  const first = f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 1, state: { counter: 1, nested: { ok: true } } });
  const second = f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 2, state: { counter: 2 } });
  assert.notEqual(first.digest, second.digest);
  assert.equal(f.store.readLatestCheckpoint({ sessionId: session.sessionId, deviceId }).state.counter, 2);
  f.reopen();
  assert.equal(f.store.getSession(session.sessionId, deviceId).state, 'interrupted');
  assert.equal(f.store.readLatestCheckpoint({ sessionId: session.sessionId, deviceId }).sequence, 2);
  const recovered = f.store.recoverSession({ sessionId: session.sessionId, deviceId });
  assert.equal(recovered.state, 'active');
  assert.equal(recovered.checkpoint.state.counter, 2);
  assert.equal(f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 3, state: { counter: 3 } }).sequence, 3);
});

test('enforces checkpoint compare-and-swap, bounded JSON and safe retention', (t) => {
  const f = fixture(t, { maxCheckpointsPerSession: 2 });
  const deviceId = seedDevice(f.store);
  const session = f.store.createSession({ deviceId, surface: 'browser' });
  f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 1, state: { value: 1 } });
  assert.throws(() => f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 3, state: { value: 3 } }), (error) => error.code === 'CHECKPOINT_SEQUENCE_CONFLICT');
  assert.throws(() => f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 2, state: 'not-an-object' }), (error) => error.code === 'INVALID_STATE');
  assert.throws(() => f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 2, state: { text: 'x'.repeat(300_000) } }), (error) => error.code === 'STATE_TOO_LARGE');
  f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 2, state: { value: 2 } });
  f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 3, state: { value: 3 } });
  const db = new DatabaseSync(f.databasePath);
  const count = db.prepare('SELECT count(*) AS total FROM checkpoints WHERE session_id=?').get(session.sessionId).total;
  db.close();
  assert.equal(count, 2);
  assert.equal(f.store.readLatestCheckpoint({ sessionId: session.sessionId, deviceId }).sequence, 3);
});

test('falls back to the newest intact checkpoint when a newer checkpoint fails its digest', (t) => {
  const f = fixture(t);
  const deviceId = seedDevice(f.store);
  const session = f.store.createSession({ deviceId, surface: 'browser' });
  f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 1, state: { stable: 'previous' } });
  f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 2, state: { stable: 'newer' } });
  const db = new DatabaseSync(f.databasePath);
  db.prepare('UPDATE checkpoints SET payload_json=? WHERE session_id=? AND sequence=2').run('{"stable":"tampered"}', session.sessionId);
  db.close();
  const recovered = f.store.readLatestCheckpoint({ sessionId: session.sessionId, deviceId });
  assert.equal(recovered.sequence, 1);
  assert.equal(recovered.state.stable, 'previous');
  assert.equal(recovered.recoveredFromOlderCheckpoint, true);
  assert.equal(recovered.skippedCorruptCheckpoints, 1);
});

test('rolls back an incomplete checkpoint transaction after an actual SIGKILL', async (t) => {
  const f = fixture(t);
  const deviceId = seedDevice(f.store);
  const session = f.store.createSession({ deviceId, surface: 'desktop' });
  f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 1, state: { value: 'committed' } });
  f.close();
  const code = `
    import { DurableStateStore } from ${JSON.stringify(storeModule)};
    const [databasePath, deviceId, sessionId] = process.argv.slice(1);
    const store = new DurableStateStore({ databasePath, faultInjector(stage) { if (stage === 'checkpoint_before_commit') process.kill(process.pid, 'SIGKILL'); } });
    store.recoverSession({ sessionId, deviceId });
    store.writeCheckpoint({ sessionId, deviceId, sequence: 2, state: { value: 'must-rollback' } });
  `;
  const child = await childExit(code, [f.databasePath, deviceId, session.sessionId]);
  assert.equal(child.signal, 'SIGKILL');
  f.reopen();
  assert.equal(f.store.getSession(session.sessionId, deviceId).state, 'interrupted');
  const checkpoint = f.store.readLatestCheckpoint({ sessionId: session.sessionId, deviceId });
  assert.equal(checkpoint.sequence, 1);
  assert.equal(checkpoint.state.value, 'committed');
  assert.equal(f.store.integrityCheck().ok, true);
});

test('recovers a checkpoint committed immediately before an actual SIGKILL', async (t) => {
  const f = fixture(t);
  const deviceId = seedDevice(f.store);
  const session = f.store.createSession({ deviceId, surface: 'desktop' });
  f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId, sequence: 1, state: { value: 1 } });
  f.close();
  const code = `
    import { DurableStateStore } from ${JSON.stringify(storeModule)};
    const [databasePath, deviceId, sessionId] = process.argv.slice(1);
    const store = new DurableStateStore({ databasePath });
    store.recoverSession({ sessionId, deviceId });
    store.writeCheckpoint({ sessionId, deviceId, sequence: 2, state: { value: 2, durable: true } });
    process.kill(process.pid, 'SIGKILL');
  `;
  const child = await childExit(code, [f.databasePath, deviceId, session.sessionId]);
  assert.equal(child.signal, 'SIGKILL');
  f.reopen();
  const checkpoint = f.store.readLatestCheckpoint({ sessionId: session.sessionId, deviceId });
  assert.equal(checkpoint.sequence, 2);
  assert.equal(checkpoint.state.durable, true);
});

test('turns interrupted dispatch into recovery_required and never silently retries', async (t) => {
  const f = fixture(t);
  const deviceId = seedDevice(f.store);
  const session = f.store.createSession({ deviceId, surface: 'android' });
  const key = 'action-process-death-01';
  const hash = 'b'.repeat(64);
  f.store.reserveAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, requestHash: hash });
  f.store.markDispatchStarted({ sessionId: session.sessionId, deviceId, idempotencyKey: key });
  f.close();
  f.reopen();
  const beforeReview = f.store.getRecoveryState({ sessionId: session.sessionId, deviceId });
  assert.equal(beforeReview.session.state, 'interrupted');
  assert.equal(beforeReview.actions[0].state, 'recovery_required');
  assert.throws(() => f.store.reserveAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, requestHash: hash }), (error) => error.code === 'SESSION_STATE_INVALID');
  f.store.recoverSession({ sessionId: session.sessionId, deviceId });
  const duplicate = f.store.reserveAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, requestHash: hash });
  assert.equal(duplicate.replay, true);
  assert.equal(duplicate.state, 'recovery_required');
  assert.throws(() => f.store.markDispatchStarted({ sessionId: session.sessionId, deviceId, idempotencyKey: key }), (error) => error.code === 'ACTION_STATE_CONFLICT');
  const reconciled = f.store.reconcileAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, outcome: 'not_executed', result: { reason: 'verified_not_sent' }, reviewedBy: 'operator-01' });
  assert.equal(reconciled.state, 'failed');
  assert.equal(reconciled.reviewedBy, 'operator-01');
});

test('reconciles dispatch state after the owning process is killed by SIGKILL', async (t) => {
  const f = fixture(t);
  const deviceId = seedDevice(f.store);
  const session = f.store.createSession({ deviceId, surface: 'desktop' });
  f.close();
  const code = `
    import { DurableStateStore } from ${JSON.stringify(storeModule)};
    const [databasePath, deviceId, sessionId] = process.argv.slice(1);
    const store = new DurableStateStore({ databasePath });
    store.recoverSession({ sessionId, deviceId });
    store.reserveAction({ sessionId, deviceId, idempotencyKey: 'action-hard-crash-001', requestHash: 'a'.repeat(64) });
    store.markDispatchStarted({ sessionId, deviceId, idempotencyKey: 'action-hard-crash-001' });
    process.kill(process.pid, 'SIGKILL');
  `;
  const child = await childExit(code, [f.databasePath, deviceId, session.sessionId]);
  assert.equal(child.signal, 'SIGKILL');
  f.reopen();
  const recovered = f.store.getRecoveryState({ sessionId: session.sessionId, deviceId });
  assert.equal(recovered.session.state, 'interrupted');
  assert.equal(recovered.actions[0].state, 'recovery_required');
  assert.throws(() => f.store.markDispatchStarted({ sessionId: session.sessionId, deviceId, idempotencyKey: 'action-hard-crash-001' }), (error) => error.code === 'SESSION_STATE_INVALID');
  const resumed = f.store.recoverSession({ sessionId: session.sessionId, deviceId });
  assert.equal(resumed.actions[0].state, 'recovery_required');
});

test('idempotency reservations are durable and reject key reuse with a different fingerprint', (t) => {
  const f = fixture(t);
  const deviceId = seedDevice(f.store);
  const session = f.store.createSession({ deviceId, surface: 'browser' });
  const key = 'action-idempotent-0001';
  const hash = 'c'.repeat(64);
  assert.equal(f.store.reserveAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, requestHash: hash }).replay, false);
  assert.equal(f.store.reserveAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, requestHash: hash }).replay, true);
  assert.throws(() => f.store.reserveAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, requestHash: 'd'.repeat(64) }), (error) => error.code === 'IDEMPOTENCY_CONFLICT');
  f.store.markDispatchStarted({ sessionId: session.sessionId, deviceId, idempotencyKey: key });
  const result = f.store.completeAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, result: { observed: true } });
  assert.equal(result.state, 'completed');
  assert.equal(f.store.completeAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, result: { observed: true } }).replay, true);
  assert.throws(() => f.store.completeAction({ sessionId: session.sessionId, deviceId, idempotencyKey: key, result: { observed: false } }), (error) => error.code === 'ACTION_RESULT_CONFLICT');
});

test('pre-dispatch reservations are marked cancelled after restart', (t) => {
  const f = fixture(t);
  const deviceId = seedDevice(f.store);
  const session = f.store.createSession({ deviceId, surface: 'desktop' });
  f.store.reserveAction({ sessionId: session.sessionId, deviceId, idempotencyKey: 'action-reserved-0001', requestHash: 'e'.repeat(64) });
  f.reopen();
  const recovery = f.store.getRecoveryState({ sessionId: session.sessionId, deviceId });
  assert.equal(recovery.actions[0].state, 'cancelled_before_dispatch');
});

test('rejects access across device ownership and expired sessions', (t) => {
  let now = 1_800_000_000_000;
  const f = fixture(t, { now: () => now });
  const owner = seedDevice(f.store, 'device-owner-0001');
  const other = seedDevice(f.store, 'device-other-0001');
  const session = f.store.createSession({ deviceId: owner, surface: 'desktop', ttlMs: 1_000 });
  assert.throws(() => f.store.getRecoveryState({ sessionId: session.sessionId, deviceId: other }), (error) => error.code === 'SESSION_NOT_FOUND');
  now += 1_001;
  assert.throws(() => f.store.writeCheckpoint({ sessionId: session.sessionId, deviceId: owner, sequence: 1, state: { test: true } }), (error) => error.code === 'SESSION_EXPIRED');
});

test('rejects invalid configuration and closed-store use', (t) => {
  const f = fixture(t);
  assert.throws(() => new DurableStateStore({ databasePath: ':memory:' }), (error) => error.code === 'INVALID_CONFIGURATION');
  const closedStore = f.store;
  f.close();
  assert.throws(() => closedStore.integrityCheck(), (error) => error.code === 'STORE_CLOSED');
});
