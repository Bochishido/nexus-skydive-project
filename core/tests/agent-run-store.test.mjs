import test from 'node:test';
import assert from 'node:assert/strict';
import { createAgentRun, beginAgentStep, validateAgentRun, nextAgentStep } from '../src/runtime/agent-runtime.mjs';
import { createAgentRunRepository } from '../src/storage/agent-run-store.mjs';
import { LOCAL_AGENT_TOOL_REGISTRY } from '../src/runtime/local-agent-tools.mjs';

const baseNow = Date.parse('2026-12-13T05:00:00.000Z');
function runAt(offset, id = `store-test-${offset}`) {
  return createAgentRun({
    objective: 'Persist a bounded local project operation',
    successCriteria: 'Checkpoint survives serialization and is validated on load',
    plan: [{ id: 'list-projects', title: 'List local projects', tool: 'project-list', arguments: {} }],
    budget: { maxSteps: 2, maxToolCalls: 2, maxElapsedMs: 120_000 }
  }, LOCAL_AGENT_TOOL_REGISTRY, { now: new Date(baseNow + offset).toISOString(), id });
}
function memoryBackend() {
  const rows = new Map();
  return {
    rows,
    async get(id) { return rows.has(id) ? structuredClone(rows.get(id)) : null; },
    async getAll() { return [...rows.values()].map(row => structuredClone(row)); },
    async put(record) { rows.set(record.id, structuredClone(record)); },
    async delete(id) { rows.delete(id); }
  };
}

test('agent run repository saves, loads and lists only validated checkpoints', async () => {
  const backend = memoryBackend();
  const repo = createAgentRunRepository({ backend, now: () => new Date(baseNow + 10), limit: 5 });
  const run = runAt(0);
  await repo.save(run);
  assert.deepEqual(await repo.load(run.id), run);
  assert.equal((await repo.list()).length, 1);
  const corrupt = structuredClone(run); corrupt.objective = 'tampered but old checksum';
  await backend.put({ id: 'corrupt', updatedAt: corrupt.updatedAt, run: corrupt });
  assert.equal(await repo.load('corrupt'), null);
  assert.equal((await repo.list()).length, 1);
});

test('agent run repository prunes old records to its configured bound', async () => {
  const backend = memoryBackend();
  const repo = createAgentRunRepository({ backend, limit: 2 });
  await repo.save(runAt(0));
  await repo.save(runAt(1));
  await repo.save(runAt(2));
  const listed = await repo.list();
  assert.equal(listed.length, 2);
  assert.equal(listed[0].id, 'store-test-2');
  assert.equal(listed[1].id, 'store-test-1');
  assert.equal(await repo.load('store-test-0'), null);
});

test('recovery marks an in-flight step interrupted and never makes it runnable again', async () => {
  const backend = memoryBackend();
  const repo = createAgentRunRepository({ backend, now: () => new Date(baseNow + 5_000) });
  const planned = runAt(0, 'store-recovery-test');
  const started = beginAgentStep(planned, 'list-projects', LOCAL_AGENT_TOOL_REGISTRY, {
    grantedPermissions: ['project:read'], now: new Date(baseNow + 1_000).toISOString()
  }).run;
  await repo.save(started);
  const recovered = await repo.recover();
  assert.equal(recovered.length, 1);
  assert.equal(recovered[0].status, 'interrupted');
  assert.equal(recovered[0].steps[0].status, 'interrupted');
  assert.equal(nextAgentStep(recovered[0]), null);
  assert.equal((await repo.load(started.id)).status, 'interrupted');
});

test('recovery leaves a pending approval waiting for the user and does not execute it', async () => {
  const backend = memoryBackend();
  const repo = createAgentRunRepository({ backend });
  const run = runAt(0);
  await repo.save(run);
  assert.deepEqual(await repo.recover(), []);
  const stillPlanned = await repo.load(run.id);
  assert.equal(validateAgentRun(stillPlanned), true);
  assert.equal(stillPlanned.status, 'planned');
  assert.equal(stillPlanned.toolCallsUsed, 0);
});

test('invalid repository limits are rejected', () => {
  assert.throws(() => createAgentRunRepository({ backend: memoryBackend(), limit: 0 }), /INVALID_AGENT_STORE_LIMIT/);
  assert.throws(() => createAgentRunRepository({ backend: memoryBackend(), limit: 101 }), /INVALID_AGENT_STORE_LIMIT/);
});
