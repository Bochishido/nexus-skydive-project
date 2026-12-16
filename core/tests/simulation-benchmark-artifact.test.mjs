import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { comparePolicies } from '../src/simulation/gridworld.mjs';

const artifact = JSON.parse(await readFile(new URL('../benchmarks/nexus-gridworld-0.9-detour-10-seeds.json', import.meta.url), 'utf8'));

test('checked-in GridWorld benchmark reproduces exactly from its documented scenario and seeds', () => {
  const { scenarioId, seedStart, seedEnd, maxSteps } = artifact.testConditions;
  const actual = comparePolicies({
    scenarioId,
    seeds: Array.from({ length: seedEnd - seedStart + 1 }, (_, index) => seedStart + index),
    maxSteps
  });
  assert.deepEqual(actual, artifact.benchmark);
});

test('benchmark artifact describes the information asymmetry and does not claim model learning', () => {
  assert.match(artifact.interpretation, /complete-map knowledge/);
  assert.match(artifact.interpretation, /not a trained-model benchmark/);
  assert.equal(artifact.benchmark.results.find(row => row.policyId === 'shortest_path').successRate, 1);
  assert.equal(artifact.benchmark.results.find(row => row.policyId === 'greedy').successRate, 0);
});
