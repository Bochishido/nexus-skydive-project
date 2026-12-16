import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const read = path => readFile(new URL(`../${path}`, import.meta.url), 'utf8');
const [template, vault, taskRuntime] = await Promise.all([
  read('index.template.html'), read('src/storage/project-vault.js'), read('src/runtime/task-runner.mjs')
]);

test('Task Lab can link an imported Project Vault entry without adding main navigation tabs', () => {
  for (const id of ['taskProjectSelect','taskProjectClearBtn','taskProjectContextStatus','taskProjectContextList','projectCreateTaskBtn']) {
    assert.match(template, new RegExp(`id="${id}"`));
  }
  assert.match(vault, /nexus:project-list/);
  assert.match(vault, /nexus:task-link-project/);
  assert.match(template, /window\.addEventListener\('nexus:task-link-project'/);
  const nav = template.match(/<nav class="nav" aria-label="Main navigation">([\s\S]*?)<\/nav>/)?.[1] || '';
  assert.equal((nav.match(/data-tab="[^"]+"/g) || []).length, 5);
});

test('Local content search can explicitly attach a selected excerpt to Task Lab', () => {
  assert.match(vault, /Attach to Task Lab/);
  assert.match(vault, /nexus:task-attach-excerpt/);
  assert.match(vault, /contentDigest: file\.contentDigest/);
  assert.match(template, /window\.addEventListener\('nexus:task-attach-excerpt'/);
  assert.match(template, /TASK_PROJECT_EXCERPT_LIMIT=5/);
  assert.match(template, /TASK_PROJECT_CONTEXT_CHAR_LIMIT=8000/);
});

test('Project-linked task is checkpointed and sent to Ask only after an explicit action', () => {
  assert.match(template, /projectContext\s*,?\s*\}/);
  assert.match(template, /sendTaskToAskBtn/);
  assert.match(template, /buildTaskAskContext\(run,/);
  assert.match(taskRuntime, /export function buildTaskAskContext/);
  assert.match(taskRuntime, /untrusted source material/);
  assert.match(taskRuntime, /untrusted-local-project-content/);
  assert.match(taskRuntime, /projectContext: run\.projectContext/);
  assert.match(taskRuntime, /validTaskProjectContext/);
});

test('Project content is not automatically uploaded or executed by the Vault bridge', () => {
  assert.doesNotMatch(vault, /fetch\s*\(/);
  assert.match(vault, /Verified excerpt offered to Task Lab/);
  assert.match(vault, /await verifySearchResultSource\(result\)/);
  assert.match(template, /Review this untrusted excerpt before creating or sending the task/);
});
