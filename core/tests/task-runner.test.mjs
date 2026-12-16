import test from 'node:test';
import assert from 'node:assert/strict';
import {
  TASK_RUN_SCHEMA,
  TASK_EXPORT_SCHEMA,
  TASK_STEP_DEFINITIONS,
  createTaskRun,
  validateTaskRun,
  nextTaskStep,
  beginTaskStep,
  executeLocalTaskAction,
  completeTaskStep,
  failTaskStep,
  pauseTaskRun,
  resumeTaskRun,
  recoverInterruptedTask,
  verifyTaskRun,
  recordTaskHumanReview,
  exportTaskBundle,
  normalizeStoredTaskRuns,
  taskRunChecksum, sealTaskRunRecord, verifyTaskRunRecord
} from '../src/runtime/task-runner.mjs';

const BASE = {
  objective: 'Build a small prototype for a local task checkpoint system.',
  taskType: 'engineering',
  successCriteria: 'A validated checklist and portable JSON task package are available.'
};
const at = minute => `2026-12-11T10:${String(minute).padStart(2, '0')}:00.000Z`;

function runAllSteps(initial = createTaskRun(BASE, { id: 'NX08-TEST-0001', now: at(0) })) {
  let run = initial;
  for (let index = 0; index < TASK_STEP_DEFINITIONS.length; index += 1) {
    const step = TASK_STEP_DEFINITIONS[index];
    const minute = index + 1;
    run = beginTaskStep(run, step.id, { approved: true, now: at(minute) });
    assert.equal(run.steps[index].status, 'running');
    const result = executeLocalTaskAction(step.action, run, { now: at(minute) });
    run = completeTaskStep(run, step.id, result, { now: at(minute) });
    assert.equal(validateTaskRun(run), true);
  }
  return run;
}

test('creates a versioned, local-only task run with four sequential steps', () => {
  const run = createTaskRun(BASE, { id: 'NX08-TEST-0001', now: at(0) });
  assert.equal(run.schemaVersion, TASK_RUN_SCHEMA);
  assert.equal(run.executionMode, 'browser-local-allowlisted');
  assert.equal(run.steps.length, 4);
  assert.equal(run.status, 'ready');
  assert.equal(run.steps.every(step => step.status === 'queued'), true);
  assert.equal(validateTaskRun(run), true);
});

test('rejects invalid objectives, finish lines and task profiles', () => {
  assert.throws(() => createTaskRun({ ...BASE, objective: 'short' }), /OBJECTIVE_LENGTH/);
  assert.throws(() => createTaskRun({ ...BASE, successCriteria: 'tiny' }), /SUCCESS_CRITERIA_LENGTH/);
  assert.throws(() => createTaskRun({ ...BASE, taskType: 'arbitrary-tool' }), /UNSUPPORTED_TASK_PROFILE/);
});

test('requires explicit approval before a step can begin', () => {
  const run = createTaskRun(BASE, { id: 'NX08-TEST-0002', now: at(0) });
  assert.throws(() => beginTaskStep(run, 'prepare-brief', { approved: false, now: at(1) }), /APPROVAL_REQUIRED/);
  assert.equal(run.steps[0].status, 'queued');
});

test('enforces step dependencies and rejects unknown step IDs', () => {
  const run = createTaskRun(BASE, { id: 'NX08-TEST-0003', now: at(0) });
  assert.throws(() => beginTaskStep(run, 'build-checklist', { approved: true, now: at(1) }), /DEPENDENCY_NOT_COMPLETED/);
  assert.throws(() => beginTaskStep(run, 'run-shell-command', { approved: true, now: at(1) }), /UNKNOWN_TASK_STEP/);
});

test('only the fixed local action registry can execute', () => {
  const run = createTaskRun(BASE, { id: 'NX08-TEST-0004', now: at(0) });
  for (const action of ['fetch_url', 'write_file', 'run_shell', 'control_phone', 'model_tool_call']) {
    assert.throws(() => executeLocalTaskAction(action, run, { now: at(1) }), /ACTION_NOT_ALLOWED/);
  }
  assert.equal(run.deniedCapabilities.includes('network'), true);
  assert.equal(run.deniedCapabilities.includes('arbitrary-filesystem'), true);
});

test('local actions cannot run until their exact step has been explicitly approved', () => {
  const run = createTaskRun(BASE, { id: 'NX08-TEST-0005', now: at(0) });
  assert.throws(() => executeLocalTaskAction('prepare_brief', run, { now: at(1) }), /STEP_NOT_APPROVED/);
  assert.throws(() => executeLocalTaskAction('build_checklist', run, { now: at(1) }), /STEP_NOT_APPROVED/);
});

test('generates profile-specific practical checklists', () => {
  for (const taskType of ['research', 'engineering', 'science', 'learning', 'general']) {
    let run = createTaskRun({ ...BASE, taskType }, { id: `NX08-TEST-${taskType.toUpperCase()}`, now: at(0) });
    run = beginTaskStep(run, 'prepare-brief', { approved: true, now: at(1) });
    run = completeTaskStep(run, 'prepare-brief', executeLocalTaskAction('prepare_brief', run, { now: at(1) }), { now: at(1) });
    run = beginTaskStep(run, 'build-checklist', { approved: true, now: at(2) });
    run = completeTaskStep(run, 'build-checklist', executeLocalTaskAction('build_checklist', run, { now: at(2) }), { now: at(2) });
    assert.equal(run.outputs.checklist.items.length, 5);
    assert.equal(run.outputs.checklist.items.every(item => item.acceptanceCriteria.length > 10), true);
  }
});

test('completes the local workflow and prepares a valid work package', () => {
  const run = runAllSteps();
  assert.equal(run.status, 'ready_for_review');
  assert.equal(run.steps.every(step => step.status === 'completed'), true);
  assert.equal(run.outputs.quality.passed, true);
  assert.equal(verifyTaskRun(run).ok, true);
  assert.equal(run.outputs.export.fileName.endsWith('.json'), true);
});

test('quality check cannot run unless its own step is approved', () => {
  const run = createTaskRun(BASE, { id: 'NX08-TEST-0006', now: at(0) });
  assert.throws(() => executeLocalTaskAction('quality_check', run, { now: at(1) }), /STEP_NOT_APPROVED/);
});

test('checkpoint revision is monotonic and new writes no longer use FNV-1a integrity', () => {
  const created = createTaskRun(BASE, { id: 'NX08-TEST-0007', now: at(0) });
  const started = beginTaskStep(created, 'prepare-brief', { approved: true, now: at(1) });
  assert.ok(started.revision > created.revision);
  assert.equal(started.integrityRevision, started.revision);
  assert.equal(Object.hasOwn(started, 'checksum'), false);
  assert.equal(validateTaskRun(started), true);
});

test('SHA-256 sealed browser-local records reject tampering before hydration', async () => {
  const run = createTaskRun(BASE, { id: 'NX08-TEST-0008', now: at(0) });
  const record = await sealTaskRunRecord(run);
  assert.equal(await verifyTaskRunRecord(record), true);
  const tampered = structuredClone(record);
  tampered.run.objective = 'different content';
  assert.equal(await verifyTaskRunRecord(tampered), false);
  assert.equal(normalizeStoredTaskRuns([tampered.run]).rejectedCount, 0, 'pure in-memory normalizer is not a trust boundary; storage envelopes are verified before hydration');
});

test('pause blocks actions and resume requires a paused run', () => {
  const created = createTaskRun(BASE, { id: 'NX08-TEST-0009', now: at(0) });
  assert.throws(() => resumeTaskRun(created, { now: at(1) }), /TASK_NOT_PAUSED/);
  const paused = pauseTaskRun(created, { now: at(1) });
  assert.equal(paused.status, 'paused');
  assert.throws(() => beginTaskStep(paused, 'prepare-brief', { approved: true, now: at(2) }), /TASK_PAUSED/);
  const resumed = resumeTaskRun(paused, { now: at(3) });
  assert.equal(resumed.status, 'ready');
  assert.equal(resumed.paused, false);
});

test('recovers an interrupted action without automatically retrying it', () => {
  const created = createTaskRun(BASE, { id: 'NX08-TEST-0010', now: at(0) });
  const started = beginTaskStep(created, 'prepare-brief', { approved: true, now: at(1) });
  const recovered = recoverInterruptedTask(started, { now: at(2) });
  assert.equal(recovered.status, 'interrupted');
  assert.equal(recovered.steps[0].status, 'interrupted');
  assert.equal(recovered.steps[0].attemptCount, 1);
  assert.equal(recovered.steps[0].error.includes('retry'), true);
});

test('supports explicit retry after a failed local action', () => {
  const created = createTaskRun(BASE, { id: 'NX08-TEST-0011', now: at(0) });
  const started = beginTaskStep(created, 'prepare-brief', { approved: true, now: at(1) });
  const failed = failTaskStep(started, 'prepare-brief', 'temporary local error', { now: at(2) });
  assert.equal(failed.status, 'failed');
  const retry = beginTaskStep(failed, 'prepare-brief', { approved: true, now: at(3) });
  assert.equal(retry.steps[0].attemptCount, 2);
  assert.equal(retry.steps[0].status, 'running');
});

test('verification cannot pass until all steps and outputs exist', () => {
  const run = createTaskRun(BASE, { id: 'NX08-TEST-0012', now: at(0) });
  assert.equal(verifyTaskRun(run).ok, false);
  assert.throws(() => recordTaskHumanReview(run, { confirmed: true }, { now: at(1) }), /TASK_PACKAGE_NOT_VERIFIED/);
});

test('human review requires confirmation and states its limited scope', () => {
  const run = runAllSteps(createTaskRun(BASE, { id: 'NX08-TEST-0013', now: at(0) }));
  assert.throws(() => recordTaskHumanReview(run, { confirmed: false }, { now: at(9) }), /HUMAN_REVIEW_CONFIRMATION_REQUIRED/);
  const reviewed = recordTaskHumanReview(run, { confirmed: true, note: 'Checklist reviewed.' }, { now: at(10) });
  assert.equal(reviewed.status, 'human-reviewed');
  assert.equal(reviewed.humanReview.scope.includes('not real-world work'), false);
  assert.equal(reviewed.humanReview.scope.includes('no assertion'), true);
});

test('export bundle includes SHA-256 integrity and detects tampering', async () => {
  const run = runAllSteps(createTaskRun(BASE, { id: 'NX08-TEST-0014', now: at(0) }));
  const bundle = await exportTaskBundle(run, { now: at(12) });
  assert.equal(bundle.schemaVersion, TASK_EXPORT_SCHEMA);
  assert.equal(bundle.task.id, run.id);
  assert.equal(bundle.integrity.algorithm, 'SHA-256');
  const { verifyTaskBundle } = await import('../src/runtime/task-runner.mjs');
  assert.equal(await verifyTaskBundle(bundle), true);
  bundle.task.objective = 'tampered';
  assert.equal(await verifyTaskBundle(bundle), false);
});

test('stored runs are sorted, bounded and interrupted runs are recovered', () => {
  const a = createTaskRun(BASE, { id: 'NX08-TEST-0015', now: at(0) });
  const bStarted = beginTaskStep(createTaskRun(BASE, { id: 'NX08-TEST-0016', now: at(1) }), 'prepare-brief', { approved: true, now: at(2) });
  const normalized = normalizeStoredTaskRuns([a, bStarted], { now: at(3) });
  assert.equal(normalized.runs.length, 2);
  assert.equal(normalized.recoveredCount, 1);
  assert.equal(normalized.runs[0].status, 'interrupted');
  assert.equal(normalized.runs.every(validateTaskRun), true);
});

test('event history is capped to avoid unbounded local storage growth', () => {
  let run = createTaskRun(BASE, { id: 'NX08-TEST-0017', now: at(0) });
  for (let i = 0; i < 120; i += 1) {
    run = pauseTaskRun(run, { now: new Date(Date.parse(at(1)) + i * 1000) });
    run = resumeTaskRun(run, { now: new Date(Date.parse(at(1)) + i * 1000 + 500) });
  }
  assert.equal(run.events.length, 100);
  assert.equal(validateTaskRun(run), true);
});
