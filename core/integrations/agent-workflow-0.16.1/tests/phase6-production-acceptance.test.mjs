import test from 'node:test';
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { createServer } from 'node:http';
import { fileURLToPath } from 'node:url';
import { resolve } from 'node:path';
import worker from '../worker/index.js';
import { createControlPlaneHarness, createSqliteControlPlaneHarness, hasNativeTestSqlite } from './helpers/control-plane-harness.mjs';
import { isTransientFailure, retryDelayForTest, runWithCircuitBreaker } from '../../../src/runtime/nexus-control-plane-client.mjs';

const TOKEN = 'nexus-phase6-local-test-token-0123456789';
const ORIGIN = 'https://nexus.example';
const SMOKE_SCRIPT = fileURLToPath(new URL('../../../scripts/verify-live-deployment.mjs', import.meta.url));

function streamedRequest(url, { method = 'POST', headers = {}, bytes, chunkSize = 4096 } = {}) {
  const state = { cancelled: false, sent: 0 };
  const body = new ReadableStream({
    pull(controller) {
      if (state.sent >= bytes) { controller.close(); return; }
      const size = Math.min(chunkSize, bytes - state.sent);
      controller.enqueue(new Uint8Array(size).fill(120));
      state.sent += size;
    },
    cancel() { state.cancelled = true; },
  });
  return {
    request: new Request(url, { method, headers, body, duplex: 'half' }),
    state,
  };
}

test('Phase 6: Agent API preflight permits implemented PUT and DELETE memory methods', async () => {
  const response = await worker.fetch(new Request('https://nexus.example/api/memories/00000000-0000-4000-8000-000000000001', {
    method: 'OPTIONS',
    headers: {
      origin: ORIGIN,
      'access-control-request-method': 'DELETE',
      'access-control-request-headers': 'authorization,content-type',
    },
  }), { NEXUS_ALLOWED_ORIGINS: ORIGIN });
  assert.equal(response.status, 204);
  assert.equal(response.headers.get('access-control-allow-origin'), ORIGIN);
  assert.equal(response.headers.get('vary'), 'Origin');
  const methods = response.headers.get('access-control-allow-methods');
  assert.match(methods, /\bPUT\b/);
  assert.match(methods, /\bDELETE\b/);
});

test('Phase 6: Agent API rejects null and untrusted origins without reflection', async () => {
  for (const origin of ['null', 'https://attacker.invalid']) {
    const response = await worker.fetch(new Request('https://nexus.example/api/health', { headers: { origin } }), {
      NEXUS_ALLOWED_ORIGINS: ORIGIN,
    });
    assert.equal(response.status, 403, `origin ${origin} must be denied`);
    assert.equal(response.headers.get('access-control-allow-origin'), null);
  }
});

test('Phase 6: Agent task body limit rejects a real stream without Content-Length before workflow creation', async () => {
  let workflowCreations = 0;
  const request = streamedRequest('https://nexus.example/api/agent/tasks', {
    headers: { authorization: `Bearer ${TOKEN}`, 'content-type': 'application/json' },
    bytes: 12_001,
    chunkSize: 2048,
  });
  assert.equal(request.request.headers.has('content-length'), false);
  const response = await worker.fetch(request.request, {
    NEXUS_ACCESS_TOKEN: TOKEN,
    NEXUS_AGENT_WORKFLOW: {
      async create() { workflowCreations += 1; throw new Error('must not be called'); },
      async get() { throw new Error('must not be called'); },
    },
  });
  assert.equal(response.status, 413);
  assert.equal((await response.json()).error.code, 'BODY_TOO_LARGE');
  assert.equal(workflowCreations, 0);
  assert.equal(request.state.cancelled, true);
});

test('Phase 6: plan and research 413 messages match their actual byte limits', async () => {
  const tokenHeader = { authorization: `Bearer ${TOKEN}`, 'content-type': 'application/json' };
  const plan = streamedRequest('https://nexus.example/api/plan', { headers: tokenHeader, bytes: 12_001 });
  const control = createControlPlaneHarness({ NEXUS_ACCESS_TOKEN: TOKEN });
  const planResponse = await worker.fetch(plan.request, {
    ...control.env,
    NEXUS_ACCESS_TOKEN: TOKEN,
    AI: { async run() { throw new Error('model call must not occur'); } },
  });
  assert.equal(planResponse.status, 413);
  assert.match((await planResponse.json()).error.message, /12,000-byte/);

  const research = streamedRequest('https://nexus.example/api/research', { headers: tokenHeader, bytes: 24_001 });
  const researchResponse = await worker.fetch(research.request, {
    ...control.env,
    NEXUS_ACCESS_TOKEN: TOKEN,
    AI: { async run() { throw new Error('model call must not occur'); } },
  });
  assert.equal(researchResponse.status, 413);
  assert.match((await researchResponse.json()).error.message, /24,000-byte/);
});

test('Phase 6: Durable Object enforces its 64 KiB bound while consuming the stream', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const request = streamedRequest('https://control/v1/tasks/ensure', {
    headers: { 'content-type': 'application/json' },
    bytes: 250_000,
    chunkSize: 8192,
  });
  assert.equal(request.request.headers.has('content-length'), false);
  const response = await h.instance.fetch(request.request);
  assert.equal(response.status, 413);
  assert.equal((await response.json()).error, 'REQUEST_BODY_TOO_LARGE');
  assert.ok(request.state.sent < 250_000, 'the Durable Object must stop consuming the stream once the 64 KiB boundary is crossed');
  const row = h.instance.sql.exec('SELECT task_id FROM nexus_tasks WHERE task_id=?', 'phase6-oversized').toArray();
  assert.equal(row.length, 0);

  const spoofed = streamedRequest('https://control/v1/tasks/ensure', {
    headers: { 'content-type': 'application/json', 'content-length': '1' },
    bytes: 250_000,
    chunkSize: 8192,
  });
  assert.equal(spoofed.request.headers.get('content-length'), '1');
  const spoofedResponse = await h.instance.fetch(spoofed.request);
  assert.equal(spoofedResponse.status, 413, 'a forged low Content-Length must not bypass actual stream accounting');
  assert.equal((await spoofedResponse.json()).error, 'REQUEST_BODY_TOO_LARGE');
  assert.ok(spoofed.state.sent < 250_000, 'the spoofed stream must also be cancelled at the actual byte limit');
});

test('Phase 6: provider 5xx and transport failures remain transient; malformed Retry-After uses bounded backoff', async t => {
  for (const status of [500, 502, 503]) assert.equal(isTransientFailure({ status }), true, `HTTP ${status} should be transient`);
  assert.equal(isTransientFailure(new TypeError('fetch failed')), true);
  assert.equal(isTransientFailure(Object.assign(new Error('timeout'), { code: 'SOURCE_FETCH_TIMEOUT' })), true);
  assert.equal(isTransientFailure(Object.assign(new Error('connection reset'), { code: 'ECONNRESET' })), true);
  assert.equal(isTransientFailure(Object.assign(new Error('request timeout'), { code: 'ETIMEDOUT' })), true);
  assert.equal(isTransientFailure({ status: 401 }), false);
  assert.equal(retryDelayForTest({ status: 503, retryAfter: 'not-a-date' }), null);
  assert.equal(retryDelayForTest({ status: 503, retryAfter: 'NaN' }), null);

  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const delays = [];
  let attempts = 0;
  const result = await runWithCircuitBreaker(h.env, 'malformed-retry-after', async () => {
    attempts += 1;
    if (attempts === 1) throw Object.assign(new Error('bad gateway'), { status: 502, retryAfter: 'not-a-date' });
    return 'recovered';
  }, { idempotent: true, retryLimit: 1, baseDelayMs: 10, random: () => 0.5, sleepImpl: async ms => delays.push(ms) });
  assert.equal(result, 'recovered');
  assert.equal(attempts, 2);
  assert.deepEqual(delays, [10], 'malformed Retry-After must fall back to the bounded exponential backoff policy');
});

test('Phase 6: Durable Object artifact-version route honors the API 132 KiB limit', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const content = 'x'.repeat(70 * 1024);
  const response = await h.instance.fetch(new Request('https://control/v1/artifacts/abcdefghi/versions', {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({
      taskId: 'missing-task', type: 'documentation', title: 'Large version fixture',
      contentFormat: 'text/markdown', content, checkpointVersion: 1, provenance: { source: 'user_created' },
    }),
  }));
  assert.notEqual(response.status, 413, '70 KiB is within the API and DO artifact-version ceiling');
  assert.equal(response.status, 404);
  assert.equal((await response.json()).error, 'ARTIFACT_NOT_FOUND');
});



function streamedPayloadRequest(url, payload, { headers = {}, chunkSize = 4096, failAfter = null } = {}) {
  const bytes = payload instanceof Uint8Array ? payload : new TextEncoder().encode(payload);
  const state = { cancelled: false, sent: 0 };
  const body = new ReadableStream({
    pull(controller) {
      if (failAfter !== null && state.sent >= failAfter) {
        controller.error(new Error('fixture stream interrupted'));
        return;
      }
      if (state.sent >= bytes.byteLength) { controller.close(); return; }
      const size = Math.min(chunkSize, bytes.byteLength - state.sent);
      controller.enqueue(bytes.slice(state.sent, state.sent + size));
      state.sent += size;
    },
    cancel() { state.cancelled = true; },
  });
  return {
    request: new Request(url, { method: 'POST', headers, body, duplex: 'half' }),
    state,
  };
}

async function authenticatedApiRequest(path, body, env) {
  const response = await worker.fetch(new Request(`https://nexus.example${path}`, {
    method: 'POST',
    headers: { authorization: `Bearer ${TOKEN}`, 'content-type': 'application/json' },
    body: JSON.stringify(body),
  }), { ...env, NEXUS_ACCESS_TOKEN: TOKEN, NEXUS_ALLOWED_ORIGINS: ORIGIN });
  let json = null;
  try { json = await response.json(); } catch {}
  return { response, json };
}

async function sha256HexText(value) {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, '0')).join('');
}

test('Phase 6.1: public commit cannot promote RECOVERY_REQUIRED write without confirmed reconciliation', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const taskId = 'phase61_recovery_commit_001';
  const saveArgs = { projectId: 'p'.repeat(40), path: 'NEXUS_Artifacts/phase61.md', content: '# Recovery audit fixture\n' };

  const ensured = await h.instance.fetch(new Request('https://control/v1/tasks/ensure', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId }),
  }));
  assert.equal(ensured.status, 201);
  const durable = await h.instance.fetch(new Request('https://control/v1/durable/tasks/create', {
    method: 'POST', headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ taskId, payload: { schema: 'phase61-audit', intent: 'recovery-commit-guard' } }),
  }));
  assert.equal(durable.status, 201);

  const proposed = await authenticatedApiRequest('/api/tools/propose', {
    taskId, toolName: 'project-save-draft', arguments: saveArgs, idempotencyKey: 'phase61_write_001',
  }, h.env);
  assert.equal(proposed.response.status, 200);
  assert.equal(proposed.json.ok, true, JSON.stringify(proposed.json));
  const operationId = proposed.json.operation.operationId;
  const checkpointVersion = proposed.json.operation.checkpointVersion;

  const approved = await authenticatedApiRequest('/api/tools/approve', {
    taskId, operationId, arguments: saveArgs, checkpointVersion,
  }, h.env);
  assert.equal(approved.response.status, 200);
  assert.equal(approved.json.ok, true, JSON.stringify(approved.json));

  const started = await authenticatedApiRequest('/api/tools/start', { taskId, operationId }, h.env);
  assert.equal(started.response.status, 200);
  assert.equal(started.json.ok, true, JSON.stringify(started.json));

  const uncertain = await authenticatedApiRequest('/api/tools/reconcile', {
    taskId, operationId, confirmed: false,
  }, h.env);
  assert.equal(uncertain.response.status, 200);
  assert.equal(uncertain.json.status, 'RECOVERY_REQUIRED');

  const result = {
    kind: 'project-draft-created',
    path: saveArgs.path,
    size: new TextEncoder().encode(saveArgs.content).byteLength,
    contentDigest: await sha256HexText(saveArgs.content),
    createdAt: '2026-12-14T00:00:00.000Z',
    executedAt: '2026-12-14T00:00:01.000Z',
  };
  const publicCommit = await authenticatedApiRequest('/api/tools/commit', { taskId, operationId, result }, h.env);
  assert.equal(publicCommit.response.status, 409, JSON.stringify(publicCommit.json));
  assert.equal(publicCommit.json.error.code, 'TOOL_OPERATION_NOT_COMMITTABLE');
  const afterBlockedCommit = h.db.prepare('SELECT status,result_json FROM nexus_tool_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  assert.equal(afterBlockedCommit.status, 'RECOVERY_REQUIRED');
  assert.equal(afterBlockedCommit.result_json, null);

  const confirmed = await authenticatedApiRequest('/api/tools/reconcile', {
    taskId, operationId, confirmed: true, result,
  }, h.env);
  assert.equal(confirmed.response.status, 200);
  assert.equal(confirmed.json.ok, true, JSON.stringify(confirmed.json));
  assert.equal(confirmed.json.recovered, true);
  const final = h.db.prepare('SELECT status,result_json FROM nexus_tool_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  assert.equal(final.status, 'SUCCEEDED');
  assert.equal(JSON.parse(final.result_json).contentDigest, result.contentDigest);
});

test('Phase 6.2: confirmed reconciliation is rejected until the operation is durably RECOVERY_REQUIRED', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const taskId = 'phase62_confirm_gate_001';
  const saveArgs = { projectId: 'q'.repeat(40), path: 'NEXUS_Artifacts/phase62-gate.md', content: '# No recovery state, no reconciliation\n' };

  const ensured = await h.instance.fetch(new Request('https://control/v1/tasks/ensure', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId }),
  }));
  assert.equal(ensured.status, 201);
  const durable = await h.instance.fetch(new Request('https://control/v1/durable/tasks/create', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId, payload: { schema: 'phase62-confirm-gate' } }),
  }));
  assert.equal(durable.status, 201);

  const proposed = await authenticatedApiRequest('/api/tools/propose', {
    taskId, toolName: 'project-save-draft', arguments: saveArgs, idempotencyKey: 'phase62_gate_write_001',
  }, h.env);
  assert.equal(proposed.response.status, 200, JSON.stringify(proposed.json));
  const operationId = proposed.json.operation.operationId;
  const approved = await authenticatedApiRequest('/api/tools/approve', {
    taskId, operationId, arguments: saveArgs, checkpointVersion: proposed.json.operation.checkpointVersion,
  }, h.env);
  assert.equal(approved.response.status, 200, JSON.stringify(approved.json));
  const started = await authenticatedApiRequest('/api/tools/start', { taskId, operationId }, h.env);
  assert.equal(started.response.status, 200, JSON.stringify(started.json));

  const result = {
    kind: 'project-draft-created',
    path: saveArgs.path,
    size: new TextEncoder().encode(saveArgs.content).byteLength,
    contentDigest: await sha256HexText(saveArgs.content),
    createdAt: '2026-12-15T00:00:00.000Z',
    executedAt: '2026-12-15T00:00:01.000Z',
  };
  const premature = await authenticatedApiRequest('/api/tools/reconcile', {
    taskId, operationId, confirmed: true, result,
  }, h.env);
  assert.equal(premature.response.status, 409, JSON.stringify(premature.json));
  assert.equal(premature.json.error.code, 'TOOL_RECOVERY_NOT_REQUIRED');
  const tool = h.db.prepare('SELECT status,result_json FROM nexus_tool_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  const durableOperation = h.db.prepare('SELECT status,result_json,after_version FROM nexus_task_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  assert.equal(tool.status, 'RUNNING');
  assert.equal(tool.result_json, null);
  assert.equal(durableOperation.status, 'prepared');
  assert.equal(durableOperation.result_json, null);
  assert.equal(durableOperation.after_version, null);
});

test('Phase 6.2: recovery racing a tool commit cannot split the tool journal from the durable checkpoint', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const taskId = 'phase62_atomic_commit_001';
  const saveArgs = { projectId: 'r'.repeat(40), path: 'NEXUS_Artifacts/phase62-atomic.md', content: '# Atomic tool + checkpoint commit\n' };

  const ensured = await h.instance.fetch(new Request('https://control/v1/tasks/ensure', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId }),
  }));
  assert.equal(ensured.status, 201);
  const durable = await h.instance.fetch(new Request('https://control/v1/durable/tasks/create', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId, payload: { schema: 'phase62-atomic-commit' } }),
  }));
  assert.equal(durable.status, 201);

  const proposed = await authenticatedApiRequest('/api/tools/propose', {
    taskId, toolName: 'project-save-draft', arguments: saveArgs, idempotencyKey: 'phase62_atomic_write_001',
  }, h.env);
  assert.equal(proposed.response.status, 200, JSON.stringify(proposed.json));
  const operationId = proposed.json.operation.operationId;
  const approved = await authenticatedApiRequest('/api/tools/approve', {
    taskId, operationId, arguments: saveArgs, checkpointVersion: proposed.json.operation.checkpointVersion,
  }, h.env);
  assert.equal(approved.response.status, 200, JSON.stringify(approved.json));
  const started = await authenticatedApiRequest('/api/tools/start', { taskId, operationId }, h.env);
  assert.equal(started.response.status, 200, JSON.stringify(started.json));

  const before = h.db.prepare('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=?').get(taskId).latest_checkpoint_version;
  const originalCommitDurableOperation = h.instance.commitDurableOperation;
  let recoveryInjected = false;
  h.instance.commitDurableOperation = async function (body, internalOptions) {
    if (!recoveryInjected) {
      recoveryInjected = true;
      const transition = await this.reconcileTool({ taskId, operationId, confirmed: false });
      assert.equal(transition.status, 200);
      assert.equal((await transition.json()).status, 'RECOVERY_REQUIRED');
    }
    return originalCommitDurableOperation.call(this, body, internalOptions);
  };

  const result = {
    kind: 'project-draft-created',
    path: saveArgs.path,
    size: new TextEncoder().encode(saveArgs.content).byteLength,
    contentDigest: await sha256HexText(saveArgs.content),
    createdAt: '2026-12-15T00:00:00.000Z',
    executedAt: '2026-12-15T00:00:01.000Z',
  };
  const racedCommit = await authenticatedApiRequest('/api/tools/commit', { taskId, operationId, result }, h.env);
  assert.equal(recoveryInjected, true);
  assert.equal(racedCommit.response.status, 409, JSON.stringify(racedCommit.json));

  const toolAfterRace = h.db.prepare('SELECT status,result_json FROM nexus_tool_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  const durableAfterRace = h.db.prepare('SELECT status,result_json,after_version FROM nexus_task_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  const taskAfterRace = h.db.prepare('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=?').get(taskId);
  assert.equal(toolAfterRace.status, 'RECOVERY_REQUIRED');
  assert.equal(toolAfterRace.result_json, null);
  assert.equal(durableAfterRace.status, 'prepared');
  assert.equal(durableAfterRace.result_json, null);
  assert.equal(durableAfterRace.after_version, null);
  assert.equal(taskAfterRace.latest_checkpoint_version, before, 'a rejected tool commit must not advance the durable checkpoint');

  const reconciled = await authenticatedApiRequest('/api/tools/reconcile', {
    taskId, operationId, confirmed: true, result,
  }, h.env);
  assert.equal(reconciled.response.status, 200, JSON.stringify(reconciled.json));
  const finalTool = h.db.prepare('SELECT status,result_json FROM nexus_tool_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  const finalDurable = h.db.prepare('SELECT status,result_json,after_version FROM nexus_task_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  const finalTask = h.db.prepare('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=?').get(taskId);
  assert.equal(finalTool.status, 'SUCCEEDED');
  assert.equal(JSON.parse(finalTool.result_json).contentDigest, result.contentDigest);
  assert.equal(finalDurable.status, 'committed');
  assert.ok(finalDurable.result_json);
  assert.equal(finalTask.latest_checkpoint_version, before + 1);
  assert.equal(finalDurable.after_version, before + 1);
});

test('Phase 6.2: public generic durable-operation routes cannot begin or commit reserved Tool Gateway operations', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const taskId = 'phase62_reserved_key_001';
  const idempotencyKey = 'phase62_reserved_001';
  const toolOperationKey = `tool:${idempotencyKey}`;
  const args = { projectId: 's'.repeat(40), path: 'NEXUS_Artifacts/phase62-reserved.md', content: '# Reserved Tool Gateway key\n' };

  const ensured = await h.instance.fetch(new Request('https://control/v1/tasks/ensure', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId }),
  }));
  assert.equal(ensured.status, 201);
  const durable = await h.instance.fetch(new Request('https://control/v1/durable/tasks/create', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId, payload: { schema: 'phase62-reserved-key' } }),
  }));
  assert.equal(durable.status, 201);

  const proposed = await authenticatedApiRequest('/api/tools/propose', {
    taskId, toolName: 'project-save-draft', arguments: args, idempotencyKey,
  }, h.env);
  assert.equal(proposed.response.status, 200, JSON.stringify(proposed.json));
  const operationId = proposed.json.operation.operationId;
  const checkpointBefore = h.db.prepare('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=?').get(taskId).latest_checkpoint_version;

  const genericBegin = await authenticatedApiRequest('/api/durable/tasks/operation/begin', {
    taskId, operationKey: 'tool:attacker-reserved-key', operationId: 'attacker_reserved_operation',
    input: { attacker: true }, snapshot: { phase: 'attacker-begin' },
  }, h.env);
  assert.equal(genericBegin.response.status, 403, JSON.stringify(genericBegin.json));
  assert.equal(genericBegin.json.error.code, 'TOOL_OPERATION_REQUIRES_CONTROLLED_GATEWAY');

  const genericCommit = await authenticatedApiRequest('/api/durable/tasks/operation/commit', {
    taskId, operationKey: toolOperationKey, operationId,
    snapshot: { phase: 'attacker-after', forged: true },
    result: { toolName: 'project-save-draft', result: { forged: true }, recovered: false },
  }, h.env);
  assert.equal(genericCommit.response.status, 403, JSON.stringify(genericCommit.json));
  assert.equal(genericCommit.json.error.code, 'TOOL_OPERATION_COMMIT_REQUIRES_CONTROLLED_GATEWAY');

  const tool = h.db.prepare('SELECT status,result_json FROM nexus_tool_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  const durableOperation = h.db.prepare('SELECT status,result_json,after_version FROM nexus_task_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  const task = h.db.prepare('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=?').get(taskId);
  assert.equal(tool.status, 'PENDING');
  assert.equal(tool.result_json, null);
  assert.equal(durableOperation.status, 'prepared');
  assert.equal(durableOperation.result_json, null);
  assert.equal(durableOperation.after_version, null);
  assert.equal(task.latest_checkpoint_version, checkpointBefore);
});


test('Phase 6.1: Agent API cancels a body rejected by a declared oversized Content-Length', async () => {
  let workflowCreations = 0;
  const fixture = streamedRequest('https://nexus.example/api/agent/tasks', {
    headers: { authorization: `Bearer ${TOKEN}`, 'content-type': 'application/json', 'content-length': '12001' },
    bytes: 48,
    chunkSize: 16,
  });
  const response = await worker.fetch(fixture.request, {
    NEXUS_ACCESS_TOKEN: TOKEN,
    NEXUS_AGENT_WORKFLOW: { async create() { workflowCreations += 1; }, async get() { throw new Error('unexpected workflow lookup'); } },
  });
  assert.equal(response.status, 413);
  assert.equal(fixture.state.sent, 0, 'the declared over-limit body must be cancelled before pulling data');
  assert.equal(fixture.state.cancelled, true);
  assert.equal(workflowCreations, 0);
});

test('Phase 6.1: Durable Object stream boundaries, malformed UTF-8 and aborted streams fail safely', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const max = 64 * 1024;
  const prefix = JSON.stringify({ taskId: 'phase61_exact_boundary' });
  const prefixBytes = new TextEncoder().encode(prefix);
  const exactPayload = `${prefix}${' '.repeat(max - prefixBytes.byteLength)}`;
  const exact = streamedPayloadRequest('https://control/v1/tasks/ensure', exactPayload, { headers: { 'content-type': 'application/json' }, chunkSize: 3072 });
  assert.equal(new TextEncoder().encode(exactPayload).byteLength, max);
  const exactResponse = await h.instance.fetch(exact.request);
  assert.equal(exactResponse.status, 201, await exactResponse.text());
  assert.equal(exact.state.cancelled, false);

  const overPayload = `${prefix}${' '.repeat(max + 1 - prefixBytes.byteLength)}`;
  const over = streamedPayloadRequest('https://control/v1/tasks/ensure', overPayload, { headers: { 'content-type': 'application/json' }, chunkSize: 4096 });
  const overResponse = await h.instance.fetch(over.request);
  assert.equal(overResponse.status, 413);
  assert.equal((await overResponse.json()).error, 'REQUEST_BODY_TOO_LARGE');
  assert.equal(over.state.sent, max + 1, 'the exactly-one-byte-over body must not cause additional stream consumption');

  const tooLargeDeclared = streamedPayloadRequest('https://control/v1/tasks/ensure', overPayload, {
    headers: { 'content-type': 'application/json', 'content-length': String(max + 1) }, chunkSize: 4096,
  });
  const declaredResponse = await h.instance.fetch(tooLargeDeclared.request);
  assert.equal(declaredResponse.status, 413);
  assert.ok(tooLargeDeclared.state.sent < new TextEncoder().encode(overPayload).byteLength);
  assert.equal(tooLargeDeclared.state.cancelled, true);

  const invalidUtf8 = new Uint8Array([...prefixBytes, 0xff]);
  const invalid = streamedPayloadRequest('https://control/v1/tasks/ensure', invalidUtf8, { headers: { 'content-type': 'application/json' } });
  const invalidResponse = await h.instance.fetch(invalid.request);
  assert.equal(invalidResponse.status, 400);
  assert.equal((await invalidResponse.json()).error, 'INVALID_BODY_ENCODING');

  const interruptedBody = new ReadableStream({
    start(controller) { controller.enqueue(prefixBytes); controller.error(new Error('network interrupted')); },
  });
  const interrupted = await h.instance.fetch(new Request('https://control/v1/tasks/ensure', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: interruptedBody, duplex: 'half',
  }));
  assert.equal(interrupted.status, 400);
  assert.equal((await interrupted.json()).error, 'INVALID_BODY');
  assert.equal(h.db.prepare('SELECT task_id FROM nexus_tasks WHERE task_id=?').get('phase61_interrupted'), undefined);
});

test('Phase 6.1: repeated and concurrent oversized Durable Object streams are each cancelled', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const requests = Array.from({ length: 4 }, (_, index) => streamedPayloadRequest('https://control/v1/tasks/ensure',
    JSON.stringify({ taskId: `phase61_concurrent_oversize_${index}` }) + ' '.repeat(80 * 1024),
    { headers: { 'content-type': 'application/json' }, chunkSize: 4096 }));
  const results = await Promise.all(requests.map(item => h.instance.fetch(item.request)));
  assert.deepEqual(results.map(response => response.status), [413, 413, 413, 413]);
  assert.ok(requests.every(item => item.state.cancelled));
  assert.ok(requests.every(item => item.state.sent < 80 * 1024));
});

function listen(server) {
  return new Promise((resolveListen, reject) => {
    server.once('error', reject);
    server.listen(0, '127.0.0.1', () => {
      server.removeListener('error', reject);
      resolveListen(server.address().port);
    });
  });
}

function runSmoke(port, extraArgs = []) {
  return new Promise((resolveRun, rejectRun) => {
    const child = spawn(process.execPath, [
      SMOKE_SCRIPT, '--api-url', `http://127.0.0.1:${port}`, '--origin', ORIGIN, ...extraArgs,
    ], { env: { ...process.env, NEXUS_ACCESS_TOKEN: TOKEN }, stdio: ['ignore', 'pipe', 'pipe'] });
    let stdout = '';
    let stderr = '';
    const timeout = setTimeout(() => child.kill('SIGKILL'), 15_000);
    child.stdout.setEncoding('utf8');
    child.stderr.setEncoding('utf8');
    child.stdout.on('data', chunk => { stdout += chunk; });
    child.stderr.on('data', chunk => { stderr += chunk; });
    child.once('error', rejectRun);
    child.once('close', (status, signal) => {
      clearTimeout(timeout);
      resolveRun({ status: status ?? (signal ? 128 : 1), signal, stdout, stderr });
    });
  });
}

test('Phase 6: standalone live smoke script passes against a local Worker-compatible fixture', async t => {
  let memoryWrites = 0;
  let streamingRequestHadContentLength = false;
  const server = createServer((request, response) => {
    const origin = request.headers.origin;
    const sendJson = (status, value, cors = false) => {
      response.writeHead(status, {
        'content-type': 'application/json',
        'cache-control': 'no-store',
        'x-request-id': 'phase6-local-smoke-01',
        ...(cors ? { 'access-control-allow-origin': ORIGIN, vary: 'Origin' } : {}),
      });
      response.end(JSON.stringify(value));
    };
    if (request.method === 'OPTIONS') {
      if (origin !== ORIGIN) { sendJson(403, { ok: false }); return; }
      response.writeHead(204, {
        'access-control-allow-origin': ORIGIN,
        'access-control-allow-methods': 'GET, POST, PUT, DELETE, OPTIONS',
        'access-control-allow-headers': 'Authorization, Content-Type, Accept, Idempotency-Key',
        'access-control-max-age': '86400',
        'vary': 'Origin',
      });
      response.end();
      return;
    }
    if (request.url === '/api/health' && request.method === 'GET') {
      if (origin && origin !== ORIGIN) { sendJson(403, { ok: false }); return; }
      sendJson(200, { ok: true, status: 'AI_BINDING_READY', durableAgentTasksEnabled: true }, origin === ORIGIN);
      return;
    }
    if (request.url === '/api/control/status' && request.method === 'GET') {
      if (request.headers.authorization !== `Bearer ${TOKEN}`) { sendJson(401, { ok: false }); return; }
      sendJson(200, { ok: true, emergencyStop: false, globalUsedTokens: 0, globalCostUsd: 0 });
      return;
    }
    if (request.url === '/api/agent/tasks' && request.method === 'POST') {
      streamingRequestHadContentLength = Object.hasOwn(request.headers, 'content-length');
      let size = 0;
      let responded = false;
      request.on('data', chunk => {
        size += chunk.byteLength;
        if (!responded && size > 12_000) {
          responded = true;
          response.writeHead(413, { 'content-type': 'application/json', 'x-request-id': 'phase6-local-smoke-02' });
          response.end(JSON.stringify({ ok: false, error: { code: 'BODY_TOO_LARGE' } }));
        }
      });
      request.on('end', () => {
        if (!responded) sendJson(400, { ok: false, error: 'INVALID_JSON' });
      });
      request.on('error', () => { if (!responded) { responded = true; response.destroy(); } });
      return;
    }
    if (request.url === '/api/memories' && request.method === 'POST') memoryWrites += 1;
    sendJson(404, { ok: false });
  });
  const port = await listen(server);
  t.after(() => new Promise(resolveClose => { server.close(resolveClose); server.closeAllConnections(); }));

  const result = await runSmoke(port);
  assert.equal(result.error, undefined, result.error?.message);
  assert.equal(result.status, 0, `${result.stdout}\n${result.stderr}`);
  assert.match(result.stdout, /PASS\s+Streaming request-size guard/);
  assert.match(result.stdout, /SKIPPED\s+Live idempotency probe/);
  assert.match(result.stdout, /SKIPPED\s+Isolated memory round-trip/);
  assert.doesNotMatch(result.stdout, new RegExp(TOKEN));
  assert.equal(streamingRequestHadContentLength, false);
  assert.equal(memoryWrites, 0);
});

test('Phase 6: smoke mutation opt-in fails closed when API has no isolated memory namespace', async t => {
  let memoryWrites = 0;
  const server = createServer((request, response) => {
    const send = (status, body, headers = {}) => { response.writeHead(status, { 'content-type': 'application/json', ...headers }); response.end(JSON.stringify(body)); };
    if (request.method === 'OPTIONS') {
      if (request.headers.origin !== ORIGIN) { send(403, {}); return; }
      response.writeHead(204, { 'access-control-allow-origin': ORIGIN, 'access-control-allow-methods': 'GET, POST, PUT, DELETE, OPTIONS', 'access-control-allow-headers': 'Authorization, Content-Type', vary: 'Origin' });
      response.end(); return;
    }
    if (request.url === '/api/health') {
      if (request.headers.origin && request.headers.origin !== ORIGIN) { send(403, { ok: false }); return; }
      send(200, { ok: true, status: 'AI_BINDING_READY', durableAgentTasksEnabled: true }, request.headers.origin === ORIGIN ? { 'access-control-allow-origin': ORIGIN, vary: 'Origin' } : {});
      return;
    }
    if (request.url === '/api/control/status') { send(request.headers.authorization === `Bearer ${TOKEN}` ? 200 : 401, { ok: true, emergencyStop: false }); return; }
    if (request.url === '/api/agent/tasks' && request.method === 'POST') { request.resume(); request.on('end', () => send(413, {})); return; }
    if (request.url === '/api/memories' && request.method === 'POST') memoryWrites += 1;
    send(404, {});
  });
  const port = await listen(server);
  t.after(() => new Promise(resolveClose => { server.close(resolveClose); server.closeAllConnections(); }));

  const result = await runSmoke(port, ['--enable-test-mutations', '--test-namespace', 'phase6-test-only', '--smoke-id', 'phase6-smoke-unique-0001']);
  assert.equal(result.error, undefined, result.error?.message);
  assert.equal(result.status, 1, result.stdout + result.stderr);
  assert.match(result.stdout, /NOT CONFIGURED\s+Isolated memory round-trip/);
  assert.match(result.stdout, /no write was attempted/);
  assert.equal(memoryWrites, 0);
});

test('Phase 6.1: concurrent starts consume one write approval and create one execution lease', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const taskId = 'phase61_approval_race_001';
  const args = { projectId: 'r'.repeat(40), path: 'NEXUS_Artifacts/approval-race.md', content: '# One authorized start\n' };
  const ensure = await h.instance.fetch(new Request('https://control/v1/tasks/ensure', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId }),
  }));
  assert.equal(ensure.status, 201);
  const durable = await h.instance.fetch(new Request('https://control/v1/durable/tasks/create', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId, payload: { schema: 'phase61', intent: 'approval-race' } }),
  }));
  assert.equal(durable.status, 201);
  const proposed = await authenticatedApiRequest('/api/tools/propose', {
    taskId, toolName: 'project-save-draft', arguments: args, idempotencyKey: 'phase61_approval_race_key',
  }, h.env);
  assert.equal(proposed.response.status, 200);
  const operationId = proposed.json.operation.operationId;
  const approved = await authenticatedApiRequest('/api/tools/approve', {
    taskId, operationId, arguments: args, checkpointVersion: proposed.json.operation.checkpointVersion,
  }, h.env);
  assert.equal(approved.response.status, 200);
  const starts = await Promise.all([
    authenticatedApiRequest('/api/tools/start', { taskId, operationId }, h.env),
    authenticatedApiRequest('/api/tools/start', { taskId, operationId }, h.env),
  ]);
  assert.deepEqual(starts.map(item => item.response.status).sort(), [200, 409]);
  const op = h.db.prepare('SELECT status FROM nexus_tool_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  assert.equal(op.status, 'RUNNING');
  const approval = h.db.prepare('SELECT status,consumed_at FROM nexus_tool_approvals WHERE operation_id=?').get(operationId);
  assert.equal(approval.status, 'consumed');
  assert.ok(Number(approval.consumed_at) > 0);
  const counter = h.db.prepare('SELECT tool_calls FROM nexus_task_execution_counters WHERE task_id=?').get(taskId);
  assert.equal(counter.tool_calls, 1);
});

test('Phase 6.2: SQLite abort rolls back tool journal, operation result, checkpoint and history together', async t => {
  if (!hasNativeTestSqlite) { t.skip('Node 22+ native SQLite harness unavailable.'); return; }
  const h = createSqliteControlPlaneHarness();
  t.after(() => h.close());
  const taskId = 'phase62_atomic_rollback_001';
  const args = { projectId: 'v'.repeat(40), path: 'NEXUS_Artifacts/phase62-rollback.md', content: '# Force a transaction rollback\n' };

  const ensured = await h.instance.fetch(new Request('https://control/v1/tasks/ensure', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId }),
  }));
  assert.equal(ensured.status, 201);
  const durable = await h.instance.fetch(new Request('https://control/v1/durable/tasks/create', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId, payload: { schema: 'phase62-atomic-rollback' } }),
  }));
  assert.equal(durable.status, 201);

  const proposed = await authenticatedApiRequest('/api/tools/propose', {
    taskId, toolName: 'project-save-draft', arguments: args, idempotencyKey: 'phase62_atomic_rollback_key',
  }, h.env);
  assert.equal(proposed.response.status, 200, JSON.stringify(proposed.json));
  const operationId = proposed.json.operation.operationId;
  const approved = await authenticatedApiRequest('/api/tools/approve', {
    taskId, operationId, arguments: args, checkpointVersion: proposed.json.operation.checkpointVersion,
  }, h.env);
  assert.equal(approved.response.status, 200, JSON.stringify(approved.json));
  const started = await authenticatedApiRequest('/api/tools/start', { taskId, operationId }, h.env);
  assert.equal(started.response.status, 200, JSON.stringify(started.json));

  const checkpointBefore = h.db.prepare('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=?').get(taskId).latest_checkpoint_version;
  const historyBefore = h.db.prepare('SELECT COUNT(*) AS total FROM nexus_task_history WHERE task_id=?').get(taskId).total;
  h.db.exec(`CREATE TRIGGER phase62_force_tool_commit_abort
    BEFORE UPDATE OF status ON nexus_tool_operations
    WHEN NEW.status='SUCCEEDED'
    BEGIN SELECT RAISE(ABORT, 'PHASE62_FORCE_ATOMIC_ROLLBACK'); END;`);

  const result = {
    kind: 'project-draft-created', path: args.path,
    size: new TextEncoder().encode(args.content).byteLength,
    contentDigest: await sha256HexText(args.content),
    createdAt: '2026-12-15T00:00:00.000Z', executedAt: '2026-12-15T00:00:01.000Z',
  };
  const aborted = await authenticatedApiRequest('/api/tools/commit', { taskId, operationId, result }, h.env);
  assert.equal(aborted.response.status, 503, JSON.stringify(aborted.json));
  assert.equal(aborted.json.error.code, 'ERR_SQLITE_ERROR');

  const tool = h.db.prepare('SELECT status,result_json,result_digest FROM nexus_tool_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  const operation = h.db.prepare('SELECT status,result_json,result_digest,after_version FROM nexus_task_operations WHERE task_id=? AND operation_id=?').get(taskId, operationId);
  const task = h.db.prepare('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=?').get(taskId);
  const historyAfter = h.db.prepare('SELECT COUNT(*) AS total FROM nexus_task_history WHERE task_id=?').get(taskId).total;
  assert.equal(tool.status, 'RUNNING');
  assert.equal(tool.result_json, null);
  assert.equal(tool.result_digest, null);
  assert.equal(operation.status, 'prepared');
  assert.equal(operation.result_json, null);
  assert.equal(operation.result_digest, null);
  assert.equal(operation.after_version, null);
  assert.equal(task.latest_checkpoint_version, checkpointBefore);
  assert.equal(historyAfter, historyBefore, 'rolled-back transaction must not append OPERATION_COMMITTED history');
  h.db.exec('DROP TRIGGER phase62_force_tool_commit_abort');
});
