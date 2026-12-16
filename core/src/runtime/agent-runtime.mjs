import { sealSha256Record, verifySha256Record } from '../crypto/integrity.mjs';
/**
 * NEXUS Core 0.15 — policy-gated agent orchestration primitives.
 * This module has no network, filesystem, storage, model, or tool-execution access.
 * A trusted host must supply those integrations and persist every returned checkpoint.
 */
export const AGENT_RUN_SCHEMA = 'nexus-agent-run-0.15';
export const AGENT_CHECKPOINT_SCHEMA = 'nexus-agent-checkpoint-0.15';
export const AGENT_EVENT_LIMIT = 300;
export const AGENT_MAX_STEPS = 30;
export const AGENT_MAX_RESULT_BYTES = 24_000;

const SAFE_ID = /^[a-z][a-z0-9-]{1,39}$/;
const RUN_ID = /^[a-zA-Z0-9_-]{5,64}$/;
const DANGEROUS_KEYS = new Set(['__proto__', 'prototype', 'constructor']);
const JSON_TYPES = new Set(['object', 'array', 'string', 'number', 'integer', 'boolean', 'null']);
const RISKS = new Set(['read_only', 'local_write', 'external_write', 'irreversible']);
const RUN_STATES = new Set(['planned', 'running', 'paused', 'interrupted', 'awaiting_approval', 'ready_for_review', 'completed', 'failed', 'cancelled']);
const STEP_STATES = new Set(['queued', 'awaiting_approval', 'running', 'completed', 'failed', 'interrupted', 'cancelled']);

export class AgentRuntimeError extends Error {
  constructor(code) { super(code); this.name = 'AgentRuntimeError'; this.code = code; }
}
const fail = code => { throw new AgentRuntimeError(code); };
const isAgentPlainObject = value => !!value && typeof value === 'object' && !Array.isArray(value) &&
  (Object.getPrototypeOf(value) === Object.prototype || Object.getPrototypeOf(value) === null) &&
  Object.keys(value).every(key => !DANGEROUS_KEYS.has(key));

export function canonicalJson(value) {
  if (value === null || typeof value === 'string' || typeof value === 'boolean') return JSON.stringify(value);
  if (typeof value === 'number' && Number.isFinite(value)) return JSON.stringify(value);
  if (Array.isArray(value)) return `[${value.map(canonicalJson).join(',')}]`;
  if (isAgentPlainObject(value)) return `{${Object.keys(value).sort().map(key => `${JSON.stringify(key)}:${canonicalJson(value[key])}`).join(',')}}`;
  fail('NON_JSON_DATA');
}
function clone(value) { return JSON.parse(canonicalJson(value)); }
function timestamp(value) {
  const date = value === undefined ? new Date() : new Date(value);
  if (!Number.isFinite(date.getTime())) fail('INVALID_TIMESTAMP');
  return date.toISOString();
}
/** One-time verifier for pre-0.30 IndexedDB records; new records require SHA-256 envelopes. */
function legacyPayloadChecksum(run) {
  const body = clone(run); delete body.checksum;
  const text = canonicalJson(body); let hash = 0x811c9dc5;
  for (let index = 0; index < text.length; index += 1) { hash ^= text.charCodeAt(index); hash = Math.imul(hash, 0x01000193); }
  return (hash >>> 0).toString(16).padStart(8, '0');
}
export function agentRunChecksum(run) { return String(Number.isInteger(run?.revision) ? run.revision : 0); }
export function verifyLegacyAgentRun(run) { return !!run && typeof run.checksum === 'string' && run.checksum === legacyPayloadChecksum(run); }

function toolIndex(registry) {
  if (!Array.isArray(registry) || registry.length === 0) fail('EMPTY_TOOL_REGISTRY');
  const index = new Map();
  for (const tool of registry) {
    if (!isAgentPlainObject(tool)) fail('INVALID_TOOL_DESCRIPTOR');
    if (typeof tool.name !== 'string' || !SAFE_ID.test(tool.name) || index.has(tool.name)) fail('INVALID_OR_DUPLICATE_TOOL_NAME');
    if (!RISKS.has(tool.risk)) fail('INVALID_TOOL_RISK');
    if (!isAgentPlainObject(tool.inputSchema)) fail('INVALID_TOOL_SCHEMA');
    if (typeof tool.permission !== 'string' || !tool.permission.trim()) fail('TOOL_PERMISSION_REQUIRED');
    if (tool.enabled !== undefined && typeof tool.enabled !== 'boolean') fail('INVALID_TOOL_ENABLED_FLAG');
    if (tool.requiresApproval !== undefined && typeof tool.requiresApproval !== 'boolean') fail('INVALID_TOOL_APPROVAL_FLAG');
    if (tool.maxResultBytes !== undefined && (!Number.isInteger(tool.maxResultBytes) || tool.maxResultBytes < 1 || tool.maxResultBytes > AGENT_MAX_RESULT_BYTES)) fail('INVALID_TOOL_RESULT_LIMIT');
    canonicalJson(tool);
    index.set(tool.name, clone(tool));
  }
  return index;
}

function validateSchema(value, schema, path = '$') {
  if (!isAgentPlainObject(schema) || !JSON_TYPES.has(schema.type)) fail('INVALID_TOOL_SCHEMA');
  const type = schema.type;
  const valid = type === 'object' ? isAgentPlainObject(value)
    : type === 'array' ? Array.isArray(value)
    : type === 'string' ? typeof value === 'string'
    : type === 'number' ? typeof value === 'number' && Number.isFinite(value)
    : type === 'integer' ? Number.isInteger(value)
    : type === 'boolean' ? typeof value === 'boolean'
    : value === null;
  if (!valid) fail(`ARGUMENT_TYPE:${path}`);
  if (type === 'object') {
    const properties = schema.properties ?? {};
    const required = schema.required ?? [];
    if (!isAgentPlainObject(properties) || !Array.isArray(required) || !required.every(key => typeof key === 'string')) fail('INVALID_TOOL_SCHEMA');
    if (required.some(key => !Object.hasOwn(value, key))) fail(`ARGUMENT_REQUIRED:${path}`);
    if (schema.additionalProperties === false && Object.keys(value).some(key => !Object.hasOwn(properties, key))) fail(`ARGUMENT_UNKNOWN_PROPERTY:${path}`);
    for (const [key, item] of Object.entries(value)) if (Object.hasOwn(properties, key)) validateSchema(item, properties[key], `${path}.${key}`);
  } else if (type === 'array') {
    if (value.length < (schema.minItems ?? 0) || value.length > (schema.maxItems ?? 100)) fail(`ARGUMENT_ARRAY_LENGTH:${path}`);
    if (schema.items) value.forEach((item, index) => validateSchema(item, schema.items, `${path}[${index}]`));
  } else if (type === 'string') {
    if (value.length < (schema.minLength ?? 0) || value.length > (schema.maxLength ?? 20_000)) fail(`ARGUMENT_STRING_LENGTH:${path}`);
    if (schema.enum && !schema.enum.includes(value)) fail(`ARGUMENT_ENUM:${path}`);
  } else if (type === 'number' || type === 'integer') {
    if (schema.minimum !== undefined && value < schema.minimum) fail(`ARGUMENT_MINIMUM:${path}`);
    if (schema.maximum !== undefined && value > schema.maximum) fail(`ARGUMENT_MAXIMUM:${path}`);
  }
}

function validatePlan(plan, registry, budget) {
  if (!Array.isArray(plan) || plan.length < 1 || plan.length > Math.min(AGENT_MAX_STEPS, budget.maxSteps)) fail('PLAN_STEP_COUNT');
  const tools = toolIndex(registry);
  const ids = new Set();
  const steps = plan.map((raw, index) => {
    if (!isAgentPlainObject(raw)) fail('INVALID_PLAN_STEP');
    if (typeof raw.id !== 'string' || !SAFE_ID.test(raw.id) || ids.has(raw.id)) fail('INVALID_OR_DUPLICATE_STEP_ID');
    ids.add(raw.id);
    const tool = tools.get(raw.tool);
    if (!tool || tool.enabled === false) fail('TOOL_NOT_REGISTERED_OR_DISABLED');
    const args = raw.arguments ?? {};
    validateSchema(args, tool.inputSchema);
    const dependencies = raw.dependsOn ?? [];
    if (!Array.isArray(dependencies) || dependencies.some(item => typeof item !== 'string') || new Set(dependencies).size !== dependencies.length) fail('INVALID_DEPENDENCIES');
    const title = raw.title ?? `Step ${index + 1}`;
    if (typeof title !== 'string' || title.length < 1 || title.length > 120) fail('INVALID_STEP_TITLE');
    const maxAttempts = raw.maxAttempts ?? 2;
    if (!Number.isInteger(maxAttempts)) fail('INVALID_MAX_ATTEMPTS');
    return {
      id: raw.id, title, tool: raw.tool,
      toolDescriptor: canonicalJson(tool), arguments: clone(args),
      argumentsCanonical: canonicalJson(args), dependsOn: [...dependencies],
      status: 'queued', attemptCount: 0, maxAttempts: Math.max(1, Math.min(3, maxAttempts)),
      approval: null, result: null, error: null, retryEligible: false,
      startedAt: null, completedAt: null,
    };
  });
  const byId = new Map(steps.map(step => [step.id, step]));
  for (const step of steps) {
    if (step.dependsOn.some(dep => dep === step.id || !byId.has(dep))) fail('INVALID_DEPENDENCY_REFERENCE');
  }
  const visiting = new Set();
  const visited = new Set();
  function visit(id) {
    if (visiting.has(id)) fail('PLAN_DEPENDENCY_CYCLE');
    if (visited.has(id)) return;
    visiting.add(id);
    for (const dep of byId.get(id).dependsOn) visit(dep);
    visiting.delete(id);
    visited.add(id);
  }
  for (const step of steps) visit(step.id);
  return steps;
}

function ensureRun(run) {
  if (!isAgentPlainObject(run) || run.schemaVersion !== AGENT_RUN_SCHEMA || !Array.isArray(run.steps) || !Array.isArray(run.events)) fail('INVALID_AGENT_RUN');
  if (!RUN_STATES.has(run.status) || !Number.isInteger(run.revision) || run.revision < 1 || !Number.isInteger(run.toolCallsUsed)) fail('INVALID_AGENT_RUN_STATE');
  if (!run.budget || !Number.isInteger(run.budget.maxSteps) || !Number.isInteger(run.budget.maxToolCalls) || !Number.isInteger(run.budget.maxElapsedMs)) fail('INVALID_AGENT_RUN_BUDGET');
  if (run.steps.length < 1 || run.steps.length > AGENT_MAX_STEPS) fail('INVALID_AGENT_RUN_STEPS');
  const ids = new Set();
  for (const step of run.steps) {
    if (!isAgentPlainObject(step) || typeof step.id !== 'string' || !SAFE_ID.test(step.id) || ids.has(step.id) || !STEP_STATES.has(step.status)) fail('INVALID_AGENT_RUN_STEP');
    ids.add(step.id);
  }
  if (run.integrityRevision !== undefined && run.integrityRevision !== run.revision) fail('INVALID_AGENT_RUN_CHECKPOINT_REVISION');
  return run;
}
export function validateAgentRun(run) { try { ensureRun(run); return true; } catch { return false; } }

function touch(run, at, type, message, stepId) {
  run.revision += 1;
  run.updatedAt = timestamp(at);
  run.checkpointAt = run.updatedAt;
  const event = { sequence: run.revision, at: run.updatedAt, type, message: String(message).slice(0, 240) };
  if (stepId) event.stepId = stepId;
  run.events.push(event);
  if (run.events.length > AGENT_EVENT_LIMIT) run.events = run.events.slice(-AGENT_EVENT_LIMIT);
  run.integrityRevision = run.revision;
  delete run.checksum;
  return run;
}

export function createAgentRun(input, registry, options = {}) {
  if (!isAgentPlainObject(input)) fail('INVALID_AGENT_INPUT');
  const objective = typeof input.objective === 'string' ? input.objective.trim() : '';
  const successCriteria = typeof input.successCriteria === 'string' ? input.successCriteria.trim() : '';
  if (objective.length < 8 || objective.length > 2_000) fail('OBJECTIVE_LENGTH');
  if (successCriteria.length < 8 || successCriteria.length > 1_000) fail('SUCCESS_CRITERIA_LENGTH');
  const raw = input.budget ?? {};
  if (!isAgentPlainObject(raw)) fail('INVALID_BUDGET');
  const budget = { maxSteps: raw.maxSteps ?? 12, maxToolCalls: raw.maxToolCalls ?? 30, maxElapsedMs: raw.maxElapsedMs ?? 3_600_000 };
  if (Object.values(budget).some(value => !Number.isInteger(value))) fail('INVALID_BUDGET');
  if (budget.maxSteps < 1 || budget.maxSteps > AGENT_MAX_STEPS || budget.maxToolCalls < 1 || budget.maxToolCalls > 100 || budget.maxElapsedMs < 1_000 || budget.maxElapsedMs > 86_400_000) fail('BUDGET_OUT_OF_RANGE');
  const steps = validatePlan(input.plan, registry, budget);
  const createdAt = timestamp(options.now);
  const id = options.id ?? `nx15-${Date.parse(createdAt).toString(16)}`;
  if (typeof id !== 'string' || !RUN_ID.test(id)) fail('INVALID_RUN_ID');
  const run = {
    schemaVersion: AGENT_RUN_SCHEMA, id, objective, successCriteria,
    status: 'planned', paused: false, createdAt, updatedAt: createdAt, checkpointAt: createdAt,
    revision: 1, budget, toolCallsUsed: 0, steps, events: [],
    verification: null, completionReview: null, integrityRevision: 1,
  };
  run.events.push({ sequence: 1, at: createdAt, type: 'RUN_CREATED', message: 'A proposed plan was validated. No tools were executed.' });
  run.integrityRevision = run.revision;
  return run;
}

export function nextAgentStep(runInput) {
  const run = ensureRun(runInput);
  if (['paused', 'interrupted', 'failed', 'cancelled', 'completed', 'ready_for_review'].includes(run.status)) return null;
  const completed = new Set(run.steps.filter(step => step.status === 'completed').map(step => step.id));
  const step = run.steps.find(item => ['queued', 'awaiting_approval'].includes(item.status) && item.dependsOn.every(dep => completed.has(dep)));
  return step ? clone(step) : null;
}

export function prepareStepForApproval(runInput, stepId, registry, options = {}) {
  const run = clone(ensureRun(runInput));
  const step = run.steps.find(item => item.id === stepId);
  if (!step || step.status !== 'queued') fail('STEP_NOT_APPROVABLE');
  if (nextAgentStep(run)?.id !== stepId) fail('DEPENDENCY_NOT_COMPLETED');
  const tool = toolIndex(registry).get(step.tool);
  if (!tool || tool.enabled === false) fail('TOOL_NOT_REGISTERED_OR_DISABLED');
  if (canonicalJson(tool) !== step.toolDescriptor) fail('TOOL_DESCRIPTOR_CHANGED');
  validateSchema(step.arguments, tool.inputSchema);
  if (tool.risk === 'read_only' && tool.requiresApproval !== true) fail('APPROVAL_NOT_REQUIRED');
  step.status = 'awaiting_approval';
  run.status = 'awaiting_approval';
  return touch(run, options.now, 'STEP_AWAITING_APPROVAL', 'Side-effecting operation is waiting for human approval.', stepId);
}

export function approveAgentStep(runInput, stepId, options = {}) {
  const run = clone(ensureRun(runInput));
  if (run.status !== 'awaiting_approval') fail('RUN_NOT_AWAITING_APPROVAL');
  if (options.approved !== true || typeof options.reviewer !== 'string' || !options.reviewer.trim()) fail('EXPLICIT_APPROVAL_REQUIRED');
  const step = run.steps.find(item => item.id === stepId);
  if (!step || step.status !== 'awaiting_approval') fail('STEP_NOT_APPROVABLE');
  step.approval = {
    approved: true, reviewer: options.reviewer.trim().slice(0, 100), at: timestamp(options.now),
    scope: `${run.id}:${stepId}`, argumentsCanonical: canonicalJson(step.arguments),
    toolDescriptor: step.toolDescriptor,
  };
  step.status = 'queued';
  run.status = 'planned';
  return touch(run, options.now, 'STEP_APPROVED', 'Reviewer approved this exact step and its current arguments.', stepId);
}

export function beginAgentStep(runInput, stepId, registry, options = {}) {
  const run = clone(ensureRun(runInput));
  if (run.paused || run.status === 'paused') fail('RUN_PAUSED');
  if (['cancelled', 'completed', 'ready_for_review', 'failed'].includes(run.status)) fail('RUN_NOT_EXECUTABLE');
  const step = run.steps.find(item => item.id === stepId);
  if (!step || step.status !== 'queued') fail('STEP_NOT_QUEUED');
  if (nextAgentStep(run)?.id !== stepId) fail('DEPENDENCY_NOT_COMPLETED');
  const tool = toolIndex(registry).get(step.tool);
  if (!tool || tool.enabled === false) fail('TOOL_NOT_REGISTERED_OR_DISABLED');
  if (canonicalJson(tool) !== step.toolDescriptor) fail('TOOL_DESCRIPTOR_CHANGED');
  validateSchema(step.arguments, tool.inputSchema);
  const needsApproval = tool.risk !== 'read_only' || tool.requiresApproval === true;
  const approval = step.approval;
  if (needsApproval && !(approval?.approved === true && approval.scope === `${run.id}:${stepId}` && approval.argumentsCanonical === canonicalJson(step.arguments) && approval.toolDescriptor === step.toolDescriptor)) fail('APPROVAL_REQUIRED');
  const at = timestamp(options.now);
  if (Date.parse(at) - Date.parse(run.createdAt) > run.budget.maxElapsedMs) fail('ELAPSED_TIME_BUDGET_EXCEEDED');
  if (run.toolCallsUsed >= run.budget.maxToolCalls) fail('TOOL_CALL_BUDGET_EXCEEDED');
  if (step.attemptCount >= step.maxAttempts) fail('ATTEMPT_LIMIT_REACHED');
  const permissions = new Set(options.grantedPermissions ?? []);
  if (!permissions.has(tool.permission)) fail('PERMISSION_DENIED');
  step.status = 'running';
  step.attemptCount += 1;
  step.startedAt = at;
  step.error = null;
  run.toolCallsUsed += 1;
  run.status = 'running';
  touch(run, options.now, 'TOOL_CALL_STARTED', `Started registered tool ${step.tool}.`, stepId);
  const envelope = {
    runId: run.id, stepId, tool: tool.name, arguments: clone(step.arguments),
    permission: tool.permission, risk: tool.risk, requiresApproval: needsApproval,
    toolDescriptor: step.toolDescriptor,
    approval: needsApproval ? clone(approval) : null,
    idempotencyKey: `${run.id}:${stepId}`,
    resultMaxBytes: Math.min(tool.maxResultBytes ?? AGENT_MAX_RESULT_BYTES, AGENT_MAX_RESULT_BYTES),
  };
  return { run, envelope };
}

export function completeAgentStep(runInput, stepId, result, options = {}) {
  const run = clone(ensureRun(runInput));
  const step = run.steps.find(item => item.id === stepId);
  if (!step || step.status !== 'running') fail('STEP_NOT_RUNNING');
  const encoded = canonicalJson(result);
  if (new TextEncoder().encode(encoded).length > AGENT_MAX_RESULT_BYTES) fail('RESULT_TOO_LARGE');
  step.result = clone(result);
  step.status = 'completed';
  step.completedAt = timestamp(options.now);
  step.error = null;
  run.status = run.status === 'paused' ? 'paused' : run.steps.every(item => item.status === 'completed') ? 'ready_for_review' : 'planned';
  return touch(run, options.now, 'STEP_COMPLETED', 'Registered tool result recorded.', stepId);
}

export function failAgentStep(runInput, stepId, error, options = {}) {
  const run = clone(ensureRun(runInput));
  const step = run.steps.find(item => item.id === stepId);
  if (!step || step.status !== 'running') fail('STEP_NOT_RUNNING');
  step.error = String(error).slice(0, 500);
  step.retryEligible = options.retryable !== false && step.attemptCount < step.maxAttempts;
  step.status = 'failed';
  step.approval = null;
  run.status = 'failed';
  return touch(run, options.now, 'TOOL_CALL_FAILED', 'Run stopped. Any retry requires review and fresh approval.', stepId);
}

export function retryFailedStep(runInput, stepId, options = {}) {
  const run = clone(ensureRun(runInput));
  const step = run.steps.find(item => item.id === stepId);
  if (options.reviewed !== true) fail('RETRY_REVIEW_REQUIRED');
  if (!step || step.status !== 'failed' || step.retryEligible !== true) fail('STEP_NOT_RETRY_ELIGIBLE');
  if (step.attemptCount >= step.maxAttempts) fail('ATTEMPT_LIMIT_REACHED');
  const completed = new Set(run.steps.filter(item => item.status === 'completed').map(item => item.id));
  if (!step.dependsOn.every(dep => completed.has(dep))) fail('DEPENDENCY_NOT_COMPLETED');
  step.status = 'queued'; step.retryEligible = false; step.approval = null; step.error = null;
  run.status = 'planned';
  return touch(run, options.now, 'FAILED_STEP_REQUEUED', 'Reviewer inspected the failure; retry is queued but not executed.', stepId);
}

export function pauseAgentRun(runInput, options = {}) {
  const run = clone(ensureRun(runInput));
  if (['completed', 'cancelled'].includes(run.status)) fail('RUN_TERMINAL');
  run.paused = true; run.status = 'paused';
  return touch(run, options.now, 'RUN_PAUSED', 'Run paused. Host must also cancel any active tool request.');
}
export function resumeAgentRun(runInput, options = {}) {
  const run = clone(ensureRun(runInput));
  if (!run.paused || run.status !== 'paused') fail('RUN_NOT_PAUSED');
  run.paused = false;
  run.status = run.steps.every(step => step.status === 'completed') ? 'ready_for_review' : 'planned';
  return touch(run, options.now, 'RUN_RESUMED', 'Run resumed. Each tool call remains subject to policy checks.');
}
export function recoverInterruptedAgentRun(runInput, options = {}) {
  const run = clone(ensureRun(runInput));
  const active = run.steps.filter(step => step.status === 'running');
  if (!active.length) return run;
  for (const step of active) {
    step.status = 'interrupted';
    step.error = 'Host stopped before a result was checkpointed. Inspect side effects before retrying.';
  }
  run.paused = false; run.status = 'interrupted';
  return touch(run, options.now, 'RUN_RECOVERED', 'Interrupted call detected; no automatic retry was performed.', active[0].id);
}
export function retryInterruptedStep(runInput, stepId, options = {}) {
  const run = clone(ensureRun(runInput));
  const step = run.steps.find(item => item.id === stepId);
  if (options.reviewed !== true) fail('SIDE_EFFECT_REVIEW_REQUIRED');
  if (!step || step.status !== 'interrupted') fail('STEP_NOT_INTERRUPTED');
  if (step.attemptCount >= step.maxAttempts) fail('ATTEMPT_LIMIT_REACHED');
  const completed = new Set(run.steps.filter(item => item.status === 'completed').map(item => item.id));
  if (!step.dependsOn.every(dep => completed.has(dep))) fail('DEPENDENCY_NOT_COMPLETED');
  step.status = 'queued'; step.retryEligible = false; step.approval = null; step.error = null;
  run.status = 'planned';
  return touch(run, options.now, 'INTERRUPTED_STEP_REQUEUED', 'Human reviewed possible side effects; fresh approval may still be required.', stepId);
}
export function cancelAgentRun(runInput, options = {}) {
  const run = clone(ensureRun(runInput));
  if (['completed', 'cancelled'].includes(run.status)) fail('RUN_TERMINAL');
  for (const step of run.steps) {
    if (['queued', 'awaiting_approval', 'failed', 'interrupted'].includes(step.status)) step.status = 'cancelled';
    else if (step.status === 'running') { step.status = 'interrupted'; step.error = 'Cancellation requested while the host tool may still be running; inspect side effects.'; }
  }
  run.paused = false; run.status = 'cancelled';
  return touch(run, options.now, 'RUN_CANCELLED', 'Run cancelled. Completed side effects are not automatically reversed.');
}
export function recordCompletionReview(runInput, input = {}, options = {}) {
  const run = clone(ensureRun(runInput));
  if (run.status !== 'ready_for_review') fail('RUN_NOT_READY_FOR_REVIEW');
  if (input.accepted !== true || typeof input.reviewer !== 'string' || !input.reviewer.trim()) fail('HUMAN_ACCEPTANCE_REQUIRED');
  if (!Array.isArray(input.checks) || input.checks.length === 0) fail('VERIFICATION_CHECKS_REQUIRED');
  const ids = new Set();
  const checks = input.checks.map(check => {
    if (!isAgentPlainObject(check) || typeof check.id !== 'string' || ids.has(check.id)) fail('INVALID_VERIFICATION_CHECK');
    if (typeof check.passed !== 'boolean' || typeof check.evidence !== 'string' || !check.evidence.trim()) fail('VERIFICATION_EVIDENCE_REQUIRED');
    ids.add(check.id);
    return { id: check.id, passed: check.passed, evidence: check.evidence.slice(0, 500) };
  });
  run.verification = { passed: checks.every(check => check.passed), checks, checkedAt: timestamp(options.now) };
  run.completionReview = { reviewer: input.reviewer.trim().slice(0, 100), accepted: true, at: timestamp(options.now) };
  run.status = run.verification.passed ? 'completed' : 'failed';
  return touch(run, options.now, 'COMPLETION_REVIEWED', 'Completion requires recorded evidence and human acceptance.');
}
export async function exportAgentCheckpoint(runInput) {
  const run = clone(ensureRun(runInput));
  const integrity = await sealSha256Record('agent-checkpoint', run.id, run);
  return { schema: AGENT_CHECKPOINT_SCHEMA, run, integrity };
}
export async function importAgentCheckpoint(packageInput) {
  if (!isAgentPlainObject(packageInput) || packageInput.schema !== AGENT_CHECKPOINT_SCHEMA || !isAgentPlainObject(packageInput.run)) fail('INVALID_CHECKPOINT_PACKAGE');
  const run = clone(ensureRun(packageInput.run));
  if (!await verifySha256Record(packageInput.integrity, 'agent-checkpoint', run.id, run)) fail('CHECKPOINT_INTEGRITY_VERIFICATION_FAILED');
  return run;
}
export function agentBudgetSnapshot(runInput, options = {}) {
  const run = ensureRun(runInput);
  const elapsedMs = Math.max(0, Date.parse(timestamp(options.now)) - Date.parse(run.createdAt));
  return {
    toolCallsUsed: run.toolCallsUsed,
    toolCallsRemaining: Math.max(0, run.budget.maxToolCalls - run.toolCallsUsed),
    elapsedMs,
    elapsedRemainingMs: Math.max(0, run.budget.maxElapsedMs - elapsedMs),
    stepsTotal: run.steps.length,
    stepsCompleted: run.steps.filter(step => step.status === 'completed').length,
  };
}
