import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../worker/index.js';
import { createControlPlaneHarness } from './helpers/control-plane-harness.mjs';
import { ensureControlTask } from '../../../src/runtime/nexus-control-plane-client.mjs';

const TOKEN = 'nexus-test-token-that-is-longer-than-24-chars';
const PLAN_ID = 'p_12345678-1234-4234-8234-123456789abc';
const RESEARCH_ID = 'r_12345678-1234-4234-8234-123456789abc';

function makeRequest(path, { method = 'GET', body, token = TOKEN, origin, headers = {} } = {}) {
  return new Request(`https://nexus.example${path}`, {
    method,
    headers: {
      ...(token ? { authorization: `Bearer ${token}` } : {}),
      ...(body !== undefined ? { 'content-type': 'application/json' } : {}),
      ...(origin ? { origin } : {}),
      ...headers,
    },
    ...(body !== undefined ? { body: typeof body === 'string' ? body : JSON.stringify(body) } : {}),
  });
}

function makeStreamingRequest(path, { token = TOKEN, origin, declaredLength, chunks } = {}) {
  const state = { pulls: 0, cancelled: false };
  const encoded = chunks.map(chunk => typeof chunk === 'string' ? new TextEncoder().encode(chunk) : chunk);
  let index = 0;
  const stream = new ReadableStream({
    pull(controller) {
      state.pulls += 1;
      if (index < encoded.length) controller.enqueue(encoded[index++]);
      else controller.close();
    },
    cancel() { state.cancelled = true; },
  });
  const headers = {
    'content-type': 'application/json',
    ...(token ? { authorization: `Bearer ${token}` } : {}),
    ...(origin ? { origin } : {}),
    ...(declaredLength !== undefined ? { 'content-length': String(declaredLength) } : {}),
  };
  return {
    request: new Request(`https://nexus.example${path}`, { method: 'POST', headers, body: stream, duplex: 'half' }),
    state,
  };
}

function makeWorkflowBinding() {
  const instances = new Map();
  const binding = {
    async create({ id, params }) {
      if (instances.has(id)) throw new Error('(instance.already_exists) Instance already exists');
      const instance = {
        id, params, sentEvents: [], state: 'queued', paused: false,
        async status() { return { status: this.state, output: this.state === 'complete' ? { ok: true } : undefined }; },
        async sendEvent(event) { this.sentEvents.push(event); },
        async pause() { this.paused = true; this.state = 'paused'; },
        async resume() { this.paused = false; this.state = 'running'; },
        async terminate() { this.state = 'terminated'; },
      };
      instances.set(id, instance);
      return instance;
    },
    async get(id) {
      if (!instances.has(id)) throw new Error('not found');
      return instances.get(id);
    },
    instances,
  };
  return binding;
}

const controlPlanes = new WeakMap();
function env(binding = makeWorkflowBinding()) {
  let controlPlane = controlPlanes.get(binding);
  if (!controlPlane) {
    controlPlane = createControlPlaneHarness({ NEXUS_ACCESS_TOKEN: TOKEN });
    controlPlanes.set(binding, controlPlane);
  }
  return {
    NEXUS_ACCESS_TOKEN: TOKEN,
    NEXUS_ALLOWED_ORIGINS: 'https://nexus.example',
    NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED: 'true',
    AI: { run: async () => ({}) },
    NEXUS_AGENT_WORKFLOW: binding,
    NEXUS_CONTROL_PLANE: controlPlane.binding,
  };
}

async function json(response) { return { status: response.status, body: await response.json() }; }

test('Agent Workflow API reflects only an exact configured browser origin', async () => {
  const binding = makeWorkflowBinding();
  const allowed = await worker.fetch(makeRequest('/api/health', { origin: 'https://nexus.example' }), env(binding));
  assert.equal(allowed.status, 200);
  assert.equal(allowed.headers.get('access-control-allow-origin'), 'https://nexus.example');
  assert.equal(allowed.headers.get('vary'), 'Origin');

  const blocked = await json(await worker.fetch(makeRequest('/api/agent/tasks', {
    method: 'POST', origin: 'https://evil.example',
    body: { mode: 'plan', objective: 'Prepare a bounded secure deployment' }
  }), env(binding)));
  assert.equal(blocked.status, 403);
  assert.equal(blocked.body.error.code, 'ORIGIN_NOT_ALLOWED');
  assert.equal(binding.instances.size, 0);
});

test('Agent Workflow preflight rejects null and untrusted origins without wildcard CORS', async () => {
  const binding = makeWorkflowBinding();
  const nullOrigin = await worker.fetch(makeRequest('/api/agent/tasks', { method: 'OPTIONS', origin: 'null' }), env(binding));
  assert.equal(nullOrigin.status, 403);
  assert.equal(nullOrigin.headers.get('access-control-allow-origin'), null);
  const hostile = await worker.fetch(makeRequest('/api/agent/tasks', { method: 'OPTIONS', origin: 'https://evil.example' }), env(binding));
  assert.equal(hostile.status, 403);
  assert.equal(hostile.headers.get('access-control-allow-origin'), null);
  const allowed = await worker.fetch(makeRequest('/api/agent/tasks', { method: 'OPTIONS', origin: 'https://nexus.example' }), env(binding));
  assert.equal(allowed.status, 204);
  assert.equal(allowed.headers.get('access-control-allow-origin'), 'https://nexus.example');
});

test('health route reports whether durable workflow binding is ready', async () => {
  const ready = await json(await worker.fetch(makeRequest('/api/health'), env()));
  assert.equal(ready.body.durableAgentTasksEnabled, true);
  const missing = await json(await worker.fetch(makeRequest('/api/health'), { NEXUS_ACCESS_TOKEN: TOKEN }));
  assert.equal(missing.body.durableAgentTasksEnabled, false);
});
test('creating plan task requires auth and a configured durable workflow binding', async () => {
  const unauthorized = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: { mode: 'plan', objective: 'Create a small project', taskType: 'general' }, token: null }), env()));
  assert.equal(unauthorized.status, 401);
  const noBinding = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: { mode: 'plan', objective: 'Create a small project' } }), { NEXUS_ACCESS_TOKEN: TOKEN }));
  assert.equal(noBinding.status, 503);
  assert.equal(noBinding.body.error.code, 'AGENT_WORKFLOW_NOT_CONFIGURED');
});
test('create endpoint validates payload and starts durable plan workflow', async () => {
  const binding = makeWorkflowBinding();
  const response = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: {
    mode: 'plan', objective: 'Prepare an accessible mobile release', taskType: 'engineering',
    successCriteria: 'A verified release package is ready.', context: 'Do not deploy it.',
  } }), env(binding)));
  assert.equal(response.status, 202);
  assert.equal(response.body.ok, true);
  assert.match(response.body.taskId, /^p_/);
  assert.equal(response.body.executed, false);
  assert.equal(binding.instances.get(response.body.taskId).params.mode, 'plan');
});
test('identical task create retries return the existing workflow ID', async () => {
  const binding = makeWorkflowBinding();
  const body = { mode: 'plan', objective: 'Prepare an accessible mobile release', taskType: 'engineering', successCriteria: 'All release checks pass.' };
  const first = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body }), env(binding)));
  const second = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body }), env(binding)));
  assert.equal(first.status, 202);
  assert.equal(second.status, 200);
  assert.equal(first.body.taskId, second.body.taskId);
  assert.equal(second.body.deduplicated, true);
  assert.equal(binding.instances.size, 1);
});

test('explicit Idempotency-Key deduplicates intentional retries and rejects payload mismatch', async () => {
  const binding = makeWorkflowBinding();
  const sharedEnv = env(binding);
  const body = { mode: 'plan', objective: 'Prepare an accessible mobile release', taskType: 'engineering' };
  const first = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body, headers: { 'idempotency-key': 'release-run-2026' } }), sharedEnv));
  const retry = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body, headers: { 'idempotency-key': 'release-run-2026' } }), sharedEnv));
  assert.equal(first.body.taskId, retry.body.taskId);
  assert.equal(retry.body.deduplicated, true);
  assert.equal(binding.instances.size, 1);

  const mismatch = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: { ...body, objective: 'Prepare a different mobile release' }, headers: { 'idempotency-key': 'release-run-2026' } }), sharedEnv));
  assert.equal(mismatch.status, 409);
  assert.equal(mismatch.body.error.code, 'IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST');
});

test('Idempotency-Key validates length and allowed characters', async () => {
  const binding = makeWorkflowBinding();
  const response = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: { mode: 'plan', objective: 'Prepare an accessible mobile release' }, headers: { 'idempotency-key': 'bad key' } }), env(binding)));
  assert.equal(response.status, 400);
  assert.equal(response.body.error.code, 'INVALID_IDEMPOTENCY_KEY');
});

test('normalized equivalent JSON payloads deduplicate regardless of property order', async () => {
  const binding = makeWorkflowBinding();
  const firstBody = { mode: 'plan', objective: 'Prepare an accessible mobile release', taskType: 'engineering', successCriteria: 'All release checks pass.' };
  const secondBody = { successCriteria: 'All release checks pass.', taskType: 'engineering', objective: 'Prepare an accessible mobile release', mode: 'plan' };
  const first = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: firstBody }), env(binding)));
  const second = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: secondBody }), env(binding)));
  assert.equal(first.body.taskId, second.body.taskId);
  assert.equal(second.body.deduplicated, true);
  assert.equal(binding.instances.size, 1);
});

test('unrelated workflow errors that merely say already used are not treated as duplicate IDs', async () => {
  const binding = makeWorkflowBinding();
  binding.create = async () => { throw new Error('workflow quota already used by another tenant'); };
  let lookups = 0;
  binding.get = async () => { lookups += 1; throw new Error('must not look up'); };
  const response = await json(await worker.fetch(makeRequest('/api/agent/tasks', {
    method: 'POST', body: { mode: 'plan', objective: 'Prepare an accessible mobile release' }
  }), env(binding)));
  assert.equal(response.status, 503);
  assert.equal(response.body.error.code, 'TASK_CREATE_FAILED');
  assert.equal(lookups, 0);
});

test('concurrent identical task create requests atomically converge on one workflow', async () => {
  const binding = makeWorkflowBinding();
  const body = { mode: 'research', objective: 'Compare durable workflow approaches', urls: ['https://developers.cloudflare.com/workflows/'] };
  const [a, b] = await Promise.all([
    worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body }), env(binding)),
    worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body }), env(binding)),
  ]);
  const [ra, rb] = await Promise.all([json(a), json(b)]);
  assert.equal(ra.body.taskId, rb.body.taskId);
  assert.equal([ra.status, rb.status].filter(status => status === 202).length, 1);
  assert.equal([ra.status, rb.status].filter(status => status === 200).length, 1);
  assert.equal(binding.instances.size, 1);
});

test('create endpoint starts research only for allowlisted HTTPS URLs', async () => {
  const binding = makeWorkflowBinding();
  const invalid = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: {
    mode: 'research', objective: 'Compare two source systems', urls: ['https://example.com/']
  } }), env(binding)));
  assert.equal(invalid.status, 400);
  const valid = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: {
    mode: 'research', objective: 'Compare durable workflow approaches', urls: ['https://developers.cloudflare.com/workflows/']
  } }), env(binding)));
  assert.equal(valid.status, 202);
  assert.match(valid.body.taskId, /^r_/);
  assert.equal(binding.instances.get(valid.body.taskId).params.mode, 'research');
});
test('Worker plan validator rejects unknown planner properties at root and nested levels', async () => {
  const { __test } = await import('../worker/index.js');
  const base = {
    title: 'Valid plan', summary: 'A bounded valid plan.', assumptions: ['One assumption.'],
    steps: [
      { title: 'One', action: 'Inspect.', acceptance_criteria: 'Inspected.', risk: 'Low.' },
      { title: 'Two', action: 'Build.', acceptance_criteria: 'Built.', risk: 'Low.' },
      { title: 'Three', action: 'Verify.', acceptance_criteria: 'Verified.', risk: 'Low.' },
    ], verification: ['Tests pass.'], unknowns: ['None.'], human_approval_required: false, approval_reason: 'Planning only.'
  };
  assert.equal(__test.validatePlan(base), true);
  assert.equal(__test.validatePlan({ ...base, model_extra: 'reject' }), false);
  const nested = structuredClone(base);
  nested.steps[0].model_extra = 'reject';
  assert.equal(__test.validatePlan(nested), false);
});

test('create endpoint rejects oversized and malformed JSON', async () => {
  const binding = makeWorkflowBinding();
  const oversized = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: JSON.stringify({ mode: 'plan', objective: 'x'.repeat(12_100) }) }), env(binding)));
  assert.equal(oversized.status, 413);
  const malformed = await json(await worker.fetch(makeRequest('/api/agent/tasks', { method: 'POST', body: '{bad json' }), env(binding)));
  assert.equal(malformed.status, 400);
});
test('streamed oversized task body without Content-Length is rejected and cancelled', async () => {
  const binding = makeWorkflowBinding();
  const { request, state } = makeStreamingRequest('/api/agent/tasks', {
    chunks: [new Uint8Array(12_001), new Uint8Array(20_000)]
  });
  const response = await worker.fetch(request, env(binding));
  assert.equal(response.status, 413);
  assert.equal((await response.json()).error.code, 'BODY_TOO_LARGE');
  assert.equal(state.cancelled, true);
  assert.equal(binding.instances.size, 0);
  assert.ok(state.pulls <= 2, `reader should stop after first over-limit chunk; pulls=${state.pulls}`);
});

test('streamed body size is enforced even when Content-Length is spoofed low', async () => {
  const binding = makeWorkflowBinding();
  const { request } = makeStreamingRequest('/api/agent/tasks', {
    declaredLength: 1,
    chunks: [new Uint8Array(12_001)]
  });
  const response = await worker.fetch(request, env(binding));
  assert.equal(response.status, 413);
  assert.equal((await response.json()).error.code, 'BODY_TOO_LARGE');
  assert.equal(binding.instances.size, 0);
});

test('status endpoint returns active status and withholds unfinished output', async () => {
  const binding = makeWorkflowBinding();
  const inst = await binding.create({ id: PLAN_ID, params: { mode: 'plan' } });
  const response = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}`), env(binding)));
  assert.equal(response.status, 200);
  assert.equal(response.body.status, 'queued');
  assert.equal(response.body.output, null);
  inst.state = 'complete';
  const complete = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}`), env(binding)));
  assert.deepEqual(complete.body.output, { ok: true });
});
test('status endpoint hides internal workflow errors and returns generic not-found for unknown IDs', async () => {
  const binding = makeWorkflowBinding();
  await binding.create({ id: PLAN_ID, params: {} });
  const instance = await binding.get(PLAN_ID);
  instance.state = 'errored';
  const failed = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}`), env(binding)));
  assert.equal(failed.body.error.code, 'AGENT_WORKFLOW_FAILED');
  assert.equal(failed.body.error.message.includes('Internal'), true);
  const missing = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${RESEARCH_ID}`), env(binding)));
  assert.equal(missing.status, 404);
});
test('decision endpoint accepts only authenticated plan decisions with bounded reason', async () => {
  const binding = makeWorkflowBinding();
  const inst = await binding.create({ id: PLAN_ID, params: { mode: 'plan' } });
  const invalid = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}/decision`, { method: 'POST', body: { decision: 'execute' } }), env(binding)));
  assert.equal(invalid.status, 400);
  const tooLong = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}/decision`, { method: 'POST', body: { decision: 'approve', reason: 'x'.repeat(501) } }), env(binding)));
  assert.equal(tooLong.status, 400);
  const accepted = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}/decision`, { method: 'POST', body: { decision: 'approve', reason: 'Looks good' } }), env(binding)));
  assert.equal(accepted.status, 202);
  assert.deepEqual(inst.sentEvents[0], { type: 'plan-decision', payload: { decision: 'approve', reason: 'Looks good' } });
  const wrongMode = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${RESEARCH_ID}/decision`, { method: 'POST', body: { decision: 'approve' } }), env(binding)));
  assert.equal(wrongMode.status, 400);
});
test('decision endpoint does not hide workflow conflict as success', async () => {
  const binding = makeWorkflowBinding();
  const inst = await binding.create({ id: PLAN_ID, params: { mode: 'plan' } });
  inst.sendEvent = async () => { throw new Error('not waiting'); };
  const response = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}/decision`, { method: 'POST', body: { decision: 'reject' } }), env(binding)));
  assert.equal(response.status, 409);
});
test('pause, resume and cancel call real workflow instance controls', async () => {
  const binding = makeWorkflowBinding();
  await binding.create({ id: PLAN_ID, params: { mode: 'plan' } });
  const controlsEnv = env(binding);
  await ensureControlTask(controlsEnv, { taskId: PLAN_ID });
  const pause = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}/pause`, { method: 'POST' }), controlsEnv));
  assert.equal(pause.body.status, 'paused');
  const resume = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}/resume`, { method: 'POST' }), controlsEnv));
  assert.equal(resume.body.status, 'running');
  const cancel = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}/cancel`, { method: 'POST' }), controlsEnv));
  assert.equal(cancel.body.status, 'terminated');
});
test('workflow control routes safely return conflicts when platform call fails', async () => {
  const binding = makeWorkflowBinding();
  const instance = await binding.create({ id: PLAN_ID, params: {} });
  instance.pause = async () => { throw new Error('bad state'); };
  const response = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}/pause`, { method: 'POST' }), env(binding)));
  assert.equal(response.status, 409);
});
test('malformed task identifiers and unsupported methods are rejected', async () => {
  const binding = makeWorkflowBinding();
  const badId = await json(await worker.fetch(makeRequest('/api/agent/tasks/../../secret'), env(binding)));
  assert.equal(badId.status, 404);
  const wrongMethod = await json(await worker.fetch(makeRequest(`/api/agent/tasks/${PLAN_ID}`, { method: 'DELETE' }), env(binding)));
  assert.equal(wrongMethod.status, 405);
});
