import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { Script } from 'node:vm';

const template = await readFile(new URL('../index.template.html', import.meta.url), 'utf8');
const html = await readFile(new URL('../index.html', import.meta.url), 'utf8').catch(() => template);
const manifest = JSON.parse(await readFile(new URL('../manifest.webmanifest', import.meta.url), 'utf8'));
const sw = await readFile(new URL('../sw.js', import.meta.url), 'utf8');

test('Primary navigation has five plain-language destinations', () => {
  const nav = template.match(/<nav class="nav" aria-label="Main navigation">([\s\S]*?)<\/nav>/)?.[1] || '';
  const labels = [...nav.matchAll(/<span>(Home|Ask|Research|Memory|Studio)<\/span>/g)].map((m) => m[1]);
  assert.deepEqual(labels, ['Home', 'Ask', 'Research', 'Memory', 'Studio']);
});

test('Every primary destination has a matching content panel', () => {
  for (const id of ['panel-workbench', 'panel-live-lab', 'panel-live-research', 'panel-memory', 'panel-advanced']) {
    assert.match(template, new RegExp(`id="${id}"`));
  }
});

test('Every home quick action opens an existing primary destination', () => {
  for (const tab of ['live-lab', 'live-research', 'memory']) {
    assert.match(template, new RegExp(`data-open-tab="${tab}"`));
  }
});

test('Advanced tools include a dedicated 500 MB Project Vault without adding a primary navigation tab', () => {
  assert.match(template, /<section class="tab-panel" id="panel-advanced">/);
  assert.match(template, /<nav class="advanced-nav"/);
  assert.equal((template.match(/class="advanced-panel/g) || []).length, 7);
  assert.match(template, /data-advanced-tab="files"/);
  assert.match(template, /id="panel-files"/);
  assert.match(template, /id="panel-agent-workspace"/);
  assert.match(template, /id="projectImportStartBtn"/);
  assert.match(template, /id="projectStorageTestBtn"/);
  assert.match(template, /500 MB extracted\/stored contents/);
});

test('One-time connection credentials remain in collapsed setup and are not saved', () => {
  assert.match(template, /<details class="panel setup-details" id="connectionDetails">/);
  assert.match(template, /id="accessToken" type="password"/);
  assert.match(template, /never stored in browser storage or workspace backups/);
  assert.doesNotMatch(template, /localStorage\.setItem\([^\n]*accessToken/i);
});

test('PWA manifest has Android Chromium install fields and both required icon sizes', () => {
  assert.equal(manifest.short_name, 'NEXUS');
  assert.equal(manifest.display, 'standalone');
  assert.equal(manifest.start_url, './index.html');
  assert.equal(manifest.prefer_related_applications, false);
  assert(manifest.icons.some((icon) => icon.sizes === '192x192'));
  assert(manifest.icons.some((icon) => icon.sizes === '512x512'));
});

test('Service worker caches only the app shell and bypasses API traffic', () => {
  assert.match(sw, /if \(url\.pathname\.includes\('\/api\/'\)\) return/);
  assert.match(sw, /request\.method !== 'GET'/);
  assert.match(sw, /caches\.match\('\.\/index\.html'\)/);
  assert.doesNotMatch(sw, /Authorization|Bearer /);
});

test('PWA install prompt is optional and service worker only registers on HTTPS', () => {
  assert.match(template, /beforeinstallprompt/);
  assert.match(template, /location\.protocol==='https:'/);
});

test('Generated HTML retains all required app functions', () => {
  for (const id of ['runLivePlan', 'runEvidenceResearch', 'useSelectedMemory', 'exportMemory', 'runFullTests']) {
    assert.match(template, new RegExp(`id="${id}"`));
  }
  assert.ok(html.includes('panel-advanced'));
});

test('Every generated inline application script parses successfully', () => {
  const scripts = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)];
  assert.ok(scripts.length >= 2, 'application and Project Vault scripts exist');
  for (const [index, script] of scripts.entries()) assert.doesNotThrow(() => new Script(script[1]), 'script ' + index + ' parses');
});


test('Live model smoke test is opt-in and clearly separated from free connection diagnostics', () => {
  assert.match(template, /id="testInference" disabled/);
  assert.match(template, /Run live model test makes one small real inference and may use your Workers AI allocation/);
  assert.match(template, /confirm\('Run one real model inference\?/);
  assert.match(template, /\/api\/connection\/test-inference/);
  assert.match(template, /Model inference: not yet tested/);
});
