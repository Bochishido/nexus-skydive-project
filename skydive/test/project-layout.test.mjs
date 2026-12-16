import test from 'node:test';
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { access, readFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const repositoryRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');

test('Skydive package and canonical project identity are alpha.12', async () => {
  const manifest = JSON.parse(await readFile(path.join(repositoryRoot, 'skydive/package.json'), 'utf8'));
  assert.equal(manifest.name, 'nexus-skydive-project');
  assert.equal(manifest.version, '0.1.0-alpha.12');
});

test('Core and Skydive integration sources are present in the canonical monorepo', async () => {
  const requiredFiles = [
    'core/integrations/agent-workflow-0.16.1/worker/index.js',
    'skydive/src/computer-use-gateway.mjs',
    'skydive/src/integration/core-skydive-bridge.mjs',
    'skydive/test/integration/core-api.integration.test.mjs',
  ];
  for (const relativePath of requiredFiles) {
    await assert.doesNotReject(() => access(path.join(repositoryRoot, relativePath)), relativePath);
  }
});

test('committed alpha.12 release ZIP matches its SHA-256 manifest', async () => {
  const releaseDirectory = path.join(repositoryRoot, 'release/0.1.0-alpha.12');
  const archive = await readFile(path.join(releaseDirectory, 'NEXUS_SKYDIVE_0.1.0-alpha.12_SOURCE.zip'));
  const manifest = await readFile(path.join(releaseDirectory, 'SHA256SUMS.txt'), 'utf8');
  const actual = createHash('sha256').update(archive).digest('hex');
  assert.equal(actual, '2bdcb8213d175f41ef39e6adbf4e8e015c14d5d9cb4b01b9bfa1d1acafb68d50');
  assert.match(manifest, new RegExp(actual));
});
