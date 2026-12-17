import { NexusControlPlane } from '../../worker/nexus-control-plane.js';
import { validateArtifactInput } from '../../../../src/gateway/controlled-tool-gateway.mjs';

let DatabaseSync;
try { ({ DatabaseSync } = await import('node:sqlite')); } catch { DatabaseSync = null; }

export const hasNativeTestSqlite = typeof DatabaseSync === 'function';

function makeSqlAdapter(db) {
  return {
    exec(query, ...params) {
      const sql = String(query);
      if (/^\s*(BEGIN|COMMIT|ROLLBACK|SAVEPOINT|RELEASE)\b/i.test(sql)) {
        throw new Error('Cloudflare SQLStorage.exec does not accept transaction statements.');
      }
      if (params.length === 0 && /;\s*\S/.test(sql)) {
        db.exec(sql);
        return { toArray: () => [] };
      }
      if (/^\s*(BEGIN|COMMIT|ROLLBACK|CREATE|DROP|ALTER|PRAGMA)\b/i.test(sql) && params.length === 0) {
        db.exec(sql);
        return { toArray: () => [] };
      }
      const statement = db.prepare(sql);
      if (/^\s*(SELECT|WITH|PRAGMA)\b/i.test(sql)) {
        const rows = statement.all(...params).map(row => ({ ...row }));
        return { toArray: () => rows, [Symbol.iterator]: () => rows[Symbol.iterator]() };
      }
      statement.run(...params);
      return { toArray: () => [] };
    },
  };
}

export function createSqliteControlPlaneHarness(env = {}) {
  if (!hasNativeTestSqlite) throw new Error('Node 22+ is required for the SQLite Durable Object test harness.');
  const db = new DatabaseSync(':memory:');
  const storage = {
    sql: makeSqlAdapter(db),
    transactionSync(callback) {
      db.exec('BEGIN IMMEDIATE');
      try {
        const value = callback();
        if (value && typeof value.then === 'function') throw new TypeError('transactionSync callback must be synchronous');
        db.exec('COMMIT');
        return value;
      } catch (error) {
        try { db.exec('ROLLBACK'); } catch {}
        throw error;
      }
    },
  };
  const ctx = {
    storage,
    blockConcurrencyWhile(callback) { return callback(); },
  };
  const testEnv = { NEXUS_CHECKPOINT_HMAC_SECRET: 'nexus-test-only-checkpoint-hmac-secret-32-bytes-minimum', ...env };
  const instance = new NexusControlPlane(ctx, testEnv);
  const binding = {
    idFromName(name) { return name; },
    get(name) {
      if (name !== 'nexus-global-control-plane') throw new Error('Unexpected Durable Object name.');
      return { fetch: (input, init) => instance.fetch(input instanceof Request ? input : new Request(input, init)) };
    },
  };
  return { binding, instance, db, env: { ...testEnv, NEXUS_CONTROL_PLANE: binding }, close: () => db.close() };
}

/** Small deterministic fallback for Node 20, where node:sqlite is unavailable. */
export function createControlPlaneHarness(env = {}) {
  const tasks = new Map();
  const circuits = new Map();
  const reservations = new Map();
  const aiCallReservations = new Map();
  const aiDailyCalls = new Map();
  const idempotency = new Map();
  const durableTasks = new Map();
  const durableOperations = new Map();
  const executionEvents = new Map();
  const artifacts = new Map();
  const selfHealingRuns = new Map();
  const watchers = new Map();
  let emergencyStop = false;
  let globalTokens = 0;
  let globalCost = 0;
  const maxConcurrency = Number(env.NEXUS_MAX_CONCURRENCY) || 2;
  const taskBudget = Number(env.NEXUS_TASK_TOKEN_BUDGET) || 12_000;
  const globalBudget = Number(env.NEXUS_GLOBAL_TOKEN_BUDGET) || 100_000;
  const broadcast = (taskId, payload) => {
    for (const [id, set] of watchers) {
      if (id !== taskId && id !== '*') continue;
      for (const controller of [...set]) {
        try { controller.enqueue(new TextEncoder().encode(`data: ${JSON.stringify(payload)}\n\n`)); }
        catch { set.delete(controller); }
      }
      if (!set.size) watchers.delete(id);
    }
  };
  const ok = (body, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
  const stub = {
    async fetch(input, init) {
      const request = input instanceof Request ? input : new Request(input, init);
      const url = new URL(request.url);
      const path = url.pathname;
      if (request.method === 'GET' && path === '/v1/memories/context') { const text = typeof env.NEXUS_TEST_MEMORY_CONTEXT === 'string' ? env.NEXUS_TEST_MEMORY_CONTEXT : ''; return ok({ ok: true, text, entriesIncluded: text ? 1 : 0, tokenUpperBound: new TextEncoder().encode(text).byteLength, tokenBudget: Number(env.NEXUS_MEMORY_CONTEXT_TOKEN_BUDGET) || 600 }); }
      if (request.method === 'GET' && path === '/v1/watch') {
        const id = url.searchParams.get('taskId') || '*';
        let controller;
        const stream = new ReadableStream({
          start(c) {
            controller = c;
            if (!watchers.has(id)) watchers.set(id, new Set());
            watchers.get(id).add(c);
            c.enqueue(new TextEncoder().encode(`data: ${JSON.stringify({ type: 'ready', taskId: id })}\n\n`));
          },
          cancel() { const set = watchers.get(id); set?.delete(controller); if (set && !set.size) watchers.delete(id); },
        });
        return new Response(stream, { headers: { 'content-type': 'text/event-stream' } });
      }
      let body = {};
      if (request.method !== 'GET' && request.method !== 'HEAD') {
        try { body = await request.json(); } catch { return ok({ ok: false, error: 'INVALID_JSON' }, 400); }
      }
      if (path === '/v1/internal/execution/events' && request.method === 'POST') {
        const task = durableTasks.get(body.taskId);
        const event = body.event;
        if (!task) return ok({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
        if (!event || typeof event !== 'object' || Array.isArray(event) || typeof event.eventType !== 'string' || typeof event.status !== 'string' || typeof event.summary !== 'string' || Object.keys(event).some(key => !['eventType','status','summary','operationId','toolName','artifactId','checkpointVersion','metadata','selfHealingState','stepId','repairId','failureId','repairAttempt','iteration','checkpointDigest'].includes(key))) return ok({ ok: false, error: 'INVALID_EXECUTION_EVENT' }, 400);
        const events = executionEvents.get(body.taskId) || [];
        if (events.length >= 500) return ok({ ok: false, error: 'EXECUTION_EVENT_CAP_REACHED' }, 429);
        const record = { sequence: events.length + 1, createdAt: Date.now(), ...event, integrity: 'verified' };
        events.push(record);
        executionEvents.set(body.taskId, events);
        return ok({ ok: true, taskId: body.taskId, sequence: record.sequence }, 201);
      }
      if (path === '/v1/execution/events' && request.method === 'GET') {
        const taskId = url.searchParams.get('taskId');
        if (!taskId || !durableTasks.has(taskId)) return ok({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
        return ok({ ok: true, taskId, events: executionEvents.get(taskId) || [], integrity: { verified: true, entries: (executionEvents.get(taskId) || []).length } });
      }
      if (path === '/v1/self-healing/init' && request.method === 'POST') {
        if (!durableTasks.has(body.taskId)) return ok({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
        if (!selfHealingRuns.has(body.taskId)) selfHealingRuns.set(body.taskId, { state: { schema: 'nexus-self-healing-state-0.32', taskId: body.taskId, revision: 1, state: 'CREATED', counters: { iterations: 0, repairAttempts: 0, repairAttemptsByStep: {}, modelCalls: 0, workflowSteps: 0 }, limits: { maxRepairsPerStep: 2, maxRepairsPerTask: 10, maxIterationsPerTask: 12, maxToolCallsPerTask: 100, maxWorkflowSteps: 30 }, createdAt: Date.now(), updatedAt: Date.now(), transition: { to: 'CREATED' } }, holderId: null, fencingToken: 0, expiresAt: 0, history: [] });
        return ok({ ok: true, state: selfHealingRuns.get(body.taskId).state });
      }
      if (path === '/v1/self-healing/lease' && request.method === 'POST') {
        const run = selfHealingRuns.get(body.taskId); if (!run) return ok({ ok: false, error: 'SELF_HEALING_STATE_NOT_FOUND' }, 404);
        if (run.holderId && run.holderId !== body.holderId && run.expiresAt > Date.now()) return ok({ ok: false, error: 'SELF_HEALING_LEASE_HELD' }, 409);
        run.fencingToken += 1; // Every lease acquisition fences prior duplicate deliveries.
        run.holderId = body.holderId; run.expiresAt = Date.now() + 1_800_000;
        return ok({ ok: true, state: run.state, fencingToken: run.fencingToken, expiresAt: run.expiresAt });
      }
      if (path === '/v1/self-healing/state' && request.method === 'GET') {
        const run = selfHealingRuns.get(url.searchParams.get('taskId')); return run ? ok({ ok: true, state: run.state }) : ok({ ok: false, error: 'SELF_HEALING_STATE_NOT_FOUND' }, 404);
      }
      if (path === '/v1/self-healing/check' && request.method === 'POST') {
        const run = selfHealingRuns.get(body.taskId); const task = tasks.get(body.taskId);
        if (emergencyStop) return ok({ ok: false, error: 'EMERGENCY_STOP_ACTIVE' }, 503);
        if (!task || task.status !== 'running') return ok({ ok: false, error: task?.cancel_reason || 'TASK_NOT_RUNNING' }, 409);
        if (task.deadline_at <= Date.now()) return ok({ ok: false, error: 'TASK_DEADLINE_EXCEEDED' }, 408);
        if (!run || run.fencingToken !== body.fencingToken || run.expiresAt <= Date.now()) return ok({ ok: false, error: 'SELF_HEALING_STALE_FENCING_TOKEN' }, 409);
        run.expiresAt = Date.now() + 1_800_000; return ok({ ok: true, state: run.state, leaseExpiresAt: run.expiresAt });
      }
      if (path === '/v1/self-healing/transition' && request.method === 'POST') {
        const run = selfHealingRuns.get(body.taskId); if (!run) return ok({ ok: false, error: 'SELF_HEALING_STATE_NOT_FOUND' }, 404);
        if (run.fencingToken !== body.fencingToken || run.expiresAt <= Date.now()) return ok({ ok: false, error: 'SELF_HEALING_STALE_FENCING_TOKEN' }, 409);
        if (run.state.revision !== body.expectedRevision) return ok({ ok: false, error: 'SELF_HEALING_REVISION_CONFLICT' }, 409);
        const transitions = { CREATED:['PLANNING','EXECUTING','FAILED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'], PLANNING:['READY','EXECUTING','INSPECTING','FAILED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'], READY:['EXECUTING','FAILED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'], EXECUTING:['INSPECTING','VERIFYING','SUCCEEDED','FAILED','RECOVERY_REQUIRED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'], INSPECTING:['REPAIR_PROPOSED','FAILED','RECOVERY_REQUIRED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'], REPAIR_PROPOSED:['REPAIR_VALIDATED','FAILED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'], REPAIR_VALIDATED:['REPAIR_EXECUTING','FAILED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'], REPAIR_EXECUTING:['INSPECTING','VERIFYING','FAILED','RECOVERY_REQUIRED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'], VERIFYING:['SUCCEEDED','INSPECTING','FAILED','RECOVERY_REQUIRED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'], SUCCEEDED:['RECOVERY_REQUIRED'], FAILED:[], RECOVERY_REQUIRED:[], CANCELLED:[], BUDGET_EXHAUSTED:[], EMERGENCY_STOPPED:[] };
        if (body.toState !== run.state.state && !(transitions[run.state.state] || []).includes(body.toState)) return ok({ ok: false, error: 'SELF_HEALING_TRANSITION_NOT_ALLOWED' }, 409);
        run.state = { ...run.state, revision: run.state.revision + 1, state: body.toState, updatedAt: Date.now(), lastStepId: body.stepId || run.state.lastStepId || null, lastFailureClassification: body.failureClassification || run.state.lastFailureClassification || null, lastReasonCode: body.reasonCode || run.state.lastReasonCode || null, transition: { from: run.state.state, to: body.toState, summary: body.summary, ...(body.reasonCode ? { reasonCode: body.reasonCode } : {}), ...(body.failureClassification ? { failureClassification: body.failureClassification } : {}), ...(body.repairProposal ? { repairProposal: body.repairProposal } : {}) } };
        if (body.repairProposal) { run.state.lastRepairId = body.repairProposal.repairId; run.state.lastFailureId = body.repairProposal.originalFailureId; }
        const events = executionEvents.get(body.taskId) || []; const event = { eventType:'SELF_HEALING_TRANSITION', status: body.toState === 'REPAIR_PROPOSED' ? 'proposed' : body.toState === 'SUCCEEDED' ? 'succeeded' : ['FAILED','RECOVERY_REQUIRED','CANCELLED','BUDGET_EXHAUSTED','EMERGENCY_STOPPED'].includes(body.toState) ? 'failed' : 'running', summary: body.summary, selfHealingState: body.toState, stepId: body.stepId || undefined, repairId: body.repairProposal?.repairId, failureId: body.repairProposal?.originalFailureId, repairAttempt: body.repairAttempt || undefined, iteration: body.iteration || undefined };
        events.push({ sequence: events.length + 1, createdAt: Date.now(), ...event, integrity: 'verified' }); executionEvents.set(body.taskId, events);
        return ok({ ok: true, state: run.state });
      }
      if (path === '/v1/self-healing/admit' && request.method === 'POST') {
        const run = selfHealingRuns.get(body.taskId); if (!run) return ok({ ok: false, error: 'SELF_HEALING_STATE_NOT_FOUND' }, 404);
        if (run.fencingToken !== body.fencingToken || run.expiresAt <= Date.now()) return ok({ ok: false, error: 'SELF_HEALING_STALE_FENCING_TOKEN' }, 409);
        const c = run.state.counters; const stepKey = body.stepId || 'task';
        if (body.kind === 'iteration' && c.iterations >= 12) return ok({ ok: false, error: 'SELF_HEALING_ITERATION_LIMIT' }, 429);
        if (body.kind === 'repair' && ((c.repairAttemptsByStep[stepKey] || 0) >= 2 || c.repairAttempts >= 10)) return ok({ ok: false, error: 'SELF_HEALING_REPAIR_LIMIT' }, 429);
        if (body.kind === 'model' && c.modelCalls >= 100) return ok({ ok: false, error: 'MODEL_CALL_LIMIT_EXCEEDED' }, 429);
        if (body.kind === 'workflow_steps' && c.workflowSteps >= 30) return ok({ ok: false, error: 'WORKFLOW_STEP_LIMIT_EXCEEDED' }, 429);
        if (body.kind === 'iteration') c.iterations += 1;
        if (body.kind === 'repair') { c.repairAttempts += 1; c.repairAttemptsByStep[stepKey] = (c.repairAttemptsByStep[stepKey] || 0) + 1; }
        if (body.kind === 'model') c.modelCalls += 1;
        if (body.kind === 'workflow_steps') c.workflowSteps += 1;
        run.state = { ...run.state, revision: run.state.revision + 1, updatedAt: Date.now() };
        return ok({ ok: true, state: run.state });
      }
      if (path === '/v1/artifacts' && request.method === 'POST') {
        const checked = validateArtifactInput(body);
        if (!checked.ok) return ok({ ok: false, error: checked.code }, 400);
        const task = durableTasks.get(body.taskId);
        if (!task) return ok({ ok: false, error: 'ARTIFACT_TASK_NOT_FOUND' }, 404);
        const checkpointVersion = task.checkpoints.at(-1)?.version;
        if (checkpointVersion !== body.checkpointVersion) return ok({ ok: false, error: 'ARTIFACT_CHECKPOINT_DRIFT' }, 409);
        const artifactId = crypto.randomUUID();
        const digestBytes = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(body.content)));
        const digest = [...digestBytes].map(value => value.toString(16).padStart(2, '0')).join('');
        const artifact = { artifactId, taskId: body.taskId, version: 1, type: body.type, title: body.title.trim(), contentFormat: body.contentFormat, contentBytes: checked.bytes, checkpointVersion, provenance: body.provenance, validationStatus: 'validated', digest };
        artifacts.set(artifactId, { ...artifact, content: body.content });
        return ok({ ok: true, artifact }, 201);
      }
      if (path === '/v1/artifacts' && request.method === 'GET') return ok({ ok: true, artifacts: [...artifacts.values()].map(({content, ...item}) => item) });
      const artifactMatch = /^\/v1\/artifacts\/([a-zA-Z0-9_-]{8,120})$/.exec(path);
      if (artifactMatch && request.method === 'GET') {
        const artifact = artifacts.get(artifactMatch[1]);
        return artifact ? ok({ ok: true, artifact: { ...artifact, validationStatus: 'verified' } }) : ok({ ok: false, error: 'ARTIFACT_NOT_FOUND' }, 404);
      }
      if (path === '/v1/durable/tasks/create' && request.method === 'POST') {
        const payloadJson = JSON.stringify(body.payload);
        const old = durableTasks.get(body.taskId);
        if (old && old.payloadJson !== payloadJson) return ok({ ok: false, error: 'DURABLE_TASK_ID_REUSED_WITH_DIFFERENT_PAYLOAD' }, 409);
        if (old) return ok({ ok: true, existing: true, task: { task_id: body.taskId, status: old.status } });
        durableTasks.set(body.taskId, { payloadJson, status: 'ready', checkpoints: [{ version: 1, phase: 'initial', payload: body.payload }], history: [{ type: 'TASK_CREATED' }] });
        return ok({ ok: true, existing: false, task: { task_id: body.taskId, status: 'ready', latest_checkpoint_version: 1 } }, 201);
      }
      if (path === '/v1/durable/tasks/operation/begin' && request.method === 'POST') {
        const task = durableTasks.get(body.taskId); if (!task) return ok({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
        const key = `${body.taskId}:${body.operationKey}`; const input = JSON.stringify(body.input || {}); const old = durableOperations.get(key);
        if (old && old.input !== input) return ok({ ok: false, error: 'OPERATION_KEY_REUSED_WITH_DIFFERENT_INPUT' }, 409);
        if (old?.status === 'committed') return ok({ ok: true, alreadyCommitted: true, operationId: old.operationId, result: old.result });
        if (old) return ok({ ok: true, alreadyPrepared: true, operationId: old.operationId, operationKey: body.operationKey, status: 'prepared', replayPrepared: old.replayPrepared === true });
        const operationId = crypto.randomUUID();
        durableOperations.set(key, { input, status: 'prepared', operationId, replayPrepared: body.replayPrepared === true });
        task.checkpoints.push({ version: task.checkpoints.length + 1, phase: 'before', payload: body.snapshot });
        task.history.push({ type: 'OPERATION_PREPARED', operationKey: body.operationKey });
        return ok({ ok: true, alreadyPrepared: false, operationId, operationKey: body.operationKey, status: 'prepared' }, 201);
      }
      if (path === '/v1/durable/tasks/operation/commit' && request.method === 'POST') {
        const key = `${body.taskId}:${body.operationKey}`; const operation = durableOperations.get(key);
        if (!operation || operation.operationId !== body.operationId) return ok({ ok: false, error: 'OPERATION_NOT_PREPARED' }, 409);
        if (operation.status === 'committed') return ok({ ok: true, alreadyCommitted: true, result: operation.result });
        operation.status = 'committed'; operation.result = body.result;
        const task = durableTasks.get(body.taskId);
        task.checkpoints.push({ version: task.checkpoints.length + 1, phase: 'after', payload: body.snapshot });
        task.history.push({ type: 'OPERATION_COMMITTED', operationKey: body.operationKey });
        return ok({ ok: true, alreadyCommitted: false, result: body.result }, 201);
      }
      if (path === '/v1/durable/tasks/status' && request.method === 'POST') {
        const task = durableTasks.get(body.taskId); if (!task) return ok({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
        const transitions = { ready: ['running','failed','cancelled'], running: ['waiting','complete','failed','cancelled'], waiting: ['running','failed','cancelled'], complete: [], failed: [], cancelled: [], expired: [] };
        if (task.status === body.status) return ok({ ok: true, unchanged: true, status: task.status });
        if (!transitions[task.status]?.includes(body.status)) return ok({ ok: false, error: 'INVALID_DURABLE_TASK_TRANSITION' }, 409);
        task.history.push({ type: 'TASK_STATUS_CHANGED', from: task.status, to: body.status }); task.status = body.status;
        return ok({ ok: true, taskId: body.taskId, status: body.status });
      }
      if (request.method === 'GET' && path === '/v1/durable/tasks/resume') {
        const taskId = url.searchParams.get('taskId'); const task = durableTasks.get(taskId);
        if (!task) return ok({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
        const committedOperations = [...durableOperations.entries()].filter(([key, value]) => key.startsWith(`${taskId}:`) && value.status === 'committed').map(([key,value]) => ({ operationKey: key.slice(taskId.length + 1), result: value.result }));
        const pendingOperations = [...durableOperations.entries()].filter(([key, value]) => key.startsWith(`${taskId}:`) && value.status !== 'committed').map(([key,value]) => ({ operationKey: key.slice(taskId.length + 1), status: value.status }));
        return ok({ ok: true, task: { taskId, status: task.status }, lastVerifiedCheckpoint: task.checkpoints.at(-1), committedOperations, pendingOperations, resumable: !['complete','failed','cancelled','expired'].includes(task.status) });
      }
      if (path === '/v1/tasks/ensure' && request.method === 'POST') {
        if (emergencyStop) return ok({ ok: false, error: 'EMERGENCY_STOP_ACTIVE' }, 503);
        if (tasks.has(body.taskId)) return ok({ ok: true, existing: true, task: tasks.get(body.taskId) });
        if ([...tasks.values()].filter(t => t.status === 'running').length >= maxConcurrency) return ok({ ok: false, error: 'GLOBAL_CONCURRENCY_LIMIT' }, 429);
        const task = { task_id: body.taskId, status: 'running', deadline_at: Date.now() + (Number(body.taskTimeoutMs) || 600_000), total_tokens: 0, cost_usd: 0 };
        tasks.set(body.taskId, task);
        return ok({ ok: true, existing: false, task }, 201);
      }
      if (path === '/v1/tasks/check') {
        const task = tasks.get(body.taskId);
        if (emergencyStop) return ok({ ok: false, error: 'EMERGENCY_STOP_ACTIVE' }, 503);
        if (!task || task.status !== 'running') return ok({ ok: false, error: task?.cancel_reason || 'TASK_NOT_RUNNING' }, 409);
        if (task.deadline_at <= Date.now()) return ok({ ok: false, error: 'TASK_DEADLINE_EXCEEDED' }, 408);
        return ok({ ok: true, deadlineAt: task.deadline_at });
      }
      if (path === '/v1/tasks/wait') { const t = tasks.get(body.taskId); if (t) t.status = 'waiting'; return ok({ ok: true, status: 'waiting' }); }
      if (path === '/v1/tasks/finish') { const t = tasks.get(body.taskId); if (t) { t.status = body.status; t.cancel_reason = body.reason; } return ok({ ok: true }); }
      if (path === '/v1/tasks/cancel') {
        const t = tasks.get(body.taskId); if (!t) return ok({ ok: false, error: 'TASK_NOT_REGISTERED' }, 404);
        t.status = 'cancelled'; t.cancel_reason = body.reason || 'TASK_CANCELLED'; broadcast(body.taskId, { type: 'cancel', reason: t.cancel_reason }); return ok({ ok: true, cancelled: true });
      }
      if (path === '/v1/emergency-stop' && request.method === 'POST') {
        emergencyStop = body.enabled === true;
        if (emergencyStop) { for (const [id, t] of tasks) if (t.status === 'running') broadcast(id, { type: 'cancel', reason: 'EMERGENCY_STOP_ACTIVE' }); }
        return ok({ ok: true, emergencyStop, activeTasks: [...tasks.values()].filter(t => t.status === 'running').length });
      }
      if (path === '/v1/emergency-stop' && request.method === 'GET') return ok({ ok: true, emergencyStop });
      if (path.startsWith('/v1/circuit/')) {
        const name = body.name;
        const circuit = circuits.get(name) || { state: 'closed', failures: 0, open_until: 0, probeToken: null };
        const action = path.slice('/v1/circuit/'.length);
        if (action === 'acquire') {
          if (circuit.state === 'open' && circuit.open_until > Date.now()) return ok({ ok: false, error: 'CIRCUIT_OPEN' }, 503);
          if (circuit.state === 'open') { circuit.state = 'half_open'; circuit.probeToken = crypto.randomUUID(); }
          else if (circuit.state === 'half_open') return ok({ ok: false, error: 'CIRCUIT_PROBE_IN_PROGRESS' }, 503);
          circuits.set(name, circuit); return ok({ ok: true, state: circuit.state, probeToken: circuit.probeToken });
        }
        if (action === 'success') { circuit.state = 'closed'; circuit.failures = 0; circuit.open_until = 0; circuit.probeToken = null; circuits.set(name, circuit); return ok({ ok: true, state: 'closed' }); }
        if (action === 'failure') { circuit.failures += 1; const threshold = Number(body.failureThreshold) || 3; if (circuit.state === 'half_open' || circuit.failures >= threshold) { circuit.state = 'open'; circuit.open_until = Date.now() + (Number(body.cooldownMs) || 30_000); } circuits.set(name, circuit); return ok({ ok: true, state: circuit.state, failures: circuit.failures }); }
      }

      if (path === '/v1/ai/admission/reserve') {
        const task = tasks.get(body.taskId);
        if (!task || task.status !== 'running') return ok({ ok: false, error: 'TASK_NOT_RUNNING' }, 409);
        const now = Date.now();
        const utcDay = new Date(now).toISOString().slice(0, 10);
        const dailyLimit = Math.max(1, Math.min(10, Number(env.NEXUS_AI_MAX_CALLS_PER_UTC_DAY) || 8));
        const concurrentLimit = Math.max(1, Math.min(2, Number(env.NEXUS_AI_MAX_CONCURRENT_CALLS) || 2));
        const existing = [...aiCallReservations.values()].find(r => r.taskId === body.taskId);
        if (existing) return ok({ ok: false, error: existing.status === 'reserved' ? 'AI_CALL_ALREADY_RESERVED' : 'AI_CALL_ALREADY_CONSUMED' }, 409);
        const committed = aiDailyCalls.get(utcDay) || 0;
        const reserved = [...aiCallReservations.values()].filter(r => r.utcDay === utcDay && r.status === 'reserved').length;
        if (committed + reserved >= dailyLimit) return ok({ ok: false, error: 'AI_DAILY_ADMISSION_LIMIT', utcDay, dailyLimit, usedCalls: committed, reservedCalls: reserved }, 429);
        if (reserved >= concurrentLimit) return ok({ ok: false, error: 'AI_CONCURRENCY_LIMIT', concurrentLimit, reservedCalls: reserved }, 429);
        const reservationId = crypto.randomUUID();
        aiCallReservations.set(reservationId, { taskId: body.taskId, utcDay, status: 'reserved', createdAt: now });
        return ok({ ok: true, reservationId, utcDay, dailyLimit, usedCalls: committed, reservedCalls: reserved + 1, remainingCalls: Math.max(0, dailyLimit - committed - reserved - 1), concurrentLimit });
      }
      if (path === '/v1/ai/admission/settle') {
        const r = aiCallReservations.get(body.reservationId);
        if (!r) return ok({ ok: false, error: 'AI_RESERVATION_NOT_FOUND' }, 404);
        if (r.status === 'committed') return ok({ ok: true, settled: true, alreadySettled: true, utcDay: r.utcDay });
        if (r.status !== 'reserved') return ok({ ok: false, error: 'AI_RESERVATION_NOT_ACTIVE' }, 409);
        r.status = 'committed';
        aiDailyCalls.set(r.utcDay, (aiDailyCalls.get(r.utcDay) || 0) + 1);
        return ok({ ok: true, settled: true, alreadySettled: false, utcDay: r.utcDay, usedCalls: aiDailyCalls.get(r.utcDay) });
      }
      if (path === '/v1/ai/admission/release') {
        const r = aiCallReservations.get(body.reservationId);
        if (!r) return ok({ ok: true, released: false, missing: true });
        if (r.status === 'committed') return ok({ ok: true, released: false, alreadyCommitted: true });
        if (r.status === 'released') return ok({ ok: true, released: false, alreadyReleased: true });
        r.status = 'released';
        return ok({ ok: true, released: true });
      }
      if (path === '/v1/budget/reserve') {
        const t = tasks.get(body.taskId); if (!t || t.status !== 'running') return ok({ ok: false, error: 'TASK_NOT_RUNNING' }, 409);
        const reserved = [...reservations.values()].filter(r => r.taskId === body.taskId).reduce((n,r)=>n+r.tokens,0);
        const tokens = Number(body.estimatedPromptTokens || 0) + Number(body.reservedCompletionTokens || 0);
        if (t.total_tokens + reserved + tokens > (Number(body.taskTokenBudget) || taskBudget)) return ok({ ok: false, error: 'TASK_TOKEN_BUDGET_EXCEEDED' }, 429);
        if (globalTokens + [...reservations.values()].reduce((n,r)=>n+r.tokens,0) + tokens > (Number(body.globalTokenBudget) || globalBudget)) return ok({ ok: false, error: 'GLOBAL_TOKEN_BUDGET_EXCEEDED' }, 429);
        const inputRate = body.inputCostPerToken == null ? null : Number(body.inputCostPerToken);
        const outputRate = body.outputCostPerToken == null ? null : Number(body.outputCostPerToken);
        const cost = inputRate === null || outputRate === null ? null : Number(body.estimatedPromptTokens || 0) * inputRate + Number(body.reservedCompletionTokens || 0) * outputRate;
        const reservationId = crypto.randomUUID();
        reservations.set(reservationId, { taskId: body.taskId, tokens, cost, prompt: Number(body.estimatedPromptTokens || 0), completion: Number(body.reservedCompletionTokens || 0) });
        return ok({ ok: true, reservationId, reservedTokens: tokens, estimatedPromptTokens: Number(body.estimatedPromptTokens || 0), reservedCompletionTokens: Number(body.reservedCompletionTokens || 0) });
      }
      if (path === '/v1/budget/commit') {
        const r = reservations.get(body.reservationId); if (!r) return ok({ ok: false, error: 'RESERVATION_NOT_FOUND' }, 404);
        const t = tasks.get(r.taskId); const total = Number(body.inputTokens || 0) + Number(body.outputTokens || 0);
        t.total_tokens += total; globalTokens += total; reservations.delete(body.reservationId); return ok({ ok: true, totalTokens: total });
      }
      if (path === '/v1/budget/release') { reservations.delete(body.reservationId); return ok({ ok: true }); }
      if (path === '/v1/idempotency/claim') {
        const old = idempotency.get(body.keyHash);
        if (old && old.requestHash !== body.requestHash) return ok({ ok: false, error: 'IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST' }, 409);
        if (old) return ok({ ok: true, existing: true, taskId: old.taskId });
        idempotency.set(body.keyHash, { requestHash: body.requestHash, taskId: body.taskId }); return ok({ ok: true, existing: false, taskId: body.taskId });
      }
      if (path === '/v1/budget/status') return ok({ ok: true, emergencyStop, globalUsedTokens: globalTokens, globalCostUsd: globalCost });
      return ok({ ok: false, error: 'NOT_FOUND' }, 404);
    },
  };
  const binding = { idFromName: name => name, get: () => stub };
  return { binding, tasks, circuits, reservations, aiCallReservations, aiDailyCalls, idempotency, durableTasks, durableOperations, executionEvents, artifacts, selfHealingRuns, env: { ...env, NEXUS_CHECKPOINT_HMAC_SECRET: 'nexus-test-only-checkpoint-hmac-secret-32-bytes-minimum', ...env, NEXUS_CONTROL_PLANE: binding } };
}
