import test from 'node:test';
import assert from 'node:assert/strict';
import {
  ensureControlTask, assertControlTaskRunnable, cancelControlTask,
  createTaskExecutionSignal, runWithCircuitBreaker, retryDelayForTest,
  reserveModelBudget, commitModelBudget, releaseModelBudget, runModelWithControls, isTransientFailure, runDurableOperation,
} from '../../../src/runtime/nexus-control-plane-client.mjs';
import { createSqliteControlPlaneHarness, hasNativeTestSqlite } from './helpers/control-plane-harness.mjs';

const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
const makeId = n => `task-${String(n).padStart(4, '0')}`;

function withSqlite(t, env = {}) {
  if (!hasNativeTestSqlite) {
    t.skip('node:sqlite is available on Node 22+; Node 20 uses client fakes in the integration suite.');
    return null;
  }
  const harness = createSqliteControlPlaneHarness(env);
  t.after(() => harness.close());
  return harness;
}

async function waitFor(predicate, timeoutMs = 500) {
  const end = Date.now() + timeoutMs;
  while (Date.now() < end) {
    if (predicate()) return true;
    await sleep(5);
  }
  return predicate();
}

test('SQLite Durable Object enforces atomic global concurrency and emergency stop', async t => {
  const h = withSqlite(t, { NEXUS_MAX_CONCURRENCY: '1', NEXUS_MAX_USER_CONCURRENCY: '1' });
  if (!h) return;
  const first = await ensureControlTask(h.env, { taskId: makeId(1) });
  assert.equal(first.existing, false);
  await assert.rejects(() => ensureControlTask(h.env, { taskId: makeId(2) }), error => error.code === 'GLOBAL_CONCURRENCY_LIMIT');
  await h.instance.fetch(new Request('https://control/v1/tasks/finish', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId: makeId(1), status: 'complete' }) }));
  assert.equal((await ensureControlTask(h.env, { taskId: makeId(2) })).existing, false);
  await h.instance.fetch(new Request('https://control/v1/tasks/finish', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId: makeId(2), status: 'complete' }) }));
  const stopped = await h.instance.fetch(new Request('https://control/v1/emergency-stop', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ enabled: true }) }));
  assert.equal((await stopped.json()).emergencyStop, true);
  await assert.rejects(() => ensureControlTask(h.env, { taskId: makeId(3) }), error => error.code === 'EMERGENCY_STOP_ACTIVE');
  await h.instance.fetch(new Request('https://control/v1/emergency-stop', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ enabled: false }) }));
  assert.equal((await ensureControlTask(h.env, { taskId: makeId(3) })).existing, false);
});

test('emergency stop aborts active task signals as well as blocking new tasks', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const taskId = makeId(21);
  await ensureControlTask(h.env, { taskId });
  const execution = await createTaskExecutionSignal(h.env, taskId);
  assert.equal(execution.signal.aborted, false);
  const response = await h.instance.fetch(new Request('https://control/v1/emergency-stop', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ enabled: true }),
  }));
  assert.equal(response.status, 200);
  assert.equal((await response.json()).emergencyStop, true);
  assert.equal(await waitFor(() => execution.signal.aborted), true);
  assert.equal(execution.signal.reason?.message || String(execution.signal.reason), 'EMERGENCY_STOP_ACTIVE');
  await assert.rejects(() => ensureControlTask(h.env, { taskId: makeId(22) }), error => error.code === 'EMERGENCY_STOP_ACTIVE');
  await execution.dispose();
  await h.instance.fetch(new Request('https://control/v1/emergency-stop', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ enabled: false }),
  }));
});

test('three-day task retention permits deterministic idempotent task reuse after terminal expiry', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const taskId = makeId(100);
  await ensureControlTask(h.env, { taskId });
  await h.instance.fetch(new Request('https://control/v1/tasks/finish', {
    method: 'POST', headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ taskId, status: 'complete' }),
  }));
  h.instance.sql.exec('UPDATE nexus_tasks SET updated_at=? WHERE task_id=?', Date.now() - 4 * 24 * 60 * 60_000, taskId);
  const reused = await ensureControlTask(h.env, { taskId });
  assert.equal(reused.existing, false);
  assert.equal(reused.task.status, 'running');
});

test('SQLite Durable Object trips circuit after transient failures and permits one recovery probe', async t => {
  const h = withSqlite(t, { NEXUS_CIRCUIT_FAILURE_THRESHOLD: '2', NEXUS_CIRCUIT_COOLDOWN_MS: '1000' });
  if (!h) return;
  const failure = Object.assign(new Error('upstream unavailable'), { status: 503 });
  await assert.rejects(() => runWithCircuitBreaker(h.env, 'test-upstream', async () => { throw failure; }, {
    idempotent: true, retryLimit: 2, baseDelayMs: 1, sleepImpl: async () => {},
  }), /upstream unavailable/);
  await assert.rejects(() => runWithCircuitBreaker(h.env, 'test-upstream', async () => 'blocked'), error => error.code === 'CIRCUIT_OPEN');
  await sleep(1_020);
  let attempts = 0;
  const recovered = await runWithCircuitBreaker(h.env, 'test-upstream', async () => { attempts += 1; return 'ok'; }, { idempotent: true, retryLimit: 2 });
  assert.equal(recovered, 'ok');
  assert.equal(attempts, 1);
  const state = await h.instance.fetch(new Request('https://control/v1/circuit/acquire', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ name: 'test-upstream' }) }));
  assert.equal((await state.json()).state, 'closed');
});

test('cancelling a HALF_OPEN recovery probe releases its lease and reopens the circuit', async t => {
  const h = withSqlite(t, { NEXUS_CIRCUIT_FAILURE_THRESHOLD: '1', NEXUS_CIRCUIT_COOLDOWN_MS: '1000' });
  if (!h) return;
  await assert.rejects(() => runWithCircuitBreaker(h.env, 'cancelled-probe', async () => {
    throw Object.assign(new Error('upstream unavailable'), { status: 503 });
  }, { idempotent: false }), /upstream unavailable/);
  await sleep(1_020);
  const controller = new AbortController();
  let startedResolve;
  const started = new Promise(resolve => { startedResolve = resolve; });
  const probe = runWithCircuitBreaker(h.env, 'cancelled-probe', async () => new Promise((_resolve, reject) => {
    startedResolve();
    controller.signal.addEventListener('abort', () => reject(controller.signal.reason || new DOMException('cancelled', 'AbortError')), { once: true });
  }), { signal: controller.signal, idempotent: false });
  await started;
  controller.abort(new DOMException('cancelled', 'AbortError'));
  await assert.rejects(() => probe);
  const retry = await h.instance.fetch(new Request('https://control/v1/circuit/acquire', {
    method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ name: 'cancelled-probe' }),
  }));
  assert.equal(retry.status, 503);
  assert.equal((await retry.json()).error, 'CIRCUIT_OPEN');
});

test('429 Retry-After is honoured and non-transient 4xx responses are never retried', async t => {
  const h = withSqlite(t);
  if (!h) return;
  assert.equal(retryDelayForTest({ status: 429, retryAfter: '2.5' }), 2_500);
  assert.equal(isTransientFailure(new TypeError('fetch failed')), true);
  assert.equal(isTransientFailure(new TypeError('INVALID_ADAPTER_REQUEST')), false);
  assert.equal(isTransientFailure(Object.assign(new TypeError('fetch failed'), { status: 401 })), false);
  const delays = [];
  let attempts = 0;
  const result = await runWithCircuitBreaker(h.env, 'rate-limited', async () => {
    attempts += 1;
    if (attempts === 1) throw Object.assign(new Error('rate limited'), { status: 429, retryAfter: '2.5' });
    return 'retried';
  }, { idempotent: true, retryLimit: 1, sleepImpl: async ms => delays.push(ms) });
  assert.equal(result, 'retried');
  assert.deepEqual(delays, [2_500]);

  attempts = 0;
  await assert.rejects(() => runWithCircuitBreaker(h.env, 'auth-error', async () => {
    attempts += 1;
    throw Object.assign(new Error('unauthorized'), { status: 401 });
  }, { idempotent: true, retryLimit: 4, sleepImpl: async () => assert.fail('401 must not be retried') }), /unauthorized/);
  assert.equal(attempts, 1);
});

test('token and optional cost budgets reserve before inference and account actual usage', async t => {
  const h = withSqlite(t, {
    NEXUS_TASK_TOKEN_BUDGET: '130', NEXUS_GLOBAL_TOKEN_BUDGET: '130',
    NEXUS_INPUT_COST_PER_TOKEN: '0.000001', NEXUS_OUTPUT_COST_PER_TOKEN: '0.000002',
    NEXUS_TASK_COST_BUDGET: '0.00012',
  });
  if (!h) return;
  await ensureControlTask(h.env, { taskId: makeId(10) });
  await assert.rejects(() => reserveModelBudget(h.env, makeId(10), {
    systemPrompt: 'System', userPrompt: 'A'.repeat(120), maxTokens: 50,
  }), error => error.code === 'TASK_TOKEN_BUDGET_EXCEEDED' || error.code === 'TASK_COST_BUDGET_EXCEEDED');
  const permitted = await reserveModelBudget(h.env, makeId(10), {
    systemPrompt: 'Small', userPrompt: 'Brief', maxTokens: 40,
  });
  assert.ok(permitted.reservationId);
  const usage = await commitModelBudget(h.env, permitted, { prompt_tokens: 8, completion_tokens: 12 });
  assert.equal(usage.totalTokens, 20);
  const status = await h.instance.fetch(new Request(`https://control/v1/budget/status?taskId=${makeId(10)}`));
  const summary = await status.json();
  assert.equal(summary.task.total_tokens, 20);
  assert.equal(summary.globalUsedTokens, 20);
  const blocked = await reserveModelBudget(h.env, makeId(10), {
    systemPrompt: 'x'.repeat(500), userPrompt: 'y'.repeat(500), maxTokens: 850,
  }).catch(error => error);
  assert.ok(blocked instanceof Error);
  await releaseModelBudget(h.env, { reservationId: 'missing-is-safe' });
});

test('explicit Idempotency-Key claims are stable and reject reuse with a different payload', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const a = await h.instance.fetch(new Request('https://control/v1/idempotency/claim', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({
    keyHash: 'a'.repeat(64), requestHash: 'b'.repeat(64), taskId: 'p_12345678-1234-4234-8234-123456789abc',
  }) }));
  assert.equal((await a.json()).existing, false);
  const duplicate = await h.instance.fetch(new Request('https://control/v1/idempotency/claim', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({
    keyHash: 'a'.repeat(64), requestHash: 'b'.repeat(64), taskId: 'p_12345678-1234-4234-8234-123456789abc',
  }) }));
  assert.equal((await duplicate.json()).existing, true);
  const conflict = await h.instance.fetch(new Request('https://control/v1/idempotency/claim', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({
    keyHash: 'a'.repeat(64), requestHash: 'c'.repeat(64), taskId: 'p_12345678-1234-4234-8234-123456789abd',
  }) }));
  assert.equal(conflict.status, 409);
});

test('task cancellation aborts a cooperative model adapter call and releases its token reservation', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const taskId = makeId(19);
  await ensureControlTask(h.env, { taskId });
  const execution = await createTaskExecutionSignal(h.env, taskId);
  let modelSignal;
  let modelStarted;
  const started = new Promise(resolve => { modelStarted = resolve; });
  const modelPromise = runModelWithControls(h.env, taskId, {
    modelTier: 'primary', systemPrompt: 'System', userPrompt: 'User', maxTokens: 64,
    signal: execution.signal,
    modelCall: ({ signal }) => new Promise((_resolve, reject) => {
      modelSignal = signal;
      modelStarted();
      if (signal.aborted) reject(signal.reason);
      else signal.addEventListener('abort', () => reject(signal.reason || new DOMException('cancelled', 'AbortError')), { once: true });
    }),
  });
  await started;
  await cancelControlTask(h.env, taskId, 'TEST_MODEL_CANCEL');
  await assert.rejects(() => modelPromise);
  assert.equal(modelSignal.aborted, true);
  const reservations = h.instance.sql.exec('SELECT COUNT(*) AS count FROM nexus_reservations').toArray()[0].count;
  assert.equal(reservations, 0);
  await execution.dispose();
});

test('cancellation watcher aborts the actual task signal', async t => {
  const h = withSqlite(t);
  if (!h) return;
  await ensureControlTask(h.env, { taskId: makeId(20) });
  const execution = await createTaskExecutionSignal(h.env, makeId(20));
  assert.equal(execution.signal.aborted, false);
  await cancelControlTask(h.env, makeId(20), 'TEST_CANCEL');
  assert.equal(await waitFor(() => execution.signal.aborted), true);
  assert.equal(execution.signal.aborted, true);
  await execution.dispose();
  await assert.rejects(() => assertControlTaskRunnable(h.env, makeId(20)), error => error.code === 'TEST_CANCEL');
});


test('AI admission slots enforce a daily cap and idempotent settlement', async t => {
  const h = withSqlite(t, { NEXUS_AI_MAX_CALLS_PER_UTC_DAY: '2', NEXUS_AI_MAX_CONCURRENT_CALLS: '2' });
  if (!h) return;
  const first = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId: makeId(701) });
  assert.equal(first.status, 200);
  const one = await first.json();
  assert.equal(one.remainingCalls, 1);
  const second = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId: makeId(702) });
  assert.equal(second.status, 200);
  assert.equal((await second.json()).remainingCalls, 0);
  const capped = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId: makeId(703) });
  assert.equal(capped.status, 429);
  assert.equal((await capped.json()).error, 'AI_DAILY_ADMISSION_LIMIT');
  const settled = await controlRequest(h, '/v1/ai/admission/settle', 'POST', { reservationId: one.reservationId });
  assert.equal((await settled.json()).usedCalls, 1);
  const repeated = await controlRequest(h, '/v1/ai/admission/settle', 'POST', { reservationId: one.reservationId });
  assert.equal((await repeated.json()).alreadySettled, true);
});

test('AI admission controls concurrency, releases preflight failures and consumes uncertain provider failures', async t => {
  const h = withSqlite(t, { NEXUS_AI_MAX_CALLS_PER_UTC_DAY: '3', NEXUS_AI_MAX_CONCURRENT_CALLS: '1' });
  if (!h) return;
  const first = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId: makeId(704) });
  const one = await first.json();
  const blocked = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId: makeId(705) });
  assert.equal(blocked.status, 429);
  assert.equal((await blocked.json()).error, 'AI_CONCURRENCY_LIMIT');
  const released = await controlRequest(h, '/v1/ai/admission/release', 'POST', { reservationId: one.reservationId });
  assert.equal((await released.json()).released, true);
  const retry = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId: makeId(705) });
  assert.equal(retry.status, 200);
  const retryValue = await retry.json();
  await controlRequest(h, '/v1/ai/admission/settle', 'POST', { reservationId: retryValue.reservationId });
  const active = h.instance.sql.exec("SELECT COUNT(*) AS count FROM nexus_ai_call_reservations WHERE status='reserved'").toArray()[0].count;
  assert.equal(active, 0);
});

test('AI concurrency counts an active provider reservation across UTC midnight', async t => {
  const h = withSqlite(t, {
    NEXUS_AI_MAX_CALLS_PER_UTC_DAY: '3',
    NEXUS_AI_MAX_CONCURRENT_CALLS: '1',
  });
  if (!h) return;
  const first = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId: makeId(711) });
  assert.equal(first.status, 200);
  const reservation = await first.json();

  const previousUtcDay = new Date(Date.now() - 24 * 60 * 60_000).toISOString().slice(0, 10);
  h.instance.sql.exec(
    'INSERT OR IGNORE INTO nexus_ai_daily_admission(utc_day,committed_calls,updated_at) VALUES(?,0,?)',
    previousUtcDay,
    Date.now(),
  );
  h.instance.sql.exec(
    'UPDATE nexus_ai_call_reservations SET utc_day=? WHERE reservation_id=?',
    previousUtcDay,
    reservation.reservationId,
  );

  const blocked = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId: makeId(712) });
  assert.equal(blocked.status, 429);
  assert.equal((await blocked.json()).error, 'AI_CONCURRENCY_LIMIT');

  const settled = await controlRequest(h, '/v1/ai/admission/settle', 'POST', {
    reservationId: reservation.reservationId,
  });
  assert.equal(settled.status, 200);

  const admitted = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId: makeId(712) });
  assert.equal(admitted.status, 200);
});

test('runModelWithControls refuses inference without Free-plan confirmation before control-plane work', async () => {
  let providerCalls = 0;
  await assert.rejects(
    () => runModelWithControls(
      { NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED: 'false' },
      makeId(799),
      { modelCall: async () => { providerCalls += 1; return {}; } },
    ),
    error => error.code === 'CLOUDFLARE_FREE_PLAN_CONFIRMATION_REQUIRED' && error.status === 503,
  );
  assert.equal(providerCalls, 0);
});

test('runModelWithControls rejects unknown model overrides before task, budget or provider reservations', async () => {
  let providerCalls = 0;
  await assert.rejects(
    () => runModelWithControls(
      { NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED: 'true' },
      makeId(798),
      {
        modelOverride: '@cf/vendor/paid-model',
        modelCall: async () => { providerCalls += 1; return {}; },
      },
    ),
    error => error.code === 'WORKERS_AI_MODEL_NOT_FREE_ALLOWLISTED' && error.status === 503,
  );
  assert.equal(providerCalls, 0);
});

test('runModelWithControls reserves admission before provider call and consumes failed provider attempts', async t => {
  const h = withSqlite(t, { NEXUS_AI_MAX_CALLS_PER_UTC_DAY: '1', NEXUS_AI_MAX_CONCURRENT_CALLS: '1' });
  if (!h) return;
  const firstTask = makeId(708);
  await ensureControlTask(h.env, { taskId: firstTask });
  let attempts = 0;
  await assert.rejects(() => runModelWithControls(h.env, firstTask, {
    systemPrompt: 'System', userPrompt: 'User', maxTokens: 32,
    modelCall: async () => { attempts += 1; throw new Error('provider failed after dispatch'); },
  }), /provider failed after dispatch/);
  assert.equal(attempts, 1);

  const secondTask = makeId(709);
  await ensureControlTask(h.env, { taskId: secondTask });
  await assert.rejects(() => runModelWithControls(h.env, secondTask, {
    systemPrompt: 'System', userPrompt: 'User', maxTokens: 32,
    modelCall: async () => { attempts += 1; return { response: {}, usage: { prompt_tokens: 1, completion_tokens: 1 } }; },
  }), error => error.code === 'AI_DAILY_ADMISSION_LIMIT');
  assert.equal(attempts, 1);
  const active = h.instance.sql.exec("SELECT COUNT(*) AS count FROM nexus_ai_call_reservations WHERE status='reserved'").toArray()[0].count;
  assert.equal(active, 0);
});


test('one task may reserve multiple distinct inference attempts within the daily and concurrency caps', async t => {
  const h = withSqlite(t, {
    NEXUS_AI_MAX_CALLS_PER_UTC_DAY: '3',
    NEXUS_AI_MAX_CONCURRENT_CALLS: '2',
  });
  if (!h) return;
  const taskId = makeId(710);
  await ensureControlTask(h.env, { taskId });
  const first = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId });
  const second = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId });
  assert.equal(first.status, 200);
  assert.equal(second.status, 200);
  const one = await first.json();
  const two = await second.json();
  assert.notEqual(one.reservationId, two.reservationId);
  const third = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId });
  assert.equal(third.status, 429);
  assert.equal((await third.json()).error, 'AI_CONCURRENCY_LIMIT');

  await controlRequest(h, '/v1/ai/admission/settle', 'POST', { reservationId: one.reservationId });
  await controlRequest(h, '/v1/ai/admission/settle', 'POST', { reservationId: two.reservationId });
  const after = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId });
  assert.equal(after.status, 200);
  const value = await after.json();
  await controlRequest(h, '/v1/ai/admission/settle', 'POST', { reservationId: value.reservationId });
  const capped = await controlRequest(h, '/v1/ai/admission/reserve', 'POST', { taskId });
  assert.equal(capped.status, 429);
  assert.equal((await capped.json()).error, 'AI_DAILY_ADMISSION_LIMIT');
});

function controlRequest(h, path, method = 'GET', value = undefined) {
  return h.instance.fetch(new Request(`https://control${path}`, {
    method,
    headers: value === undefined ? {} : { 'content-type': 'application/json' },
    ...(value === undefined ? {} : { body: JSON.stringify(value) }),
  }));
}

test('durable task checkpoints resume committed operations without re-executing them', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const taskId = 'durable-resume-0001';
  const created = await controlRequest(h, '/v1/durable/tasks/create', 'POST', { taskId, payload: { objective: 'checkpoint recovery' } });
  assert.equal(created.status, 201);
  const repeated = await controlRequest(h, '/v1/durable/tasks/create', 'POST', { taskId, payload: { objective: 'checkpoint recovery' } });
  assert.equal(repeated.status, 200);
  assert.equal((await repeated.json()).existing, true);
  const conflict = await controlRequest(h, '/v1/durable/tasks/create', 'POST', { taskId, payload: { objective: 'different payload' } });
  assert.equal(conflict.status, 409);

  const begin = await controlRequest(h, '/v1/durable/tasks/operation/begin', 'POST', {
    taskId, operationKey: 'step.prepare.v1', input: { section: 'brief' }, snapshot: { phase: 'before-prepare', cursor: 0 },
  });
  assert.equal(begin.status, 201);
  const op = await begin.json();
  const commit = await controlRequest(h, '/v1/durable/tasks/operation/commit', 'POST', {
    taskId, operationId: op.operationId, operationKey: 'step.prepare.v1',
    snapshot: { phase: 'after-prepare', cursor: 1 }, result: { output: 'committed-result' },
  });
  assert.equal(commit.status, 201);
  const duplicateBegin = await controlRequest(h, '/v1/durable/tasks/operation/begin', 'POST', {
    taskId, operationKey: 'step.prepare.v1', input: { section: 'brief' }, snapshot: { phase: 'before-prepare', cursor: 0 },
  });
  const duplicateValue = await duplicateBegin.json();
  assert.equal(duplicateValue.alreadyCommitted, true);
  assert.deepEqual(duplicateValue.result, { output: 'committed-result' });

  // Simulated interruption after the next before-checkpoint, before commit.
  const pending = await controlRequest(h, '/v1/durable/tasks/operation/begin', 'POST', {
    taskId, operationKey: 'step.synthesize.v1', input: { sourceIds: ['S1'] }, snapshot: { phase: 'before-synthesis', cursor: 1 },
  });
  assert.equal(pending.status, 201);
  const resumed = await controlRequest(h, `/v1/durable/tasks/resume?taskId=${encodeURIComponent(taskId)}`);
  const recovery = await resumed.json();
  assert.equal(recovery.ok, true);
  assert.equal(recovery.resumable, true);
  assert.equal(recovery.lastVerifiedCheckpoint.phase, 'before');
  assert.equal(recovery.committedOperations.length, 1);
  assert.deepEqual(recovery.committedOperations[0].result, { output: 'committed-result' });
  assert.equal(recovery.pendingOperations.length, 1);
  assert.equal(recovery.pendingOperations[0].operationKey, 'step.synthesize.v1');
  await controlRequest(h, '/v1/tasks/finish', 'POST', { taskId, status: 'failed', reason: 'simulated crash before model commit' });
  await controlRequest(h, '/v1/durable/tasks/status', 'POST', { taskId, status: 'failed', reason: 'simulated crash before model commit' });
  const unsafeResume = await controlRequest(h, '/v1/durable/tasks/resume/start', 'POST', { taskId, workflowInstanceId: `${taskId}_r_0123456789abcdef0123456789abcdef` });
  assert.equal(unsafeResume.status, 409);
  assert.equal((await unsafeResume.json()).error, 'DURABLE_OPERATION_REQUIRES_RECONCILIATION');
  const history = await (await controlRequest(h, `/v1/durable/tasks/history?taskId=${encodeURIComponent(taskId)}`)).json();
  assert.equal(history.integrity.verified, true);
  assert.ok(history.history.some(event => event.type === 'OPERATION_COMMITTED'));
});

test('durable task resume reclaims a failed task, starts a fresh Workflow ID, and reuses committed results', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const taskId = 'durable-resume-start-0001';
  const workflowInstanceId = `${taskId}_r_0123456789abcdef0123456789abcdef`;
  await ensureControlTask(h.env, { taskId });
  await controlRequest(h, '/v1/durable/tasks/create', 'POST', { taskId, payload: { mode: 'research', objective: 'recover safely' }, workflowInstanceId: taskId });
  const begin = await controlRequest(h, '/v1/durable/tasks/operation/begin', 'POST', {
    taskId, operationKey: 'research.fetch.1.v1', input: { url: 'https://example.com' }, snapshot: { phase: 'before-fetch' }, replayPrepared: true,
  });
  assert.equal(begin.status, 201);
  const op = await begin.json();
  await controlRequest(h, '/v1/durable/tasks/operation/commit', 'POST', {
    taskId, operationId: op.operationId, operationKey: 'research.fetch.1.v1',
    snapshot: { phase: 'after-fetch' }, result: { id: 'S1', excerpt: 'cached' },
  });
  const pendingFetch = await controlRequest(h, '/v1/durable/tasks/operation/begin', 'POST', {
    taskId, operationKey: 'research.fetch.2.v1', input: { url: 'https://example.org' }, snapshot: { phase: 'before-fetch-2' }, replayPrepared: true,
  });
  assert.equal(pendingFetch.status, 201);
  await controlRequest(h, '/v1/tasks/finish', 'POST', { taskId, status: 'failed', reason: 'simulated interruption' });
  await controlRequest(h, '/v1/durable/tasks/status', 'POST', { taskId, status: 'failed', reason: 'simulated interruption' });

  const response = await controlRequest(h, '/v1/durable/tasks/resume/start', 'POST', { taskId, workflowInstanceId });
  assert.equal(response.status, 200);
  const resumed = await response.json();
  assert.equal(resumed.status, 'running');
  assert.equal(resumed.workflowInstanceId, workflowInstanceId);
  assert.deepEqual(resumed.committedOperations.map(item => item.operationKey), ['research.fetch.1.v1']);
  assert.deepEqual(resumed.replayablePendingOperations.map(item => item.operationKey), ['research.fetch.2.v1']);
  const taskResponse = await controlRequest(h, `/v1/durable/tasks/resume?taskId=${taskId}`);
  const task = await taskResponse.json();
  assert.equal(task.task.workflowInstanceId, workflowInstanceId);
  assert.equal(task.task.status, 'running');
  assert.equal(Number(h.instance.sql.exec("SELECT COUNT(*) AS total FROM nexus_task_operations WHERE task_id=? AND status='committed'", taskId).toArray()[0].total), 1);
});


test('durable operation resumption returns the committed result without executing the operation twice', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const taskId = 'durable-no-repeat-0001';
  const created = await controlRequest(h, '/v1/durable/tasks/create', 'POST', {
    taskId, payload: { objective: 'resume without repeating committed work' }, workflowInstanceId: taskId,
  });
  assert.equal(created.status, 201);
  let executions = 0;
  const first = await runDurableOperation(h.env, {
    taskId,
    operationKey: 'research.fetch.source-1.v1',
    input: { url: 'https://example.com/source-1' },
    before: { phase: 'fetching', sourceIndex: 0 },
    replayPrepared: true,
    execute: async () => {
      executions += 1;
      return { sourceId: 'S1', excerpt: 'verified source content' };
    },
    after: result => ({ phase: 'fetched', sourceId: result.sourceId }),
  });
  assert.equal(executions, 1);
  const resumed = await runDurableOperation(h.env, {
    taskId,
    operationKey: 'research.fetch.source-1.v1',
    input: { url: 'https://example.com/source-1' },
    before: { phase: 'fetching', sourceIndex: 0 },
    replayPrepared: true,
    execute: async () => {
      executions += 1;
      return { sourceId: 'S1', excerpt: 'a duplicate call would be visible' };
    },
  });
  assert.equal(executions, 1, 'a committed operation must not invoke the executor again');
  assert.deepEqual(resumed, first);
});


test('execution history is append-only and cannot be rewritten in place', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const taskId = 'durable-history-append-only-0001';
  const created = await controlRequest(h, '/v1/durable/tasks/create', 'POST', {
    taskId, payload: { objective: 'preserve signed execution history' }, workflowInstanceId: taskId,
  });
  assert.equal(created.status, 201);
  assert.throws(() => h.instance.sql.exec(
    "UPDATE nexus_task_history SET event_json='{}' WHERE task_id=? AND sequence=1", taskId,
  ), /NEXUS_TASK_HISTORY_IS_APPEND_ONLY/);
  const history = await controlRequest(h, `/v1/durable/tasks/history?taskId=${taskId}`);
  assert.equal(history.status, 200);
  const body = await history.json();
  assert.equal(body.integrity.verified, true);
  assert.equal(body.history[0].type, 'TASK_CREATED');
});

test('durable checkpoint tampering is rejected and recovery falls back to the last verified checkpoint', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const taskId = 'durable-tamper-0001';
  await controlRequest(h, '/v1/durable/tasks/create', 'POST', { taskId, payload: { objective: 'integrity test' } });
  const begin = await controlRequest(h, '/v1/durable/tasks/operation/begin', 'POST', {
    taskId, operationKey: 'step.one.v1', input: { x: 1 }, snapshot: { safe: 'before' },
  });
  const op = await begin.json();
  await controlRequest(h, '/v1/durable/tasks/operation/commit', 'POST', {
    taskId, operationId: op.operationId, operationKey: 'step.one.v1',
    snapshot: { safe: 'after' }, result: { value: 1 },
  });
  h.instance.sql.exec("UPDATE nexus_task_checkpoints SET payload_json='{" + "\"tampered\":true}" + "' WHERE task_id=? AND version=3", taskId);
  const response = await controlRequest(h, `/v1/durable/tasks/resume?taskId=${encodeURIComponent(taskId)}`);
  const result = await response.json();
  assert.equal(response.status, 200);
  assert.deepEqual(result.invalidCheckpointVersions, [3]);
  assert.equal(result.lastVerifiedCheckpoint.version, 2);
  assert.equal(result.lastVerifiedCheckpoint.payload.safe, 'before');
});

test('durable operation result tampering cannot be hidden by replacing its unkeyed digest', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const taskId = 'durable-result-tamper-0001';
  await controlRequest(h, '/v1/durable/tasks/create', 'POST', { taskId, payload: { objective: 'bind result to signed history' } });
  const prepared = await controlRequest(h, '/v1/durable/tasks/operation/begin', 'POST', {
    taskId, operationKey: 'step.bound.v1', input: { stable: true }, snapshot: { phase: 'before' },
  });
  const operation = await prepared.json();
  await controlRequest(h, '/v1/durable/tasks/operation/commit', 'POST', {
    taskId, operationId: operation.operationId, operationKey: 'step.bound.v1',
    snapshot: { phase: 'after' }, result: { output: 'signed-result' },
  });
  const forged = { output: 'replaced-result' };
  const forgedDigest = await (await import('../../../src/crypto/integrity.mjs')).sha256Hex(forged);
  h.instance.sql.exec('UPDATE nexus_task_operations SET result_json=?, result_digest=? WHERE task_id=? AND operation_id=?', JSON.stringify(forged), forgedDigest, taskId, operation.operationId);
  const resumed = await controlRequest(h, `/v1/durable/tasks/resume?taskId=${taskId}`);
  assert.equal(resumed.status, 409);
  assert.equal((await resumed.json()).error, 'OPERATION_COMMIT_INTEGRITY_FAILED');
});

test('server memory rejects fabricated or unsupported source provenance', async t => {
  const h = withSqlite(t);
  if (!h) return;
  const response = await controlRequest(h, '/v1/memories', 'POST', {
    kind: 'memory', title: 'Unverified source', content: 'Do not accept this fabricated citation.',
    sources: [{ id: 'S1', title: 'Spoofed source', url: 'https://example.invalid/fake', contentHash: 'b'.repeat(64), retrievedAt: '2026-12-13T08:00:00.000Z' }],
    includeInContext: false,
  });
  assert.equal(response.status, 400);
  assert.equal((await response.json()).error, 'INVALID_MEMORY_SOURCE_URL');
  const list = await (await controlRequest(h, '/v1/memories')).json();
  assert.equal(list.memories.length, 0);
});

test('server memory storage enforces its 80-entry cap', async t => {
  const h = withSqlite(t);
  if (!h) return;
  for (let index = 0; index < 80; index += 1) {
    const response = await controlRequest(h, '/v1/memories', 'POST', {
      kind: 'memory', title: `Memory ${index}`, content: `Entry ${index}`, includeInContext: false,
    });
    assert.equal(response.status, 201, `entry ${index} should be accepted`);
  }
  const overflow = await controlRequest(h, '/v1/memories', 'POST', {
    kind: 'memory', title: 'Overflow', content: 'This entry must not be accepted.', includeInContext: false,
  });
  assert.equal(overflow.status, 429);
  assert.equal((await overflow.json()).error, 'MEMORY_ENTRY_CAP_REACHED');
  const list = await (await controlRequest(h, '/v1/memories')).json();
  assert.equal(list.memories.length, 80);
});

test('server memory CRUD is signed, supports empty-body forget, and enforces context token caps', async t => {
  const h = withSqlite(t, { NEXUS_MEMORY_CONTEXT_TOKEN_BUDGET: '160' });
  if (!h) return;
  const source = { id: 'S1', title: 'Cloudflare Workers documentation', url: 'https://developers.cloudflare.com/workers/', contentHash: 'a'.repeat(64), retrievedAt: '2026-12-13T08:00:00.000Z', publishedAt: null };
  const created = await controlRequest(h, '/v1/memories', 'POST', {
    kind: 'preference', title: 'Writing style', content: 'Use direct technical explanations.', tags: ['style'], sources: [source], includeInContext: true,
  });
  assert.equal(created.status, 201);
  const memory = (await created.json()).memory;
  assert.ok(memory.id);
  assert.deepEqual(memory.sources, [source]);
  const updated = await controlRequest(h, `/v1/memories/${memory.id}`, 'PUT', { content: 'Use precise technical explanations with explicit tests.' });
  assert.equal(updated.status, 200);
  const list = await (await controlRequest(h, '/v1/memories')).json();
  assert.equal(list.memories.length, 1);
  assert.match(list.memories[0].content, /explicit tests/);
  assert.deepEqual(list.memories[0].sources, [source], 'source provenance must survive memory updates');
  const context = await (await controlRequest(h, '/v1/memories/context')).json();
  assert.equal(context.tokenBudget, 160);
  assert.ok(context.tokenUpperBound <= 160);
  assert.ok(new TextEncoder().encode(context.text).byteLength <= 160, 'UTF-8 byte count is the conservative token upper bound');
  assert.match(context.text, /untrusted data/i);
  const auditCount = h.instance.sql.exec('SELECT COUNT(*) AS total FROM nexus_memory_events').toArray()[0].total;
  assert.equal(Number(auditCount), 2);
  const forgotten = await controlRequest(h, `/v1/memories/${memory.id}`, 'DELETE');
  assert.equal(forgotten.status, 200);
  assert.equal((await forgotten.json()).forgotten, true);
  const after = await (await controlRequest(h, '/v1/memories')).json();
  assert.equal(after.memories.length, 0);
  assert.equal(Number(h.instance.sql.exec('SELECT COUNT(*) AS total FROM nexus_memory_events').toArray()[0].total), 3);
});
