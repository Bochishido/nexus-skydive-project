import test from 'node:test';
import assert from 'node:assert/strict';
import worker from '../../../core/integrations/agent-workflow-0.16.1/worker/index.js';
import { createSqliteControlPlaneHarness } from '../../../core/integrations/agent-workflow-0.16.1/tests/helpers/control-plane-harness.mjs';
import { NexusCoreClient, NexusCoreApiError } from '../../src/integration/nexus-core-client.mjs';

const TOKEN = 'nexus-computer-use-integration-token-0123456789';
const HASH = 'a'.repeat(64);

function makeCore() {
  const harness = createSqliteControlPlaneHarness({ NEXUS_ACCESS_TOKEN: TOKEN });
  const client = new NexusCoreClient({
    baseUrl: 'https://nexus.integration.test',
    accessToken: TOKEN,
    fetchImpl: (input, init) => worker.fetch(new Request(input, init), harness.env),
    timeoutMs: 3_000,
  });
  return { harness, client };
}

function rawRequest(path, { method = 'GET', body, token = TOKEN } = {}, env) {
  return worker.fetch(new Request(`https://nexus.integration.test${path}`, {
    method,
    headers: { ...(body !== undefined ? { 'content-type': 'application/json' } : {}), ...(token ? { authorization: `Bearer ${token}` } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body),
  }), env);
}

const taskInput = (taskId = 'cu_api_integration_0001') => ({
  taskId, surface: 'desktop', allowlist: ['Nexusfixture'],
  scope: 'Dedicated authenticated X11 test display only', maxActions: 5, maxDurationMs: 60_000,
});
const clickArgs = (idempotencyKey = 'core_click_action_0001', observationSequence = 1) => ({
  sessionId: 'session_api_test_0001',
  action: { idempotencyKey, observationSequence, type: 'click', targetId: 'fixture-window' },
});

test('Core computer-use task bootstrap is authenticated, strictly scoped and durable', async () => {
  const { harness, client } = makeCore();
  try {
    const denied = await rawRequest('/api/computer-use/tasks', { method: 'POST', body: taskInput(), token: null }, harness.env);
    assert.equal(denied.status, 401);

    const invalid = await rawRequest('/api/computer-use/tasks', { method: 'POST', body: { ...taskInput(), unexpected: true } }, harness.env);
    assert.equal(invalid.status, 400);

    const insecureScope = await rawRequest('/api/computer-use/tasks', { method: 'POST', body: { ...taskInput(), surface: 'browser', allowlist: ['http://example.com'] } }, harness.env);
    assert.equal(insecureScope.status, 400);

    const created = await client.createComputerUseTask(taskInput());
    assert.equal(created.ok, true);
    assert.equal(created.durable, true);
    assert.equal(created.checkpointVersion, 1);
    assert.match(created.scopeDigest, /^[a-f0-9]{64}$/);

    const repeated = await client.createComputerUseTask(taskInput());
    assert.equal(repeated.taskId, created.taskId);
    assert.equal(repeated.scopeDigest, created.scopeDigest);
  } finally { harness.close(); }
});

test('Core binds computer-use approvals to signed task scope, open session, fresh observations and observed targets', async () => {
  const { harness, client } = makeCore();
  const taskId = 'cu_api_control_0001';
  const sessionId = 'session_api_test_0001';
  try {
    await client.createComputerUseTask(taskInput(taskId));

    const unsafe = await rawRequest('/api/tools/propose', {
      method: 'POST', body: { taskId, toolName: 'computer-use-action', idempotencyKey: 'unsafe_type_0001', arguments: {
        sessionId, action: { idempotencyKey: 'unsafe_action_0001', observationSequence: 1, type: 'type', targetId: 'input', text: 'do not allow' },
      } },
    }, harness.env);
    assert.equal(unsafe.status, 400);

    await assert.rejects(
      () => client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'no_session_action_0001', arguments: clickArgs() }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_SESSION_NOT_OPEN',
    );
    await assert.rejects(
      () => client.proposeTool({ taskId, toolName: 'computer-use-session-open', idempotencyKey: 'wrong_scope_open_0001', arguments: {
        surface: 'desktop', allowlist: ['OtherApp'], scope: 'Different authorization scope', maxActions: 5, maxDurationMs: 60_000,
      } }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_TASK_SCOPE_MISMATCH',
    );

    const openArgs = { surface: 'desktop', allowlist: ['Nexusfixture'], scope: 'Dedicated authenticated X11 test display only', maxActions: 5, maxDurationMs: 60_000 };
    const openProposal = await client.proposeTool({ taskId, toolName: 'computer-use-session-open', idempotencyKey: 'core_open_session_0001', arguments: openArgs });
    await client.approveTool({ taskId, operationId: openProposal.operation.operationId, arguments: openArgs, checkpointVersion: openProposal.operation.checkpointVersion });
    await client.startTool({ taskId, operationId: openProposal.operation.operationId });
    const opened = { sessionId, surface: 'desktop', status: 'active', expiresAt: Date.now() + 60_000, checkpointSequence: 1, observationSequence: 1, targetIds: ['fixture-window'] };
    await client.commitTool({ taskId, operationId: openProposal.operation.operationId, result: opened });

    const observeArgs = { sessionId };
    const observeProposal = await client.proposeTool({ taskId, toolName: 'computer-use-observe', idempotencyKey: 'core_observe_session_0001', arguments: observeArgs });
    await client.startTool({ taskId, operationId: observeProposal.operation.operationId });
    const observation = { sessionId, sequence: 2, targetCount: 1, contextDigest: HASH, width: 1280, height: 720, checkpointSequence: 2, targetIds: ['fixture-window'] };
    await client.commitTool({ taskId, operationId: observeProposal.operation.operationId, result: observation });

    await assert.rejects(
      () => client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'unobserved_target_0001', arguments: { sessionId, action: { idempotencyKey: 'unobserved_target_action_01', observationSequence: 2, type: 'click', targetId: 'not-in-observation' } } }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_TARGET_NOT_OBSERVED',
    );
    await assert.rejects(
      () => client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'stale_action_sequence_0001', arguments: clickArgs('stale_action_sequence_01', 1) }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_OBSERVATION_STALE',
    );

    const staleAfterApprovalArgs = clickArgs('stale_after_approval_0001', 2);
    const staleAfterApproval = await client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'stale_after_approval_0001', arguments: staleAfterApprovalArgs });
    await client.approveTool({ taskId, operationId: staleAfterApproval.operation.operationId, arguments: staleAfterApprovalArgs, checkpointVersion: staleAfterApproval.operation.checkpointVersion });

    // A new committed observation after user approval must invalidate the old
    // action at Core's start boundary, before approval consumption or dispatch.
    const newerObservationProposal = await client.proposeTool({ taskId, toolName: 'computer-use-observe', idempotencyKey: 'core_observe_session_0002', arguments: observeArgs });
    await client.startTool({ taskId, operationId: newerObservationProposal.operation.operationId });
    const newerObservation = { ...observation, sequence: 3, checkpointSequence: 3 };
    await client.commitTool({ taskId, operationId: newerObservationProposal.operation.operationId, result: newerObservation });
    await assert.rejects(
      () => client.startTool({ taskId, operationId: staleAfterApproval.operation.operationId }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_OBSERVATION_STALE',
    );

    const args = clickArgs('core_click_action_0001', 3);
    const proposal = await client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'core_click_action_0001', arguments: args });
    assert.equal(proposal.operation.status, 'PENDING');
    assert.equal(proposal.operation.requiresApproval, true);
    assert.equal(proposal.operation.permission, 'computer:control');

    const approval = await client.approveTool({ taskId, operationId: proposal.operation.operationId, arguments: args, checkpointVersion: proposal.operation.checkpointVersion });
    assert.equal(approval.approval.status, 'issued');

    const stopOn = await rawRequest('/api/control/emergency-stop', { method: 'POST', body: { enabled: true } }, harness.env);
    assert.equal(stopOn.status, 200);
    await assert.rejects(() => client.startTool({ taskId, operationId: proposal.operation.operationId }), error => error instanceof NexusCoreApiError && error.code === 'EMERGENCY_STOP_ACTIVE');
    const stopOff = await rawRequest('/api/control/emergency-stop', { method: 'POST', body: { enabled: false } }, harness.env);
    assert.equal(stopOff.status, 200);
    const started = await client.startTool({ taskId, operationId: proposal.operation.operationId });
    assert.equal(started.operation.status, 'RUNNING');
    assert.deepEqual(started.operation.arguments, args);

    const result = {
      sessionId, status: 'completed', actionType: 'click', observationSequence: 4,
      driver: 'test-driver', verified: true, stateChanged: true, evidenceDigest: HASH, checkpointSequence: 3, targetIds: ['fixture-window'],
    };
    const committed = await client.commitTool({ taskId, operationId: proposal.operation.operationId, result });
    assert.equal(committed.operation.status, 'SUCCEEDED');
    assert.equal(committed.replayed, false);

    const duplicate = await client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'core_click_action_0001', arguments: args });
    assert.equal(duplicate.operation.status, 'SUCCEEDED');
    const replay = await client.startTool({ taskId, operationId: proposal.operation.operationId });
    assert.equal(replay.replayed, true);
    assert.deepEqual(replay.result, result);

    const uncertainArgs = clickArgs('core_click_action_0002', 4);
    const uncertainProposal = await client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'core_click_action_0002', arguments: uncertainArgs });
    await client.approveTool({ taskId, operationId: uncertainProposal.operation.operationId, arguments: uncertainArgs, checkpointVersion: uncertainProposal.operation.checkpointVersion });
    await client.startTool({ taskId, operationId: uncertainProposal.operation.operationId });
    const recovery = await client.reconcileTool({ taskId, operationId: uncertainProposal.operation.operationId, confirmed: false });
    assert.equal(recovery.status, 'RECOVERY_REQUIRED');
    await assert.rejects(
      () => client.reconcileTool({ taskId, operationId: uncertainProposal.operation.operationId, confirmed: true, result: { ...result, observationSequence: 4 } }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_REQUIRES_FRESH_OBSERVATION',
    );

    const events = await client.getExecutionEvents(taskId);
    const eventTypes = new Set(events.events.map(event => event.eventType));
    assert.ok(eventTypes.has('APPROVAL_VERIFIED'));
    assert.ok(eventTypes.has('OPERATION_STARTED'));
    assert.ok(eventTypes.has('OPERATION_COMPLETED'));
    assert.ok(eventTypes.has('OPERATION_RECOVERY_REQUIRED'));

    const recoverable = await client.listRecoverableTools();
    assert.ok(recoverable.operations.some(item => item.operationId === uncertainProposal.operation.operationId && item.status === 'RECOVERY_REQUIRED'));
  } finally { harness.close(); }
});

test('Core enforces browser-origin, surface and action-budget boundaries from the signed task payload', async () => {
  const { harness, client } = makeCore();
  const taskId = 'cu_api_browser_scope_0001';
  const sessionId = 'session_api_browser_0001';
  const task = {
    taskId, surface: 'browser', allowlist: ['https://portal.example'],
    scope: 'Read-only navigation within the approved portal origin.', maxActions: 1, maxDurationMs: 60_000,
  };
  try {
    await client.createComputerUseTask(task);
    const openArgs = { surface: task.surface, allowlist: task.allowlist, scope: task.scope, maxActions: task.maxActions, maxDurationMs: task.maxDurationMs };
    const openedProposal = await client.proposeTool({ taskId, toolName: 'computer-use-session-open', idempotencyKey: 'browser_open_session_0001', arguments: openArgs });
    await client.approveTool({ taskId, operationId: openedProposal.operation.operationId, arguments: openArgs, checkpointVersion: openedProposal.operation.checkpointVersion });
    await client.startTool({ taskId, operationId: openedProposal.operation.operationId });
    await client.commitTool({ taskId, operationId: openedProposal.operation.operationId, result: {
      sessionId, surface: 'browser', status: 'active', expiresAt: Date.now() + 60_000,
      checkpointSequence: 1, observationSequence: 1, targetIds: [],
    } });
    const observeArgs = { sessionId };
    const observeProposal = await client.proposeTool({ taskId, toolName: 'computer-use-observe', idempotencyKey: 'browser_observe_0001', arguments: observeArgs });
    await client.startTool({ taskId, operationId: observeProposal.operation.operationId });
    await client.commitTool({ taskId, operationId: observeProposal.operation.operationId, result: {
      sessionId, sequence: 2, targetCount: 0, contextDigest: HASH, width: 1280, height: 720, checkpointSequence: 2, targetIds: [],
    } });

    await assert.rejects(
      () => client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'browser_bad_origin_0001', arguments: {
        sessionId, action: { idempotencyKey: 'browser_bad_origin_act_01', observationSequence: 2, type: 'navigate', url: 'https://evil.example/phishing' },
      } }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_ORIGIN_NOT_ALLOWED',
    );
    await assert.rejects(
      () => client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'browser_wrong_surface_0001', arguments: {
        sessionId, action: { idempotencyKey: 'browser_wrong_surface_act_01', observationSequence: 2, type: 'tap', targetId: 'not-used' },
      } }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_ACTION_NOT_ALLOWED_FOR_SURFACE',
    );

    const allowedArgs = { sessionId, action: { idempotencyKey: 'browser_allowed_nav_0001', observationSequence: 2, type: 'navigate', url: 'https://portal.example/reports' } };
    const allowed = await client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'browser_allowed_nav_0001', arguments: allowedArgs });
    await client.approveTool({ taskId, operationId: allowed.operation.operationId, arguments: allowedArgs, checkpointVersion: allowed.operation.checkpointVersion });
    await client.startTool({ taskId, operationId: allowed.operation.operationId });
    await client.commitTool({ taskId, operationId: allowed.operation.operationId, result: {
      sessionId, status: 'completed', actionType: 'navigate', observationSequence: 3,
      driver: 'test-browser', verified: true, stateChanged: true, evidenceDigest: HASH, checkpointSequence: 3, targetIds: [],
    } });
    await assert.rejects(
      () => client.proposeTool({ taskId, toolName: 'computer-use-action', idempotencyKey: 'browser_budget_overflow_0001', arguments: {
        sessionId, action: { idempotencyKey: 'browser_budget_overflow_act_01', observationSequence: 3, type: 'back' },
      } }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_ACTION_BUDGET_EXCEEDED',
    );
  } finally { harness.close(); }
});

test('Core refuses computer-use proposals when the durable authorization payload fails HMAC verification', async () => {
  const { harness, client } = makeCore();
  const task = taskInput('cu_api_tamper_scope_0001');
  try {
    await client.createComputerUseTask(task);
    const row = harness.db.prepare('SELECT payload_json FROM nexus_durable_tasks WHERE task_id=?').get(task.taskId);
    const payload = JSON.parse(row.payload_json);
    payload.allowlist = ['Nexusfixture', 'OtherApp'];
    harness.db.prepare('UPDATE nexus_durable_tasks SET payload_json=? WHERE task_id=?').run(JSON.stringify(payload), task.taskId);
    await assert.rejects(
      () => client.proposeTool({ taskId: task.taskId, toolName: 'computer-use-session-open', idempotencyKey: 'tampered_open_scope_0001', arguments: {
        surface: task.surface, allowlist: task.allowlist, scope: task.scope, maxActions: task.maxActions, maxDurationMs: task.maxDurationMs,
      } }),
      error => error instanceof NexusCoreApiError && error.code === 'COMPUTER_USE_TASK_INTEGRITY_FAILED',
    );
  } finally { harness.close(); }
});
