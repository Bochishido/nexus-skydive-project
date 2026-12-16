import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const html = await readFile(new URL('../index.html', import.meta.url), 'utf8');
const template = await readFile(new URL('../index.template.html', import.meta.url), 'utf8');
const runtime = await readFile(new URL('../src/runtime/task-runner.mjs', import.meta.url), 'utf8');
const pwaHtml = await readFile(new URL('../pwa-site/index.html', import.meta.url), 'utf8');
const sw = await readFile(new URL('../sw.js', import.meta.url), 'utf8');

test('Core 0.8 Task Lab is available from Home without adding a sixth navigation tab', () => {
  assert.match(html, /id="openTaskLab"/);
  assert.match(html, /id="taskLabDetails"/);
  assert.match(html, /data-tab="workbench"/);
  const mainNav = html.match(/<nav class="nav" aria-label="Main navigation">([\s\S]*?)<\/nav>/)?.[1] || '';
  assert.equal((mainNav.match(/data-tab="[^"]+"/g) || []).length, 5);
});

test('Task Lab includes objective, profile, measurable finish line and saved-run controls', () => {
  for (const id of ['taskRunObjective', 'taskRunProfile', 'taskRunCriteria', 'createTaskRunBtn', 'taskRunHistorySelect', 'loadTaskRunBtn']) {
    assert.match(html, new RegExp(`id="${id}"`));
  }
});

test('Every task action requires an approval button and supports checkpoint recovery controls', () => {
  for (const id of ['approveNextTaskStepBtn', 'pauseTaskRunBtn', 'resumeTaskRunBtn', 'verifyTaskRunBtn', 'exportTaskRunBtn', 'recordTaskHumanReviewBtn']) {
    assert.match(html, new RegExp(`id="${id}"`));
  }
  assert.match(html, /Nothing was retried automatically/);
});

test('Generated app inlines the task runtime and removes build markers', () => {
  assert.match(html, /NEXUS Core 0\.8/);
  assert.match(html, /TASK_RUN_SCHEMA = 'nexus-task-run-0\.8'/);
  assert.doesNotMatch(html, /__NEXUS_(?:MEMORY_CORE|TASK_RUNTIME)__/);
});

test('Task runtime has a fixed action allowlist and no external execution surface', () => {
  assert.match(runtime, /const ALLOWED_ACTIONS = new Set/);
  assert.match(runtime, /STEP_NOT_APPROVED/);
  assert.match(runtime, /ACTION_NOT_ALLOWED/);
  assert.doesNotMatch(runtime, /\bfetch\s*\(/);
  assert.doesNotMatch(runtime, /\beval\s*\(/);
  assert.doesNotMatch(runtime, /child_process|localStorage|document\./);
});

test('Task run storage is separate from existing memory and app state schemas', () => {
  assert.match(runtime, /nexus_core_08_task_runs/);
  assert.match(runtime, /TASK_RUN_LIMIT = 12/);
  assert.match(runtime, /TASK_EVENT_LIMIT = 100/);
  assert.match(runtime, /sealTaskRunRecord/);
  assert.match(runtime, /verifyTaskRunRecord/);
  assert.match(runtime, /verifyLegacyTaskRun/);
  assert.doesNotMatch(runtime, /FNV-1a-32|not a cryptographic signature/);
});

test('PWA package preserves the Core 0.8 task runner and bumps the Core 0.33.2 cache version', () => {
  assert.match(pwaHtml, /TASK_RUN_SCHEMA = 'nexus-task-run-0\.8'/);
  assert.match(sw, /nexus-core-0\.33\.2-shell/);
  assert.match(sw, /if \(url\.pathname\.includes\('\/api\/'\)\) return/);
});

test('Task Lab states the boundary between prepared work and the real-world goal', () => {
  assert.match(template, /does not browse the internet, edit your other files, control your phone/);
  assert.match(template, /This review confirms only that you inspected the generated brief and checklist/);
  assert.match(runtime, /not proof that the real-world objective was completed/);
});
