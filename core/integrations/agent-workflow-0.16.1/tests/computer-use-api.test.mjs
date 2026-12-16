import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker/index.js';
import { createSqliteControlPlaneHarness } from './helpers/control-plane-harness.mjs';

const TOKEN = 'nexus-core-computer-use-api-test-token-0123456789';

function request(path, { method = 'GET', body, token = TOKEN } = {}) {
  const headers = new Headers();
  if (body !== undefined) headers.set('content-type', 'application/json');
  if (token) headers.set('authorization', `Bearer ${token}`);
  return new Request(`https://nexus-core.test${path}`, {
    method, headers, body: body === undefined ? undefined : JSON.stringify(body),
  });
}

const browserTask = (taskId = 'computer_use_api_task_001') => ({
  taskId, surface: 'browser', allowlist: ['https://portal.example.com'],
  scope: 'Read the customer portal dashboard only.', maxActions: 8, maxDurationMs: 90_000,
});

test('computer-use task bootstrap is authenticated, validates exact scope, and persists Core checkpoints', async t => {
  const harness = createSqliteControlPlaneHarness({ NEXUS_ACCESS_TOKEN: TOKEN });
  t.after(() => harness.close());

  const unauthorized = await worker.fetch(request('/api/computer-use/tasks', { method: 'POST', body: browserTask(), token: null }), harness.env);
  assert.equal(unauthorized.status, 401);

  for (const invalid of [
    { ...browserTask('computer_use_http_001'), allowlist: ['http://portal.example.com'] },
    { ...browserTask('computer_use_path_001'), allowlist: ['https://portal.example.com/private'] },
    { ...browserTask('computer_use_cred_001'), allowlist: ['https://user:secret@portal.example.com'] },
    { ...browserTask('computer_use_dup_001'), allowlist: ['https://portal.example.com', 'https://portal.example.com'] },
    { ...browserTask('computer_use_extra_001'), unexpected: true },
  ]) {
    const response = await worker.fetch(request('/api/computer-use/tasks', { method: 'POST', body: invalid }), harness.env);
    assert.equal(response.status, 400, JSON.stringify(invalid));
  }

  const created = await worker.fetch(request('/api/computer-use/tasks', { method: 'POST', body: browserTask() }), harness.env);
  assert.equal(created.status, 201);
  const createdBody = await created.json();
  assert.equal(createdBody.ok, true);
  assert.equal(createdBody.durable, true);
  assert.equal(createdBody.checkpointVersion, 1);
  assert.match(createdBody.scopeDigest, /^[a-f0-9]{64}$/);

  const row = harness.db.prepare('SELECT schema_version,status,payload_json,payload_digest,latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=?').get(createdBody.taskId);
  assert.ok(row);
  assert.equal(row.schema_version, 'nexus-durable-task-0.30');
  assert.equal(row.latest_checkpoint_version, 1);
  assert.deepEqual(JSON.parse(row.payload_json), {
    schema: 'nexus-computer-use-task-0.33.2', surface: 'browser', allowlist: ['https://portal.example.com'],
    scope: 'Read the customer portal dashboard only.', maxActions: 8, maxDurationMs: 90_000, scopeDigest: createdBody.scopeDigest,
  });

  const duplicate = await worker.fetch(request('/api/computer-use/tasks', { method: 'POST', body: browserTask() }), harness.env);
  assert.equal(duplicate.status, 200);
  const duplicateBody = await duplicate.json();
  assert.equal(duplicateBody.existing, true);
  assert.equal(duplicateBody.scopeDigest, createdBody.scopeDigest);
  assert.equal(harness.db.prepare('SELECT COUNT(*) AS count FROM nexus_durable_tasks WHERE task_id=?').get(createdBody.taskId).count, 1);
});

test('computer-use cancellation is authenticated, bounded and reflected in Core task state', async t => {
  const harness = createSqliteControlPlaneHarness({ NEXUS_ACCESS_TOKEN: TOKEN });
  t.after(() => harness.close());
  const bootstrap = await worker.fetch(request('/api/computer-use/tasks', { method: 'POST', body: browserTask('computer_use_cancel_001') }), harness.env);
  assert.equal(bootstrap.status, 201);

  const denied = await worker.fetch(request('/api/computer-use/tasks/cancel', { method: 'POST', body: { taskId: 'computer_use_cancel_001' }, token: null }), harness.env);
  assert.equal(denied.status, 401);
  const invalid = await worker.fetch(request('/api/computer-use/tasks/cancel', { method: 'POST', body: { taskId: '../bad', reason: 'x' } }), harness.env);
  assert.equal(invalid.status, 400);

  const cancelled = await worker.fetch(request('/api/computer-use/tasks/cancel', {
    method: 'POST', body: { taskId: 'computer_use_cancel_001', reason: 'USER_CANCELLED' },
  }), harness.env);
  assert.equal(cancelled.status, 200);
  const body = await cancelled.json();
  assert.equal(body.cancelled, true);
  assert.equal(body.durableStatus, 'cancelled');
  assert.equal(harness.db.prepare('SELECT status FROM nexus_durable_tasks WHERE task_id=?').get('computer_use_cancel_001').status, 'cancelled');
});