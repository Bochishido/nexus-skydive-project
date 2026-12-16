/** Build the self-contained Android-friendly index.html with tested memory core. */
import { readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const root = process.cwd();
const templatePath = resolve(root, 'index.template.html');
const memoryPath = resolve(root, 'src/memory/store.mjs');
const storagePath = resolve(root, 'src/storage/durable-workspace.mjs');
const projectVaultPath = resolve(root, 'src/storage/project-vault.js');
const integrityPath = resolve(root, 'src/crypto/integrity.mjs');
const taskRuntimePath = resolve(root, 'src/runtime/task-runner.mjs');
const simulationPath = resolve(root, 'src/simulation/gridworld.mjs');
const agentRuntimePath = resolve(root, 'src/runtime/agent-runtime.mjs');
const localAgentToolsPath = resolve(root, 'src/runtime/local-agent-tools.mjs');
const agentStorePath = resolve(root, 'src/storage/agent-run-store.mjs');
const controlledGatewayPath = resolve(root, 'src/gateway/controlled-tool-gateway.mjs');
const outputPath = resolve(root, 'index.html');
let template = await readFile(templatePath, 'utf8');
let memory = await readFile(memoryPath, 'utf8');
let storage = await readFile(storagePath, 'utf8');
let projectVault = await readFile(projectVaultPath, 'utf8');
let integrityRuntime = await readFile(integrityPath, 'utf8');
let taskRuntime = await readFile(taskRuntimePath, 'utf8');
let simulationRuntime = await readFile(simulationPath, 'utf8');
let agentRuntime = await readFile(agentRuntimePath, 'utf8');
let localAgentTools = await readFile(localAgentToolsPath, 'utf8');
let agentStore = await readFile(agentStorePath, 'utf8');
let controlledGateway = await readFile(controlledGatewayPath, 'utf8');
const storageMarker = '/*__NEXUS_STORAGE_CORE__*/';
if (template.split(storageMarker).length !== 2) throw new Error('Expected exactly one NEXUS storage core marker.');
storage = storage
  .replace(/^export\s+const\s+/gm, 'const ')
  .replace(/^export\s+async\s+function\s+/gm, 'async function ')
  .replace(/^export\s+function\s+/gm, 'function ');
if (/^export\s/m.test(storage)) throw new Error('Untransformed module export in durable workspace storage.');
template = template.replace(storageMarker, `/* Inlined from src/storage/durable-workspace.mjs by scripts/build-index.mjs */\n${storage}`);
const integrityMarker = '/*__NEXUS_INTEGRITY_CORE__*/';
if (template.split(integrityMarker).length !== 2) throw new Error('Expected exactly one NEXUS integrity core marker.');
integrityRuntime = integrityRuntime
  .replace(/^export\s+async\s+function\s+/gm, 'async function ')
  .replace(/^export\s+function\s+/gm, 'function ');
if (/^export\s/m.test(integrityRuntime)) throw new Error('Untransformed export in integrity core.');
template = template.replace(integrityMarker, `/* Inlined from src/crypto/integrity.mjs by scripts/build-index.mjs */\n${integrityRuntime}`);
const taskMarker = '/*__NEXUS_TASK_RUNTIME__*/';
if (template.split(taskMarker).length !== 2) throw new Error('Expected exactly one NEXUS task runtime marker.');
taskRuntime = taskRuntime
  .replace(/^import\s+\{[^}]+\}\s+from\s+['"][^'"]+['"];?\s*$/gm, '')
  .replace(/^export\s+const\s+/gm, 'const ')
  .replace(/^export\s+async\s+function\s+/gm, 'async function ')
  .replace(/^export\s+function\s+/gm, 'function ');
if (/^export\s/m.test(taskRuntime)) throw new Error('Untransformed module export in task runtime.');
template = template.replace(taskMarker, `/* Inlined from src/runtime/task-runner.mjs by scripts/build-index.mjs */\n${taskRuntime}`);
const simulationMarker = '/*__NEXUS_SIMULATION_RUNTIME__*/';
if (template.split(simulationMarker).length !== 2) throw new Error('Expected exactly one NEXUS simulation runtime marker.');
simulationRuntime = simulationRuntime
  .replace(/^export\s+const\s+/gm, 'const ')
  .replace(/^export\s+function\s+/gm, 'function ');
if (/^export\s/m.test(simulationRuntime)) throw new Error('Untransformed module export in simulation runtime.');
template = template.replace(simulationMarker, `/* Inlined from src/simulation/gridworld.mjs by scripts/build-index.mjs */\n${simulationRuntime}`);
const agentRuntimeMarker = '/*__NEXUS_AGENT_RUNTIME__*/';
if (template.split(agentRuntimeMarker).length !== 2) throw new Error('Expected exactly one NEXUS agent runtime marker.');
agentRuntime = agentRuntime
  .replace(/^import\s+\{[^}]+\}\s+from\s+['"][^'"]+['"];?\s*$/gm, '')
  .replace(/^export\s+const\s+/gm, 'const ')
  .replace(/^export\s+class\s+/gm, 'class ')
  .replace(/^export\s+async\s+function\s+/gm, 'async function ')
  .replace(/^export\s+function\s+/gm, 'function ');
if (/^export\s/m.test(agentRuntime)) throw new Error('Untransformed module export in agent runtime.');
template = template.replace(agentRuntimeMarker, () => `/* Inlined from src/runtime/agent-runtime.mjs by scripts/build-index.mjs */\n${agentRuntime}`);
const localAgentToolsMarker = '/*__NEXUS_LOCAL_AGENT_TOOLS__*/';
if (template.split(localAgentToolsMarker).length !== 2) throw new Error('Expected exactly one NEXUS local agent tools marker.');
localAgentTools = localAgentTools
  .replace(/^export\s+const\s+/gm, 'const ')
  .replace(/^export\s+function\s+/gm, 'function ');
if (/^export\s/m.test(localAgentTools)) throw new Error('Untransformed module export in local agent tools.');
template = template.replace(localAgentToolsMarker, () => `const { LOCAL_AGENT_TOOL_REGISTRY, createLocalAgentToolExecutor } = (() => {\n/* Inlined from src/runtime/local-agent-tools.mjs by scripts/build-index.mjs */\n${localAgentTools}\nreturn { LOCAL_AGENT_TOOL_REGISTRY, createLocalAgentToolExecutor };\n})();`);
const agentStoreMarker = '/*__NEXUS_AGENT_RUN_STORE__*/';
if (template.split(agentStoreMarker).length !== 2) throw new Error('Expected exactly one NEXUS agent run store marker.');
agentStore = agentStore
  .replace(/^import\s+\{[^}]+\}\s+from\s+['"][^'"]+['"];?\s*$/gm, '')
  .replace(/^export\s+const\s+/gm, 'const ')
  .replace(/^export\s+function\s+/gm, 'function ');
if (/^import\s|^export\s/m.test(agentStore)) throw new Error('Untransformed import/export in agent run store.');
template = template.replace(agentStoreMarker, () => `/* Inlined from src/storage/agent-run-store.mjs by scripts/build-index.mjs */\n${agentStore}`);
const gatewayMarker = '/*__NEXUS_CONTROLLED_GATEWAY__*/';
if (template.split(gatewayMarker).length !== 2) throw new Error('Expected exactly one NEXUS controlled gateway marker.');
controlledGateway = controlledGateway.replace(/^export\s+const\s+/gm, 'const ').replace(/^export\s+async\s+function\s+/gm, 'async function ').replace(/^export\s+function\s+/gm, 'function ');
if (/^export\s/m.test(controlledGateway)) throw new Error('Untransformed export in controlled gateway module.');
template = template.replace(gatewayMarker, () => `const { validateArtifactInput, buildStaticArtifactDocument, buildMarkdownArtifactDocument, MAX_ARTIFACT_BYTES } = (() => {\n/* Inlined in an isolated closure from src/gateway/controlled-tool-gateway.mjs */\n${controlledGateway}\nreturn { validateArtifactInput, buildStaticArtifactDocument, buildMarkdownArtifactDocument, MAX_ARTIFACT_BYTES };\n})();`);
const marker = '/*__NEXUS_MEMORY_CORE__*/';
if (template.split(marker).length !== 2) throw new Error('Expected exactly one NEXUS memory core marker.');
memory = memory
  .replace(/^export\s+const\s+/gm, 'const ')
  .replace(/^export\s+function\s+/gm, 'function ');
if (/^export\s/m.test(memory)) throw new Error('Untransformed module export in memory core.');
template = template.replace(marker, `/* Inlined from src/memory/store.mjs by scripts/build-index.mjs */\n${memory}`);
const vaultMarker = '/*__NEXUS_PROJECT_VAULT_SCRIPT__*/';
if (template.split(vaultMarker).length !== 2) throw new Error('Expected exactly one NEXUS Project Vault script marker.');
template = template.replace(vaultMarker, `/* Inlined from src/storage/project-vault.js by scripts/build-index.mjs */\n${projectVault}`);
await writeFile(outputPath, template, 'utf8');
console.log('Built self-contained index.html');
