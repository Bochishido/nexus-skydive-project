import test from 'node:test';
import assert from 'node:assert/strict';
import {
  beginAgentStep, completeAgentStep, createAgentRun, prepareStepForApproval, approveAgentStep
} from '../src/runtime/agent-runtime.mjs';
import { LOCAL_AGENT_TOOL_REGISTRY, createLocalAgentToolExecutor } from '../src/runtime/local-agent-tools.mjs';
import { createAgentRunRepository } from '../src/storage/agent-run-store.mjs';

const NOW = '2026-12-13T05:00:00.000Z';
const PROJECT_ID = 'project-0123456789abcdef0123456789abcdef0123456789';
function memoryBackend() {
  const rows = new Map();
  return {
    async get(id) { return rows.get(id) || null; },
    async getAll() { return [...rows.values()]; },
    async put(row) { rows.set(row.id, structuredClone(row)); },
    async delete(id) { rows.delete(id); }
  };
}
function makeRun(id, tool, args) {
  return createAgentRun({
    objective: 'Complete a bounded local Project Vault operation',
    successCriteria: 'The selected registered tool completes and its checkpoint is recoverable',
    budget: { maxSteps: 2, maxToolCalls: 2, maxElapsedMs: 60_000 },
    plan: [{ id: 'local-step', title: 'Run registered local operation', tool, arguments: args }]
  }, LOCAL_AGENT_TOOL_REGISTRY, { id, now: NOW });
}

 test('read-only local project search executes through Agent Runtime and survives checkpoint reload', async () => {
  const repository = createAgentRunRepository({ backend: memoryBackend(), locksImpl: null, now: () => new Date(NOW) });
  const vault = {
    async listProjects() { return [{ id: PROJECT_ID, name: 'NEXUS', fileCount: 4 }]; },
    async searchProject(projectId, query, limit) {
      assert.equal(projectId, PROJECT_ID); assert.equal(query, 'approval'); assert.equal(limit, 5);
      return [{ path: 'src/agent.js', lineStart: 10, lineEnd: 12, snippet: 'approval is required', score: 2.4, matchType: 'phrase', contentDigest: 'a'.repeat(64) }];
    },
    async readTextFile() { throw new Error('not used'); },
    async saveDraft() { throw new Error('write must not be used'); }
  };
  const executor = createLocalAgentToolExecutor({ vault, now: () => new Date(NOW) });
  let run = makeRun('nx27-local-search', 'project-search', { projectId: PROJECT_ID, query: 'approval', limit: 5 });
  await repository.save(run);
  const started = beginAgentStep(run, 'local-step', LOCAL_AGENT_TOOL_REGISTRY, { grantedPermissions: ['project:read'], now: NOW });
  run = started.run; await repository.save(run);
  const result = await executor(started.envelope);
  run = completeAgentStep(run, 'local-step', result, { now: NOW }); await repository.save(run);
  const restored = await repository.load(run.id);
  assert.equal(restored.status, 'ready_for_review');
  assert.equal(restored.steps[0].result.results[0].path, 'src/agent.js');
  assert.equal(restored.steps[0].result.results[0].contentDigest, 'a'.repeat(64));
});

test('create-only draft remains untouched until exact approval, then executes and persists evidence', async () => {
  const repository = createAgentRunRepository({ backend: memoryBackend(), locksImpl: null, now: () => new Date(NOW) });
  const saved = [];
  const vault = {
    async listProjects() { return []; }, async searchProject() { return []; }, async readTextFile() { throw new Error('not used'); },
    async saveDraft(projectId, path, content) {
      saved.push({ projectId, path, content });
      return { path, size: new TextEncoder().encode(content).byteLength, contentDigest: 'b'.repeat(64), createdAt: NOW };
    }
  };
  const executor = createLocalAgentToolExecutor({ vault, now: () => new Date(NOW) });
  const args = { projectId: PROJECT_ID, path: 'NEXUS_Artifacts/review.md', content: '# Reviewed findings' };
  let run = makeRun('nx27-local-write', 'project-save-draft', args);
  run = prepareStepForApproval(run, 'local-step', LOCAL_AGENT_TOOL_REGISTRY, { now: NOW });
  await repository.save(run);
  assert.equal(saved.length, 0, 'preparing a write must not touch the vault');
  run = approveAgentStep(run, 'local-step', { approved: true, reviewer: 'Current device user', now: NOW });
  await repository.save(run);
  const started = beginAgentStep(run, 'local-step', LOCAL_AGENT_TOOL_REGISTRY, { grantedPermissions: ['project:write'], now: NOW });
  run = started.run; await repository.save(run);
  const result = await executor(started.envelope);
  run = completeAgentStep(run, 'local-step', result, { now: NOW }); await repository.save(run);
  const restored = await repository.load(run.id);
  assert.equal(saved.length, 1);
  assert.deepEqual(saved[0], { ...args });
  assert.equal(restored.status, 'ready_for_review');
  assert.equal(restored.steps[0].result.kind, 'project-draft-created');
  assert.equal(restored.steps[0].result.contentDigest, 'b'.repeat(64));
});
