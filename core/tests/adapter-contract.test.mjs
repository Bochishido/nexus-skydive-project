import test from 'node:test';
import assert from 'node:assert/strict';
import {
  AdapterError,
  ModelAdapter,
  OfflineDemoAdapter,
  normalizeResponse,
  preflightToolCall,
  selectAvailableAdapter,
  validateRequest,
} from '../src/adapters/contract.mjs';

test('valid request passes shape validation', () => {
  assert.equal(validateRequest({ taskId: 't-1', messages: [{ role: 'user', content: 'hello' }] }), true);
});

test('request without task id is rejected', () => {
  assert.throws(() => validateRequest({ messages: [{ role: 'user', content: 'x' }] }), AdapterError);
});

test('offline adapter returns normalized response', async () => {
  const adapter = new OfflineDemoAdapter();
  const result = await adapter.generate({ taskId: 't-1', messages: [{ role: 'user', content: 'research this' }] });
  assert.equal(result.provider, 'nexus-offline-demo');
  assert.equal(result.model, 'template-engine-0.2');
  assert.equal(typeof result.text, 'string');
  assert.deepEqual(result.toolCalls, []);
});

test('normalizer preserves parallel tool-call order', () => {
  const result = normalizeResponse({ toolCalls: [{ id: 'a', name: 'one' }, { id: 'b', name: 'two' }] });
  assert.deepEqual(result.toolCalls.map(call => call.id), ['a', 'b']);
});

test('normalizer rejects malformed tool JSON', () => {
  assert.throws(() => normalizeResponse({ toolCalls: [{ name: 'lookup', arguments: '{bad' }] }), AdapterError);
});

test('tool preflight rejects unlisted names', () => {
  assert.deepEqual(preflightToolCall({ name: 'erase', arguments: {} }, { allowlist: ['read'] }), { ok: false, reason: 'TOOL_NOT_ALLOWLISTED' });
});

test('tool preflight is not execution and reports preflight only', () => {
  assert.deepEqual(preflightToolCall({ name: 'read', arguments: { id: 'x' } }, { allowlist: ['read'] }), { ok: true, reason: 'PREFLIGHT_ONLY' });
});

test('router only selects available compatible adapters', () => {
  const chosen = selectAvailableAdapter([
    { id: 'cloud', available: false, capabilities: ['tool-use'], modalities: ['text'] },
    { id: 'offline', available: true, capabilities: [], modalities: ['text'] },
  ], { modality: 'text' });
  assert.equal(chosen.id, 'offline');
});

test('base adapter makes missing implementations explicit', async () => {
  const adapter = new ModelAdapter({ provider: 'example', model: 'stub' });
  await assert.rejects(() => adapter.generate({}), error => error.code === 'NOT_IMPLEMENTED');
});
