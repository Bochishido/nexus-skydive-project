import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const read = path => readFile(new URL(`../${path}`, import.meta.url), 'utf8');
const [template, build, vault, worker] = await Promise.all([
  read('index.template.html'), read('scripts/build-index.mjs'), read('src/storage/project-vault.js'), read('sw.js')
]);

test('Project Vault is embedded in the normal NEXUS Studio route', () => {
  assert.match(template, /id="panel-files"/);
  for (const id of ['projectPickFilesBtn','projectPickZipBtn','projectPickFolderBtn','projectImportStartBtn','projectImportPauseBtn','projectVaultList','projectVaultDetail']) {
    assert.match(template, new RegExp(`id="${id}"`));
  }
});

test('Large import ceiling is decimal 500 MB for selected and expanded data', () => {
  assert.match(vault, /MAX_IMPORT_BYTES = 500_000_000/);
  assert.match(vault, /MAX_EXPANDED_BYTES = 500_000_000/);
  assert.match(template, /500 MB selected input/);
  assert.match(template, /500 MB extracted\/stored contents/);
});

test('Build embeds the streaming Project Vault runtime in the app HTML', () => {
  assert.match(template, /__NEXUS_PROJECT_VAULT_SCRIPT__/);
  assert.match(build, /src\/storage\/project-vault\.js/);
  assert.match(build, /__NEXUS_PROJECT_VAULT_SCRIPT__/);
  assert.doesNotMatch(template, /NexusProjectFiles/);
});

test('PWA cache version is bumped for the Core 0.33 release', () => {
  assert.match(worker, /nexus-core-0\.33\.2-shell/);
});

test('Project Vault includes an opt-in local content-index workflow in the real Studio panel', () => {
  for (const id of ['projectContentIndexHeading','projectBuildIndexBtn','projectCancelIndexBtn','projectContentIndexProgress','projectContentIndexStatus','projectContentSearchInput','projectContentSearchBtn','projectContentSearchResults']) {
    assert.match(template, new RegExp(`id="${id}"`));
  }
  assert.match(template, /Build \/ refresh local index/);
  assert.match(template, /Cancel indexing/);
  assert.match(template, /Nothing is sent to AI unless you explicitly add a result to Ask/);
  assert.match(template, /the index is local browser data, not encrypted/i);
  assert.match(template, /detection is heuristic and can miss secrets/i);
  assert.match(template, /2,000 text files, 1 MiB per file and 32 MiB total text scanned/);
});

test('Project content indexing is bounded, text-only and explicitly user initiated', () => {
  assert.match(vault, /MAX_INDEX_FILE_BYTES = 1 \* MiB/);
  assert.match(vault, /MAX_INDEX_TOTAL_BYTES = 32 \* MiB/);
  assert.match(vault, /MAX_INDEX_FILES = 2000/);
  assert.match(vault, /function isIndexablePath/);
  assert.match(vault, /function containsPotentialSecret/);
  assert.match(vault, /await hasher\.finish\(\)/);
  assert.match(vault, /project\.searchIndexStatus = 'stale'/);
  assert.match(vault, /async function searchProjectContent/);
  assert.match(vault, /async function insertSearchResultIntoAsk/);
  assert.match(vault, /async function verifySearchResultSource/);
  assert.match(vault, /BM25-style|idf \* \(tf/);
  assert.doesNotMatch(vault, /fetch\s*\(/);
});

test('Project search only inserts an excerpt after the user activates the result action', () => {
  assert.match(vault, /action\.addEventListener\('click', async \(\) => \{ action\.disabled = true; try \{ await insertSearchResultIntoAsk\(result\)/);
  assert.match(vault, /Review it before sending/);
  assert.match(vault, /No file was sent automatically/);
  assert.match(vault, /actual OPFS bytes at the point of handoff/);
  assert.match(vault, /SHA-256:/);
});
