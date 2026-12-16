/**
 * Build the standalone Agent API Dashboard worker with all source modules inlined.
 * Durable Workflow entrypoint and Durable Object class are deployed separately via Wrangler.
 */
import { readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const root = process.cwd();
const read = path => readFile(resolve(root, path), 'utf8');
const parentRead = path => readFile(resolve(root, '../../', path), 'utf8');
const [adapterRaw, researchRaw, taskRuntimeRaw, gatewayRaw, controlRaw, apiExecutionRaw, workerRaw] = await Promise.all([
  read('src/adapters/cloudflare-workers-ai.mjs'),
  read('src/research/engine.mjs'),
  read('src/runtime/agent-task-workflow.mjs'),
  parentRead('src/gateway/controlled-tool-gateway.mjs'),
  parentRead('src/runtime/nexus-control-plane-client.mjs'),
  parentRead('src/runtime/nexus-api-execution.mjs'),
  read('worker/index.js'),
]);

const stripExports = source => source
  .replace(/^export\s+const\s+/gm, 'const ')
  .replace(/^export\s+async\s+function\s+/gm, 'async function ')
  .replace(/^export\s+function\s+/gm, 'function ');

const adapter = stripExports(adapterRaw);
const research = stripExports(researchRaw);
let taskRuntime = stripExports(taskRuntimeRaw);
const gateway = stripExports(gatewayRaw);
// The standalone API worker has its own output schema/prompt constants.
taskRuntime = taskRuntime.replace(/\bPLAN_SCHEMA\b/g, 'AGENT_PLAN_SCHEMA').replace(/\bRESEARCH_SYSTEM_PROMPT\b/g, 'AGENT_RESEARCH_SYSTEM_PROMPT');
let control = stripExports(controlRaw);
let apiExecution = stripExports(apiExecutionRaw);
let worker = workerRaw;

taskRuntime = taskRuntime.replace(/^import \{[\s\S]*?\} from '\.\.\/adapters\/cloudflare-workers-ai\.mjs';\s*\n/m, '');
taskRuntime = taskRuntime.replace(/^import \{[\s\S]*?\} from '\.\.\/research\/engine\.mjs';\s*\n/m, '');
taskRuntime = taskRuntime.replace(/^import \{[\s\S]*?\} from '\.\.\/\.\.\/\.\.\/\.\.\/src\/runtime\/nexus-control-plane-client\.mjs';\s*\n/m, '');
taskRuntime = taskRuntime.replace(/^import \{ validateToolProposal, validateTransparencyEnvelope, MAX_ARTIFACT_BYTES \} from '\.\.\/\.\.\/\.\.\/\.\.\/src\/gateway\/controlled-tool-gateway\.mjs';\s*\n/m, '');
apiExecution = apiExecution.replace(/^import \{[\s\S]*?\} from '\.\/nexus-control-plane-client\.mjs';\s*\n/m, '');
worker = worker.replace(/^import \{ CLOUDFLARE_WORKERS_AI_MODEL, generateStructuredPlan \} from '\.\.\/src\/adapters\/cloudflare-workers-ai\.mjs';\s*\n/m, '');
worker = worker.replace(/^import \{[\s\S]*?\} from '\.\.\/src\/research\/engine\.mjs';\s*\n/m, '');
worker = worker.replace(/^import \{[\s\S]*?\} from '\.\.\/src\/runtime\/agent-task-workflow\.mjs';\s*\n/m, '');
worker = worker.replace(/^import \{[\s\S]*?\} from '\.\.\/\.\.\/\.\.\/src\/runtime\/nexus-control-plane-client\.mjs';\s*\n/m, '');
worker = worker.replace(/^import \{ executeManagedRequest, controlPlaneErrorResponse \} from '\.\.\/\.\.\/\.\.\/src\/runtime\/nexus-api-execution\.mjs';\s*\n/m, '');

const all = `${taskRuntime}\n${worker}`;
for (const unresolved of [
  "from '../adapters/cloudflare-workers-ai.mjs'",
  "from '../research/engine.mjs'",
  "from '../../../../src/runtime/nexus-control-plane-client.mjs'",
  "from '../src/runtime/agent-task-workflow.mjs'",
  "from '../../../src/runtime/nexus-control-plane-client.mjs'",
  "from '../../../src/runtime/nexus-api-execution.mjs'",
]) {
  if (all.includes(unresolved)) throw new Error(`Could not remove module import: ${unresolved}`);
}
if (apiExecution.includes("from './nexus-control-plane-client.mjs'")) throw new Error('Could not remove control-plane client import.');
if (!gateway.includes('function validateToolProposal') || !taskRuntime.includes('async function runAgentTaskWorkflow') || !control.includes('function runModelWithControls') ||
    !apiExecution.includes('async function executeManagedRequest') || !adapter.includes('const CLOUDFLARE_WORKERS_AI_MODEL') ||
    !research.includes('function validateResearchRequest')) {
  throw new Error('One or more Agent API bundle dependencies were not transformed.');
}

const bundle = [
  '/* GENERATED FILE — edit source modules under src/ and the parent NEXUS src/runtime control-plane modules, then run npm run build:dashboard. */',
  adapter.trim(), research.trim(), gateway.trim(), control.trim(), apiExecution.trim(), taskRuntime.trim(), worker.trim(), '',
].join('\n\n');
const outputPath = resolve(root, 'worker/dashboard-worker.js');
await writeFile(outputPath, bundle, 'utf8');
process.stdout.write(`Built ${outputPath.replace(root + '/', '')}\n`);
