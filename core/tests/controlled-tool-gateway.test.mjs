import test from 'node:test';
import assert from 'node:assert/strict';
import { LOCAL_AGENT_TOOL_REGISTRY } from '../src/runtime/local-agent-tools.mjs';
import {
  CONTROLLED_TOOL_REGISTRY, rfc8785CanonicalJson, validateToolProposal, validateToolResult,
  validateArtifactInput, sanitizeStaticHtml, renderMarkdownToSafeHtml,
  buildStaticArtifactDocument, buildMarkdownArtifactDocument, validateExecutionEvent, validateTransparencyEnvelope,
} from '../src/gateway/controlled-tool-gateway.mjs';

const validSearch = { projectId: 'p'.repeat(40), query: 'auth flow', limit: 5 };
const validSave = { projectId: 'p'.repeat(40), path: 'NEXUS_Artifacts/review.md', content: '# Review\n\nChecked.' };

test('tool registry is an explicit immutable allowlist with strict schemas and policy metadata', () => {
  assert.deepEqual(Object.keys(CONTROLLED_TOOL_REGISTRY).sort(), [
    'computer-use-action', 'computer-use-observe', 'computer-use-session-close', 'computer-use-session-open',
    'project-list', 'project-read', 'project-save-draft', 'project-search',
  ]);
  for (const descriptor of Object.values(CONTROLLED_TOOL_REGISTRY)) {
    assert.equal(descriptor.inputSchema.additionalProperties, false);
    assert.equal(typeof descriptor.permission, 'string');
    assert.ok(descriptor.maxRequestBytes > 0 && descriptor.maxResultBytes > 0 && descriptor.timeoutMs > 0);
    assert.ok(descriptor.idempotency && descriptor.audit);
  }
  assert.equal(CONTROLLED_TOOL_REGISTRY['project-save-draft'].requiresApproval, true);
  assert.equal(CONTROLLED_TOOL_REGISTRY['project-search'].requiresApproval, false);
});

test('server gateway schemas remain aligned with the existing browser-local Project Vault tool registry', () => {
  const local = new Map(LOCAL_AGENT_TOOL_REGISTRY.map(tool => [tool.name, tool]));
  const projectTools = Object.entries(CONTROLLED_TOOL_REGISTRY).filter(([name]) => name.startsWith('project-'));
  assert.deepEqual([...local.keys()].sort(), projectTools.map(([name]) => name).sort());
  for (const [name, descriptor] of projectTools) {
    const existing = local.get(name);
    assert.deepEqual(descriptor.inputSchema, existing.inputSchema, `${name} argument schema drift`);
    assert.equal(descriptor.permission, existing.permission);
    assert.equal(descriptor.requiresApproval, existing.requiresApproval === true);
    assert.equal(descriptor.maxResultBytes, existing.maxResultBytes);
    assert.equal(descriptor.classification, existing.risk);
  }
});

test('computer-use tools are separately scoped, audited and strict about unsafe action payloads', () => {
  const tools = CONTROLLED_TOOL_REGISTRY;
  assert.equal(tools['computer-use-session-open'].permission, 'computer:session:open');
  assert.equal(tools['computer-use-session-open'].requiresApproval, true);
  assert.equal(tools['computer-use-action'].permission, 'computer:control');
  assert.equal(tools['computer-use-action'].requiresApproval, true);
  assert.equal(tools['computer-use-observe'].requiresApproval, false);
  assert.equal(tools['computer-use-session-close'].requiresApproval, false);

  const openArgs = { surface: 'browser', allowlist: ['https://example.com'], scope: 'Inspect the signed-in customer portal only.', maxActions: 5, maxDurationMs: 60_000 };
  assert.equal(validateToolProposal('computer-use-session-open', openArgs).ok, true);
  assert.equal(validateToolProposal('computer-use-session-open', { ...openArgs, allowlist: ['http://example.com'] }).ok, false);
  assert.equal(validateToolProposal('computer-use-session-open', { ...openArgs, allowlist: ['https://example.com/path'] }).ok, false);
  assert.equal(validateToolProposal('computer-use-session-open', { ...openArgs, unexpected: true }).ok, false);

  const observeArgs = { sessionId: 'session_12345678' };
  assert.equal(validateToolProposal('computer-use-observe', observeArgs).ok, true);
  const action = { sessionId: 'session_12345678', action: { idempotencyKey: 'computer_click_001', observationSequence: 2, type: 'click', targetId: 'node-123' } };
  assert.equal(validateToolProposal('computer-use-action', action).ok, true);
  assert.equal(validateToolProposal('computer-use-action', { ...action, action: { ...action.action, text: 'credential injection' } }).ok, false);
  assert.equal(validateToolProposal('computer-use-action', { ...action, action: { ...action.action, type: 'type', text: 'password' } }).ok, false);
  assert.equal(validateToolProposal('computer-use-action', { ...action, action: { ...action.action, idempotencyKey: 'x'.repeat(101) } }).ok, false);

  const openResult = { sessionId: 'session_12345678', surface: 'browser', status: 'active', expiresAt: Date.now() + 60_000, checkpointSequence: 1, observationSequence: 1, targetIds: ['node-123'] };
  assert.equal(validateToolResult('computer-use-session-open', openResult).ok, true);
  assert.equal(validateToolResult('computer-use-session-open', { ...openResult, screenshot: 'base64-data' }).ok, false);
  const actionResult = { sessionId: 'session_12345678', status: 'completed', actionType: 'click', observationSequence: 3, driver: 'playwright', verified: true, stateChanged: true, evidenceDigest: 'a'.repeat(64), checkpointSequence: 4, targetIds: ['node-123'] };
  assert.equal(validateToolResult('computer-use-action', actionResult).ok, true);
  assert.equal(validateToolResult('computer-use-action', { ...actionResult, pageText: 'sensitive' }).ok, false);
});

test('RFC 8785 canonicalization sorts keys and normalizes negative zero', () => {
  assert.equal(rfc8785CanonicalJson({ z: 1, a: { d: 2, c: 3 }, n: -0 }), '{"a":{"c":3,"d":2},"n":0,"z":1}');
  assert.throws(() => rfc8785CanonicalJson({ x: Number.NaN }), /NON_FINITE/);
  assert.throws(() => rfc8785CanonicalJson('\uD800'), /INVALID_UNICODE/);
  const cycle = {}; cycle.self = cycle;
  assert.throws(() => rfc8785CanonicalJson(cycle), /CYCLE/);
});

test('rejects unknown and unregistered tools', () => {
  assert.equal(validateToolProposal('shell-exec', {}).code, 'TOOL_NOT_REGISTERED');
  assert.equal(validateToolProposal('unregistered-tool', {}).ok, false);
});

test('rejects extra, missing, wrong-type and malformed nested arguments', () => {
  assert.equal(validateToolProposal('project-search', { ...validSearch, shell: true }).code, 'INVALID_TOOL_ARGUMENTS');
  assert.equal(validateToolProposal('project-search', { projectId: 'p'.repeat(40) }).ok, false);
  assert.equal(validateToolProposal('project-search', { ...validSearch, limit: '5' }).ok, false);
  assert.equal(validateToolProposal('project-search', { ...validSearch, filter: { nested: true } }).ok, false);
  assert.equal(validateToolProposal('project-read', { projectId: 'p'.repeat(40), path: 'x.js', nested: { extra: true } }).ok, false);
});

test('rejects oversized requests and unsafe save paths before approval can be issued', () => {
  const long = { ...validSave, content: 'x'.repeat(180_001) };
  assert.equal(validateToolProposal('project-save-draft', long).ok, false);
  for (const path of [
    '../private.md', 'NEXUS_Artifacts/../private.md', 'NEXUS_Artifacts//empty.md',
    'NEXUS_Artifacts/./draft.md', 'NEXUS_Artifacts\\..\\private.md',
    'NEXUS_Artifacts/folder/../../private.md', 'NEXUS_Artifacts/name. ',
    'NEXUS_Artifacts/name.\u0000md',
  ]) {
    assert.equal(validateToolProposal('project-save-draft', { ...validSave, path }).ok, false, path);
  }
  assert.equal(validateToolProposal('project-save-draft', validSave).ok, true);
});

test('independently validates tool results and rejects invalid/oversized data', () => {
  const digest = 'a'.repeat(64);
  const readResult = { kind: 'project-read', projectId: 'p'.repeat(40), path: 'README.md', size: 5, contentDigest: digest, text: 'hello', executedAt: '2026-12-13T00:00:00.000Z' };
  assert.equal(validateToolResult('project-read', readResult).ok, true);
  assert.equal(validateToolResult('project-read', { ...readResult, isAdmin: true }).ok, false);
  assert.equal(validateToolResult('project-read', { ...readResult, contentDigest: 'no' }).ok, false);
  assert.equal(validateToolResult('project-read', { ...readResult, text: 'x'.repeat(13_000) }).ok, false);
  assert.equal(validateToolResult('unknown', readResult).ok, false);
});

test('validates artifact metadata strictly and enforces version, provenance and size', () => {
  const artifact = { taskId: 'task_001', type: 'markdown', title: 'Release notes', content: '# Release\n\nDone.', contentFormat: 'text/markdown', checkpointVersion: 2, provenance: { source: 'user_created', sourceRefs: [] } };
  assert.equal(validateArtifactInput(artifact).ok, true);
  assert.equal(validateArtifactInput({ ...artifact, additional: true }).ok, false);
  assert.equal(validateArtifactInput({ ...artifact, checkpointVersion: 0 }).ok, false);
  assert.equal(validateArtifactInput({ ...artifact, contentFormat: 'text/html' }).ok, false);
  assert.equal(validateArtifactInput({ ...artifact, provenance: { source: 'user_created', hidden: true } }).ok, false);
  assert.equal(validateArtifactInput({ ...artifact, content: 'x'.repeat(132_000) }).ok, false);
});

test('HTML sanitizer strips script, event handlers, inline CSS, dangerous URLs, frames and external resources', () => {
  const source = `<h1 onclick="alert(1)">Report</h1><script>parent.postMessage('x','*')</script><img src="https://evil.invalid/x" onerror="alert(2)"><a href="javascript:alert(3)" target="_top">go</a><iframe src="https://evil.invalid"></iframe><p style="background:url(https://evil.invalid)">Safe text</p>`;
  const safe = sanitizeStaticHtml(source);
  assert.match(safe, /<h1>Report<\/h1>/);
  assert.match(safe, /Safe text/);
  assert.doesNotMatch(safe, /script|onclick|onerror|javascript:|iframe|style=|https:\/\/evil/i);
  const document = buildStaticArtifactDocument(source);
  assert.match(document, /script-src 'none'/);
  assert.match(document, /connect-src 'none'/);
  assert.match(document, /default-src 'none'/);
  assert.doesNotMatch(document, /parent\.postMessage|https:\/\/evil/i);
  assert.throws(() => sanitizeStaticHtml('x'.repeat(132_000)), /CONTENT_LIMIT/);
});

test('malformed HTML is rendered as inert safe markup and does not create executable attributes', () => {
  const safe = sanitizeStaticHtml('<p><b>broken</p><img src=x onerror=alert(1)><unknown data-x=1>text</unknown><');
  assert.match(safe, /broken/);
  assert.match(safe, /text/);
  assert.doesNotMatch(safe, /onerror|src=|data-x|<unknown/);
});

test('Markdown renderer escapes HTML and emits a restricted semantic subset', () => {
  const safe = renderMarkdownToSafeHtml('# Title\n\n**bold** and `code`\n\n<script>alert(1)</script>\n\n- item');
  assert.match(safe, /<h1>Title<\/h1>/);
  assert.match(safe, /<strong>bold<\/strong>/);
  assert.match(safe, /<code>code<\/code>/);
  assert.match(safe, /&lt;script&gt;/);
  assert.doesNotMatch(safe, /<script>/);
  assert.match(buildMarkdownArtifactDocument('# Safe'), /script-src 'none'/);
});

test('execution event schema rejects malformed fields and secret-bearing summaries', () => {
  const event = { eventType: 'OPERATION_COMPLETED', status: 'succeeded', summary: 'project-read result passed validation.', operationId: 'op_123', toolName: 'project-read', checkpointVersion: 3, metadata: { resultBytes: 120 } };
  assert.equal(validateExecutionEvent(event).ok, true);
  assert.equal(validateExecutionEvent({ ...event, surprise: true }).ok, false);
  assert.equal(validateExecutionEvent({ ...event, summary: 'access token: abcdefghijklmnop' }).ok, false);
  assert.equal(validateExecutionEvent({ ...event, eventType: 'MODEL_PRIVATE_REASONING' }).ok, false);
  assert.equal(validateExecutionEvent({ ...event, status: 'complete-before-confirmation' }).ok, false);
});


test('transparency envelope accepts safe event summaries and exact artifact references but rejects chain-of-thought and fabricated results', () => {
  const event = { eventType:'OPERATION_COMPLETED', status:'succeeded', summary:'The project-read output passed validation.', operationId:'op_123', toolName:'project-read', checkpointVersion:3 };
  const valid = { thought_summary:'NEXUS read the selected file through the registered tool and verified its digest.', decision_summary:'The file matched its stored SHA-256.', execution_trace:[event], checkpoint_events:[{eventType:'CHECKPOINT_SAVED',status:'committed',summary:'Saved the after-operation checkpoint.',checkpointVersion:4}], tool_proposals:[], tool_results:[{operationId:'op_123',toolName:'project-read',status:'SUCCEEDED',resultDigest:'a'.repeat(64),checkpointVersion:4}], artifact_references:[{artifactId:'artifact_123',title:'Reviewed report',type:'markdown',version:1,digest:'b'.repeat(64),validationStatus:'verified'}], final_answer:'The verified read is ready for review.' };
  assert.equal(validateTransparencyEnvelope(valid).ok,true);
  assert.equal(validateTransparencyEnvelope({...valid,chain_of_thought:'hidden reasoning'}).ok,false);
  assert.equal(validateTransparencyEnvelope({...valid,thought_summary:'Bearer abcdefghijklmnop'}).ok,false);
  assert.equal(validateTransparencyEnvelope({...valid,tool_results:[{...valid.tool_results[0],status:'completed-before-commit'}]}).ok,false);
  assert.equal(validateTransparencyEnvelope({...valid,artifact_references:[{...valid.artifact_references[0],validationStatus:'unverified'}]}).ok,false);
});