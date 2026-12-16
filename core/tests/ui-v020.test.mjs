import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const read = path => readFile(new URL(`../${path}`, import.meta.url), 'utf8');
const [template, sw, manifest, pwaBuilder] = await Promise.all([
  read('index.template.html'), read('sw.js'), read('manifest.webmanifest'), read('scripts/build-pwa-site.mjs')
]);

test('Core 0.20 home uses one hero and four actual work destinations', () => {
  assert.match(template, /class="home-hero"/);
  assert.match(template, /id="homeHeroTitle"/);
  assert.match(template, /id="openTaskLab"/);
  assert.match(template, /Your workspace/);
  assert.equal((template.match(/class="workspace-tile/g) || []).length, 4);
});

test('Uploaded benchmark values are shown with the rule-based disclaimer', () => {
  assert.match(template, /Shortest path<\/small><strong>10<span>\/10/);
  assert.match(template, /Greedy<\/small><strong>0<span>\/10/);
  assert.match(template, /Random<\/small><strong>0<span>\/10/);
  assert.match(template, /not a trained AI benchmark/);
});

test('No fictitious performance or uptime dashboard is introduced', () => {
  assert.doesNotMatch(template, /All Systems Online|98%|99\.9%|60 FPS/);
});

test('Older starters, Task Lab and offline demo remain accessible', () => {
  for (const id of ['taskLabDetails','starterGrid','offlineDemoDetails','homeMoreTools']) assert.match(template, new RegExp(`id="${id}"`));
  assert.match(template, /More ways to use NEXUS/);
});

test('Native-model card opens the correct Studio section', () => {
  assert.match(template, /data-open-advanced="native-model"/);
  assert.match(template, /data-open-advanced="simulation"/);
  assert.match(template, /data-advanced-tab=/);
});

test('PWA shell includes the cinematic hero asset and a new cache key', () => {
  assert.match(sw, /nexus-core-0\.33\.2-shell/);
  assert.match(sw, /assets\/nexus-hero\.webp/);
  assert.match(pwaBuilder, /assets\/nexus-hero\.webp/);
  assert.equal(JSON.parse(manifest).theme_color, '#050b0a');
});

test('Home benchmark values agree with the uploaded source artifact', async () => {
  const benchmark = JSON.parse(await read('benchmarks/nexus-simulation-benchmark-0.9-uploaded.json'));
  assert.equal(benchmark.scenarioId, 'detour-maze');
  const shortest = benchmark.results.find(result => result.policyId === 'shortest_path');
  const greedy = benchmark.results.find(result => result.policyId === 'greedy');
  const random = benchmark.results.find(result => result.policyId === 'random');
  assert.equal(shortest.successes, 10);
  assert.equal(greedy.successes, 0);
  assert.equal(random.successes, 0);
  assert.equal(benchmark.seeds.length, 10);
});

test('Core 0.33 package version and hero asset are present', async () => {
  const pkg = JSON.parse(await read('package.json'));
  assert.equal(pkg.version, '0.33.2');
  const hero = await readFile(new URL('../assets/nexus-hero.webp', import.meta.url));
  assert.ok(hero.length > 100000);
  const icon192 = await readFile(new URL('../icons/nexus-192.png', import.meta.url));
  const icon512 = await readFile(new URL('../icons/nexus-512.png', import.meta.url));
  assert.ok(icon192.length > 500);
  assert.ok(icon512.length > 500);
});


test('Core 0.25 retains and integrates portable workspace backup and IndexedDB recovery into the real app', () => {
  assert.match(template, /__NEXUS_STORAGE_CORE__/);
  assert.match(template, /NexusDurableWorkspace\.initialize\(\)/);
  for (const id of ['exportWorkspaceBackup','chooseWorkspaceBackup','workspaceBackupFile','confirmWorkspaceRestore','workspaceStorageStatus']) {
    assert.match(template, new RegExp(`id="${id}"`));
  }
  assert.match(template, /NexusDurableWorkspace\.restoreBackup/);
  assert.match(template, /No local data was changed/);
  assert.match(sw, /nexus-core-0\.33\.2-shell/);
});


test('workspace backup selection captures the File before resetting the file input', () => {
  assert.match(template, /const file=event\.target\.files\?\.\[0\];resetWorkspaceRestore\(\);if\(!file\)return/);
});


test('Workspace recovery controls belong only to the Memory destination', () => {
  const memoryStart = template.indexOf('<section class="tab-panel" id="panel-memory">');
  const backupStart = template.indexOf('<section class="panel workspace-backup-panel"');
  const advancedStart = template.indexOf('<section class="tab-panel" id="panel-advanced">');
  assert.ok(memoryStart >= 0 && backupStart > memoryStart && advancedStart > backupStart);
  const sectionTags = template.slice(memoryStart, backupStart).match(/<\/?section\b[^>]*>/g) || [];
  const depth = sectionTags.reduce((level, tag) => level + (tag.startsWith('</') ? -1 : 1), 0);
  assert.equal(depth, 1, 'backup panel must be a child of Memory, not a global panel');
});

test('Visible app version reflects the current Core 0.33 release', () => {
  assert.match(template, /CORE 0\.33\.2<\/span>/);
  assert.doesNotMatch(template, /CORE 0\.20<\/span>/);
});


test('Memory panel can explicitly sync reviewed local memories with provenance to server', () => {
  assert.match(template, /id="syncReviewedMemoriesToServer"/);
  assert.match(template, /memory\.review\?\.status==='user-reviewed'/);
  assert.match(template, /crypto\.subtle\.digest\('SHA-256'/);
  assert.match(template, /sources:memory\.sources/);
  assert.match(template, /already synced/);
});
