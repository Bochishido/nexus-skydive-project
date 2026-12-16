import test from 'node:test';
import { sealTaskRunRecord, verifyTaskRunRecord } from '../src/runtime/task-runner.mjs';
import assert from 'node:assert/strict';
import {
  createTaskRun, beginTaskStep, executeLocalTaskAction, completeTaskStep,
  validateTaskRun, verifyTaskRun, exportTaskBundle, taskRunChecksum, TASK_PROJECT_CONTEXT_SCHEMA, normalizeStoredTaskRuns, buildTaskAskContext
} from '../src/runtime/task-runner.mjs';

const projectContext = () => ({
  projectId: 'project-12345678-1234-4234-9234-123456789abc',
  projectName: 'NEXUS Mobile App',
  indexGeneration: 'index-12345678-1234-4234-9234-123456789abc',
  linkedAt: '2026-12-13T00:00:00.000Z',
  excerpts: [{
    path: 'src/app.js',
    snippet: 'function renderHome() { return "hello"; }',
    contentDigest: 'a'.repeat(64),
    fileId: 'project-12345678-1234-4234-9234-123456789abc::src/app.js',
    chunkId: 'index-12345678-1234-4234-9234-123456789abc::project-12345678-1234-4234-9234-123456789abc::src/app.js',
    indexGeneration: 'index-12345678-1234-4234-9234-123456789abc'
  }]
});
const base = {
  objective: 'Improve the existing Android app without losing working features.',
  taskType: 'engineering',
  successCriteria: 'A safe improvement plan with source references and regression checks.'
};

function completeAll(run) {
  const steps = ['prepare-brief','build-checklist','quality-check','prepare-export'];
  for (const id of steps) {
    run = beginTaskStep(run, id, { approved: true, now: new Date('2026-12-13T00:01:00.000Z') });
    const step = run.steps.find(item => item.id === id);
    const result = executeLocalTaskAction(step.action, run, { now: new Date('2026-12-13T00:01:00.000Z') });
    run = completeTaskStep(run, id, result, { now: new Date('2026-12-13T00:01:00.000Z') });
  }
  return run;
}

test('creates a valid task with a linked local project and bounded excerpt snapshot', () => {
  const run = createTaskRun({ ...base, projectContext: projectContext() }, { id: 'NX08-PROJECT-0001', now: new Date('2026-12-13T00:00:00.000Z') });
  assert.equal(run.projectContext.schema, TASK_PROJECT_CONTEXT_SCHEMA);
  assert.equal(run.projectContext.projectName, 'NEXUS Mobile App');
  assert.equal(run.projectContext.excerpts.length, 1);
  assert.equal(run.projectContext.trust, 'untrusted-local-project-content');
  assert.equal(validateTaskRun(run), true);
});

test('prepared brief preserves the project and explicitly labels excerpts untrusted', () => {
  let run = createTaskRun({ ...base, projectContext: projectContext() }, { id: 'NX08-PROJECT-0002' });
  run = beginTaskStep(run, 'prepare-brief', { approved: true });
  const brief = executeLocalTaskAction('prepare_brief', run);
  assert.equal(brief.projectContext.projectId, run.projectContext.projectId);
  assert.equal(brief.projectContext.excerpts[0].path, 'src/app.js');
  assert.equal(brief.projectContext.trust, 'untrusted-local-project-content');
});

test('checklist and quality report retain verifiable project references', () => {
  let run = createTaskRun({ ...base, projectContext: projectContext() }, { id: 'NX08-PROJECT-0003' });
  run = beginTaskStep(run, 'prepare-brief', { approved: true });
  run = completeTaskStep(run, 'prepare-brief', executeLocalTaskAction('prepare_brief', run));
  run = beginTaskStep(run, 'build-checklist', { approved: true });
  run = completeTaskStep(run, 'build-checklist', executeLocalTaskAction('build_checklist', run));
  assert.equal(run.outputs.checklist.projectReferences[0].path, 'src/app.js');
  run = beginTaskStep(run, 'quality-check', { approved: true });
  const quality = executeLocalTaskAction('quality_check', run);
  assert.equal(quality.passed, true);
  assert.equal(quality.checks.find(item => item.id === 'Q07').passed, true);
});

test('rejects malformed project references, traversal paths, invalid hashes and oversized excerpt collections', () => {
  const invalid = [
    { ...projectContext(), projectId: '../outside' },
    { ...projectContext(), excerpts: [{ ...projectContext().excerpts[0], path: '../secret.txt' }] },
    { ...projectContext(), excerpts: [{ ...projectContext().excerpts[0], contentDigest: 'not-a-hash' }] },
    { ...projectContext(), excerpts: Array.from({ length: 6 }, (_, i) => ({ ...projectContext().excerpts[0], path: `src/${i}.js` })) },
    { ...projectContext(), excerpts: [{ ...projectContext().excerpts[0], snippet: 'x'.repeat(2001) }] },
    { ...projectContext(), excerpts: Array.from({ length: 5 }, (_, i) => ({ ...projectContext().excerpts[0], path: `src/${i}.js`, snippet: 'x'.repeat(1700) })) }
  ];
  for (const context of invalid) assert.throws(() => createTaskRun({ ...base, projectContext: context }));
});

test('project reference tampering is detected by the browser-local SHA-256 envelope', async () => {
  const run = createTaskRun({ ...base, projectContext: projectContext() }, { id: 'NX08-PROJECT-0004' });
  const record = await sealTaskRunRecord(run);
  const tampered = structuredClone(record);
  tampered.run.projectContext.excerpts[0].snippet = 'Changed after checkpoint';
  assert.equal(await verifyTaskRunRecord(record), true);
  assert.equal(await verifyTaskRunRecord(tampered), false);
});

test('project context round-trips only after its local SHA-256 record is verified', async () => {
  const run = createTaskRun({ ...base, projectContext: projectContext() }, { id: 'NX08-PROJECT-0007' });
  const record = await sealTaskRunRecord(run);
  const serialized = JSON.stringify({ schema: 'nexus-task-lab-store-0.30', records: [record] });
  const restoredRecord = JSON.parse(serialized).records[0];
  assert.equal(await verifyTaskRunRecord(restoredRecord), true);
  assert.equal(restoredRecord.run.projectContext.projectName, 'NEXUS Mobile App');
  assert.equal(restoredRecord.run.projectContext.excerpts[0].contentDigest, 'a'.repeat(64));
  const altered = JSON.parse(serialized);
  altered.records[0].run.projectContext.excerpts[0].snippet = 'tampered after storage';
  assert.equal(await verifyTaskRunRecord(altered.records[0]), false);
});

test('Ask handoff preserves a short selected excerpt and labels it as untrusted', () => {
  const run = createTaskRun({ ...base, projectContext: projectContext() }, { id: 'NX08-PROJECT-0008' });
  const handoff = buildTaskAskContext(run, '', 2000);
  assert.equal(handoff.includedCount, 1);
  assert.equal(handoff.shortenedCount, 0);
  assert.match(handoff.context, /untrusted source material/);
  assert.match(handoff.context, /function renderHome/);
  assert.ok(handoff.context.length <= 2000);
});

test('Ask handoff compacts large project evidence without changing saved task snapshots', () => {
  const source = projectContext();
  source.excerpts = Array.from({ length: 5 }, (_, index) => ({
    path: `src/components/very-long-source-path-${index}.js`,
    snippet: `// excerpt ${index}\n` + 'const value = "project evidence"; '.repeat(44),
    contentDigest: (index.toString(16)).repeat(64),
    fileId: `project-12345678-1234-4234-9234-123456789abc::src/components/very-long-source-path-${index}.js`,
    chunkId: `index-12345678-1234-4234-9234-123456789abc::project-12345678-1234-4234-9234-123456789abc::src/components/very-long-source-path-${index}.js`,
    indexGeneration: 'index-12345678-1234-4234-9234-123456789abc'
  }));
  const run = createTaskRun({ ...base, projectContext: source }, { id: 'NX08-PROJECT-0009' });
  const original = run.projectContext.excerpts.map(item => item.snippet);
  const handoff = buildTaskAskContext(run, '', 2000);
  assert.ok(handoff.context.length <= 2000);
  assert.equal(handoff.totalCount, 5);
  assert.ok(handoff.includedCount >= 1);
  assert.ok(handoff.shortenedCount + handoff.omittedCount > 0);
  assert.match(handoff.context, /full local Task Lab snapshot/);
  assert.deepEqual(run.projectContext.excerpts.map(item => item.snippet), original);
});

test('Ask handoff rejects an existing context that leaves no safe room for a project summary', () => {
  const run = createTaskRun({ ...base, projectContext: projectContext() }, { id: 'NX08-PROJECT-0010' });
  assert.throws(() => buildTaskAskContext(run, 'x'.repeat(1950), 2000), /ASK_CONTEXT_SPACE_REQUIRED/);
});

test('legacy task records without projectContext remain valid and restorable', () => {
  const run = createTaskRun(base, { id: 'NX08-PROJECT-0005' });
  delete run.projectContext;
  // Rebuild the legacy checksum as an existing 0.8 checkpoint would contain.
  run.checksum = taskRunChecksum(run);
  assert.equal(validateTaskRun(run), true);
});

test('completed project-aware task export includes SHA-256 and grounded file/chunk identifiers', async () => {
  const run = completeAll(createTaskRun({ ...base, projectContext: projectContext() }, { id: 'NX08-PROJECT-0006' }));
  assert.equal(verifyTaskRun(run).ok, true);
  const bundle = await exportTaskBundle(run);
  assert.equal(bundle.integrity.algorithm, 'SHA-256');
  assert.equal(bundle.task.projectContext.excerpts.length, 1);
  assert.equal(bundle.task.projectContext.excerpts[0].fileId, projectContext().excerpts[0].fileId);
  assert.equal(bundle.task.outputs.brief.projectContext.trust, 'untrusted-local-project-content');
  assert.match(bundle.task.outputs.export.privacy, /project names and selected source excerpts/);
});
