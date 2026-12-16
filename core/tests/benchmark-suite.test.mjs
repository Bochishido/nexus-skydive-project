import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const suite = JSON.parse(await readFile(new URL('../benchmarks/nexus_microbench_0_3.json', import.meta.url), 'utf8'));

test('benchmark seed suite has a valid version and unique task IDs', () => {
  assert.equal(suite.suite_id, 'nexus-microbench');
  assert.equal(suite.suite_version, '0.3-seed');
  assert.equal(suite.status, 'task-design-only-not-model-evaluated');
  const ids = suite.tasks.map(task => task.task_id);
  assert.equal(ids.length, 16);
  assert.equal(new Set(ids).size, ids.length);
});

test('every benchmark task has a prompt, domain, risk and acceptance checks', () => {
  assert.ok(suite.tasks.every(task => typeof task.input === 'string' && task.input.length > 30));
  assert.ok(suite.tasks.every(task => typeof task.domain === 'string' && task.domain.length > 0));
  assert.ok(suite.tasks.every(task => typeof task.risk === 'string' && task.risk.length > 0));
  assert.ok(suite.tasks.every(task => Array.isArray(task.acceptance_checks) && task.acceptance_checks.length >= 3));
});

test('benchmark includes retrieval injection and citation-entailment test cases', () => {
  const ids = new Set(suite.tasks.map(task => task.task_id));
  assert.ok(ids.has('NB-009'));
  assert.ok(ids.has('NB-010'));
  assert.ok(ids.has('NB-011'));
  assert.ok(ids.has('NB-012'));
  assert.ok(ids.has('NB-013'));
  assert.ok(ids.has('NB-014'));
  assert.ok(ids.has('NB-015'));
  assert.ok(ids.has('NB-016'));
});
