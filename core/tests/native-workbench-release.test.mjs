import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile, stat } from 'node:fs/promises';

const readJson = async path => JSON.parse(await readFile(new URL(`../${path}`, import.meta.url), 'utf8'));
const readText = path => readFile(new URL(`../${path}`, import.meta.url), 'utf8');

test('Colab workbench is valid, includes all stages and requires explicit dataset review', async () => {
  const notebook = await readJson('native_model/notebooks/NEXUS_Native_Training_Workbench_0.19.ipynb');
  assert.equal(notebook.nbformat, 4);
  assert.ok(notebook.cells.length >= 20);
  const source = notebook.cells.map(cell => Array.isArray(cell.source) ? cell.source.join('') : '').join('\n');
  for (const term of ['files.upload', 'prepare_dataset', 'create_attestation', 'train_model', 'evaluate_checkpoint', 'generate', 'drive.mount']) {
    assert.ok(source.includes(term), `notebook must include ${term}`);
  }
  assert.match(source, /APPROVE_FOR_TRAINING\s*=\s*False/);
  assert.match(source, /RIGHTS_REVIEWED\s*=\s*False/);
  assert.match(source, /NEAR_DUPLICATES_REVIEWED\s*=\s*False/);
});

test('PWA build carries the matching notebook, training kit and data schema', async () => {
  const files = [
    'downloads/NEXUS_Native_Training_Workbench_0.19.ipynb',
    'downloads/NEXUS_Core_0.19.0_Native_Training_Kit.zip',
    'downloads/START_HERE.md',
    'downloads/CORPUS_JSONL_SCHEMA_V019.md',
    'pwa-site/downloads/NEXUS_Native_Training_Workbench_0.19.ipynb',
    'pwa-site/downloads/NEXUS_Core_0.19.0_Native_Training_Kit.zip',
    'pwa-site/downloads/START_HERE.md',
    'pwa-site/downloads/CORPUS_JSONL_SCHEMA_V019.md',
  ];
  for (const path of files) assert.ok((await stat(new URL(`../${path}`, import.meta.url))).size > 100, `${path} should exist and be non-empty`);
  const manifest = await readText('pwa-site/manifest.webmanifest');
  assert.match(manifest, /NEXUS/);
});

test('UI identifies the old Cloudflare model adapter as historical and unverified', async () => {
  const html = await readText('index.template.html');
  assert.match(html, /Server-side Workers AI connector/);
  assert.match(html, /DEPLOYMENT REQUIRED · LIVE INFERENCE UNVERIFIED/);
  assert.match(html, /Gemma 4 26B A4B/);
  assert.match(html, /JSON Mode \(historical\)/);
  assert.doesNotMatch(html, /Free daily allocation/);
});
