import test from 'node:test';
import assert from 'node:assert/strict';
import {
  createAgentRun, beginAgentStep, prepareStepForApproval, approveAgentStep
} from '../src/runtime/agent-runtime.mjs';
import { LOCAL_AGENT_TOOL_REGISTRY, createLocalAgentToolExecutor } from '../src/runtime/local-agent-tools.mjs';

const NOW = '2026-12-13T04:00:00.000Z';
const PROJECT_ID = 'project-0123456789abcdef0123456789abcdef0123456789';
const vault = {
  async listProjects() { return [{ id: PROJECT_ID, name: 'Demo', status: 'complete' }]; },
  async searchProject(projectId, query, limit) {
    return Array.from({ length: Math.min(limit, 2) }, (_, i) => ({
      path: `src/file-${i}.js`, lineStart: 4 + i, lineEnd: 7 + i,
      snippet: `Match for ${query} ${'x'.repeat(900)}`, score: 2.5 - i,
      matchType: 'phrase', contentDigest: 'a'.repeat(64)
    }));
  },
  async readTextFile(projectId, path, maxBytes) {
    return { path, size: 18, contentDigest: 'b'.repeat(64), text: 'Verified local source' .slice(0, maxBytes) };
  },
  async saveDraft(projectId, path, content) {
    return { path, size: new TextEncoder().encode(content).byteLength, contentDigest: 'c'.repeat(64), createdAt: NOW };
  }
};

function createRun(tool, args, id = 'agent-tool-test') {
  return createAgentRun({
    objective: 'Perform a bounded local project operation',
    successCriteria: 'The registered operation returns verified local evidence',
    budget: { maxSteps: 2, maxToolCalls: 2, maxElapsedMs: 60_000 },
    plan: [{ id: 'local-action', title: 'Run bounded local action', tool, arguments: args }]
  }, LOCAL_AGENT_TOOL_REGISTRY, { now: NOW, id });
}
function startRead(tool, args) {
  const run = createRun(tool, args);
  return beginAgentStep(run, 'local-action', LOCAL_AGENT_TOOL_REGISTRY, { grantedPermissions: ['project:read'], now: NOW }).envelope;
}
function startApprovedWrite(args) {
  let run = createRun('project-save-draft', args);
  run = prepareStepForApproval(run, 'local-action', LOCAL_AGENT_TOOL_REGISTRY, { now: NOW });
  run = approveAgentStep(run, 'local-action', { approved: true, reviewer: 'Device user', now: NOW });
  return beginAgentStep(run, 'local-action', LOCAL_AGENT_TOOL_REGISTRY, { grantedPermissions: ['project:write'], now: NOW }).envelope;
}

test('registered local tool surface is deliberately narrow', () => {
  assert.deepEqual(LOCAL_AGENT_TOOL_REGISTRY.map(tool => tool.name), ['project-list', 'project-search', 'project-read', 'project-save-draft']);
  assert.equal(LOCAL_AGENT_TOOL_REGISTRY.some(tool => /shell|network|delete|phone|browser/i.test(tool.name)), false);
  assert.throws(() => createLocalAgentToolExecutor({ vault: { listProjects() {} } }), /PROJECT_VAULT_TOOL_API_REQUIRED/);
});

test('project-list invokes only the read-only local vault bridge', async () => {
  const executor = createLocalAgentToolExecutor({ vault, now: () => new Date(NOW) });
  const result = await executor(startRead('project-list', {}));
  assert.equal(result.kind, 'project-list');
  assert.equal(result.count, 1);
  assert.equal(result.projects[0].id, PROJECT_ID);
  assert.equal(result.executedAt, NOW);
});

test('project-search enforces schema bounds and caps result count and snippet length', async () => {
  const executor = createLocalAgentToolExecutor({ vault, now: () => new Date(NOW) });
  const result = await executor(startRead('project-search', { projectId: PROJECT_ID, query: 'approval', limit: 5 }));
  assert.equal(result.results.length, 2);
  assert.ok(result.results.every(row => row.snippet.length <= 700));
  assert.throws(() => createRun('project-search', { projectId: PROJECT_ID, query: 'x'.repeat(121) }), /ARGUMENT_STRING_LENGTH/);
});

test('project-read uses the vault verified-read API and returns bounded text', async () => {
  const executor = createLocalAgentToolExecutor({ vault, now: () => new Date(NOW) });
  const result = await executor(startRead('project-read', { projectId: PROJECT_ID, path: 'README.md', maxBytes: 1024 }));
  assert.equal(result.text, 'Verified local source');
  assert.equal(result.contentDigest, 'b'.repeat(64));
});

test('write operation requires exact persisted approval and records a create-only result', async () => {
  const executor = createLocalAgentToolExecutor({ vault, now: () => new Date(NOW) });
  const args = { projectId: PROJECT_ID, path: 'NEXUS_Artifacts/review.md', content: '# Reviewed' };
  const envelope = startApprovedWrite(args);
  const result = await executor(envelope);
  assert.equal(result.kind, 'project-draft-created');
  assert.equal(result.path, args.path);
  assert.equal(result.contentDigest, 'c'.repeat(64));
});

test('approved draft executor forwards the durable gateway operation identity to the local write intent', async () => {
  let savedOperationId = null;
  const executor = createLocalAgentToolExecutor({ vault: { ...vault, async saveDraft(projectId, path, content, operationId) {
    savedOperationId = operationId;
    return vault.saveDraft(projectId, path, content);
  } }, now: () => new Date(NOW) });
  const operationId = 'gateway-operation-012345';
  const result = await executor(startApprovedWrite({ projectId: PROJECT_ID, path: 'NEXUS_Artifacts/review.md', content: '# Reviewed' }), { operationId });
  assert.equal(savedOperationId, operationId);
  assert.equal(result.kind, 'project-draft-created');
});

test('write executor rejects an envelope with missing or changed exact approval before touching the vault', async () => {
  let writes = 0;
  const executor = createLocalAgentToolExecutor({ vault: { ...vault, async saveDraft() { writes++; return vault.saveDraft(...arguments); } } });
  const args = { projectId: PROJECT_ID, path: 'NEXUS_Artifacts/review.md', content: 'approved content' };
  const missing = startApprovedWrite(args); delete missing.approval;
  await assert.rejects(executor(missing), /EXACT_APPROVAL_REQUIRED/);
  const changed = startApprovedWrite(args); changed.arguments.content = 'different content';
  await assert.rejects(executor(changed), /EXACT_APPROVAL_REQUIRED/);
  assert.equal(writes, 0);
});

test('executor rejects descriptor, permission, risk, and result-limit tampering', async () => {
  const executor = createLocalAgentToolExecutor({ vault });
  const envelope = startRead('project-list', {});
  const descriptor = structuredClone(envelope); descriptor.toolDescriptor = '{}';
  await assert.rejects(executor(descriptor), /DESCRIPTOR_MISMATCH/);
  const permission = structuredClone(envelope); permission.permission = 'admin:root';
  await assert.rejects(executor(permission), /POLICY_MISMATCH/);
  const risk = structuredClone(envelope); risk.risk = 'external_write';
  await assert.rejects(executor(risk), /POLICY_MISMATCH/);
  const limit = structuredClone(envelope); limit.resultMaxBytes = 0;
  await assert.rejects(executor(limit), /RESULT_LIMIT_INVALID/);
});

test('executor stops before and after a vault call when aborted', async () => {
  const controller = new AbortController(); controller.abort();
  const executor = createLocalAgentToolExecutor({ vault });
  await assert.rejects(executor(startRead('project-list', {}), { signal: controller.signal }), error => error.name === 'AbortError');
});

test('result payloads are bounded even when a vault adapter returns excessive data', async () => {
  const largeVault = { ...vault, async listProjects() { return [{ id: 'p', name: 'x'.repeat(20_000) }]; } };
  const executor = createLocalAgentToolExecutor({ vault: largeVault });
  await assert.rejects(executor(startRead('project-list', {})), /RESULT_TOO_LARGE/);
});
