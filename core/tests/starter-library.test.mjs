import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { Script } from 'node:vm';
import { ALLOWED_RESEARCH_HOSTS } from '../src/research/engine.mjs';

const template = await readFile(new URL('../index.template.html', import.meta.url), 'utf8');

function getCatalog() {
  const match = template.match(/const starterCatalog=(\{[\s\S]*?\n\});\nlet activeCustomTemplateId/);
  assert.ok(match, 'starter catalog source exists');
  return new Script(`(${match[1]})`).runInNewContext();
}

test('Home provides eight prepared starter workflows', () => {
  const catalog = getCatalog();
  assert.deepEqual(Object.keys(catalog).sort(), [
    'agent-memory', 'agent-safety', 'app', 'experiment', 'improve', 'invention', 'learn', 'tool-calling'
  ]);
  assert.equal((template.match(/data-starter=/g) || []).length, 8);
});

test('Every starter routes to a supported plain-language workflow', () => {
  const catalog = getCatalog();
  for (const item of Object.values(catalog)) {
    assert.ok(['ask', 'research'].includes(item.target));
    assert.ok(typeof item.title === 'string' && item.title.length > 5);
    assert.ok(typeof item.objective === 'string' && item.objective.length >= 8);
    if (item.target === 'ask') assert.ok(['research', 'engineering', 'science', 'general'].includes(item.taskType));
  }
});

test('Research starter URLs use HTTPS and the backend allowlist', () => {
  const catalog = getCatalog();
  for (const item of Object.values(catalog).filter((entry) => entry.target === 'research')) {
    assert.ok(item.urls.length >= 1 && item.urls.length <= 3);
    for (const value of item.urls) {
      const url = new URL(value);
      assert.equal(url.protocol, 'https:');
      assert.ok(ALLOWED_RESEARCH_HOSTS.includes(url.hostname));
      assert.equal(url.username, '');
      assert.equal(url.password, '');
      assert.equal(url.hash, '');
    }
  }
});

test('Starter apply function fills editable fields and does not submit a request', () => {
  const body = template.match(/function applyStarterRecord\(record\)\{([\s\S]*?)\n\}\ndocument\.querySelectorAll\('\[data-starter\]'\)/)?.[1];
  assert.ok(body, 'starter apply function exists');
  assert.match(body, /\.value=record\.objective/);
  assert.match(body, /Nothing has been sent/);
  assert.doesNotMatch(body, /fetch\(|runLivePlan\(|runEvidenceResearch\(/);
});

test('Personal templates support save, update, load and delete', () => {
  assert.match(template, /id="saveAskTemplate"/);
  assert.match(template, /id="saveResearchTemplate"/);
  assert.match(template, /id="updateAskTemplate"/);
  assert.match(template, /id="updateResearchTemplate"/);
  assert.match(template, /function renderCustomTemplates\(\)/);
  assert.match(template, /function saveCustomTemplate\(target,update=false\)/);
  assert.match(template, /Saved starter deleted/);
});

test('Personal template library is bounded and validates research source hosts', () => {
  const body = template.match(/function saveCustomTemplate\(target,update=false\)\{([\s\S]*?)\n\}\n\$\('saveAskTemplate'/)?.[1];
  assert.ok(body);
  assert.match(body, /state\.customTemplates\.length>=20/);
  assert.match(body, /record\.objective\.length>4000/);
  assert.match(body, /allowedHosts\.has\(url\.hostname\.toLowerCase\(\)\)/);
  assert.match(body, /if\(!persist\(\)\)\{state\.customTemplates=previousTemplates/);
});

test('Custom template deletion uses textContent for user-provided names', () => {
  const body = template.match(/function renderCustomTemplates\(\)\{([\s\S]*?)\n\}\nfunction saveCustomTemplate/)?.[1];
  assert.ok(body);
  assert.match(body, /title\.textContent=item\.title/);
  assert.doesNotMatch(body, /innerHTML\s*=\s*item\.title/);
});

test('The Home guide explains placeholders, editing, review and memory limitations', () => {
  assert.match(template, /Text inside \[square brackets\] is a placeholder/);
  assert.match(template, /change the prompt, task type, success target or source links/);
  assert.match(template, /An AI plan is a proposal, not completed work/);
  assert.match(template, /Only reviewed records can be reused/);
});

test('Capability labels distinguish available, setup-required and not-built features', () => {
  assert.match(template, /AVAILABLE NOW/);
  assert.match(template, /NEEDS SETUP/);
  assert.match(template, /NOT BUILT YET/);
  assert.match(template, /does not yet operate your phone/);
});

test('Ask and Research drafts have clear controls to clear the editable fields', () => {
  assert.match(template, /id="clearAskDraft"/);
  assert.match(template, /id="clearResearchDraft"/);
  assert.match(template, /maxlength="4000"/);
  assert.match(template, /maxlength="6144"/);
});
