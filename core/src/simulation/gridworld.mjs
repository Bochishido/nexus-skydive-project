/**
 * NEXUS Core 0.9 — deterministic GridWorld simulation.
 * This module has no network, filesystem, browser or arbitrary-code access.
 * Actions affect only an immutable in-memory simulation state.
 */

export const SIMULATION_SCHEMA = 'nexus-gridworld-0.9';
export const ACTIONS = Object.freeze(['north', 'east', 'south', 'west', 'wait']);
export const POLICIES = Object.freeze(['shortest_path', 'greedy', 'random']);
export const SCENARIOS = Object.freeze({
  'starter-maze': Object.freeze({
    id: 'starter-maze',
    title: 'Starter maze',
    width: 7,
    height: 7,
    start: Object.freeze({ x: 0, y: 0 }),
    goal: Object.freeze({ x: 6, y: 6 }),
    walls: Object.freeze([
      [1, 0], [1, 1], [1, 2], [1, 3], [1, 5], [1, 6],
      [2, 3], [3, 3], [4, 3], [5, 3],
      [3, 5], [4, 5], [5, 5]
    ]),
    hazards: Object.freeze([[4, 1], [5, 1]]),
    description: 'Navigate around walls. Two hazard cells reduce the score.'
  }),
  'detour-maze': Object.freeze({
    id: 'detour-maze',
    title: 'Detour maze',
    width: 7,
    height: 7,
    start: Object.freeze({ x: 0, y: 0 }),
    goal: Object.freeze({ x: 6, y: 0 }),
    walls: Object.freeze([[3, 0], [3, 1], [3, 2], [3, 3], [3, 4], [3, 5]]),
    hazards: Object.freeze([[1, 5], [5, 5]]),
    description: 'The shortest route requires moving away from the goal before moving toward it.'
  }),
  'open-field': Object.freeze({
    id: 'open-field',
    title: 'Open field',
    width: 7,
    height: 7,
    start: Object.freeze({ x: 0, y: 0 }),
    goal: Object.freeze({ x: 6, y: 6 }),
    walls: Object.freeze([[2, 1], [2, 2], [2, 3], [4, 3], [4, 4]]),
    hazards: Object.freeze([[3, 3], [5, 4]]),
    description: 'A more open route with a few obstacles and hazards.'
  })
});

const DELTAS = Object.freeze({
  north: Object.freeze({ x: 0, y: -1 }),
  east: Object.freeze({ x: 1, y: 0 }),
  south: Object.freeze({ x: 0, y: 1 }),
  west: Object.freeze({ x: -1, y: 0 }),
  wait: Object.freeze({ x: 0, y: 0 })
});

const keyOf = ({ x, y }) => `${x},${y}`;
const manhattan = (a, b) => Math.abs(a.x - b.x) + Math.abs(a.y - b.y);
const isInteger = value => Number.isInteger(value);

export function getScenario(scenarioId = 'starter-maze') {
  const scenario = SCENARIOS[scenarioId];
  if (!scenario) throw new Error('UNKNOWN_SCENARIO');
  return scenario;
}

export function createGridWorld({ scenarioId = 'starter-maze', seed = 1, maxSteps = 48, energyBudget = 48 } = {}) {
  const scenario = getScenario(scenarioId);
  if (!Number.isInteger(seed) || seed < 0 || seed > 0xffffffff) throw new Error('INVALID_SEED');
  if (!Number.isInteger(maxSteps) || maxSteps < 1 || maxSteps > 200) throw new Error('INVALID_STEP_BUDGET');
  if (!Number.isInteger(energyBudget) || energyBudget < 1 || energyBudget > 200) throw new Error('INVALID_ENERGY_BUDGET');
  return {
    schema: SIMULATION_SCHEMA,
    scenarioId,
    seed,
    width: scenario.width,
    height: scenario.height,
    start: { ...scenario.start },
    goal: { ...scenario.goal },
    walls: scenario.walls.map(([x, y]) => ({ x, y })),
    hazards: scenario.hazards.map(([x, y]) => ({ x, y })),
    position: { ...scenario.start },
    stepCount: 0,
    energy: energyBudget,
    maxEnergy: energyBudget,
    maxSteps,
    rewardTotal: 0,
    collisions: 0,
    hazardVisits: 0,
    visited: [{ ...scenario.start }],
    events: [],
    status: 'running'
  };
}

export function validateGridWorld(state) {
  if (!state || state.schema !== SIMULATION_SCHEMA) throw new Error('INVALID_SIMULATION_SCHEMA');
  const scenario = getScenario(state.scenarioId);
  if (state.width !== scenario.width || state.height !== scenario.height) throw new Error('SCENARIO_DIMENSION_MISMATCH');
  const validPoint = point => point && Number.isInteger(point.x) && Number.isInteger(point.y)
    && point.x >= 0 && point.y >= 0 && point.x < state.width && point.y < state.height;
  if (!validPoint(state.start) || !validPoint(state.goal) || !validPoint(state.position)) throw new Error('INVALID_POSITION');
  if (keyOf(state.start) !== keyOf(scenario.start) || keyOf(state.goal) !== keyOf(scenario.goal)) throw new Error('SCENARIO_ENDPOINT_MISMATCH');
  if (!Number.isInteger(state.seed) || state.seed < 0 || state.seed > 0xffffffff) throw new Error('INVALID_SEED');
  if (!Number.isInteger(state.maxSteps) || state.maxSteps < 1 || state.maxSteps > 200) throw new Error('INVALID_STEP_BUDGET');
  if (!Number.isInteger(state.maxEnergy) || state.maxEnergy < 1 || state.maxEnergy > 200) throw new Error('INVALID_ENERGY_BUDGET');
  if (!Number.isInteger(state.stepCount) || state.stepCount < 0 || state.stepCount > state.maxSteps) throw new Error('INVALID_STEP_COUNT');
  if (!Number.isInteger(state.energy) || state.energy < 0 || state.energy > state.maxEnergy || state.energy !== state.maxEnergy - state.stepCount) throw new Error('INVALID_ENERGY');
  if (!Number.isFinite(state.rewardTotal) || Math.abs(state.rewardTotal) > 5000) throw new Error('INVALID_REWARD');
  if (!Number.isInteger(state.collisions) || state.collisions < 0 || state.collisions > state.stepCount) throw new Error('INVALID_COLLISION_COUNT');
  if (!Number.isInteger(state.hazardVisits) || state.hazardVisits < 0 || state.hazardVisits > state.stepCount) throw new Error('INVALID_HAZARD_COUNT');
  if (!['running', 'success', 'energy_depleted', 'time_limit'].includes(state.status)) throw new Error('INVALID_SIMULATION_STATUS');

  const exactMap = (points, expected, code) => {
    if (!Array.isArray(points) || points.length !== expected.length || points.some(point => !validPoint(point))) throw new Error(code);
    const actualKeys = points.map(keyOf);
    const expectedKeys = expected.map(([x, y]) => `${x},${y}`);
    if (new Set(actualKeys).size !== actualKeys.length || actualKeys.sort().join('|') !== expectedKeys.sort().join('|')) throw new Error(code);
  };
  exactMap(state.walls, scenario.walls, 'INVALID_WALL_MAP');
  exactMap(state.hazards, scenario.hazards, 'INVALID_HAZARD_MAP');
  const wallKeys = new Set(state.walls.map(keyOf));
  const hazardKeys = new Set(state.hazards.map(keyOf));
  if (wallKeys.has(keyOf(state.start)) || wallKeys.has(keyOf(state.goal)) || wallKeys.has(keyOf(state.position))) throw new Error('POSITION_INSIDE_WALL');
  if (hazardKeys.has(keyOf(state.start)) || hazardKeys.has(keyOf(state.goal))) throw new Error('INVALID_HAZARD_MAP');

  const atGoal = keyOf(state.position) === keyOf(state.goal);
  if (state.status === 'success' && !atGoal) throw new Error('INCONSISTENT_SUCCESS_STATE');
  if (state.status === 'energy_depleted' && state.energy !== 0) throw new Error('INCONSISTENT_ENERGY_TERMINAL');
  if (state.status === 'time_limit' && state.stepCount !== state.maxSteps) throw new Error('INCONSISTENT_TIME_TERMINAL');
  if (state.status === 'running' && (atGoal || state.energy === 0 || state.stepCount === state.maxSteps)) throw new Error('INCONSISTENT_RUNNING_STATE');

  if (!Array.isArray(state.visited) || state.visited.length !== state.stepCount + 1 || state.visited.length > 201 || state.visited.some(point => !validPoint(point) || wallKeys.has(keyOf(point)))) throw new Error('INVALID_VISIT_HISTORY');
  if (keyOf(state.visited[0]) !== keyOf(state.start) || keyOf(state.visited.at(-1)) !== keyOf(state.position)) throw new Error('VISIT_HISTORY_MISMATCH');
  if (!Array.isArray(state.events) || state.events.length !== Math.min(state.stepCount, 100)) throw new Error('INVALID_EVENT_HISTORY');
  for (let index = 0; index < state.events.length; index += 1) {
    const event = state.events[index];
    const expectedStep = state.stepCount - state.events.length + index + 1;
    if (!event || event.step !== expectedStep || !ACTIONS.includes(event.action) || !validPoint(event.from) || !validPoint(event.to)
      || typeof event.collision !== 'boolean' || typeof event.hazard !== 'boolean' || !Number.isFinite(event.reward)
      || !['running', 'success', 'energy_depleted', 'time_limit'].includes(event.status)) throw new Error('INVALID_EVENT_HISTORY');
    const visitIndex = event.step;
    if (keyOf(event.to) !== keyOf(state.visited[visitIndex])) throw new Error('EVENT_HISTORY_MISMATCH');
    if (visitIndex > 0 && keyOf(event.from) !== keyOf(state.visited[visitIndex - 1])) throw new Error('EVENT_HISTORY_MISMATCH');
  }
  if (state.events.length && state.events.at(-1).status !== state.status) throw new Error('EVENT_STATUS_MISMATCH');
  return true;
}

export function observeGridWorld(state, { radius = 2 } = {}) {
  validateGridWorld(state);
  if (!Number.isInteger(radius) || radius < 0 || radius > 7) throw new Error('INVALID_SENSOR_RADIUS');
  const within = point => manhattan(state.position, point) <= radius;
  return {
    scenarioId: state.scenarioId,
    position: { ...state.position },
    goal: { ...state.goal },
    distanceToGoal: manhattan(state.position, state.goal),
    energy: state.energy,
    stepCount: state.stepCount,
    status: state.status,
    visibleWalls: state.walls.filter(within).map(point => ({ ...point })),
    visibleHazards: state.hazards.filter(within).map(point => ({ ...point })),
    sensorRadius: radius
  };
}

function pushEvent(events, event) {
  const next = [...events, event];
  return next.slice(-100);
}

export function stepGridWorld(state, action) {
  validateGridWorld(state);
  if (state.status !== 'running') throw new Error('SIMULATION_ALREADY_TERMINAL');
  if (!ACTIONS.includes(action)) throw new Error('ACTION_NOT_ALLOWED');

  const delta = DELTAS[action];
  const candidate = { x: state.position.x + delta.x, y: state.position.y + delta.y };
  const inBounds = candidate.x >= 0 && candidate.y >= 0 && candidate.x < state.width && candidate.y < state.height;
  const wall = inBounds && state.walls.some(point => point.x === candidate.x && point.y === candidate.y);
  const collision = action !== 'wait' && (!inBounds || wall);
  const position = collision ? { ...state.position } : candidate;
  const hazard = !collision && state.hazards.some(point => point.x === position.x && point.y === position.y);
  const reachedGoal = !collision && position.x === state.goal.x && position.y === state.goal.y;
  const energy = Math.max(0, state.energy - 1);
  const stepCount = state.stepCount + 1;
  const reward = reachedGoal ? 10 : collision ? -1 : hazard ? -2 : action === 'wait' ? -0.5 : -0.1;
  let status = reachedGoal ? 'success' : energy === 0 ? 'energy_depleted' : stepCount >= state.maxSteps ? 'time_limit' : 'running';
  const event = {
    step: stepCount,
    action,
    from: { ...state.position },
    to: { ...position },
    collision,
    hazard,
    reward,
    status
  };
  const next = {
    ...state,
    position,
    stepCount,
    energy,
    rewardTotal: Number((state.rewardTotal + reward).toFixed(4)),
    collisions: state.collisions + (collision ? 1 : 0),
    hazardVisits: state.hazardVisits + (hazard ? 1 : 0),
    visited: [...state.visited, { ...position }].slice(-201),
    events: pushEvent(state.events, event),
    status
  };
  validateGridWorld(next);
  return { state: next, event, observation: observeGridWorld(next, { radius: 2 }) };
}

function validNeighbors(state, position) {
  return ['north', 'east', 'south', 'west'].map(action => {
    const delta = DELTAS[action];
    return { action, point: { x: position.x + delta.x, y: position.y + delta.y } };
  }).filter(({ point }) => point.x >= 0 && point.y >= 0 && point.x < state.width && point.y < state.height)
    .filter(({ point }) => !state.walls.some(wall => wall.x === point.x && wall.y === point.y));
}

export function findShortestPath(state) {
  validateGridWorld(state);
  const startKey = keyOf(state.position);
  const goalKey = keyOf(state.goal);
  if (startKey === goalKey) return [];
  const queue = [{ point: { ...state.position }, actions: [] }];
  const visited = new Set([startKey]);
  while (queue.length) {
    const current = queue.shift();
    for (const neighbor of validNeighbors(state, current.point)) {
      const key = keyOf(neighbor.point);
      if (visited.has(key)) continue;
      const actions = [...current.actions, neighbor.action];
      if (key === goalKey) return actions;
      visited.add(key);
      queue.push({ point: neighbor.point, actions });
    }
  }
  return null;
}

function deterministicRandom(seed, step) {
  let value = (seed ^ Math.imul(step + 1, 0x9e3779b1)) >>> 0;
  value ^= value << 13; value ^= value >>> 17; value ^= value << 5;
  return (value >>> 0) / 0x100000000;
}

export function chooseSimulationAction(state, policyId) {
  validateGridWorld(state);
  if (!POLICIES.includes(policyId)) throw new Error('POLICY_NOT_ALLOWED');
  if (state.status !== 'running') return null;
  if (policyId === 'shortest_path') {
    const path = findShortestPath(state);
    return path?.[0] || 'wait';
  }
  const neighbors = validNeighbors(state, state.position);
  if (!neighbors.length) return 'wait';
  if (policyId === 'greedy') {
    const visitedCounts = new Map();
    state.visited.forEach(point => visitedCounts.set(keyOf(point), (visitedCounts.get(keyOf(point)) || 0) + 1));
    neighbors.sort((a, b) => {
      const da = manhattan(a.point, state.goal), db = manhattan(b.point, state.goal);
      const va = visitedCounts.get(keyOf(a.point)) || 0, vb = visitedCounts.get(keyOf(b.point)) || 0;
      return da - db || va - vb || ACTIONS.indexOf(a.action) - ACTIONS.indexOf(b.action);
    });
    return neighbors[0].action;
  }
  const allActions = ['north', 'east', 'south', 'west'];
  const choice = Math.floor(deterministicRandom(state.seed, state.stepCount) * allActions.length);
  return allActions[choice];
}

export function runEpisode({ scenarioId = 'starter-maze', seed = 1, policyId = 'shortest_path', maxSteps = 48, energyBudget = 48 } = {}) {
  if (!POLICIES.includes(policyId)) throw new Error('POLICY_NOT_ALLOWED');
  let state = createGridWorld({ scenarioId, seed, maxSteps, energyBudget });
  const actions = [];
  while (state.status === 'running' && state.stepCount < state.maxSteps) {
    const action = chooseSimulationAction(state, policyId);
    if (!action) break;
    const result = stepGridWorld(state, action);
    state = result.state;
    actions.push(action);
  }
  return {
    schema: 'nexus-simulation-episode-0.9',
    scenarioId,
    seed,
    policyId,
    status: state.status,
    success: state.status === 'success',
    steps: state.stepCount,
    energyUsed: state.maxEnergy - state.energy,
    collisions: state.collisions,
    hazardVisits: state.hazardVisits,
    reward: state.rewardTotal,
    actions,
    finalPosition: { ...state.position }
  };
}

export function comparePolicies({ scenarioId = 'starter-maze', seeds = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10], policies = POLICIES, maxSteps = 48 } = {}) {
  getScenario(scenarioId);
  if (!Array.isArray(seeds) || seeds.length < 1 || seeds.length > 100 || seeds.some(seed => !Number.isInteger(seed) || seed < 0 || seed > 0xffffffff)) throw new Error('INVALID_SEED_SET');
  if (!Array.isArray(policies) || policies.length < 1 || policies.length > POLICIES.length || policies.some(policy => !POLICIES.includes(policy))) throw new Error('INVALID_POLICY_SET');
  const results = policies.map(policyId => {
    const episodes = seeds.map(seed => runEpisode({ scenarioId, seed, policyId, maxSteps }));
    const count = episodes.length;
    const successCount = episodes.filter(episode => episode.success).length;
    const mean = key => Number((episodes.reduce((sum, episode) => sum + episode[key], 0) / count).toFixed(3));
    return {
      policyId,
      episodes: count,
      successes: successCount,
      successRate: Number((successCount / count).toFixed(4)),
      meanSteps: mean('steps'),
      meanReward: mean('reward'),
      meanCollisions: mean('collisions'),
      meanEnergyUsed: mean('energyUsed'),
      runs: episodes
    };
  });
  return {
    schema: 'nexus-simulation-benchmark-0.9',
    scenarioId,
    seeds: [...seeds],
    maxSteps,
    results,
    note: 'Deterministic rule-based baselines only. This is not an AI model benchmark.'
  };
}
