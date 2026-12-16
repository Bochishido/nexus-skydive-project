import test from 'node:test';
import assert from 'node:assert/strict';
import { access, readFile, stat } from 'node:fs/promises';
import { resolve } from 'node:path';

const root = process.cwd();

test('source archive contains every required PWA build input, including both app icons', async () => {
  const required = [
    'index.template.html',
    'manifest.webmanifest',
    'sw.js',
    'assets/nexus-hero.webp',
    'icons/nexus-192.png',
    'icons/nexus-512.png',
    'downloads/START_HERE.md',
    'downloads/NEXUS_Native_Training_Workbench_0.19.ipynb',
    'downloads/NEXUS_Core_0.19.0_Native_Training_Kit.zip',
    'downloads/README_V019.md',
    'downloads/CORPUS_JSONL_SCHEMA_V019.md',
    'src/runtime/agent-runtime.mjs',
    'src/runtime/local-agent-tools.mjs',
    'src/storage/agent-run-store.mjs',
    'tests/agent-workspace-integration.test.mjs',
  ];
  for (const relative of required) await access(resolve(root, relative));
  assert.ok((await stat(resolve(root, 'icons/nexus-192.png'))).size > 10_000);
  assert.ok((await stat(resolve(root, 'icons/nexus-512.png'))).size > 30_000);
});

test('package version, visible app badge and service-worker cache use one release version', async () => {
  const pkg = JSON.parse(await readFile(resolve(root, 'package.json'), 'utf8'));
  const html = await readFile(resolve(root, 'index.template.html'), 'utf8');
  const sw = await readFile(resolve(root, 'sw.js'), 'utf8');
  assert.equal(pkg.version, '0.33.2');
  assert.match(html, /CORE 0\.33\.2/);
  assert.match(html, /appVersion:'0\.33\.2'/);
  assert.match(sw, /nexus-core-0\.33\.2-shell/);
});

test('agent modules are bundled in an isolated scope so inlined helpers cannot collide', async () => {
  const build = await readFile(resolve(root, 'scripts/build-index.mjs'), 'utf8');
  const generated = await readFile(resolve(root, 'index.html'), 'utf8');
  assert.match(build, /LOCAL_AGENT_TOOL_REGISTRY, createLocalAgentToolExecutor/);
  assert.match(build, /\(\(\) => \{/);
  assert.match(generated, /const \{ LOCAL_AGENT_TOOL_REGISTRY, createLocalAgentToolExecutor \} = \(\(\) => \{/);
});
