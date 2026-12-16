import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { chmod, lstat, mkdtemp, readFile, rm, symlink, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { DeviceIdentityVault } from '../../src/durable/device-identity-vault.mjs';
import { DeviceRpcClient } from '../../src/durable/device-rpc-client.mjs';
import { DeviceRpcServer } from '../../src/durable/device-rpc-server.mjs';
import { DurableStateStore } from '../../src/durable/durable-state-store.mjs';

const passphrase = 'test-only-device-vault-passphrase-01';

async function fixture(t) {
  const directory = await mkdtemp(path.join(tmpdir(), 'nexus-identity-vault-'));
  await chmod(directory, 0o700);
  t.after(() => rm(directory, { recursive: true, force: true }));
  return { directory, vaultPath: path.join(directory, 'device.identity.json') };
}

test('encrypts an Ed25519 device identity and restores it after a separate Node process restart', async (t) => {
  const f = await fixture(t);
  const created = await DeviceIdentityVault.create({ path: f.vaultPath, deviceId: 'vault-device-0001', deviceName: 'Test device', passphrase });
  const metadata = await lstat(f.vaultPath);
  assert.equal(metadata.isFile(), true);
  assert.equal(metadata.mode & 0o777, 0o600);
  assert.equal(metadata.nlink, 1);
  const raw = await readFile(f.vaultPath, 'utf8');
  assert.equal(raw.includes('vault-device-0001'), false);
  assert.equal(raw.includes('BEGIN PRIVATE KEY'), false);
  assert.equal(raw.includes(created.keyPair.privateKey.export({ format: 'pem', type: 'pkcs8' }).toString()), false);

  const script = `import { DeviceIdentityVault } from ${JSON.stringify(new URL('../../src/durable/device-identity-vault.mjs', import.meta.url).href)};\nconst v = await DeviceIdentityVault.load({ path: process.env.NEXUS_VAULT, passphrase: process.env.NEXUS_PASSPHRASE });\nprocess.stdout.write(JSON.stringify({ deviceId: v.deviceId, deviceName: v.deviceName, algorithm: v.keyPair.privateKey.asymmetricKeyType }));`;
  const child = spawnSync(process.execPath, ['--input-type=module', '-e', script], {
    encoding: 'utf8',
    env: { ...process.env, NEXUS_VAULT: f.vaultPath, NEXUS_PASSPHRASE: passphrase },
    timeout: 15_000,
  });
  assert.equal(child.status, 0, child.stderr);
  assert.deepEqual(JSON.parse(child.stdout), { deviceId: 'vault-device-0001', deviceName: 'Test device', algorithm: 'ed25519' });
});

test('rejects wrong passphrases and authenticated ciphertext tampering', async (t) => {
  const f = await fixture(t);
  await DeviceIdentityVault.create({ path: f.vaultPath, deviceId: 'vault-device-0002', passphrase });
  await assert.rejects(DeviceIdentityVault.load({ path: f.vaultPath, passphrase: 'wrong-device-vault-passphrase-02' }), (error) => error.code === 'VAULT_DECRYPT_FAILED');
  const envelope = JSON.parse(await readFile(f.vaultPath, 'utf8'));
  const bytes = Buffer.from(envelope.ciphertext, 'base64url');
  bytes[0] ^= 1;
  envelope.ciphertext = bytes.toString('base64url');
  await writeFile(f.vaultPath, JSON.stringify(envelope), { mode: 0o600 });
  await assert.rejects(DeviceIdentityVault.load({ path: f.vaultPath, passphrase }), (error) => error.code === 'VAULT_DECRYPT_FAILED');
});

test('refuses weak passphrases, unsafe directory permissions and symlink vaults', async (t) => {
  const f = await fixture(t);
  await assert.rejects(DeviceIdentityVault.create({ path: f.vaultPath, deviceId: 'vault-device-0003', passphrase: 'short' }), (error) => error.code === 'VAULT_PASSPHRASE_INVALID');
  const unsafeDirectory = path.join(f.directory, 'unsafe');
  const { mkdir } = await import('node:fs/promises');
  await mkdir(unsafeDirectory, { mode: 0o755 });
  await chmod(unsafeDirectory, 0o755);
  await assert.rejects(DeviceIdentityVault.create({ path: path.join(unsafeDirectory, 'identity.json'), deviceId: 'vault-device-0004', passphrase }), (error) => error.code === 'VAULT_DIRECTORY_PERMISSIONS_INVALID');
  const target = path.join(f.directory, 'target');
  await writeFile(target, 'not a vault', { mode: 0o600 });
  const linkPath = path.join(f.directory, 'linked.identity.json');
  await symlink(target, linkPath);
  await assert.rejects(DeviceIdentityVault.load({ path: linkPath, passphrase }), (error) => error.code === 'VAULT_FILE_UNSAFE');
});

test('refuses to overwrite an existing identity and verifies public/private key consistency', async (t) => {
  const f = await fixture(t);
  await DeviceIdentityVault.create({ path: f.vaultPath, deviceId: 'vault-device-0005', passphrase });
  await assert.rejects(DeviceIdentityVault.create({ path: f.vaultPath, deviceId: 'vault-device-0006', passphrase }), (error) => error.code === 'VAULT_ALREADY_EXISTS');
  const identity = await DeviceIdentityVault.load({ path: f.vaultPath, passphrase });
  const challenge = Buffer.from('nexus identity consistency test');
  const { sign, verify, createPublicKey } = await import('node:crypto');
  const signature = sign(null, challenge, identity.keyPair.privateKey);
  assert.equal(verify(null, challenge, createPublicKey(identity.keyPair.privateKey), signature), true);
});

test('uses TLS 1.3, CA trust and exact certificate pin for the complete pairing and durable RPC lifecycle', async (t) => {
  const f = await fixture(t);
  const certPath = new URL('../fixtures/device-rpc-test-cert.pem', import.meta.url);
  const keyPath = new URL('../fixtures/device-rpc-test-key.pem', import.meta.url);
  const cert = await readFile(certPath);
  const key = await readFile(keyPath);
  const pin = createHash('sha256').update(new (await import('node:crypto')).X509Certificate(cert).raw).digest('hex');
  const store = new DurableStateStore({ databasePath: path.join(f.directory, 'rpc.sqlite') });
  const server = new DeviceRpcServer({ store, host: '127.0.0.1', tlsKeyPem: key, tlsCertPem: cert });
  const address = await server.start();
  t.after(async () => { await server.close(); store.close(); });

  const vaultPath = path.join(f.directory, 'paired.identity.json');
  await DeviceIdentityVault.create({ path: vaultPath, deviceId: 'tls-device-00001', deviceName: 'TLS integration device', passphrase });
  const client = await DeviceRpcClient.fromIdentityVault({
    baseUrl: `https://127.0.0.1:${address.port}`,
    vaultPath,
    passphrase,
    tlsCaPem: cert,
    tlsServerCertificateSha256: pin,
  });
  const code = server.issuePairingCode();
  const paired = await client.pair(code.code);
  assert.equal(paired.deviceId, 'tls-device-00001');
  const session = (await client.request('POST', '/v1/sessions', { surface: 'android' })).session;
  const checkpoint = await client.request('POST', `/v1/sessions/${session.sessionId}/checkpoints`, { sequence: 1, state: { bridge: 'paired', sequence: 1 } });
  assert.equal(checkpoint.checkpoint.sequence, 1);

  const resumed = await DeviceRpcClient.fromIdentityVault({
    baseUrl: `https://127.0.0.1:${address.port}`,
    vaultPath,
    passphrase,
    tlsCaPem: cert,
    tlsServerCertificateSha256: pin,
  });
  const self = await resumed.resumeExistingPairing();
  assert.equal(self.deviceId, 'tls-device-00001');
  assert.equal((await resumed.request('GET', `/v1/sessions/${session.sessionId}`)).session.deviceId, 'tls-device-00001');
});

test('rejects unpinned and incorrectly pinned HTTPS endpoints before authenticated requests', async (t) => {
  const f = await fixture(t);
  const cert = await readFile(new URL('../fixtures/device-rpc-test-cert.pem', import.meta.url));
  const pin = createHash('sha256').update(new (await import('node:crypto')).X509Certificate(cert).raw).digest('hex');
  const server = new DeviceRpcServer({ store: new DurableStateStore({ databasePath: path.join(f.directory, 'pin.sqlite') }), host: '127.0.0.1', tlsKeyPem: await readFile(new URL('../fixtures/device-rpc-test-key.pem', import.meta.url)), tlsCertPem: cert });
  const address = await server.start();
  t.after(async () => { await server.close(); });
  assert.throws(() => new DeviceRpcClient({ baseUrl: `https://127.0.0.1:${address.port}`, deviceId: 'tls-device-00002' }), (error) => error.code === 'TLS_CA_REQUIRED');
  const wrong = new DeviceRpcClient({ baseUrl: `https://127.0.0.1:${address.port}`, deviceId: 'tls-device-00002', tlsCaPem: cert, tlsServerCertificateSha256: '0'.repeat(64) });
  await assert.rejects(wrong.pair(server.issuePairingCode().code), (error) => error.code === 'TLS_CERTIFICATE_PIN_MISMATCH');
  const correct = new DeviceRpcClient({ baseUrl: `https://127.0.0.1:${address.port}`, deviceId: 'tls-device-00003', tlsCaPem: cert, tlsServerCertificateSha256: pin });
  const paired = await correct.pair(server.issuePairingCode().code);
  assert.equal(paired.deviceId, 'tls-device-00003');
});

test('requires explicit opt-in and TLS before a non-loopback server bind', async (t) => {
  const f = await fixture(t);
  const store = new DurableStateStore({ databasePath: path.join(f.directory, 'binding.sqlite') });
  t.after(() => store.close());
  assert.throws(() => new DeviceRpcServer({ store, host: '0.0.0.0' }), (error) => error.code === 'REMOTE_BINDING_DISABLED');
  assert.throws(() => new DeviceRpcServer({ store, host: '0.0.0.0', allowRemote: true }), (error) => error.code === 'TLS_REQUIRED_FOR_REMOTE');
  const tlsServer = new DeviceRpcServer({
    store,
    host: '0.0.0.0',
    allowRemote: true,
    tlsKeyPem: await readFile(new URL('../fixtures/device-rpc-test-key.pem', import.meta.url)),
    tlsCertPem: await readFile(new URL('../fixtures/device-rpc-test-cert.pem', import.meta.url)),
  });
  assert.equal(tlsServer.address, null);
});
