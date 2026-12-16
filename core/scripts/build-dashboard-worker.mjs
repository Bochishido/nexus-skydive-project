/**
 * Build a self-contained Cloudflare Dashboard editor artifact from tested source.
 * Source modules remain authoritative in src/ and worker/.
 */
import { readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const root = process.cwd();
const read = path => readFile(resolve(root, path), 'utf8');
const [adapterRaw, researchRaw, controlRaw, apiExecutionRaw, workerRaw] = await Promise.all([
  read('src/adapters/cloudflare-workers-ai.mjs'),
  read('src/research/engine.mjs'),
  read('src/runtime/nexus-control-plane-client.mjs'),
  read('src/runtime/nexus-api-execution.mjs'),
  read('worker/index.js'),
]);

const stripExports = source => source
  .replace(/^export\s+const\s+/gm, 'const ')
  .replace(/^export\s+async\s+function\s+/gm, 'async function ')
  .replace(/^export\s+function\s+/gm, 'function ');

const adapter = stripExports(adapterRaw);
const research = stripExports(researchRaw);
let control = stripExports(controlRaw);
let apiExecution = stripExports(apiExecutionRaw);
let worker = workerRaw;

apiExecution = apiExecution.replace(
  /^import \{[\s\S]*?\} from '\.\/nexus-control-plane-client\.mjs';\s*\n/m,
  '',
);
worker = worker.replace(/^import \{ CLOUDFLARE_WORKERS_AI_MODEL, generateStructuredPlan \} from '\.\.\/src\/adapters\/cloudflare-workers-ai\.mjs';\s*\n/m, '');
worker = worker.replace(/^import \{[\s\S]*?\} from '\.\.\/src\/runtime\/nexus-control-plane-client\.mjs';\s*\n/m, '');
worker = worker.replace(/^import \{ executeManagedRequest, controlPlaneErrorResponse \} from '\.\.\/src\/runtime\/nexus-api-execution\.mjs';\s*\n/m, '');
worker = worker.replace(/^import \{[\s\S]*?\} from '\.\.\/src\/research\/engine\.mjs';\s*\n/m, '');

for (const unresolved of [
  "from '../src/adapters/cloudflare-workers-ai.mjs'",
  "from '../src/runtime/nexus-control-plane-client.mjs'",
  "from '../src/runtime/nexus-api-execution.mjs'",
  "from '../src/research/engine.mjs'",
]) {
  if (worker.includes(unresolved)) throw new Error(`Could not remove Worker module import: ${unresolved}`);
}
if (apiExecution.includes("from './nexus-control-plane-client.mjs'")) throw new Error('Could not remove control-plane client import.');
if (!adapter.includes('const CLOUDFLARE_WORKERS_AI_MODEL') || !research.includes('function validateResearchRequest') ||
    !control.includes('function runModelWithControls') || !apiExecution.includes('async function executeManagedRequest')) {
  throw new Error('One or more Phase 2 modules were not transformed as expected.');
}

const bundle = [
  '/* GENERATED FILE — edit source modules under src/ and worker/index.js, then run npm run build:dashboard. */',
  adapter.trim(), research.trim(), control.trim(), apiExecution.trim(), worker.trim(), '',
].join('\n\n');
const outputPath = resolve(root, 'worker/dashboard-worker.js');
await writeFile(outputPath, bundle, 'utf8');
process.stdout.write(`Built ${outputPath.replace(root + '/', '')}\n`);
