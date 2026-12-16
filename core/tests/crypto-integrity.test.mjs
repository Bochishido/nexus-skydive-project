import test from 'node:test';
import assert from 'node:assert/strict';
import { canonicalJson, sha256Hex, sealSha256Record, verifySha256Record, hmacSha256Hex, verifyHmacSha256 } from '../src/crypto/integrity.mjs';

const secret = 'nexus-test-secret-material-32-bytes-minimum';

test('canonical JSON is key-order stable and SHA-256 envelopes detect payload tampering', async () => {
  assert.equal(canonicalJson({ b: 2, a: 1 }), canonicalJson({ a: 1, b: 2 }));
  assert.equal((await sha256Hex('nexus')).length, 64);
  const payload = { taskId: 'task-1', checkpoint: { version: 2, phase: 'after' } };
  const sealed = await sealSha256Record('checkpoint', 'task-1', payload);
  assert.equal(sealed.algorithm, 'SHA-256');
  assert.equal(await verifySha256Record(sealed, 'checkpoint', 'task-1', payload), true);
  assert.equal(await verifySha256Record(sealed, 'checkpoint', 'task-1', { ...payload, checkpoint: { version: 3, phase: 'after' } }), false);
  assert.equal(await verifySha256Record(sealed, 'other-kind', 'task-1', payload), false);
});

test('HMAC-SHA-256 signatures verify only with the server secret and reject tampering', async () => {
  const payload = { schema: 'nexus-server-record-0.30', sequence: 3, content: 'memory record' };
  const signature = await hmacSha256Hex(payload, secret);
  assert.equal(signature.length, 64);
  assert.equal(await verifyHmacSha256(payload, signature, secret), true);
  assert.equal(await verifyHmacSha256({ ...payload, content: 'altered' }, signature, secret), false);
  assert.equal(await verifyHmacSha256(payload, signature, 'different-secret-material-32-bytes'), false);
  await assert.rejects(() => hmacSha256Hex(payload, 'short'), /CHECKPOINT_HMAC_SECRET_MISSING_OR_WEAK/);
});
