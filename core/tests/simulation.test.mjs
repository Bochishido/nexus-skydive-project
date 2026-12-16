import test from 'node:test';
import assert from 'node:assert/strict';
import {
  ACTIONS, POLICIES, SCENARIOS, SIMULATION_SCHEMA,
  createGridWorld, validateGridWorld, observeGridWorld, stepGridWorld,
  findShortestPath, chooseSimulationAction, runEpisode, comparePolicies
} from '../src/simulation/gridworld.mjs';

test('Core 0.9 simulator exposes only known deterministic scenarios, actions and policies', () => {
  assert.deepEqual(Object.keys(SCENARIOS).sort(), ['detour-maze', 'open-field', 'starter-maze']);
  assert.deepEqual(ACTIONS, ['north', 'east', 'south', 'west', 'wait']);
  assert.deepEqual(POLICIES, ['shortest_path', 'greedy', 'random']);
});

test('world creation validates budgets and produces a versioned initial state', () => {
  const state = createGridWorld({ seed: 17 });
  assert.equal(state.schema, SIMULATION_SCHEMA);
  assert.equal(state.status, 'running');
  assert.deepEqual(state.position, { x: 0, y: 0 });
  assert.equal(validateGridWorld(state), true);
  assert.throws(() => createGridWorld({ seed: -1 }), /INVALID_SEED/);
  assert.throws(() => createGridWorld({ maxSteps: 201 }), /INVALID_STEP_BUDGET/);
  assert.throws(() => createGridWorld({ energyBudget: 0 }), /INVALID_ENERGY_BUDGET/);
});


test('saved-world validation rejects tampered maps, energy, status and event history', () => {
  const base = createGridWorld({ scenarioId: 'detour-maze', energyBudget: 30, maxSteps: 40 });
  const alteredMap = structuredClone(base);
  alteredMap.walls.pop();
  assert.throws(() => validateGridWorld(alteredMap), /INVALID_WALL_MAP/);

  const alteredEnergy = structuredClone(base);
  alteredEnergy.energy -= 1;
  assert.throws(() => validateGridWorld(alteredEnergy), /INVALID_ENERGY/);

  const alteredStatus = structuredClone(base);
  alteredStatus.status = 'success';
  assert.throws(() => validateGridWorld(alteredStatus), /INCONSISTENT_SUCCESS_STATE/);

  const oneStep = stepGridWorld(base, 'south').state;
  const alteredEvent = structuredClone(oneStep);
  alteredEvent.events[0].step = 9;
  assert.throws(() => validateGridWorld(alteredEvent), /INVALID_EVENT_HISTORY/);
  assert.equal(validateGridWorld(oneStep), true);
});

test('event history remains valid after the rolling 100-event window advances', () => {
  let state = createGridWorld({ scenarioId: 'open-field', energyBudget: 150, maxSteps: 150 });
  for (let i = 0; i < 105; i += 1) state = stepGridWorld(state, 'wait').state;
  assert.equal(state.events.length, 100);
  assert.equal(state.visited.length, 106);
  assert.equal(validateGridWorld(state), true);
});

test('observation is bounded by sensor radius and does not expose arbitrary actions', () => {
  const state = createGridWorld({ scenarioId: 'detour-maze' });
  const local = observeGridWorld(state, { radius: 1 });
  assert.equal(local.sensorRadius, 1);
  assert.ok(local.visibleWalls.every(point => Math.abs(point.x) + Math.abs(point.y) <= 1));
  assert.equal('filesystem' in local, false);
  assert.throws(() => observeGridWorld(state, { radius: 8 }), /INVALID_SENSOR_RADIUS/);
});

test('step is immutable, consumes energy and records a deterministic event', () => {
  const before = createGridWorld();
  const { state: after, event } = stepGridWorld(before, 'south');
  assert.deepEqual(before.position, { x: 0, y: 0 });
  assert.deepEqual(after.position, { x: 0, y: 1 });
  assert.equal(after.energy, before.energy - 1);
  assert.equal(event.step, 1);
  assert.equal(after.events.length, 1);
});

test('wall and boundary collisions are recorded without moving through obstacles', () => {
  const initial = createGridWorld();
  const boundary = stepGridWorld(initial, 'north');
  assert.equal(boundary.event.collision, true);
  assert.deepEqual(boundary.state.position, initial.position);
  const nearWall = stepGridWorld(boundary.state, 'east');
  const next = stepGridWorld(nearWall.state, 'north');
  assert.equal(next.event.collision, true);
});

test('invalid actions and actions after terminal state are rejected', () => {
  const state = createGridWorld();
  assert.throws(() => stepGridWorld(state, 'launch_shell'), /ACTION_NOT_ALLOWED/);
  let current = state;
  for (const action of findShortestPath(current)) current = stepGridWorld(current, action).state;
  assert.equal(current.status, 'success');
  assert.throws(() => stepGridWorld(current, 'wait'), /SIMULATION_ALREADY_TERMINAL/);
});

test('shortest path solves each included scenario within the deterministic budget', () => {
  for (const scenarioId of Object.keys(SCENARIOS)) {
    const episode = runEpisode({ scenarioId, policyId: 'shortest_path', seed: 123 });
    assert.equal(episode.success, true, scenarioId);
    assert.ok(episode.steps <= 40);
    assert.equal(episode.collisions, 0);
  }
});

test('detour scenario separates a globally planned baseline from a greedy local baseline', () => {
  const result = comparePolicies({ scenarioId: 'detour-maze', seeds: [1, 2, 3, 4, 5] });
  const shortest = result.results.find(row => row.policyId === 'shortest_path');
  const greedy = result.results.find(row => row.policyId === 'greedy');
  assert.equal(shortest.successRate, 1);
  assert.equal(greedy.successRate, 0);
  assert.ok(shortest.meanSteps < greedy.meanSteps);
});

test('random policy is reproducible for a fixed scenario and seed', () => {
  const a = runEpisode({ scenarioId: 'starter-maze', seed: 987, policyId: 'random' });
  const b = runEpisode({ scenarioId: 'starter-maze', seed: 987, policyId: 'random' });
  assert.deepEqual(a, b);
});

test('benchmark aggregates success, steps, reward, collisions and energy', () => {
  const result = comparePolicies({ scenarioId: 'open-field', seeds: [3, 4, 5] });
  assert.equal(result.schema, 'nexus-simulation-benchmark-0.9');
  assert.equal(result.results.length, 3);
  for (const row of result.results) {
    assert.equal(row.episodes, 3);
    assert.equal(row.runs.length, 3);
    assert.ok(row.successRate >= 0 && row.successRate <= 1);
    assert.ok(Number.isFinite(row.meanReward));
    assert.ok(Number.isFinite(row.meanEnergyUsed));
  }
});

test('benchmark rejects oversized seed sets and unknown policies', () => {
  assert.throws(() => comparePolicies({ seeds: Array.from({ length: 101 }, (_, i) => i) }), /INVALID_SEED_SET/);
  assert.throws(() => comparePolicies({ policies: ['arbitrary-code'] }), /INVALID_POLICY_SET/);
});
