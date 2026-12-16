import test from 'node:test';
import assert from 'node:assert/strict';
import { createSqliteControlPlaneHarness } from './helpers/control-plane-harness.mjs';

const makeHarness = () => createSqliteControlPlaneHarness();
async function request(h, path, body, method = body === undefined ? 'GET' : 'POST') {
  const response = await h.instance.fetch(new Request(`https://nexus-control-plane${path}`, {
    method,
    headers: body === undefined ? undefined : { 'content-type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  }));
  let json; try { json = await response.json(); } catch { json = null; }
  return { response, json };
}
async function task(h, taskId = 'phase4_task_001') {
  const registered = await request(h, '/v1/tasks/ensure', { taskId });
  assert.ok(registered.response.ok, JSON.stringify(registered.json));
  const created = await request(h, '/v1/durable/tasks/create', { taskId, payload: { schema: 'phase4-test', intent: 'tool-gateway-test' } });
  assert.equal(created.response.status, 201, JSON.stringify(created.json));
  return taskId;
}
async function propose(h, taskId, toolName = 'project-search', args = { projectId: 'p'.repeat(40), query: 'auth flow', limit: 5 }, idempotencyKey = `idemp_${toolName}_001`) {
  return request(h, '/v1/tools/propose', { taskId, toolName, arguments: args, idempotencyKey });
}
const readResult = () => ({ kind: 'project-search', projectId: 'p'.repeat(40), query: 'auth flow', count: 1, results: [{ path: 'src/auth.mjs', lineStart: 1, lineEnd: 2, snippet: 'validate token', score: 1, matchType: 'text', contentDigest: 'a'.repeat(64) }], executedAt: '2026-12-13T12:00:00.000Z' });
const saveArgs = { projectId: 'p'.repeat(40), path: 'NEXUS_Artifacts/phase4.md', content: '# Approved draft\n' };
const digestText = async text => Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))), byte => byte.toString(16).padStart(2, '0')).join('');
const saveResult = async () => ({ kind: 'project-draft-created', path: saveArgs.path, size: new TextEncoder().encode(saveArgs.content).byteLength, contentDigest: await digestText(saveArgs.content), createdAt: '2026-12-13T12:00:00.000Z', executedAt: '2026-12-13T12:00:01.000Z' });

function closeAfter(t, h) { t.after(() => h.close()); }

test('read-only proposal is journaled, independently validated, committed and idempotently replayed', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h);
  const proposed = await propose(h, taskId);
  assert.equal(proposed.response.status, 201, JSON.stringify(proposed.json));
  const op = proposed.json.operation;
  assert.equal(op.status, 'PENDING'); assert.equal(op.requiresApproval, false); assert.equal(op.checkpointVersion, 2);
  const started = await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  assert.equal(started.response.status, 200, JSON.stringify(started.json));
  const committed = await request(h, '/v1/tools/commit', { taskId, operationId: op.operationId, result: readResult() });
  assert.equal(committed.response.status, 201, JSON.stringify(committed.json));
  assert.equal(committed.json.operation.status, 'SUCCEEDED');
  const replayStart = await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  assert.equal(replayStart.json.replayed, true);
  assert.deepEqual(replayStart.json.result, readResult());
  const replayProposal = await propose(h, taskId);
  assert.equal(replayProposal.json.existing, true);
  assert.equal(replayProposal.json.operation.status, 'SUCCEEDED');
  const history = await request(h, `/v1/execution/events?taskId=${taskId}`);
  assert.equal(history.json.integrity.verified, true);
  assert.deepEqual(history.json.events.map(event => event.eventType), ['TASK_RECEIVED', 'CHECKPOINT_SAVED', 'TOOL_VALIDATED', 'TOOL_PROPOSED', 'OPERATION_STARTED', 'CHECKPOINT_SAVED', 'OPERATION_COMPLETED']);
});

test('rejects model-supplied identity claims, unknown operations and altered idempotency payloads', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h);
  const injected = await request(h, '/v1/tools/propose', { taskId, principal: 'admin', userId: 'root', toolName: 'project-list', arguments: {}, idempotencyKey: 'identity_claim_001' });
  assert.equal(injected.response.status, 400);
  const unknown = await propose(h, taskId, 'shell-exec', {}, 'unknown_tool_001');
  assert.equal(unknown.response.status, 403);
  const malformedOperationId = await request(h, '/v1/tools/propose', { taskId, operationId: '../invalid', toolName: 'project-list', arguments: {}, idempotencyKey: 'invalid_operation_id_001' });
  assert.equal(malformedOperationId.response.status, 400);
  const first = await propose(h, taskId);
  assert.equal(first.response.status, 201);
  const altered = await propose(h, taskId, 'project-search', { projectId: 'p'.repeat(40), query: 'different query' });
  assert.equal(altered.response.status, 409);
});

test('human approval binds HMAC to exact tool, arguments, principal, task and checkpoint and consumes once', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_write_task_001');
  const proposed = await propose(h, taskId, 'project-save-draft', saveArgs, 'write_operation_001');
  assert.equal(proposed.response.status, 201, JSON.stringify(proposed.json));
  const op = proposed.json.operation;
  const noApproval = await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  assert.equal(noApproval.response.status, 403);
  const altered = await request(h, '/v1/tools/approve', { taskId, operationId: op.operationId, arguments: { ...saveArgs, content: 'altered' }, checkpointVersion: op.checkpointVersion });
  assert.equal(altered.response.status, 409);
  const approved = await request(h, '/v1/tools/approve', { taskId, operationId: op.operationId, arguments: saveArgs, checkpointVersion: op.checkpointVersion });
  assert.equal(approved.response.status, 201, JSON.stringify(approved.json));
  assert.equal(approved.json.approval.status, 'issued');
  assert.equal('signature' in approved.json.approval, false);
  assert.equal('nonce' in approved.json.approval, false);
  const dbApproval = h.db.prepare('SELECT * FROM nexus_tool_approvals WHERE approval_id=?').get(approved.json.approval.approvalId);
  assert.equal(dbApproval.principal, 'primary'); assert.equal(dbApproval.user_id, null);
  assert.equal(dbApproval.nonce_hash.length, 64); assert.equal(dbApproval.signature_hmac.length, 64);
  const started = await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  assert.equal(started.response.status, 200, JSON.stringify(started.json));
  const duplicateStart = await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  assert.equal(duplicateStart.response.status, 409);
  const result = await saveResult();
  const commit = await request(h, '/v1/tools/commit', { taskId, operationId: op.operationId, result });
  assert.equal(commit.response.status, 201, JSON.stringify(commit.json));
  const events = await request(h, `/v1/execution/events?taskId=${taskId}`);
  assert.ok(events.json.events.some(event => event.eventType === 'APPROVAL_VERIFIED'));
});

test('rejects expired and tampered HMAC approvals and cross-task reuse', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_approval_task_001');
  const proposed = await propose(h, taskId, 'project-save-draft', saveArgs, 'write_operation_002');
  const op = proposed.json.operation;
  const approved = await request(h, '/v1/tools/approve', { taskId, operationId: op.operationId, arguments: saveArgs, checkpointVersion: op.checkpointVersion });
  assert.equal(approved.response.status, 201);
  const approvalId = approved.json.approval.approvalId;
  h.db.prepare("UPDATE nexus_tool_approvals SET expires_at=? WHERE approval_id=?").run(Date.now() - 1, approvalId);
  const expired = await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  assert.equal(expired.response.status, 403);

  const taskTwo = await task(h, 'phase4_approval_task_002');
  const proposedTwo = await propose(h, taskTwo, 'project-save-draft', saveArgs, 'write_operation_003');
  const opTwo = proposedTwo.json.operation;
  const approvedTwo = await request(h, '/v1/tools/approve', { taskId: taskTwo, operationId: opTwo.operationId, arguments: saveArgs, checkpointVersion: opTwo.checkpointVersion });
  assert.equal(approvedTwo.response.status, 201);
  const crossTask = await request(h, '/v1/tools/start', { taskId, operationId: opTwo.operationId });
  assert.equal(crossTask.response.status, 404);
  h.db.prepare("UPDATE nexus_tool_approvals SET signature_hmac='00' WHERE approval_id=?").run(approvedTwo.json.approval.approvalId);
  const tampered = await request(h, '/v1/tools/start', { taskId: taskTwo, operationId: opTwo.operationId });
  assert.equal(tampered.response.status, 403);
});

test('duplicate concurrent starts serialize to one active executor lease', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_concurrent_task_001');
  const proposed = await propose(h, taskId, 'project-list', {}, 'concurrent_list_001');
  const operationId = proposed.json.operation.operationId;
  const starts = await Promise.all([
    request(h, '/v1/tools/start', { taskId, operationId }),
    request(h, '/v1/tools/start', { taskId, operationId }),
  ]);
  assert.equal(starts.filter(item => item.response.ok).length, 1);
  assert.equal(starts.filter(item => item.response.status === 409).length, 1);
  const succeeded = await request(h, '/v1/tools/commit', { taskId, operationId, result: { kind: 'project-list', count: 0, projects: [], executedAt: '2026-12-13T12:00:00.000Z' } });
  assert.equal(succeeded.response.status, 201);
});

test('rejects malformed/oversized results and checkpoint drift without marking success', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_result_task_001');
  const proposed = await propose(h, taskId); const op = proposed.json.operation;
  await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  const malformed = await request(h, '/v1/tools/commit', { taskId, operationId: op.operationId, result: { ...readResult(), secret: true } });
  assert.equal(malformed.response.status, 400);
  const state = h.db.prepare('SELECT status FROM nexus_tool_operations WHERE operation_id=?').get(op.operationId);
  assert.equal(state.status, 'RUNNING');
  // A second prepared operation advances the task checkpoint and makes the original proposal unstartable.
  const driftTask = await task(h, 'phase4_drift_task_001');
  const proposal = await propose(h, driftTask);
  const op2 = proposal.json.operation;
  await request(h, '/v1/durable/tasks/operation/begin', { taskId: driftTask, operationKey: 'external.checkpoint.change', input: { source: 'test' }, snapshot: { phase: 'test' } });
  const drifted = await request(h, '/v1/tools/start', { taskId: driftTask, operationId: op2.operationId });
  assert.equal(drifted.response.status, 409);
});

test('uncertain local writes enter recovery-required and only matching readback can commit', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_recovery_task_001');
  const proposed = await propose(h, taskId, 'project-save-draft', saveArgs, 'write_recovery_001'); const op = proposed.json.operation;
  const approval = await request(h, '/v1/tools/approve', { taskId, operationId: op.operationId, arguments: saveArgs, checkpointVersion: op.checkpointVersion });
  assert.equal(approval.response.status, 201);
  await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  const uncertain = await request(h, '/v1/tools/reconcile', { taskId, operationId: op.operationId, confirmed: false });
  assert.equal(uncertain.json.status, 'RECOVERY_REQUIRED');
  const startAgain = await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  assert.equal(startAgain.response.status, 409);
  const mismatch = await request(h, '/v1/tools/reconcile', { taskId, operationId: op.operationId, confirmed: true, result: { ...(await saveResult()), contentDigest: '0'.repeat(64) } });
  assert.equal(mismatch.response.status, 409);
  const match = await request(h, '/v1/tools/reconcile', { taskId, operationId: op.operationId, confirmed: true, result: await saveResult() });
  assert.equal(match.response.status, 201, JSON.stringify(match.json));
  assert.equal(match.json.recovered, true);
});

test('read-only interrupted operations can be reconciled from a fresh independently validated read', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_read_recovery_001');
  const proposed = await propose(h, taskId); const op = proposed.json.operation;
  await request(h, '/v1/tools/start', { taskId, operationId: op.operationId });
  await request(h, '/v1/tools/reconcile', { taskId, operationId: op.operationId, confirmed: false });
  const recovered = await request(h, '/v1/tools/reconcile', { taskId, operationId: op.operationId, confirmed: true, result: readResult() });
  assert.equal(recovered.response.status, 201, JSON.stringify(recovered.json));
  assert.equal(recovered.json.recovered, true);
});

test('artifact records are persisted, signed, version-addressable and tampering is rejected', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_artifact_task_001');
  const artifact = { taskId, type: 'markdown', title: 'Generated report', content: '# Report\n\nReviewed.', contentFormat: 'text/markdown', checkpointVersion: 1, provenance: { source: 'agent_task_output', sourceRefs: [] } };
  const created = await request(h, '/v1/artifacts', artifact);
  assert.equal(created.response.status, 201, JSON.stringify(created.json));
  const artifactId = created.json.artifact.artifactId;
  const loaded = await request(h, `/v1/artifacts/${artifactId}`);
  assert.equal(loaded.response.status, 200); assert.equal(loaded.json.artifact.validationStatus, 'verified');
  const versionTwo = await request(h, `/v1/artifacts/${artifactId}/versions`, { ...artifact, title: 'Generated report revised', content: '# Report v2\n\nReviewed again.' });
  assert.equal(versionTwo.response.status, 201, JSON.stringify(versionTwo.json));
  assert.equal(versionTwo.json.artifact.version, 2);
  const originalVersion = await request(h, `/v1/artifacts/${artifactId}?version=1`);
  const latestVersion = await request(h, `/v1/artifacts/${artifactId}`);
  assert.equal(originalVersion.json.artifact.content, artifact.content);
  assert.equal(latestVersion.json.artifact.content, '# Report v2\n\nReviewed again.');
  const versionEvents = await request(h, `/v1/execution/events?taskId=${taskId}`);
  assert.equal(versionEvents.json.integrity.verified, true);
  assert.ok(versionEvents.json.events.some(event => event.eventType === 'ARTIFACT_CREATED'));
  assert.ok(versionEvents.json.events.some(event => event.eventType === 'ARTIFACT_VERSION_CREATED'));
  h.db.prepare("UPDATE nexus_artifacts SET content='tampered' WHERE artifact_id=? AND version=2").run(artifactId);
  const tampered = await request(h, `/v1/artifacts/${artifactId}`);
  assert.equal(tampered.response.status, 409);
  const listed = await request(h, `/v1/artifacts?taskId=${taskId}`);
  assert.equal(listed.response.status, 409);
});

test('expired execution leases become recoverable without repeating uncertain operations', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_recovery_task_001');
  const proposed = await propose(h, taskId, 'project-search', { projectId: 'p'.repeat(40), query: 'crash recovery', limit: 3 }, 'recoverable_read_001');
  const operationId = proposed.json.operation.operationId;
  const started = await request(h, '/v1/tools/start', { taskId, operationId });
  assert.equal(started.response.status, 200);
  h.db.prepare("UPDATE nexus_tool_operations SET lease_expires_at=?,updated_at=? WHERE task_id=? AND operation_id=?").run(Date.now() - 10, Date.now() - 70_000, taskId, operationId);
  const recoveredList = await request(h, '/v1/tools/recoverable');
  assert.equal(recoveredList.response.status, 200, JSON.stringify(recoveredList.json));
  assert.equal(recoveredList.json.operations.length, 1);
  assert.equal(recoveredList.json.operations[0].status, 'RECOVERY_REQUIRED');
  assert.equal(recoveredList.json.operations[0].arguments.query, 'crash recovery');
  assert.equal(recoveredList.json.operations[0].operationId, operationId);
  const eventCount = h.db.prepare("SELECT COUNT(*) AS count FROM nexus_execution_events WHERE task_id=? AND event_json LIKE '%OPERATION_RECOVERY_REQUIRED%'").get(taskId).count;
  const secondScan = await request(h, '/v1/tools/recoverable');
  assert.equal(secondScan.json.operations.length, 1);
  const secondEventCount = h.db.prepare("SELECT COUNT(*) AS count FROM nexus_execution_events WHERE task_id=? AND event_json LIKE '%OPERATION_RECOVERY_REQUIRED%'").get(taskId).count;
  assert.equal(secondEventCount, eventCount, 'repeated scans must not duplicate recovery events');
  assert.equal(h.db.prepare('SELECT status FROM nexus_tool_operations WHERE operation_id=?').get(operationId).status, 'RECOVERY_REQUIRED');
});

test('recoverable operation listing rejects tampered canonical arguments', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_recovery_tamper_001');
  const proposed = await propose(h, taskId, 'project-list', {}, 'recoverable_tamper_001');
  const operationId = proposed.json.operation.operationId;
  await request(h, '/v1/tools/start', { taskId, operationId });
  h.db.prepare("UPDATE nexus_tool_operations SET status='RECOVERY_REQUIRED',arguments_json=? WHERE operation_id=?").run('{"injected":true}', operationId);
  const scan = await request(h, '/v1/tools/recoverable');
  assert.equal(scan.response.status, 409);
  assert.equal(scan.json.error, 'TOOL_RECOVERY_RECORD_INTEGRITY_FAILED');
});

test('artifact list verifies signatures and rejects a modified event chain', async t => {
  const h = makeHarness(); closeAfter(t, h); const taskId = await task(h, 'phase4_event_task_001');
  const added = await request(h, '/v1/internal/execution/events', { taskId, event: { eventType: 'TASK_RECEIVED', status: 'pending', summary: 'Task received by the controlled workflow.' } });
  assert.equal(added.response.status, 201, JSON.stringify(added.json));
  const listed = await request(h, `/v1/execution/events?taskId=${taskId}`);
  assert.equal(listed.json.integrity.verified, true);
  h.db.prepare("UPDATE nexus_execution_events SET event_json='{}' WHERE task_id=? AND sequence=1").run(taskId);
  const tampered = await request(h, `/v1/execution/events?taskId=${taskId}`);
  assert.equal(tampered.response.status, 409);
});
