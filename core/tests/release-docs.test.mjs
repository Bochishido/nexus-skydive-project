import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const read = path => readFile(new URL(`../${path}`, import.meta.url), 'utf8');
const [readme, start, guide, runtime, deployment, pwaInstall, qa, changelog, architecture, template, pwaBuilder, simGuide, modelGuide, modelReadme, modelCard, registry, sourceRegister, adapter] = await Promise.all([
  read('README.md'), read('START_HERE.md'), read('TASK_LAB_GUIDE.md'), read('TASK_RUNTIME.md'),
  read('DEPLOYMENT.md'), read('PWA_INSTALL.md'), read('QA_REPORT.md'), read('CHANGELOG.md'),
  read('ARCHITECTURE.md'), read('index.template.html'), read('scripts/build-pwa-site.mjs'),
  read('SIMULATION_LAB.md'), read('NATIVE_MODEL_FOUNDATION.md'), read('native_model/README.md'),
  read('native_model/MODEL_CARD.json'), read('native_model/MODEL_REGISTRY.json'), read('SOURCE_REGISTER.md'), read('src/adapters/cloudflare-workers-ai.mjs')
]);

test('release documentation identifies the Core 0.27 one-pack and verified local retrieval upgrade, preserving earlier foundations', () => {
  assert.match(readme, /^# NEXUS Core 0\.27\.0/m);
  assert.match(start, /^# NEXUS Core 0\.27\.0/m);
  assert.match(pwaInstall, /^# NEXUS Core 0\.27\.0/m);
  assert.match(qa, /^# NEXUS Core 0\.27\.0/m);
  assert.match(changelog, /^## 0\.27\.0/m);
  assert.match(architecture, /^# NEXUS Architecture — Core 0\.9/m);
  assert.match(template, /CORE 0\.33\.2/);
  assert.match(readme, /Project Vault/);
  assert.match(readme, /Task Lab/i);
  assert.match(readme, /project retrieval/i);
  assert.match(readme, /BM25-style/i);
  assert.match(readme, /selected project excerpts/i);
  assert.match(readme, /verified local project retrieval/i);
  assert.match(readme, /Agent Workspace/i);
  assert.match(readme, /four registered tools/i);
  assert.match(qa, /project-to-task handoff/i);
  assert.match(qa, /verified local project retrieval/i);
  assert.match(qa, /project-to-task handoff/i);
  assert.match(qa, /project-save-draft/i);
  assert.match(qa, /exact user approval/i);
  assert.match(readme, /500 MB decimal/);
  assert.match(readme, /Gemma|Cloudflare/);
  assert.match(start, /live model test/i);
});

test('Core 0.32 identifies bounded self-healing and documents its actual automation boundary', async () => {
  const phase5 = await read('docs/NEXUS_CORE_0.32.0_PHASE5_ENGINEERING.md');
  const packageJson = JSON.parse(await read('package.json'));
  assert.equal(packageJson.version, '0.33.2');
  assert.match(readme, /^# NEXUS Core 0\.32\.0/m);
  assert.match(changelog, /^## 0\.32\.0/m);
  assert.match(phase5, /no autonomous Project Vault read executor|tool proposals are saved for human review/i);
  assert.match(phase5, /child-task|delegation/i);
  assert.match(phase5, /key-ring rotation is not implemented/i);
  assert.match(phase5, /Cloudflare production/i);
});

test('user guide explains Task Lab manual retry and the new Simulation Lab', () => {
  assert.match(guide, /approve a retry/i);
  assert.match(runtime, /no retry is performed automatically/i);
  assert.match(start, /Studio/);
  assert.match(simGuide, /same scenario, policy and seed/i);
});

test('public release docs disclose model, training and Android limitations', () => {
  assert.match(readme, /not yet a capable assistant/i);
  assert.match(start, /native model remains experimental/i);
  assert.match(modelGuide, /not a capable assistant/i);
  assert.match(modelReadme, /pipeline[- ]smoke[- ]test/i);
  assert.match(qa, /not integrated into Ask/i);
  assert.match(pwaInstall, /not an APK/i);
});

test('Core 0.9 preserves the existing Worker API and Core 0.8 Task Lab runtime', () => {
  assert.match(deployment, /two independent deployables/i);
  assert.match(deployment, /Gemma 4/i);
  assert.match(deployment, /NEXUS_ALLOWED_ORIGINS/i);
  assert.match(runtime, /nexus_core_08_task_runs/);
  assert.match(readme, /Task Lab/);
});

test('PWA packaging text and model lineage registry are current', () => {
  assert.match(pwaBuilder, /NEXUS Core 0\.33\.2 app site/);
  assert.match(pwaInstall, /not an APK/i);
  assert.match(modelCard, /\"initialized_from\": \"random\"/);
  assert.match(modelCard, /\"architecture_novelty\": \"No novelty claim/);
  assert.match(registry, /native_from_scratch/);
  assert.match(registry, /external_provider/);
});


test('Core 0.27 current provider metadata is accurate and source identifiers are unique', () => {
  assert.match(template, /Cloudflare Workers AI — JSON Mode \(historical\)/);
  assert.match(template, /Gemma 4 26B A4B/);
  assert.match(template, /Traditional function calling/);
  assert.match(template, /DEPLOYMENT REQUIRED · LIVE INFERENCE UNVERIFIED/);
  assert.match(adapter, /@cf\/google\/gemma-4-26b-a4b-it/);
  assert.match(adapter, /max_completion_tokens/);
  assert.doesNotMatch(adapter, /max_tokens:/);
  const ids = [...sourceRegister.matchAll(/^\| (S\d+) \|/gm)].map(match => match[1]);
  const bulletIds = [...sourceRegister.matchAll(/^- \*\*(S\d+) —/gm)].map(match => match[1]);
  const all = [...ids, ...bulletIds];
  assert.equal(new Set(all).size, all.length, 'SOURCE_REGISTER must not reuse source identifiers');
});
