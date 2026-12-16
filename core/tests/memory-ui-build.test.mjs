import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

test('self-contained app includes generated memory core and user-controlled memory controls', async () => {
  const html = await readFile(new URL('../index.html', import.meta.url), 'utf8');
  assert.ok(html.includes('function createReviewedMemory'));
  assert.ok(html.includes('function normalizeImportedMemories'));
  assert.ok(html.includes('id="panel-memory"'));
  assert.ok(html.includes('id="memoryReviewConfirm"'));
  assert.ok(html.includes('id="useSelectedMemory"'));
  assert.ok(!html.includes('__NEXUS_MEMORY_CORE__'));
});

test('self-contained app has unique element IDs', async () => {
  const html = await readFile(new URL('../index.html', import.meta.url), 'utf8');
  const ids = [...html.matchAll(/\bid="([^"]+)"/g)].map(match => match[1]);
  assert.equal(new Set(ids).size, ids.length);
});
