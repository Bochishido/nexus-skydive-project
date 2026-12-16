import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { generateKeyPairSync, sign } from 'node:crypto';
import { DurableStateStore } from '../../src/durable/durable-state-store.mjs';
import { DeviceRpcServer } from '../../src/durable/device-rpc-server.mjs';
import { DeviceRpcClient } from '../../src/durable/device-rpc-client.mjs';

async function setup(t, { now = Date.now, maxBodyBytes = 256 * 1024 } = {}) {
  const directory = mkdtempSync(path.join(tmpdir(), 'nexus-rpc-test-'));
  const databasePath = path.join(directory, 'rpc.sqlite');
  let store = new DurableStateStore({ databasePath, now });
  let server = new DeviceRpcServer({ store, now, maxBodyBytes });
  let address = await server.start();
  t.after(async () => {
    try { await server?.close(); } catch { /* already closed */ }
    try { store?.close(); } catch { /* already closed */ }
    rmSync(directory, { recursive: true, force: true });
  });
  return {
    directory,
    databasePath,
    get store() { return store; },
    get server() { return server; },
    get address() { return address; },
    async restart() {
      await server.close();
      store.close();
      store = new DurableStateStore({ databasePath, now });
      server = new DeviceRpcServer({ store, now, maxBodyBytes });
      address = await server.start();
    },
  };
}

async function newPairedClient(server, address, deviceId = 'rpc-device-00001', now = Date.now, keyPair = undefined) {
  const client = new DeviceRpcClient({ baseUrl: `http://${address.host}:${address.port}`, deviceId, now, ...(keyPair ? { keyPair } : {}) });
  const pairingCode = server.issuePairingCode();
  const paired = await client.pair(pairingCode.code);
  assert.equal(paired.deviceId, deviceId);
  return client;
}

async function signedRequest({ address, deviceId, privateKey, path: requestPath, method = 'GET', body = Buffer.alloc(0), timestamp = Date.now(), nonce = 'nonce-unique-000000000001' }) {
  const { canonicalRequest } = await import('../../src/durable/durable-state-store.mjs');
  const canonical = canonicalRequest({ method, path: requestPath, timestamp, nonce, body });
  const signature = sign(null, canonical, privateKey).toString('base64url');
  return fetch(`http://${address.host}:${address.port}${requestPath}`, {
    method,
    headers: {
      'x-nexus-device-id': deviceId,
      'x-nexus-timestamp': String(timestamp),
      'x-nexus-nonce': nonce,
      'x-nexus-signature': signature,
      ...(method === 'GET' ? {} : { 'content-type': 'application/json' }),
    },
    body: method === 'GET' ? undefined : body,
  });
}

test('pairs a device once and completes authenticated local RPC lifecycle', async (t) => {
  const f = await setup(t);
  const client = await newPairedClient(f.server, f.address);
  assert.equal(client.paired, true);
  const created = await client.request('POST', '/v1/sessions', { surface: 'desktop' });
  assert.equal(created.session.state, 'active');
  const sessionId = created.session.sessionId;
  const cp = await client.request('POST', `/v1/sessions/${sessionId}/checkpoints`, { sequence: 1, state: { view: 'home', count: 7 } });
  assert.equal(cp.checkpoint.sequence, 1);
  const latest = await client.request('GET', `/v1/sessions/${sessionId}/checkpoints/latest`);
  assert.deepEqual(latest.checkpoint.state, { view: 'home', count: 7 });
  const actionKey = 'rpc-action-key-0001';
  const requestHash = 'f'.repeat(64);
  const reserved = await client.request('POST', `/v1/sessions/${sessionId}/actions/${actionKey}`, { requestHash });
  assert.equal(reserved.action.state, 'reserved');
  const dispatch = await client.request('POST', `/v1/sessions/${sessionId}/actions/${actionKey}/dispatch`, {});
  assert.equal(dispatch.action.state, 'dispatch_started');
  const completed = await client.request('POST', `/v1/sessions/${sessionId}/actions/${actionKey}/complete`, { result: { verified: true } });
  assert.equal(completed.action.state, 'completed');
  assert.equal((await client.request('GET', `/v1/sessions/${sessionId}`)).session.deviceId, client.deviceId);
});

test('restores persistent checkpoint and action reconciliation over real RPC after process restart', async (t) => {
  const f = await setup(t);
  const restartKeys = generateKeyPairSync('ed25519');
  const client = await newPairedClient(f.server, f.address, 'rpc-restart-device-01', Date.now, restartKeys);
  const session = (await client.request('POST', '/v1/sessions', { surface: 'android' })).session;
  await client.request('POST', `/v1/sessions/${session.sessionId}/checkpoints`, { sequence: 1, state: { screen: 'settings', revision: 4 } });
  const key = 'rpc-crash-action-01';
  await client.request('POST', `/v1/sessions/${session.sessionId}/actions/${key}`, { requestHash: '1'.repeat(64) });
  await client.request('POST', `/v1/sessions/${session.sessionId}/actions/${key}/dispatch`, {});

  await f.restart();
  // The private key is retained by the test harness; production mobile/desktop clients must load it from OS secure storage.
  const resumedClient = new DeviceRpcClient({ baseUrl: `http://${f.address.host}:${f.address.port}`, deviceId: client.deviceId, keyPair: restartKeys });
  await resumedClient.resumeExistingPairing();
  const interrupted = await resumedClient.request('GET', `/v1/sessions/${session.sessionId}/recovery`);
  assert.equal(interrupted.recovery.session.state, 'interrupted');
  assert.equal(interrupted.recovery.actions[0].state, 'recovery_required');

  const recovered = await resumedClient.request('POST', `/v1/sessions/${session.sessionId}/recover`, {});
  assert.equal(recovered.recovery.state, 'active');
  assert.equal(recovered.recovery.checkpoint.state.screen, 'settings');
  assert.equal(recovered.recovery.actions[0].state, 'recovery_required');

  const reconciled = await resumedClient.request('POST', `/v1/sessions/${session.sessionId}/actions/${key}/reconcile`, {
    outcome: 'not_executed', result: { verifiedNotSent: true }, reviewedBy: 'reviewer-01',
  });
  assert.equal(reconciled.action.state, 'failed');
  assert.equal((await resumedClient.request('POST', `/v1/sessions/${session.sessionId}/actions/${key}`, { requestHash: '1'.repeat(64) })).action.state, 'failed');
});

test('rejects unpaired, unsigned, malformed and tampered requests', async (t) => {
  const f = await setup(t);
  const response = await fetch(`http://${f.address.host}:${f.address.port}/v1/sessions`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: '{"surface":"desktop"}' });
  assert.equal(response.status, 401);
  assert.equal((await response.json()).error.code, 'RPC_AUTH_REQUIRED');

  const keys = generateKeyPairSync('ed25519');
  const client = new DeviceRpcClient({ baseUrl: `http://${f.address.host}:${f.address.port}`, deviceId: 'rpc-tamper-device-01', keyPair: keys });
  await client.pair(f.server.issuePairingCode().code);
  const wrongBody = Buffer.from('{"surface":"desktop"}');
  const signedBody = Buffer.from('{}');
  const { canonicalRequest } = await import('../../src/durable/durable-state-store.mjs');
  const timestamp = Date.now();
  const nonce = 'nonce-body-tamper-000000001';
  const canonical = canonicalRequest({ method: 'POST', path: '/v1/sessions', timestamp, nonce, body: signedBody });
  const signature = sign(null, canonical, keys.privateKey).toString('base64url');
  const bad = await fetch(`http://${f.address.host}:${f.address.port}/v1/sessions`, {
    method: 'POST', headers: {
      'content-type': 'application/json',
      'x-nexus-device-id': client.deviceId,
      'x-nexus-timestamp': String(timestamp),
      'x-nexus-nonce': nonce,
      'x-nexus-signature': signature,
    }, body: wrongBody,
  });
  assert.equal(bad.status, 401);
  assert.equal((await bad.json()).error.code, 'RPC_SIGNATURE_INVALID');
});

test('persists nonce replay protection across RPC requests', async (t) => {
  const f = await setup(t);
  const keys = generateKeyPairSync('ed25519');
  const client = new DeviceRpcClient({ baseUrl: `http://${f.address.host}:${f.address.port}`, deviceId: 'rpc-replay-device-01', keyPair: keys });
  await client.pair(f.server.issuePairingCode().code);
  const requestPath = '/v1/sessions';
  const timestamp = Date.now();
  const nonce = 'nonce-replay-protection-0001';
  const first = await signedRequest({ address: f.address, deviceId: client.deviceId, privateKey: keys.privateKey, path: requestPath, method: 'POST', body: Buffer.from('{"surface":"desktop"}'), timestamp, nonce });
  assert.equal(first.status, 201);
  const second = await signedRequest({ address: f.address, deviceId: client.deviceId, privateKey: keys.privateKey, path: requestPath, method: 'POST', body: Buffer.from('{"surface":"desktop"}'), timestamp, nonce });
  assert.equal(second.status, 409);
  assert.equal((await second.json()).error.code, 'RPC_REPLAY_DETECTED');
});

test('rejects expired signatures and revokes paired devices immediately', async (t) => {
  let serverNow = Date.now();
  const clientNow = serverNow;
  const f = await setup(t, { now: () => serverNow });
  const keys = generateKeyPairSync('ed25519');
  const client = await newPairedClient(f.server, f.address, 'rpc-revoked-device-01', () => clientNow, keys);
  serverNow += 120_000;
  await assert.rejects(client.request('POST', '/v1/sessions', { surface: 'desktop' }), (error) => error.code === 'RPC_TIMESTAMP_EXPIRED');
  assert.equal(f.store.revokeDevice(client.deviceId), true);
  const currentClient = new DeviceRpcClient({ baseUrl: `http://${f.address.host}:${f.address.port}`, deviceId: client.deviceId, now: () => serverNow, keyPair: keys });
  await assert.rejects(currentClient.resumeExistingPairing(), (error) => error.code === 'DEVICE_UNAUTHORIZED');
});

test('enforces device ownership, request size limits and remote bind denial', async (t) => {
  const f = await setup(t, { maxBodyBytes: 1_024 });
  const first = await newPairedClient(f.server, f.address, 'rpc-owner-device-01');
  const other = await newPairedClient(f.server, f.address, 'rpc-other-device-01');
  const session = (await first.request('POST', '/v1/sessions', { surface: 'desktop' })).session;
  await assert.rejects(other.request('GET', `/v1/sessions/${session.sessionId}`), (error) => error.code === 'SESSION_NOT_FOUND');
  await assert.rejects(first.request('POST', `/v1/sessions/${session.sessionId}/checkpoints`, { sequence: 1, state: { blob: 'x'.repeat(2_000) } }), (error) => error.code === 'REQUEST_TOO_LARGE');
  assert.throws(() => new DeviceRpcServer({ store: f.store, host: '0.0.0.0' }), (error) => error.code === 'REMOTE_BINDING_DISABLED');
});

test('pairing credentials are one-time and short-lived', async (t) => {
  let now = Date.now();
  const f = await setup(t, { now: () => now });
  const client1 = new DeviceRpcClient({ baseUrl: `http://${f.address.host}:${f.address.port}`, deviceId: 'rpc-pairing-device-01', now: () => now });
  const code = f.server.issuePairingCode({ ttlMs: 10_000 });
  await client1.pair(code.code);
  const client2 = new DeviceRpcClient({ baseUrl: `http://${f.address.host}:${f.address.port}`, deviceId: 'rpc-pairing-device-02', now: () => now });
  await assert.rejects(client2.pair(code.code), (error) => error.code === 'PAIRING_CODE_INVALID');
  const expired = f.server.issuePairingCode({ ttlMs: 10_000 });
  now += 10_001;
  const client3 = new DeviceRpcClient({ baseUrl: `http://${f.address.host}:${f.address.port}`, deviceId: 'rpc-pairing-device-03', now: () => now });
  await assert.rejects(client3.pair(expired.code), (error) => error.code === 'PAIRING_CODE_INVALID');
});

test('client rejects remote transport and reports timeout configuration errors', () => {
  assert.throws(() => new DeviceRpcClient({ baseUrl: 'http://192.0.2.10:9000', deviceId: 'rpc-device-remote-01' }), (error) => error.code === 'REMOTE_RPC_DISABLED');
  assert.throws(() => new DeviceRpcClient({ baseUrl: 'http://127.0.0.1:9000', deviceId: 'rpc-device-timeout-01', timeoutMs: 99 }), (error) => error.code === 'INVALID_TIMEOUT');
});
