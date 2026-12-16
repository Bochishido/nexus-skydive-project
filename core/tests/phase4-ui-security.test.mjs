import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { buildStaticArtifactDocument, buildMarkdownArtifactDocument } from '../src/gateway/controlled-tool-gateway.mjs';

const template = await readFile(new URL('../index.template.html', import.meta.url), 'utf8');
const vault = await readFile(new URL('../src/storage/project-vault.js', import.meta.url), 'utf8');
const apiWorker = await readFile(new URL('../integrations/agent-workflow-0.16.1/worker/index.js', import.meta.url), 'utf8');

test('artifact preview is a restrictive sandbox without script or same-origin permissions', () => {
  const match = template.match(/<iframe\b[^>]*id="artifactPreview"[^>]*>/i);
  assert.ok(match, 'artifact preview iframe exists');
  assert.match(match[0], /sandbox=""/);
  assert.match(match[0], /referrerpolicy="no-referrer"/i);
  assert.doesNotMatch(match[0], /allow-scripts|allow-same-origin|allow-top-navigation|allow-popups/i);
  assert.match(template, /preview\.srcdoc=buildStaticArtifactDocument\(artifact\.content\)/);
  assert.match(template, /preview\.srcdoc=buildMarkdownArtifactDocument\(artifact\.content\)/);
  assert.match(template, /\$\('artifactContent'\)\.textContent=artifact\.content/);
});

test('static HTML and Markdown documents carry a deny-by-default CSP and inert content', () => {
  const html = buildStaticArtifactDocument('<h1>Safe</h1><script>parent.alert(1)</script><img src="https://invalid.test/a">');
  assert.match(html, /default-src 'none'/);
  assert.match(html, /script-src 'none'/);
  assert.match(html, /connect-src 'none'/);
  assert.match(html, /frame-src 'none'/);
  assert.doesNotMatch(html, /parent\.alert|https:\/\/invalid\.test|<script>/);
  const markdown = buildMarkdownArtifactDocument('# Safe\n\n<script>alert(1)</script>');
  assert.match(markdown, /default-src 'none'/);
  assert.match(markdown, /script-src 'none'/);
  assert.match(markdown, /&lt;script&gt;/);
  assert.doesNotMatch(markdown, /<script>/);
});

test('artifact and execution transparency UI controls are wired to authenticated APIs', () => {
  for (const id of ['artifactRefreshBtn', 'artifactSelect', 'artifactVersionSelect', 'artifactCreateBtn', 'artifactSaveVersionBtn', 'artifactDownloadBtn', 'executionRefreshBtn', 'recoverToolsBtn']) {
    assert.match(template, new RegExp(`id="${id}"`));
  }
  assert.match(template, /addEventListener\('click',createArtifactFromWorkspace\)/);
  assert.match(template, /addEventListener\('click',saveArtifactAsVersion\)/);
  assert.match(template, /addEventListener\('click',recoverInterruptedToolOperations\)/);
  assert.match(template, /nexusGatewayRequest\('\/api\/execution\/events\?/);
  assert.match(template, /summary\.textContent=event\.summary/);
  assert.match(template, /heading\.textContent=event\.eventType/);
  assert.match(template, /Untrusted artifact preview/);
  assert.doesNotMatch(template, /allow-scripts|allow-same-origin/);
});

test('browser Project Vault exposes digest-verifying draft readback and no privileged arbitrary executor', () => {
  assert.match(vault, /async function agentVerifyDraft\(/);
  assert.match(vault, /calculateStreamDigest\(file\.stream\(\), null, null, 256 \* 1024, file\.size\)/);
  assert.match(vault, /verifyDraft: agentVerifyDraft/);
  assert.match(template, /vault\.verifyDraft\(operation\.arguments\.projectId,operation\.arguments\.path,operation\.operationId\)/);
  assert.match(vault, /createObjectStore\('agentDraftIntents'/);
  assert.match(vault, /agentDraftIntents.*operationId/s);
  assert.match(template, /uncertain writes were not rerun/i);
  assert.match(apiWorker, /path === '\/api\/tools\/recoverable' && request\.method === 'GET'/);
});
