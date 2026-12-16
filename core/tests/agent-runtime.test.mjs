import test from 'node:test';
import assert from 'node:assert/strict';
import {
  AgentRuntimeError, agentBudgetSnapshot, agentRunChecksum, approveAgentStep, beginAgentStep,
  cancelAgentRun, completeAgentStep, createAgentRun, exportAgentCheckpoint,
  failAgentStep, importAgentCheckpoint, nextAgentStep, pauseAgentRun,
  prepareStepForApproval, recordCompletionReview, recoverInterruptedAgentRun,
  resumeAgentRun, retryFailedStep, retryInterruptedStep, validateAgentRun,
} from '../src/runtime/agent-runtime.mjs';

const NOW = '2026-12-12T00:00:00.000Z';
const registry = [
  { name: 'search-web', risk: 'read_only', permission: 'research:read', maxResultBytes: 5000,
    inputSchema: { type: 'object', properties: { query: { type: 'string', minLength: 2, maxLength: 200 } }, required: ['query'], additionalProperties: false } },
  { name: 'save-file', risk: 'local_write', permission: 'files:write',
    inputSchema: { type: 'object', properties: { name: { type: 'string', minLength: 1, maxLength: 80 } }, required: ['name'], additionalProperties: false } },
  { name: 'send-email', risk: 'external_write', permission: 'email:send',
    inputSchema: { type: 'object', properties: { to: { type: 'string', minLength: 3, maxLength: 200 } }, required: ['to'], additionalProperties: false } },
  { name: 'disabled-tool', risk: 'read_only', permission: 'x:read', enabled: false,
    inputSchema: { type: 'object', properties: {}, additionalProperties: false } },
];
function plan() {
  return [
    { id: 'research', title: 'Research sources', tool: 'search-web', arguments: { query: 'NEXUS agent architecture' } },
    { id: 'save-report', title: 'Save report', tool: 'save-file', arguments: { name: 'nexus-report.md' }, dependsOn: ['research'] },
  ];
}
function makeRun(overrides = {}) {
  return createAgentRun({
    objective: 'Prepare a sourced project report',
    successCriteria: 'A checked report is saved for review',
    plan: overrides.plan ?? plan(),
    budget: overrides.budget ?? { maxSteps: 10, maxToolCalls: 10, maxElapsedMs: 600_000 },
  }, registry, { now: NOW, id: 'nexus-test-015' });
}
function expectCode(code, fn) {
  assert.throws(fn, error => error instanceof AgentRuntimeError && (error.code === code || error.code.startsWith(`${code}:`)));
}
function completeResearch(run) {
  const started = beginAgentStep(run, 'research', registry, { grantedPermissions: ['research:read'], now: NOW });
  return completeAgentStep(started.run, 'research', { summary: 'Found three sources' }, { now: NOW });
}
function getApprovedSaveStep(run) {
  let next = prepareStepForApproval(run, 'save-report', registry, { now: NOW });
  next = approveAgentStep(next, 'save-report', { approved: true, reviewer: 'User', now: NOW });
  return next;
}
function completeWholeRun() {
  let run = completeResearch(makeRun());
  run = getApprovedSaveStep(run);
  const started = beginAgentStep(run, 'save-report', registry, { grantedPermissions: ['files:write'], now: NOW });
  return completeAgentStep(started.run, 'save-report', { saved: true }, { now: NOW });
}

test('create accepts a bounded plan and returns a valid run', () => {
  const run = makeRun();
  assert.equal(validateAgentRun(run), true);
  assert.equal(run.status, 'planned');
  assert.equal(nextAgentStep(run).id, 'research');
});
test('rejects short objective and success criteria', () => {
  expectCode('OBJECTIVE_LENGTH', () => createAgentRun({ objective: 'small', successCriteria: 'large enough criterion', plan: plan() }, registry, { now: NOW }));
  expectCode('SUCCESS_CRITERIA_LENGTH', () => createAgentRun({ objective: 'A sufficient objective', successCriteria: 'short', plan: plan() }, registry, { now: NOW }));
});
test('rejects budgets outside supported ranges and non-integer budgets', () => {
  expectCode('BUDGET_OUT_OF_RANGE', () => makeRun({ budget: { maxSteps: 40, maxToolCalls: 10, maxElapsedMs: 10_000 } }));
  expectCode('INVALID_BUDGET', () => makeRun({ budget: { maxSteps: '10', maxToolCalls: 10, maxElapsedMs: 10_000 } }));
});
test('rejects unregistered, disabled and duplicate tools', () => {
  expectCode('TOOL_NOT_REGISTERED_OR_DISABLED', () => makeRun({ plan: [{ id: 'one', tool: 'run-shell', arguments: {} }] }));
  expectCode('TOOL_NOT_REGISTERED_OR_DISABLED', () => makeRun({ plan: [{ id: 'one', tool: 'disabled-tool', arguments: {} }] }));
  const duplicate = [...registry, { ...registry[0] }];
  expectCode('INVALID_OR_DUPLICATE_TOOL_NAME', () => createAgentRun({ objective: 'Prepare a report', successCriteria: 'A reviewed report exists', plan: plan() }, duplicate, { now: NOW }));
});
test('rejects invalid and duplicate step identifiers', () => {
  expectCode('INVALID_OR_DUPLICATE_STEP_ID', () => makeRun({ plan: [{ id: '../bad', tool: 'search-web', arguments: { query: 'test' } }] }));
  expectCode('INVALID_OR_DUPLICATE_STEP_ID', () => makeRun({ plan: [
    { id: 'research', tool: 'search-web', arguments: { query: 'test' } },
    { id: 'research', tool: 'search-web', arguments: { query: 'test 2' } },
  ] }));
});
test('validates required, typed, length-limited and unknown arguments', () => {
  expectCode('ARGUMENT_REQUIRED', () => makeRun({ plan: [{ id: 'research', tool: 'search-web', arguments: {} }] }));
  expectCode('ARGUMENT_TYPE', () => makeRun({ plan: [{ id: 'research', tool: 'search-web', arguments: { query: 123 } }] }));
  expectCode('ARGUMENT_STRING_LENGTH', () => makeRun({ plan: [{ id: 'research', tool: 'search-web', arguments: { query: 'x' } }] }));
  expectCode('ARGUMENT_UNKNOWN_PROPERTY', () => makeRun({ plan: [{ id: 'research', tool: 'search-web', arguments: { query: 'test', shell: true } }] }));
});
test('rejects missing dependencies and dependency cycles', () => {
  expectCode('INVALID_DEPENDENCY_REFERENCE', () => makeRun({ plan: [{ id: 'research', tool: 'search-web', arguments: { query: 'test' }, dependsOn: ['missing'] }] }));
  expectCode('PLAN_DEPENDENCY_CYCLE', () => makeRun({ plan: [
    { id: 'one', tool: 'search-web', arguments: { query: 'one' }, dependsOn: ['two'] },
    { id: 'two', tool: 'search-web', arguments: { query: 'two' }, dependsOn: ['one'] },
  ] }));
});
test('dependency scheduler blocks downstream actions until prerequisites complete', () => {
  const run = makeRun();
  expectCode('DEPENDENCY_NOT_COMPLETED', () => beginAgentStep(run, 'save-report', registry, { grantedPermissions: ['files:write'], now: NOW }));
  assert.equal(nextAgentStep(run).id, 'research');
});
test('read-only registered tool still requires its permission scope', () => {
  expectCode('PERMISSION_DENIED', () => beginAgentStep(makeRun(), 'research', registry, { grantedPermissions: [], now: NOW }));
});
test('read-only operation returns a narrow execution envelope and stable idempotency key', () => {
  const started = beginAgentStep(makeRun(), 'research', registry, { grantedPermissions: ['research:read'], now: NOW });
  assert.equal(started.envelope.tool, 'search-web');
  assert.equal(started.envelope.idempotencyKey, 'nexus-test-015:research');
  assert.equal(started.run.toolCallsUsed, 1);
});
test('side-effecting action requires persisted exact-step approval', () => {
  let run = completeResearch(makeRun());
  expectCode('APPROVAL_REQUIRED', () => beginAgentStep(run, 'save-report', registry, { grantedPermissions: ['files:write'], now: NOW }));
  run = prepareStepForApproval(run, 'save-report', registry, { now: NOW });
  assert.equal(run.status, 'awaiting_approval');
  run = approveAgentStep(run, 'save-report', { approved: true, reviewer: 'User', now: NOW });
  const started = beginAgentStep(run, 'save-report', registry, { grantedPermissions: ['files:write'], now: NOW });
  assert.equal(started.envelope.requiresApproval, true);
});
test('approval requires an explicit reviewer and cannot be applied in another run state', () => {
  const run = makeRun();
  expectCode('RUN_NOT_AWAITING_APPROVAL', () => approveAgentStep(run, 'research', { approved: true, reviewer: 'User', now: NOW }));
  const pending = prepareStepForApproval(completeResearch(run), 'save-report', registry, { now: NOW });
  expectCode('EXPLICIT_APPROVAL_REQUIRED', () => approveAgentStep(pending, 'save-report', { approved: false, reviewer: 'User', now: NOW }));
});
test('approval becomes invalid when arguments change', () => {
  let run = getApprovedSaveStep(completeResearch(makeRun()));
  run.steps[1].arguments.name = 'other-file.md';
  // Mutating approved arguments without revising the approval digest must still fail closed.
  expectCode('APPROVAL_REQUIRED', () => beginAgentStep(run, 'save-report', registry, { grantedPermissions: ['files:write'], now: NOW }));
});
test('tool descriptor changes invalidate a proposed plan', () => {
  const changed = structuredClone(registry);
  changed[0].permission = 'admin:root';
  expectCode('TOOL_DESCRIPTOR_CHANGED', () => beginAgentStep(makeRun(), 'research', changed, { grantedPermissions: ['admin:root'], now: NOW }));
});
test('approval on a read-only action can be required by registry policy', () => {
  const forced = [{ ...registry[0], requiresApproval: true }];
  const run = createAgentRun({ objective: 'Run this approved read operation', successCriteria: 'Read is completed correctly', plan: [{ id: 'read-it', tool: 'search-web', arguments: { query: 'test query' } }] }, forced, { now: NOW, id: 'nexus-test-read' });
  const pending = prepareStepForApproval(run, 'read-it', forced, { now: NOW });
  const approved = approveAgentStep(pending, 'read-it', { approved: true, reviewer: 'User', now: NOW });
  assert.equal(beginAgentStep(approved, 'read-it', forced, { grantedPermissions: ['research:read'], now: NOW }).envelope.requiresApproval, true);
});
test('result size is bounded and JSON-only', () => {
  let run = makeRun();
  run = beginAgentStep(run, 'research', registry, { grantedPermissions: ['research:read'], now: NOW }).run;
  expectCode('RESULT_TOO_LARGE', () => completeAgentStep(run, 'research', { payload: 'x'.repeat(25_000) }, { now: NOW }));
  expectCode('NON_JSON_DATA', () => completeAgentStep(run, 'research', { payload: undefined }, { now: NOW }));
});
test('successful tools move the run forward and finally to human review', () => {
  const run = completeWholeRun();
  assert.equal(run.status, 'ready_for_review');
  assert.equal(nextAgentStep(run), null);
});
test('human acceptance requires evidence and cannot override failed checks', () => {
  const ready = completeWholeRun();
  expectCode('VERIFICATION_EVIDENCE_REQUIRED', () => recordCompletionReview(ready, { accepted: true, reviewer: 'User', checks: [{ id: 'exists', passed: true, evidence: '' }] }, { now: NOW }));
  const failed = recordCompletionReview(ready, { accepted: true, reviewer: 'User', checks: [{ id: 'exists', passed: false, evidence: 'File was not found' }] }, { now: NOW });
  assert.equal(failed.status, 'failed');
  const accepted = recordCompletionReview(ready, { accepted: true, reviewer: 'User', checks: [{ id: 'exists', passed: true, evidence: 'Artifact hash was recorded' }] }, { now: NOW });
  assert.equal(accepted.status, 'completed');
});
test('tool-call budget is charged before dispatch and stops extra calls', () => {
  let run = makeRun({ budget: { maxSteps: 5, maxToolCalls: 1, maxElapsedMs: 600_000 } });
  run = completeAgentStep(beginAgentStep(run, 'research', registry, { grantedPermissions: ['research:read'], now: NOW }).run, 'research', { summary: 'done' }, { now: NOW });
  run = prepareStepForApproval(run, 'save-report', registry, { now: NOW });
  run = approveAgentStep(run, 'save-report', { approved: true, reviewer: 'User', now: NOW });
  expectCode('TOOL_CALL_BUDGET_EXCEEDED', () => beginAgentStep(run, 'save-report', registry, { grantedPermissions: ['files:write'], now: NOW }));
});
test('elapsed-time budget is checked before a new tool dispatch', () => {
  const run = makeRun({ budget: { maxSteps: 5, maxToolCalls: 10, maxElapsedMs: 1000 } });
  expectCode('ELAPSED_TIME_BUDGET_EXCEEDED', () => beginAgentStep(run, 'research', registry, { grantedPermissions: ['research:read'], now: '2026-12-12T00:00:02.000Z' }));
});
test('failure stops the run; retry is opt-in, reviewed and bounded', () => {
  let run = beginAgentStep(makeRun(), 'research', registry, { grantedPermissions: ['research:read'], now: NOW }).run;
  run = failAgentStep(run, 'research', 'temporary transport error', { retryable: true, now: NOW });
  assert.equal(run.status, 'failed');
  assert.equal(nextAgentStep(run), null);
  expectCode('RETRY_REVIEW_REQUIRED', () => retryFailedStep(run, 'research', { reviewed: false, now: NOW }));
  run = retryFailedStep(run, 'research', { reviewed: true, now: NOW });
  run = beginAgentStep(run, 'research', registry, { grantedPermissions: ['research:read'], now: NOW }).run;
  run = failAgentStep(run, 'research', 'second error', { retryable: true, now: NOW });
  expectCode('STEP_NOT_RETRY_ELIGIBLE', () => retryFailedStep(run, 'research', { reviewed: true, now: NOW }));
});
test('non-retryable failure cannot be manually retried', () => {
  let run = beginAgentStep(makeRun(), 'research', registry, { grantedPermissions: ['research:read'], now: NOW }).run;
  run = failAgentStep(run, 'research', 'permanent error', { retryable: false, now: NOW });
  expectCode('STEP_NOT_RETRY_ELIGIBLE', () => retryFailedStep(run, 'research', { reviewed: true, now: NOW }));
});
test('pause and resume preserve checkpoints', () => {
  let run = pauseAgentRun(makeRun(), { now: NOW });
  assert.equal(nextAgentStep(run), null);
  run = resumeAgentRun(run, { now: NOW });
  assert.equal(nextAgentStep(run).id, 'research');
});
test('tool completion during pause preserves paused state until explicit resume', () => {
  let run = beginAgentStep(makeRun(), 'research', registry, { grantedPermissions: ['research:read'], now: NOW }).run;
  run = pauseAgentRun(run, { now: NOW });
  run = completeAgentStep(run, 'research', { summary: 'Returned while pause was being processed' }, { now: NOW });
  assert.equal(run.status, 'paused');
  run = resumeAgentRun(run, { now: NOW });
  assert.equal(run.status, 'planned');
  assert.equal(nextAgentStep(run).id, 'save-report');
});
test('pause after all steps complete resumes into review instead of getting stuck', () => {
  const run = pauseAgentRun(completeWholeRun(), { now: NOW });
  const resumed = resumeAgentRun(run, { now: NOW });
  assert.equal(resumed.status, 'ready_for_review');
});
test('interrupted steps are never automatically retried', () => {
  const started = beginAgentStep(makeRun(), 'research', registry, { grantedPermissions: ['research:read'], now: NOW }).run;
  const recovered = recoverInterruptedAgentRun(started, { now: NOW });
  assert.equal(recovered.status, 'interrupted');
  assert.equal(recovered.steps[0].status, 'interrupted');
  assert.equal(nextAgentStep(recovered), null);
});
test('interrupted retry requires inspection and re-approval', () => {
  let run = completeResearch(makeRun());
  run = getApprovedSaveStep(run);
  run = beginAgentStep(run, 'save-report', registry, { grantedPermissions: ['files:write'], now: NOW }).run;
  run = recoverInterruptedAgentRun(run, { now: NOW });
  expectCode('SIDE_EFFECT_REVIEW_REQUIRED', () => retryInterruptedStep(run, 'save-report', { reviewed: false, now: NOW }));
  run = retryInterruptedStep(run, 'save-report', { reviewed: true, now: NOW });
  expectCode('APPROVAL_REQUIRED', () => beginAgentStep(run, 'save-report', registry, { grantedPermissions: ['files:write'], now: NOW }));
});
test('portable checkpoint uses Web Crypto SHA-256 and detects accidental corruption', async () => {
  const checkpoint = await exportAgentCheckpoint(makeRun());
  assert.equal(checkpoint.integrity.algorithm, 'SHA-256');
  assert.deepEqual(await importAgentCheckpoint(checkpoint), checkpoint.run);
  checkpoint.run.objective = 'tampered objective';
  await assert.rejects(() => importAgentCheckpoint(checkpoint), error => error.code === 'CHECKPOINT_INTEGRITY_VERIFICATION_FAILED');
});
test('cancel stops future work and marks active work uncertain', () => {
  const active = beginAgentStep(makeRun(), 'research', registry, { grantedPermissions: ['research:read'], now: NOW }).run;
  const cancelled = cancelAgentRun(active, { now: NOW });
  assert.equal(cancelled.status, 'cancelled');
  assert.equal(cancelled.steps[0].status, 'interrupted');
  assert.equal(nextAgentStep(cancelled), null);
});
test('event history is bounded', () => {
  let run = makeRun();
  for (let i = 0; i < 160; i += 1) run = pauseAgentRun(run, { now: NOW }).status === 'paused' ? resumeAgentRun(pauseAgentRun(run, { now: NOW }), { now: NOW }) : run;
  assert.equal(run.events.length, 300);
  assert.ok(run.events.every((event, index, events) => index === 0 || event.sequence > events[index - 1].sequence));
});
test('budget snapshot reports usage and remaining allowance', () => {
  const run = beginAgentStep(makeRun(), 'research', registry, { grantedPermissions: ['research:read'], now: NOW }).run;
  const snapshot = agentBudgetSnapshot(run, { now: '2026-12-12T00:00:02.000Z' });
  assert.equal(snapshot.toolCallsUsed, 1);
  assert.equal(snapshot.toolCallsRemaining, 9);
  assert.equal(snapshot.elapsedMs, 2000);
});
test('rejects impossible time budgets and malformed tool definitions', () => {
  expectCode('INVALID_TOOL_RESULT_LIMIT', () => createAgentRun({ objective: 'Prepare a valid report', successCriteria: 'A valid report is saved', plan: plan() }, [{ ...registry[0], maxResultBytes: -1 }], { now: NOW }));
  expectCode('INVALID_TOOL_RISK', () => createAgentRun({ objective: 'Prepare a valid report', successCriteria: 'A valid report is saved', plan: [{ id: 'step-1', tool: 'bad-tool', arguments: {} }] }, [{ name: 'bad-tool', risk: 'unknown', permission: 'x', inputSchema: { type: 'object' } }], { now: NOW }));
});
test('rejects checkpoint revision mismatch before task runtime operations', () => {
  const run = makeRun();
  run.revision += 1;
  assert.equal(validateAgentRun(run), false);
  expectCode('INVALID_AGENT_RUN_CHECKPOINT_REVISION', () => nextAgentStep(run));
});
