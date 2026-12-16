import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const read = path => readFile(new URL(`../${path}`, import.meta.url), 'utf8');
const [template, html, runtime, builder, sw, packageJson] = await Promise.all([
  read('index.template.html'), read('index.html'), read('src/simulation/gridworld.mjs'),
  read('scripts/build-index.mjs'), read('sw.js'), read('package.json')
]);

test('Core 0.9 retains five everyday tabs and adds Simulation Lab and Native Model under More', () => {
  assert.equal((template.match(/data-tab="[^"]+"/g) || []).length, 5);
  assert.match(template, /data-advanced-tab="simulation"/);
  assert.match(template, /data-advanced-tab="native-model"/);
  assert.match(template, /id="panel-simulation"/);
  assert.match(template, /id="panel-native-model"/);
});

test('Simulation Lab exposes environment, policy, seed, step, run and benchmark controls', () => {
  for (const id of ['simScenario','simPolicy','simSeed','createSimulationBtn','approveSimulationStepBtn','runSimulationBtn','runSimulationBenchmarkBtn','exportSimulationBenchmarkBtn','simulationBoard']) {
    assert.match(template, new RegExp(`id="${id}"`));
  }
});

test('Simulation runtime is deterministic and free of side-effect APIs', () => {
  assert.match(runtime, /SIMULATION_SCHEMA = 'nexus-gridworld-0\.9'/);
  assert.match(runtime, /function comparePolicies/);
  assert.doesNotMatch(runtime, /\bfetch\s*\(|\beval\s*\(|localStorage|document\.|child_process|process\./);
});

test('Simulation runtime is reproducibly inlined into the standalone application', () => {
  assert.match(builder, /src\/simulation\/gridworld\.mjs/);
  assert.match(html, /deterministic GridWorld simulation/);
  assert.doesNotMatch(html, /__NEXUS_SIMULATION_RUNTIME__/);
});

test('Native Model panel accurately labels the random-init training path and demo-corpus limit', () => {
  assert.match(template, /random weights/i);
  assert.match(template, /pipeline-smoke-test only/i);
  assert.match(template, /not a ChatGPT replacement/i);
  assert.match(template, /does not run inside this browser app or on your Android phone/i);
});

test('Simulation and native-model copy commands are wired', () => {
  assert.match(template, /copyNativeTrainCommand/);
  assert.match(template, /copyNativeEvalCommand/);
  assert.match(template, /runSimulationBenchmarkBtn/);
});

test('PWA shell cache is bumped to Core 0.33.2', () => {
  assert.match(sw, /nexus-core-0\.33\.2-shell/);
  assert.match(packageJson, /"version": "0\.33.2"/);
});


test('Native model panel displays measured smoke-run metrics and disclaims architectural novelty', () => {
  assert.match(template, /111,872/);
  assert.match(template, /3\.861 → 2\.785/);
  assert.match(template, /3\.868 → 2\.837/);
  assert.match(template, /conventional educational Transformer baseline, not a novel architecture claim/i);
  assert.match(template, /The output is incoherent/i);
});

test('Simulation run-to-end message distinguishes additional steps from total episode steps', () => {
  assert.match(template, /Episode finished after '\+count\+' additional steps.*Total episode steps: '\+state\.stepCount/);
});
