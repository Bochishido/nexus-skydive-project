import test from 'node:test';
import assert from 'node:assert/strict';
import { createSqliteControlPlaneHarness } from './helpers/control-plane-harness.mjs';
import {
  controlPlaneRequest, ensureControlTask, createDurableTaskRecord,
  cancelControlTask, setControlEmergencyStop, runDurableOperation,
} from '../../../src/runtime/nexus-control-plane-client.mjs';
import {
  SELF_HEALING_LIMITS, classifySelfHealingFailure, createRepairProposal,
  initializeSelfHealing, runSelfHealingStep, transitionSelfHealing,
  validateRepairProposal,
} from '../../../src/runtime/self-healing-engine.mjs';
import { validateExecutionEvent } from '../../../src/gateway/controlled-tool-gateway.mjs';

function makeHarness() { return createSqliteControlPlaneHarness(); }
function closeAfter(t, h) { t.after(() => h.close()); }
async function setup(h, taskId) {
  await ensureControlTask(h.env, { taskId, taskTimeoutMs: 60_000 });
  await createDurableTaskRecord(h.env, taskId, { schema: 'phase5-test-0.32', objective: 'Preserve a fixed success criterion.' });
  return initializeSelfHealing(h.env, taskId, 'phase5-worker-001');
}
async function request(h, path, body, method = body === undefined ? 'GET' : 'POST') {
  const response = await h.instance.fetch(new Request(`https://nexus-control-plane${path}`, {
    method,
    headers: body === undefined ? undefined : { 'content-type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  }));
  let json = null;
  try { json = await response.json(); } catch {}
  return { response, json };
}
async function currentState(h, taskId) {
  return controlPlaneRequest(h.env, `/v1/self-healing/state?taskId=${encodeURIComponent(taskId)}`);
}
const invalidOutput = () => Object.assign(new Error('INVALID_STRUCTURED_OUTPUT'), { code: 'INVALID_STRUCTURED_OUTPUT', validationFailure: true });

// End-to-end happy path: the server owns all transition and repair admission decisions.
test('bounded self-healing repairs a correctable output failure and verifies success independently', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-success-0001';
  const lease = await setup(h, taskId);
  let executions = 0; let verifications = 0;
  const immutableCriteria = Object.freeze({ objective: 'Produce a valid plan', successCriteria: 'Exactly three typed steps' });
  const result = await runSelfHealingStep({
    env: h.env, taskId, stepId: 'plan.generate', fencingToken: lease.fencingToken,
    operationClass: 'non_side_effecting',
    execute: async ({ attempt }) => {
      executions += 1;
      assert.equal(immutableCriteria.objective, 'Produce a valid plan');
      if (attempt === 0) throw invalidOutput();
      return { objective: immutableCriteria.objective, stepCount: 3, schemaValid: true };
    },
    verify: async output => { verifications += 1; return { ok: output.schemaValid && output.stepCount === 3 }; },
  });
  assert.equal(result.state, 'SUCCEEDED');
  assert.equal(result.repairsUsed, 1);
  assert.equal(executions, 2);
  assert.equal(verifications, 1);
  const state = await currentState(h, taskId);
  assert.equal(state.state.state, 'SUCCEEDED');
  assert.equal(state.state.counters.iterations, 2);
  assert.equal(state.state.counters.repairAttemptsByStep['plan.generate'], 1);
  const history = await controlPlaneRequest(h.env, `/v1/self-healing/history?taskId=${taskId}`);
  assert.equal(history.integrity.selfHealingHistoryVerified, true);
  assert.equal(history.integrity.executionEventsVerified, true);
  assert.ok(history.history.some(item => item.checkpoint.state === 'REPAIR_PROPOSED'));
  assert.ok(history.history.some(item => item.checkpoint.state === 'REPAIR_VALIDATED'));
  assert.ok(history.history.some(item => item.checkpoint.state === 'VERIFYING'));
  assert.ok(history.history.some(item => item.checkpoint.state === 'SUCCEEDED'));
});

test('failure classifier fails closed for unknowns and protects state-changing operations', () => {
  assert.equal(classifySelfHealingFailure(Object.assign(new Error('ETIMEDOUT'), { code: 'ETIMEDOUT' }), { operationClass: 'read_only' }).classification, 'recoverable_read_only');
  assert.equal(classifySelfHealingFailure(invalidOutput(), { operationClass: 'non_side_effecting', validationFailure: true }).classification, 'correctable_validation');
  assert.equal(classifySelfHealingFailure(Object.assign(new Error('mystery'), { code: 'UNCLASSIFIED_FAILURE' }), { operationClass: 'read_only' }).classification, 'unknown');
  assert.equal(classifySelfHealingFailure(Object.assign(new Error('permission denied'), { code: 'PERMISSION_DENIED' }), { operationClass: 'read_only' }).classification, 'non_recoverable');
  assert.equal(classifySelfHealingFailure(Object.assign(new Error('external write uncertain'), { code: 'EXTERNAL_WRITE_UNCERTAIN' }), { operationClass: 'state_changing' }).terminalState, 'RECOVERY_REQUIRED');
});

test('repair proposal schema rejects additional properties and registered write tools', async () => {
  const failure = { classification: 'correctable_validation', code: 'INVALID_STRUCTURED_OUTPUT' };
  const proposal = createRepairProposal({ taskId: 'p5-proposal-0001', stepId: 'plan.generate', failureId: `f_${crypto.randomUUID()}`, failure, repairAttempt: 1 });
  assert.equal(validateRepairProposal(proposal, { taskId: 'p5-proposal-0001', stepId: 'plan.generate', repairAttempt: 1 }).ok, true);
  assert.equal(validateRepairProposal({ ...proposal, unexpected: true }, { taskId: proposal.parentTaskId, stepId: proposal.parentStepId, repairAttempt: 1 }).code, 'REPAIR_PROPOSAL_SCHEMA_INVALID');
  const writeToolProposal = { ...proposal, failureClassification: 'recoverable_read_only', correctiveAction: 'retry_read_only', requiredTools: ['project-save-draft'] };
  assert.equal(validateRepairProposal(writeToolProposal, { taskId: proposal.parentTaskId, stepId: proposal.parentStepId, repairAttempt: 1 }).code, 'REPAIR_TOOL_NOT_READ_ONLY');
  const readToolProposal = { ...writeToolProposal, requiredTools: ['project-list'] };
  assert.equal(validateRepairProposal(readToolProposal, { taskId: proposal.parentTaskId, stepId: proposal.parentStepId, repairAttempt: 1 }).ok, true);
});

test('state-changing failure is not automatically repaired or retried', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-write-safe-0001'; const lease = await setup(h, taskId);
  let executions = 0; let verifications = 0;
  await assert.rejects(() => runSelfHealingStep({
    env: h.env, taskId, stepId: 'write.operation', fencingToken: lease.fencingToken,
    operationClass: 'state_changing',
    execute: async () => { executions += 1; throw Object.assign(new Error('write outcome uncertain'), { code: 'EXTERNAL_WRITE_UNCERTAIN' }); },
    verify: async () => { verifications += 1; return { ok: true }; },
  }), error => error.terminalState === 'RECOVERY_REQUIRED');
  const state = await currentState(h, taskId);
  assert.equal(state.state.state, 'RECOVERY_REQUIRED');
  assert.equal(state.state.counters.repairAttempts, 0);
  assert.equal(executions, 1);
  assert.equal(verifications, 0);
});

test('cancellation before execution records CANCELLED and starts no callback', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-cancel-before-0001'; const lease = await setup(h, taskId);
  await cancelControlTask(h.env, taskId, 'USER_CANCELLED');
  let executions = 0;
  await assert.rejects(() => runSelfHealingStep({
    env: h.env, taskId, stepId: 'plan.generate', fencingToken: lease.fencingToken,
    execute: async () => { executions += 1; return {}; }, verify: async () => ({ ok: true }),
  }), error => error.terminalState === 'CANCELLED');
  assert.equal(executions, 0);
  assert.equal((await currentState(h, taskId)).state.state, 'CANCELLED');
});

test('cancellation during execution prevents verification and every later operation', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-cancel-active-0001'; const lease = await setup(h, taskId);
  let executions = 0; let verifications = 0;
  await assert.rejects(() => runSelfHealingStep({
    env: h.env, taskId, stepId: 'plan.generate', fencingToken: lease.fencingToken,
    execute: async () => { executions += 1; await cancelControlTask(h.env, taskId, 'USER_CANCELLED'); return { result: true }; },
    verify: async () => { verifications += 1; return { ok: true }; },
  }), error => error.terminalState === 'CANCELLED');
  assert.equal(executions, 1);
  assert.equal(verifications, 0);
  assert.equal((await currentState(h, taskId)).state.state, 'CANCELLED');
});

test('emergency stop before and during execution blocks subsequent work', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-emergency-0001'; const lease = await setup(h, taskId);
  await setControlEmergencyStop(h.env, true);
  let executions = 0;
  await assert.rejects(() => runSelfHealingStep({
    env: h.env, taskId, stepId: 'plan.generate', fencingToken: lease.fencingToken,
    execute: async () => { executions += 1; return {}; }, verify: async () => ({ ok: true }),
  }), error => error.terminalState === 'EMERGENCY_STOPPED');
  assert.equal(executions, 0);
  assert.equal((await currentState(h, taskId)).state.state, 'EMERGENCY_STOPPED');
  await setControlEmergencyStop(h.env, false);
});

test('every new lease claim increments the fence and rejects stale worker writes', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-fence-0001'; const first = await setup(h, taskId);
  const second = await controlPlaneRequest(h.env, '/v1/self-healing/lease', { taskId, holderId: 'phase5-worker-001' });
  assert.ok(second.fencingToken > first.fencingToken);
  await assert.rejects(() => transitionSelfHealing(h.env, taskId, first.fencingToken, 'PLANNING', 'plan.generate', 'Stale worker attempt.'), /SELF_HEALING_STALE_FENCING_TOKEN/);
  await transitionSelfHealing(h.env, taskId, second.fencingToken, 'PLANNING', 'plan.generate', 'Current fenced worker transition.');
});

test('durable iteration, per-step repair, per-task repair, workflow and model-call ceilings are atomic', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-budgets-0001'; const lease = await setup(h, taskId);
  for (let i = 0; i < SELF_HEALING_LIMITS.maxIterationsPerTask; i += 1) await controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'iteration', stepId: 'budget.step' });
  await assert.rejects(() => controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'iteration', stepId: 'budget.step' }), /SELF_HEALING_ITERATION_LIMIT/);
  for (let step = 0; step < 5; step += 1) {
    for (let attempt = 0; attempt < SELF_HEALING_LIMITS.maxRepairsPerStep; attempt += 1) await controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'repair', stepId: `repair.step.${step}` });
  }
  await assert.rejects(() => controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'repair', stepId: 'repair.step.extra' }), /SELF_HEALING_REPAIR_LIMIT/);
  for (let i = 0; i < SELF_HEALING_LIMITS.maxWorkflowSteps; i += 1) await controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'workflow_steps', stepId: `workflow.${i}` });
  await assert.rejects(() => controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'workflow_steps', stepId: 'workflow.extra' }), /WORKFLOW_STEP_LIMIT_EXCEEDED/);
  for (let i = 0; i < 100; i += 1) await controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'model', stepId: 'model' });
  await assert.rejects(() => controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'model', stepId: 'model' }), /MODEL_CALL_LIMIT_EXCEEDED/);
  const state = await currentState(h, taskId);
  assert.equal(state.state.counters.iterations, 12);
  assert.equal(state.state.counters.repairAttempts, 10);
  assert.equal(state.state.counters.modelCalls, 100);
  assert.equal(state.state.counters.workflowSteps, 30);
});

test('concurrent iteration admissions cannot over-consume the durable counter', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-concurrent-budget-0001'; const lease = await setup(h, taskId);
  const admissions = await Promise.allSettled([
    controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'iteration', stepId: 'same-step' }),
    controlPlaneRequest(h.env, '/v1/self-healing/admit', { taskId, fencingToken: lease.fencingToken, kind: 'iteration', stepId: 'same-step' }),
  ]);
  assert.equal(admissions.filter(result => result.status === 'fulfilled').length, 1);
  assert.equal(admissions.filter(result => result.status === 'rejected').length, 1);
  assert.equal((await currentState(h, taskId)).state.counters.iterations, 1);
});

test('phase-two token, cost, deadline and gateway call ceilings terminate before a second attempt', async t => {
  for (const code of ['TOKEN_BUDGET_EXHAUSTED', 'COST_BUDGET_EXHAUSTED', 'TASK_DEADLINE_EXCEEDED', 'TOOL_CALL_LIMIT_EXCEEDED']) {
    const h = makeHarness();
    try {
      const taskId = `p5-${code.toLowerCase().replaceAll('_', '-')}`; const lease = await setup(h, taskId);
      let executions = 0;
      await assert.rejects(() => runSelfHealingStep({
        env: h.env, taskId, stepId: 'plan.generate', fencingToken: lease.fencingToken,
        execute: async () => { executions += 1; throw Object.assign(new Error(code), { code }); },
        verify: async () => ({ ok: true }),
      }), error => error.terminalState === 'BUDGET_EXHAUSTED');
      assert.equal(executions, 1, code);
      assert.equal((await currentState(h, taskId)).state.state, 'BUDGET_EXHAUSTED');
    } finally { h.close(); }
  }
});

test('gateway tool-call ceiling is checked in the same atomic operation-start transaction', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-tool-ceiling-0001'; await setup(h, taskId);
  const proposed = await controlPlaneRequest(h.env, '/v1/tools/propose', { taskId, toolName: 'project-list', arguments: {}, idempotencyKey: 'tool_call_ceiling_001' });
  h.db.prepare('UPDATE nexus_task_execution_counters SET tool_calls=? WHERE task_id=?').run(100, taskId);
  const started = await request(h, '/v1/tools/start', { taskId, operationId: proposed.operation.operationId });
  assert.equal(started.response.status, 429);
  assert.equal(started.json.error, 'TOOL_CALL_LIMIT_EXCEEDED');
  const operation = h.db.prepare('SELECT status FROM nexus_tool_operations WHERE task_id=?').get(taskId);
  assert.equal(operation.status, 'PENDING');
});

test('write-capable gateway tool cannot start without fresh approval and never increments the execution counter', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-write-gateway-0001'; await setup(h, taskId);
  const proposed = await controlPlaneRequest(h.env, '/v1/tools/propose', {
    taskId, toolName: 'project-save-draft', idempotencyKey: 'write_no_approval_001',
    arguments: { projectId: 'p'.repeat(40), path: 'NEXUS_Artifacts/phase5.md', content: '# Draft' },
  });
  assert.equal(proposed.operation.requiresApproval, true);
  const started = await request(h, '/v1/tools/start', { taskId, operationId: proposed.operation.operationId });
  assert.equal(started.response.status, 403);
  assert.equal(h.db.prepare('SELECT tool_calls FROM nexus_task_execution_counters WHERE task_id=?').get(taskId).tool_calls, 0);
  assert.equal(h.db.prepare('SELECT status FROM nexus_tool_operations WHERE task_id=?').get(taskId).status, 'PENDING');
});

test('cancellation and emergency stop are rechecked atomically at the Gateway write-start boundary', async t => {
  const saveArguments = { projectId: 'p'.repeat(40), path: 'NEXUS_Artifacts/phase5-stop-test.md', content: '# Approved draft' };

  // Cancellation after issuing an approval must prevent the start transaction
  // from consuming it or creating a write execution.
  {
    const h = makeHarness(); closeAfter(t, h);
    const taskId = 'p5-gateway-cancel-write-0001'; await setup(h, taskId);
    const proposal = await controlPlaneRequest(h.env, '/v1/tools/propose', {
      taskId, toolName: 'project-save-draft', idempotencyKey: 'phase5_cancel_write_001', arguments: saveArguments,
    });
    const approved = await request(h, '/v1/tools/approve', {
      taskId, operationId: proposal.operation.operationId, arguments: saveArguments, checkpointVersion: proposal.operation.checkpointVersion,
    });
    assert.equal(approved.response.status, 201);
    const approvalId = approved.json.approval.approvalId;
    await cancelControlTask(h.env, taskId, 'USER_CANCELLED');
    const start = await request(h, '/v1/tools/start', { taskId, operationId: proposal.operation.operationId });
    assert.equal(start.response.status, 409);
    assert.equal(h.db.prepare('SELECT status FROM nexus_tool_operations WHERE task_id=?').get(taskId).status, 'AUTHORIZED');
    assert.equal(h.db.prepare('SELECT status FROM nexus_tool_approvals WHERE approval_id=?').get(approvalId).status, 'issued');
    assert.equal(h.db.prepare('SELECT tool_calls FROM nexus_task_execution_counters WHERE task_id=?').get(taskId).tool_calls, 0);
  }

  // Emergency stop is checked in the same atomic start boundary, even for an
  // already approved operation. No counter or operation state is advanced.
  {
    const h = makeHarness(); closeAfter(t, h);
    const taskId = 'p5-gateway-emergency-write-0001'; await setup(h, taskId);
    const proposal = await controlPlaneRequest(h.env, '/v1/tools/propose', {
      taskId, toolName: 'project-save-draft', idempotencyKey: 'phase5_stop_write_001', arguments: saveArguments,
    });
    const approved = await request(h, '/v1/tools/approve', {
      taskId, operationId: proposal.operation.operationId, arguments: saveArguments, checkpointVersion: proposal.operation.checkpointVersion,
    });
    assert.equal(approved.response.status, 201);
    const approvalId = approved.json.approval.approvalId;
    await setControlEmergencyStop(h.env, true);
    const start = await request(h, '/v1/tools/start', { taskId, operationId: proposal.operation.operationId });
    assert.equal(start.response.status, 503);
    assert.equal(start.json.error, 'EMERGENCY_STOP_ACTIVE');
    assert.equal(h.db.prepare('SELECT status FROM nexus_tool_operations WHERE task_id=?').get(taskId).status, 'AUTHORIZED');
    assert.equal(h.db.prepare('SELECT status FROM nexus_tool_approvals WHERE approval_id=?').get(approvalId).status, 'issued');
    assert.equal(h.db.prepare('SELECT tool_calls FROM nexus_task_execution_counters WHERE task_id=?').get(taskId).tool_calls, 0);
    await setControlEmergencyStop(h.env, false);
  }
});

test('repair loop cannot convert claimed success into task success without independent verification', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-no-fake-success-0001'; const lease = await setup(h, taskId);
  let attempts = 0;
  await assert.rejects(() => runSelfHealingStep({
    env: h.env, taskId, stepId: 'plan.generate', fencingToken: lease.fencingToken, operationClass: 'non_side_effecting',
    execute: async () => { attempts += 1; return { modelClaimsSuccess: true, criteriaMatched: false }; },
    verify: async result => ({ ok: result.criteriaMatched === true }),
  }), error => error.terminalState === 'BUDGET_EXHAUSTED' && error.code === 'SELF_HEALING_REPAIR_LIMIT');
  assert.equal(attempts, 3); // Initial result plus the two policy-bounded repair attempts.
  assert.notEqual((await currentState(h, taskId)).state.state, 'SUCCEEDED');
});

test('verification timeout preserves an unresolved recovery state', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-verify-timeout-0001'; const lease = await setup(h, taskId);
  await assert.rejects(() => runSelfHealingStep({
    env: h.env, taskId, stepId: 'plan.generate', fencingToken: lease.fencingToken,
    execute: async () => ({ result: 'present' }),
    verify: async () => { throw Object.assign(new Error('VERIFICATION_TIMEOUT'), { code: 'VERIFICATION_TIMEOUT' }); },
  }), error => error.terminalState === 'RECOVERY_REQUIRED');
  assert.equal((await currentState(h, taskId)).state.state, 'RECOVERY_REQUIRED');
});

test('restart from INSPECTING resumes the persisted failure without replaying the initial operation', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-resume-inspecting-0001'; const lease = await setup(h, taskId);
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'PLANNING', 'plan.generate', 'Planning recorded.');
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'EXECUTING', 'plan.generate', 'Execution recorded.');
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'INSPECTING', 'plan.generate', 'Failure inspection checkpoint persisted.', { failureClassification: 'correctable_validation', reasonCode: 'INVALID_STRUCTURED_OUTPUT' });
  let executions = 0;
  const result = await runSelfHealingStep({
    env: h.env, taskId, stepId: 'plan.generate', fencingToken: lease.fencingToken,
    operationClass: 'non_side_effecting',
    execute: async ({ attempt }) => { executions += 1; assert.equal(attempt, 1); return { repaired: true }; },
    verify: async output => ({ ok: output.repaired }),
  });
  assert.equal(result.state, 'SUCCEEDED');
  assert.equal(result.repairsUsed, 1);
  assert.equal(executions, 1);
});

test('restart from REPAIR_VALIDATED restores the exact proposal and does not reset repair counters', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-resume-repair-0001'; const lease = await setup(h, taskId);
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'PLANNING', 'plan.generate', 'Planning recorded.');
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'EXECUTING', 'plan.generate', 'Execution recorded.');
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'INSPECTING', 'plan.generate', 'Correctable failure inspected.', { failureClassification: 'correctable_validation', reasonCode: 'INVALID_STRUCTURED_OUTPUT' });
  const proposal = createRepairProposal({ taskId, stepId: 'plan.generate', failureId: `f_${crypto.randomUUID()}`, failure: { classification: 'correctable_validation', code: 'INVALID_STRUCTURED_OUTPUT' }, repairAttempt: 1 });
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'REPAIR_PROPOSED', 'plan.generate', 'Proposal persisted.', { failureClassification: 'correctable_validation', repairProposal: proposal, repairAttempt: 1 });
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'REPAIR_VALIDATED', 'plan.generate', 'Proposal validated.', { failureClassification: 'correctable_validation', repairProposal: proposal, repairAttempt: 1 });
  const newerLease = await controlPlaneRequest(h.env, '/v1/self-healing/lease', { taskId, holderId: 'phase5-worker-001' });
  let received;
  const result = await runSelfHealingStep({
    env: h.env, taskId, stepId: 'plan.generate', fencingToken: newerLease.fencingToken,
    execute: async ({ attempt, repairProposal }) => { received = repairProposal; assert.equal(attempt, 1); return { restored: true }; },
    verify: async output => ({ ok: output.restored }),
  });
  assert.equal(result.state, 'SUCCEEDED');
  assert.equal(received.repairId, proposal.repairId);
  assert.equal(result.repairsUsed, 1);
});

test('a prepared but uncommitted model operation is not automatically replayed after interruption', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-uncertain-model-0001'; const lease = await setup(h, taskId);
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'PLANNING', 'plan.generate', 'Planning started.');
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'EXECUTING', 'plan.generate', 'Execution started.');
  await controlPlaneRequest(h.env, '/v1/durable/tasks/operation/begin', {
    taskId, operationKey: 'test.uncommitted.model.v1', input: { objective: 'fixed' }, snapshot: { phase: 'test' }, replayPrepared: false,
  });
  await assert.rejects(() => runDurableOperation(h.env, {
    taskId, operationKey: 'test.uncommitted.model.v1', input: { objective: 'fixed' }, before: { phase: 'test' },
    execute: async () => { throw new Error('This executor must not run.'); },
  }), /DURABLE_OPERATION_REQUIRES_RECONCILIATION/);
  assert.equal((await currentState(h, taskId)).state.state, 'EXECUTING');
});

test('replay-only durable operation never creates a missing operation or invokes its executor', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-replay-only-0001'; await setup(h, taskId);
  let executed = false;
  await assert.rejects(() => runDurableOperation(h.env, {
    taskId, operationKey: 'missing.replay.only.v1', input: {}, before: { phase: 'replay' }, replayOnly: true,
    execute: async () => { executed = true; return { result: true }; },
  }), /DURABLE_OPERATION_REPLAY_NOT_FOUND/);
  assert.equal(executed, false);
  assert.equal(h.db.prepare('SELECT COUNT(*) AS total FROM nexus_task_operations WHERE task_id=?').get(taskId).total, 0);
});

test('HMAC checkpoint, event and prior durable histories verify and fail closed on tampering', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-integrity-0001'; const lease = await setup(h, taskId);
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'PLANNING', 'plan.generate', 'Test transition.');
  const intact = await currentState(h, taskId);
  assert.equal(intact.integrity.selfHealingHistoryVerified, true);
  assert.equal(intact.integrity.executionEventsVerified, true);
  assert.equal(intact.integrity.durableHistoryVerified, true);
  const trigger = h.db.prepare("SELECT name FROM sqlite_master WHERE type='trigger' AND name='nexus_self_healing_history_immutable_update'").get();
  assert.ok(trigger);
  assert.throws(() => h.db.prepare('UPDATE nexus_self_healing_history SET signature_hmac=? WHERE task_id=? AND revision=1').run('0'.repeat(64), taskId), /NEXUS_SELF_HEALING_HISTORY_IS_APPEND_ONLY/);
  h.db.exec('DROP TRIGGER nexus_self_healing_history_immutable_update');
  h.db.prepare('UPDATE nexus_self_healing_history SET signature_hmac=? WHERE task_id=? AND revision=1').run('0'.repeat(64), taskId);
  const tampered = await request(h, `/v1/self-healing/state?taskId=${taskId}`, undefined);
  assert.equal(tampered.response.status, 409);
});

test('missing or reordered execution events cannot be accepted as a valid self-healing history', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-event-gap-0001'; const lease = await setup(h, taskId);
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'PLANNING', 'plan.generate', 'Test transition.');
  const latest = h.db.prepare('SELECT MAX(sequence) AS sequence FROM nexus_execution_events WHERE task_id=?').get(taskId).sequence;
  h.db.prepare('DELETE FROM nexus_execution_events WHERE task_id=? AND sequence=?').run(taskId, latest);
  const missing = await request(h, `/v1/self-healing/state?taskId=${taskId}`, undefined);
  assert.equal(missing.response.status, 409);
});

test('durable checkpoint tampering blocks self-healing state reads', async t => {
  const h = makeHarness(); closeAfter(t, h);
  const taskId = 'p5-durable-tamper-0001'; const lease = await setup(h, taskId);
  await transitionSelfHealing(h.env, taskId, lease.fencingToken, 'PLANNING', 'plan.generate', 'Test transition.');
  h.db.prepare('UPDATE nexus_task_checkpoints SET payload_json=? WHERE task_id=? AND version=1').run('{"tampered":true}', taskId);
  const result = await request(h, `/v1/self-healing/state?taskId=${taskId}`, undefined);
  assert.equal(result.response.status, 409);
});

test('execution-event validation accepts bounded decision summaries but rejects private metadata', () => {
  const good = { eventType: 'SELF_HEALING_TRANSITION', status: 'running', summary: 'A read-only repair was proposed and not yet executed.', selfHealingState: 'REPAIR_PROPOSED', stepId: 'plan.generate', checkpointDigest: 'a'.repeat(64), metadata: { failureClassification: 'recoverable_read_only', reasonCode: 'HTTP_503' } };
  assert.equal(validateExecutionEvent(good).ok, true);
  assert.equal(validateExecutionEvent({ ...good, metadata: { api_key: 'secret' } }).ok, false);
});
