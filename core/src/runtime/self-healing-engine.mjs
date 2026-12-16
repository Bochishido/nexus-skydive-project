/**
 * NEXUS Core 0.33.2 — bounded, controller-owned self-healing execution.
 * Model output is never an execution policy. The Durable Object owns limits,
 * leases, counters, state transitions and the signed checkpoint/event history.
 */
import { controlPlaneRequest } from './nexus-control-plane-client.mjs';
import { CONTROLLED_TOOL_REGISTRY } from '../gateway/controlled-tool-gateway.mjs';

export const SELF_HEALING_SCHEMA = 'nexus-self-healing-0.32';
export const REPAIR_PROPOSAL_SCHEMA = 'nexus-repair-proposal-0.32';
export const REPAIR_PROPOSAL_JSON_SCHEMA = Object.freeze({
  type: 'object',
  properties: {
    schema: { type: 'string', const: REPAIR_PROPOSAL_SCHEMA },
    repairId: { type: 'string', pattern: '^r_[0-9a-f-]{36}$' },
    parentTaskId: { type: 'string', minLength: 3, maxLength: 160 },
    parentStepId: { type: 'string', minLength: 1, maxLength: 100 },
    originalFailureId: { type: 'string', pattern: '^f_[0-9a-f-]{36}$' },
    failureClassification: { type: 'string', enum: ['recoverable_read_only', 'correctable_validation'] },
    correctiveAction: { type: 'string', enum: ['retry_read_only', 'regenerate_structured_output'] },
    evidence: { type: 'string', maxLength: 240 },
    requiredTools: { type: 'array', maxItems: 4, items: { type: 'string' } },
    expectedResult: { type: 'string', maxLength: 300 },
    verificationMethod: { type: 'string', maxLength: 120 },
    estimatedTokenBudget: { type: 'integer', minimum: 0, maximum: 4000 },
    estimatedExecutionCost: { type: 'number', minimum: 0 },
    repairAttempt: { type: 'integer', minimum: 1, maximum: 2 },
  },
  required: ['schema', 'repairId', 'parentTaskId', 'parentStepId', 'originalFailureId', 'failureClassification', 'correctiveAction', 'evidence', 'requiredTools', 'expectedResult', 'verificationMethod', 'estimatedTokenBudget', 'estimatedExecutionCost', 'repairAttempt'],
  additionalProperties: false,
});
export const SELF_HEALING_LIMITS = Object.freeze({
  maxRepairsPerStep: 2,
  maxRepairsPerTask: 10,
  maxIterationsPerTask: 12,
  maxToolCallsPerTask: 100,
  maxWorkflowSteps: 30,
  leaseMs: 30 * 60_000,
});

export const SELF_HEALING_STATES = Object.freeze([
  'CREATED', 'PLANNING', 'READY', 'EXECUTING', 'INSPECTING',
  'REPAIR_PROPOSED', 'REPAIR_VALIDATED', 'REPAIR_EXECUTING',
  'VERIFYING', 'SUCCEEDED', 'FAILED', 'RECOVERY_REQUIRED',
  'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED',
]);

export const SELF_HEALING_TRANSITIONS = Object.freeze({
  CREATED: ['PLANNING', 'EXECUTING', 'FAILED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'],
  PLANNING: ['READY', 'EXECUTING', 'INSPECTING', 'FAILED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'],
  READY: ['EXECUTING', 'FAILED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'],
  EXECUTING: ['INSPECTING', 'VERIFYING', 'SUCCEEDED', 'FAILED', 'RECOVERY_REQUIRED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'],
  INSPECTING: ['REPAIR_PROPOSED', 'FAILED', 'RECOVERY_REQUIRED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'],
  REPAIR_PROPOSED: ['REPAIR_VALIDATED', 'FAILED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'],
  REPAIR_VALIDATED: ['REPAIR_EXECUTING', 'FAILED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'],
  REPAIR_EXECUTING: ['INSPECTING', 'VERIFYING', 'FAILED', 'RECOVERY_REQUIRED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'],
  VERIFYING: ['SUCCEEDED', 'INSPECTING', 'FAILED', 'RECOVERY_REQUIRED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'],
  SUCCEEDED: ['RECOVERY_REQUIRED'], FAILED: [], RECOVERY_REQUIRED: [], CANCELLED: [], BUDGET_EXHAUSTED: [], EMERGENCY_STOPPED: [],
});

const TERMINAL_FAILURE_CODES = new Map([
  ['TASK_CANCELLED', 'CANCELLED'], ['REQUEST_CANCELLED', 'CANCELLED'], ['CANCELLED', 'CANCELLED'],
  ['TASK_NOT_RUNNING', 'FAILED'], ['SELF_HEALING_REPLAY_VERIFICATION_FAILED', 'RECOVERY_REQUIRED'],
  ['DURABLE_OPERATION_REQUIRES_RECONCILIATION', 'RECOVERY_REQUIRED'], ['DURABLE_OPERATION_REPLAY_NOT_FOUND', 'RECOVERY_REQUIRED'],
  ['EMERGENCY_STOP_ACTIVE', 'EMERGENCY_STOPPED'], ['EMERGENCY_STOPPED', 'EMERGENCY_STOPPED'],
  ['TASK_DEADLINE_EXCEEDED', 'BUDGET_EXHAUSTED'], ['VERIFICATION_TIMEOUT', 'RECOVERY_REQUIRED'], ['INDEPENDENT_VERIFICATION_UNAVAILABLE', 'RECOVERY_REQUIRED'], ['TOKEN_BUDGET_EXHAUSTED', 'BUDGET_EXHAUSTED'],
  ['COST_BUDGET_EXHAUSTED', 'BUDGET_EXHAUSTED'], ['TASK_TOKEN_BUDGET_EXCEEDED', 'BUDGET_EXHAUSTED'],
  ['TASK_COST_BUDGET_EXCEEDED', 'BUDGET_EXHAUSTED'], ['GLOBAL_TOKEN_BUDGET_EXCEEDED', 'BUDGET_EXHAUSTED'],
  ['GLOBAL_COST_BUDGET_EXCEEDED', 'BUDGET_EXHAUSTED'], ['SELF_HEALING_ITERATION_LIMIT', 'BUDGET_EXHAUSTED'],
  ['SELF_HEALING_REPAIR_LIMIT', 'BUDGET_EXHAUSTED'], ['MODEL_CALL_LIMIT_EXCEEDED', 'BUDGET_EXHAUSTED'], ['TOOL_CALL_LIMIT_EXCEEDED', 'BUDGET_EXHAUSTED'],
  ['WORKFLOW_STEP_LIMIT_EXCEEDED', 'BUDGET_EXHAUSTED'],
]);

const NON_RECOVERABLE_PATTERNS = [
  /PERMISSION|FORBIDDEN|UNAUTHORIZED|APPROVAL|SIGNATURE|HMAC|INTEGRITY|UNKNOWN_TOOL|TOOL_NOT_ALLOWED|SECURITY|AUTHORIZATION|CHECKPOINT_DRIFT/i,
];
const CORRECTABLE_OUTPUT_CODES = new Set([
  'INVALID_STRUCTURED_OUTPUT', 'MODEL_OUTPUT_NOT_JSON', 'MODEL_OUTPUT_NOT_OBJECT',
  'EMPTY_MODEL_RESULT', 'INVALID_RESEARCH_OUTPUT', 'INVALID_PLAN_OUTPUT',
]);
const TRANSIENT_READ_CODES = new Set([
  'ETIMEDOUT', 'ECONNRESET', 'ECONNREFUSED', 'EAI_AGAIN', 'NETWORK_ERROR',
  'UPSTREAM_TIMEOUT', 'UPSTREAM_UNAVAILABLE', 'RATE_LIMITED', 'HTTP_429',
  'HTTP_502', 'HTTP_503', 'HTTP_504', 'READ_TIMEOUT',
]);

function failureCode(error) {
  const candidate = error?.code || error?.cause?.code || error?.message || 'UNKNOWN_FAILURE';
  return String(candidate).trim().split(/[\s:]/, 1)[0].slice(0, 80).toUpperCase() || 'UNKNOWN_FAILURE';
}

export function classifySelfHealingFailure(error, context = {}) {
  const code = failureCode(error);
  if (error?.name === 'AbortError' && context.signal?.reason) {
    const abortCode = String(context.signal.reason?.message || context.signal.reason).toUpperCase();
    if (abortCode.includes('EMERGENCY_STOP')) return { classification: 'terminal_control', terminalState: 'EMERGENCY_STOPPED', code: 'EMERGENCY_STOP_ACTIVE', recoverable: false };
    return { classification: 'terminal_control', terminalState: 'CANCELLED', code: 'TASK_CANCELLED', recoverable: false };
  }
  if (TERMINAL_FAILURE_CODES.has(code)) return { classification: 'terminal_control', terminalState: TERMINAL_FAILURE_CODES.get(code), code, recoverable: false };
  const operationClass = context.operationClass || 'unknown';
  if (operationClass === 'state_changing' || operationClass === 'write' || context.requiresApproval === true) {
    return { classification: 'protected_write', terminalState: 'RECOVERY_REQUIRED', code, recoverable: false };
  }
  if (NON_RECOVERABLE_PATTERNS.some(pattern => pattern.test(code))) {
    return { classification: 'non_recoverable', terminalState: 'FAILED', code, recoverable: false };
  }
  const status = Number(error?.status || error?.statusCode || error?.response?.status);
  if (operationClass === 'read_only' && (TRANSIENT_READ_CODES.has(code) || [408, 425, 429, 502, 503, 504].includes(status) || error?.transient === true)) {
    return { classification: 'recoverable_read_only', terminalState: null, code, recoverable: true };
  }
  if ((context.nonSideEffecting === true || operationClass === 'non_side_effecting') && (CORRECTABLE_OUTPUT_CODES.has(code) || context.validationFailure === true || error?.validationFailure === true)) {
    return { classification: 'correctable_validation', terminalState: null, code, recoverable: true };
  }
  return { classification: 'unknown', terminalState: 'FAILED', code, recoverable: false };
}

const PROPOSAL_KEYS = [
  'schema', 'repairId', 'parentTaskId', 'parentStepId', 'originalFailureId',
  'failureClassification', 'correctiveAction', 'evidence', 'requiredTools',
  'expectedResult', 'verificationMethod', 'estimatedTokenBudget',
  'estimatedExecutionCost', 'repairAttempt',
];

export function createRepairProposal({ taskId, stepId, failureId, failure, repairAttempt, requiredTools = [], estimatedTokenBudget = 850, estimatedExecutionCost = 0 }) {
  const action = failure?.classification === 'recoverable_read_only' ? 'retry_read_only' : 'regenerate_structured_output';
  return {
    schema: REPAIR_PROPOSAL_SCHEMA,
    repairId: `r_${crypto.randomUUID()}`,
    parentTaskId: taskId,
    parentStepId: stepId,
    originalFailureId: failureId,
    failureClassification: failure?.classification || 'unknown',
    correctiveAction: action,
    evidence: `failure_code=${String(failure?.code || 'UNKNOWN_FAILURE').slice(0, 80)}`,
    requiredTools: [...requiredTools],
    expectedResult: action === 'retry_read_only' ? 'A fresh read-only result that passes the independent verifier.' : 'A schema-valid structured result preserving the immutable task inputs.',
    verificationMethod: action === 'retry_read_only' ? 'independent_read_result_validation' : 'strict_schema_and_task_context_validation',
    estimatedTokenBudget,
    estimatedExecutionCost,
    repairAttempt,
  };
}

export function validateRepairProposal(proposal, { taskId, stepId, repairAttempt } = {}) {
  const fail = code => ({ ok: false, code });
  if (!proposal || typeof proposal !== 'object' || Array.isArray(proposal)) return fail('REPAIR_PROPOSAL_NOT_OBJECT');
  const keys = Object.keys(proposal);
  if (keys.length !== PROPOSAL_KEYS.length || PROPOSAL_KEYS.some(key => !Object.hasOwn(proposal, key)) || keys.some(key => !PROPOSAL_KEYS.includes(key))) return fail('REPAIR_PROPOSAL_SCHEMA_INVALID');
  if (proposal.schema !== REPAIR_PROPOSAL_SCHEMA) return fail('REPAIR_PROPOSAL_VERSION_INVALID');
  if (typeof proposal.repairId !== 'string' || !/^r_[0-9a-f-]{36}$/i.test(proposal.repairId)) return fail('REPAIR_ID_INVALID');
  if (proposal.parentTaskId !== taskId || proposal.parentStepId !== stepId || typeof taskId !== 'string' || typeof stepId !== 'string') return fail('REPAIR_PARENT_MISMATCH');
  if (typeof proposal.originalFailureId !== 'string' || !/^f_[0-9a-f-]{36}$/i.test(proposal.originalFailureId)) return fail('REPAIR_FAILURE_REFERENCE_INVALID');
  if (!['recoverable_read_only', 'correctable_validation'].includes(proposal.failureClassification)) return fail('REPAIR_FAILURE_CLASS_NOT_AUTOMATIC');
  if (!['retry_read_only', 'regenerate_structured_output'].includes(proposal.correctiveAction)) return fail('REPAIR_ACTION_NOT_ALLOWED');
  if (typeof proposal.evidence !== 'string' || proposal.evidence.length > 240 || /(?:Bearer\s+|(?:api[_-]?key|password|secret|token)\s*[:=])/i.test(proposal.evidence)) return fail('REPAIR_EVIDENCE_INVALID');
  if (!Array.isArray(proposal.requiredTools) || proposal.requiredTools.length > 4) return fail('REPAIR_TOOLS_INVALID');
  for (const toolName of proposal.requiredTools) {
    const descriptor = CONTROLLED_TOOL_REGISTRY[toolName];
    if (!descriptor || descriptor.classification !== 'read_only' || descriptor.requiresApproval !== false || descriptor.idempotency !== 'read_safe') return fail('REPAIR_TOOL_NOT_READ_ONLY');
  }
  if (proposal.correctiveAction === 'retry_read_only' && proposal.requiredTools.length !== 1) return fail('REPAIR_READ_TOOL_REQUIRED');
  if (proposal.correctiveAction === 'regenerate_structured_output' && proposal.requiredTools.length !== 0) return fail('REPAIR_MODEL_TOOL_NOT_ALLOWED');
  if (typeof proposal.expectedResult !== 'string' || proposal.expectedResult.length > 300 || typeof proposal.verificationMethod !== 'string' || proposal.verificationMethod.length > 120) return fail('REPAIR_EXPECTATION_INVALID');
  if (!Number.isSafeInteger(proposal.estimatedTokenBudget) || proposal.estimatedTokenBudget < 0 || proposal.estimatedTokenBudget > 4_000) return fail('REPAIR_TOKEN_ESTIMATE_INVALID');
  if (typeof proposal.estimatedExecutionCost !== 'number' || !Number.isFinite(proposal.estimatedExecutionCost) || proposal.estimatedExecutionCost < 0 || proposal.estimatedExecutionCost > 100) return fail('REPAIR_COST_ESTIMATE_INVALID');
  if (!Number.isSafeInteger(proposal.repairAttempt) || proposal.repairAttempt < 1 || proposal.repairAttempt > SELF_HEALING_LIMITS.maxRepairsPerStep || (repairAttempt !== undefined && proposal.repairAttempt !== repairAttempt)) return fail('REPAIR_ATTEMPT_INVALID');
  return { ok: true, proposal };
}

export async function initializeSelfHealing(env, taskId, holderId = taskId) {
  const initialized = await controlPlaneRequest(env, '/v1/self-healing/init', { taskId });
  const lease = await controlPlaneRequest(env, '/v1/self-healing/lease', { taskId, holderId });
  return { state: lease.state || initialized.state, fencingToken: lease.fencingToken, holderId };
}

export async function checkSelfHealing(env, taskId, fencingToken) {
  return controlPlaneRequest(env, '/v1/self-healing/check', { taskId, fencingToken });
}

export async function transitionSelfHealing(env, taskId, fencingToken, toState, stepId, summary, details = {}) {
  const current = await controlPlaneRequest(env, `/v1/self-healing/state?taskId=${encodeURIComponent(taskId)}`);
  return controlPlaneRequest(env, '/v1/self-healing/transition', {
    taskId, fencingToken, expectedRevision: current.state.revision,
    toState, stepId, summary,
    failureClassification: details.failureClassification || null,
    repairProposal: details.repairProposal || null,
    reasonCode: details.reasonCode || null,
    repairAttempt: details.repairAttempt ?? null,
    iteration: details.iteration ?? null,
  });
}

export async function admitSelfHealingAction(env, taskId, fencingToken, kind, stepId) {
  return controlPlaneRequest(env, '/v1/self-healing/admit', { taskId, fencingToken, kind, stepId });
}

function terminalError(state, code) {
  const error = new Error(code || state);
  error.code = code || state;
  error.terminalState = state;
  return error;
}

async function enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iteration) {
  let failure = null;
  if (signal?.aborted) {
    failure = classifySelfHealingFailure(Object.assign(new Error('TASK_CANCELLED'), { name: 'AbortError' }), { signal });
  } else {
    try { await checkSelfHealing(env, taskId, fencingToken); }
    catch (error) { failure = classifySelfHealingFailure(error, { signal }); }
  }
  if (!failure) return;
  if (failure.terminalState) {
    const current = await controlPlaneRequest(env, `/v1/self-healing/state?taskId=${encodeURIComponent(taskId)}`);
    if (!['SUCCEEDED', 'FAILED', 'RECOVERY_REQUIRED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'].includes(current.state.state)) {
      await transitionSelfHealing(env, taskId, fencingToken, failure.terminalState, stepId, 'A durable cancellation, emergency stop, deadline or task stop was detected; no new operation was admitted.', { failureClassification: failure.classification, reasonCode: failure.code, iteration: iteration || null });
    }
    throw terminalError(failure.terminalState, failure.code);
  }
  throw terminalError('FAILED', failure.code || 'SELF_HEALING_CONTROL_CHECK_FAILED');
}

/**
 * Deterministic bounded controller. The callbacks do work only after a durable
 * admission decision; all model/tool execution remains outside this module and
 * must still pass the existing model-budget or Controlled Tool Gateway boundary.
 */
export async function runSelfHealingStep({
  env, taskId, stepId, fencingToken, signal = null,
  execute, verify, operationClass = 'unknown',
  requiredTools = [], estimatedTokenBudget = 850,
  onDecision = null,
} = {}) {
  if (typeof execute !== 'function' || typeof verify !== 'function') throw new TypeError('SELF_HEALING_EXECUTE_AND_VERIFY_REQUIRED');

  let stateResponse = await controlPlaneRequest(env, `/v1/self-healing/state?taskId=${encodeURIComponent(taskId)}`);
  let persisted = stateResponse.state;
  let repairsUsed = persisted.counters.repairAttemptsByStep?.[stepId] || 0;
  let iterations = persisted.counters.iterations || 0;
  let proposal = persisted.transition?.repairProposal || null;
  let previousFailure = null;
  let lastResult;

  const isTerminal = value => ['SUCCEEDED', 'FAILED', 'RECOVERY_REQUIRED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'].includes(value);
  const stateNow = async () => {
    stateResponse = await controlPlaneRequest(env, `/v1/self-healing/state?taskId=${encodeURIComponent(taskId)}`);
    persisted = stateResponse.state;
    repairsUsed = persisted.counters.repairAttemptsByStep?.[stepId] || 0;
    iterations = persisted.counters.iterations || 0;
    return persisted;
  };
  const stop = async (terminalState, code, summary) => {
    const current = await stateNow();
    if (!isTerminal(current.state) || (current.state === 'SUCCEEDED' && terminalState === 'RECOVERY_REQUIRED')) {
      await transitionSelfHealing(env, taskId, fencingToken, terminalState, stepId, summary || `Self-healing stopped: ${code}.`, {
        failureClassification: terminalState === 'RECOVERY_REQUIRED' ? 'protected_write' : 'terminal_control',
        reasonCode: code, repairProposal: proposal, repairAttempt: repairsUsed || null, iteration: iterations || null,
      });
    }
    throw terminalError(terminalState, code);
  };
  const transition = async (next, summary, details = {}) => {
    await transitionSelfHealing(env, taskId, fencingToken, next, stepId, summary, details);
    return stateNow();
  };

  // Terminal states are immutable apart from demoting a previously verified
  // result when its durable result cannot be independently re-verified.
  if (persisted.state === 'SUCCEEDED') {
    try {
      const replay = await execute({ attempt: repairsUsed, repairProposal: proposal, previousFailure: null, signal, replayOnly: true });
      const replayVerification = await verify(replay, { attempt: repairsUsed, repairProposal: proposal, previousFailure: null, replayed: true });
      if (replayVerification === true || replayVerification?.ok === true) {
        return { result: replay, verification: replayVerification, repairsUsed, iterations, state: 'SUCCEEDED', replayed: true };
      }
      return await stop('RECOVERY_REQUIRED', 'SELF_HEALING_REPLAY_VERIFICATION_FAILED', 'A previously verified result failed independent replay verification.');
    } catch (error) {
      if (error?.terminalState) throw error;
      return await stop('RECOVERY_REQUIRED', failureCode(error), 'The committed result could not be safely replayed for independent verification.');
    }
  }
  if (isTerminal(persisted.state)) throw terminalError(persisted.state, persisted.lastReasonCode || persisted.state);

  await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);

  // Restore failure context from the last signed checkpoint after a worker restart.
  if (persisted.state === 'INSPECTING') {
    const classification = persisted.transition?.failureClassification || persisted.lastFailureClassification;
    const code = persisted.transition?.reasonCode || persisted.lastReasonCode;
    if (!['recoverable_read_only', 'correctable_validation'].includes(classification) || typeof code !== 'string') {
      return await stop('RECOVERY_REQUIRED', 'SELF_HEALING_FAILURE_CONTEXT_MISSING', 'The persisted inspection state lacks sufficient signed failure context to resume safely.');
    }
    const restoredError = Object.assign(new Error(code), {
      code,
      validationFailure: classification === 'correctable_validation',
    });
    previousFailure = { error: restoredError, classification, code };
  }

  if (persisted.state === 'CREATED') {
    await transition('PLANNING', 'The bounded self-healing controller started immutable task planning.');
  }
  await admitSelfHealingAction(env, taskId, fencingToken, 'workflow_steps', stepId);
  await stateNow();

  if (persisted.state === 'PLANNING' || persisted.state === 'READY') {
    await transition('EXECUTING', 'NEXUS began the bounded non-side-effecting task step.');
  } else if (!['EXECUTING', 'INSPECTING', 'REPAIR_PROPOSED', 'REPAIR_VALIDATED', 'REPAIR_EXECUTING', 'VERIFYING'].includes(persisted.state)) {
    return await stop('RECOVERY_REQUIRED', 'SELF_HEALING_RESUME_STATE_UNSUPPORTED', 'The persisted controller state cannot be resumed safely.');
  }

  // Resume an interrupted independent verification by replaying only an already
  // committed journal result. The replay-only Durable Operation request cannot
  // create a missing operation or start another model request.
  if (persisted.state === 'VERIFYING') {
    try {
      await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);
      const replay = await execute({ attempt: repairsUsed, repairProposal: proposal, previousFailure: null, signal, replayOnly: true });
      const verification = await verify(replay, { attempt: repairsUsed, repairProposal: proposal, previousFailure: null, replayed: true });
      if (verification === true || verification?.ok === true) {
        await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);
        await transition('SUCCEEDED', 'Independent verification resumed from the committed journal result and confirmed the task success criteria.', { repairProposal: proposal, repairAttempt: repairsUsed || null, iteration: iterations, reasonCode: 'VERIFICATION_PASSED' });
        return { result: replay, verification, repairsUsed, iterations, state: 'SUCCEEDED', replayed: true };
      }
      const invalid = Object.assign(new Error('INVALID_STRUCTURED_OUTPUT'), { code: 'INVALID_STRUCTURED_OUTPUT', validationFailure: true });
      previousFailure = { error: invalid, classification: 'correctable_validation', code: invalid.code };
      const failure = classifySelfHealingFailure(invalid, { operationClass, nonSideEffecting: operationClass === 'non_side_effecting', validationFailure: true });
      await transition('INSPECTING', 'Resumed independent verification did not satisfy the immutable task success criteria.', { failureClassification: failure.classification, reasonCode: failure.code, iteration: iterations });
    } catch (error) {
      if (error?.terminalState) throw error;
      const failure = classifySelfHealingFailure(error, { operationClass, nonSideEffecting: operationClass === 'non_side_effecting', signal });
      if (failure.terminalState) return await stop(failure.terminalState, failure.code, 'Verification could not be safely resumed; execution was stopped.');
      await transition('INSPECTING', 'Resumed verification failed; deterministic recovery policy is evaluating the failure.', { failureClassification: failure.classification, reasonCode: failure.code, iteration: iterations });
      previousFailure = { error, classification: failure.classification, code: failure.code };
    }
  }

  // Resume a persisted proposal without generating a replacement or resetting
  // repair counters. The checkpoint is the source of truth, not model output.
  if (persisted.state === 'REPAIR_PROPOSED' || persisted.state === 'REPAIR_VALIDATED') {
    proposal = persisted.transition?.repairProposal || null;
    const repairAttempt = proposal?.repairAttempt;
    const proposalCheck = validateRepairProposal(proposal, { taskId, stepId, repairAttempt });
    if (!proposalCheck.ok) return await stop('RECOVERY_REQUIRED', proposalCheck.code, 'A persisted repair proposal failed strict restart validation.');
    if (persisted.state === 'REPAIR_PROPOSED') {
      await transition('REPAIR_VALIDATED', 'The persisted repair proposal passed strict restart validation; no model-controlled policy was restored.', { failureClassification: proposal.failureClassification, repairProposal: proposal, repairAttempt, iteration: iterations });
    }
    await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);
    const currentRepairs = (await stateNow()).counters.repairAttemptsByStep?.[stepId] || 0;
    if (currentRepairs < proposal.repairAttempt) {
      const admitted = await admitSelfHealingAction(env, taskId, fencingToken, 'repair', stepId);
      repairsUsed = admitted.state.counters.repairAttemptsByStep?.[stepId] || proposal.repairAttempt;
    } else if (currentRepairs === proposal.repairAttempt) {
      repairsUsed = currentRepairs; // The repair admission was durably committed before interruption.
    } else {
      return await stop('RECOVERY_REQUIRED', 'SELF_HEALING_REPAIR_COUNTER_MISMATCH', 'The persisted repair counter does not match its proposal.');
    }
    await transition('REPAIR_EXECUTING', 'NEXUS resumed the already validated and durably admitted non-side-effecting repair.', { failureClassification: proposal.failureClassification, repairProposal: proposal, repairAttempt: repairsUsed, iteration: iterations });
    if (onDecision) await onDecision({ outcome: 'repair_resumed', proposal, repairsUsed, iterations });
  }

  while (iterations < SELF_HEALING_LIMITS.maxIterationsPerTask) {
    await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);

    if (persisted.state !== 'INSPECTING') {
      try {
        const iterationAdmission = await admitSelfHealingAction(env, taskId, fencingToken, 'iteration', stepId);
        iterations = iterationAdmission.state.counters.iterations;
        await admitSelfHealingAction(env, taskId, fencingToken, 'model', stepId);
        const beforeExecute = await stateNow();
        if (beforeExecute.state !== 'REPAIR_EXECUTING' && beforeExecute.state !== 'EXECUTING') {
          await transition('EXECUTING', 'NEXUS resumed the bounded execution step.');
        }
        lastResult = await execute({ attempt: repairsUsed, repairProposal: proposal, previousFailure, signal, replayOnly: false });
        await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);
        const current = await stateNow();
        if (current.state !== 'VERIFYING') {
          await transition('VERIFYING', 'The execution result was produced; independent validation is now running.', { repairProposal: proposal, repairAttempt: repairsUsed || null, iteration: iterations });
        }
        const verification = await verify(lastResult, { attempt: repairsUsed, repairProposal: proposal, previousFailure });
        if (verification === true || verification?.ok === true) {
          await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);
          await transition('SUCCEEDED', 'Independent verification confirmed the expected structured result.', { repairProposal: proposal, repairAttempt: repairsUsed || null, iteration: iterations, reasonCode: 'VERIFICATION_PASSED' });
          if (onDecision) await onDecision({ outcome: 'verified', repairsUsed, iterations, proposal, verification });
          return { result: lastResult, verification, repairsUsed, iterations, state: 'SUCCEEDED' };
        }
        const validationError = Object.assign(new Error('INVALID_STRUCTURED_OUTPUT'), { code: 'INVALID_STRUCTURED_OUTPUT', validationFailure: true });
        previousFailure = { error: validationError, classification: 'correctable_validation', code: validationError.code };
      } catch (error) {
        if (['CANCELLED', 'EMERGENCY_STOPPED', 'BUDGET_EXHAUSTED', 'RECOVERY_REQUIRED'].includes(error?.terminalState)) throw error;
        const caughtFailure = classifySelfHealingFailure(error, { operationClass, nonSideEffecting: operationClass === 'non_side_effecting', signal });
        if (caughtFailure.classification === 'terminal_control' && caughtFailure.terminalState) {
          return await stop(caughtFailure.terminalState, caughtFailure.code, 'A durable stop or resource limit was reached; no further operation will start.');
        }
        if (caughtFailure.terminalState === 'RECOVERY_REQUIRED') {
          return await stop('RECOVERY_REQUIRED', caughtFailure.code, 'An interrupted or uncertain operation requires reconciliation; automatic replay is disabled.');
        }
        previousFailure = { error, classification: caughtFailure.classification, code: caughtFailure.code };
      }

      await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);
      const failure = classifySelfHealingFailure(previousFailure.error, {
        operationClass,
        nonSideEffecting: operationClass === 'non_side_effecting',
        validationFailure: previousFailure.error?.validationFailure === true,
        requiresApproval: operationClass === 'state_changing',
        signal,
      });
      const current = await stateNow();
      if (current.state !== 'INSPECTING') {
        await transition('INSPECTING', 'NEXUS inspected the failure and checked whether a safe repair class applies.', {
          failureClassification: failure.classification, reasonCode: failure.code, repairAttempt: repairsUsed || null, iteration: iterations,
        });
      }
      previousFailure = { ...previousFailure, classification: failure.classification, code: failure.code };
    } else {
      // The signed inspection checkpoint is resumed without repeating the step.
      const restored = persisted.transition || {};
      const classification = restored.failureClassification || persisted.lastFailureClassification;
      const code = restored.reasonCode || persisted.lastReasonCode;
      const restoredError = previousFailure?.error || Object.assign(new Error(code || 'UNKNOWN_FAILURE'), { code: code || 'UNKNOWN_FAILURE', validationFailure: classification === 'correctable_validation' });
      previousFailure = { error: restoredError, classification, code };
    }

    const failure = classifySelfHealingFailure(previousFailure.error, {
      operationClass,
      nonSideEffecting: operationClass === 'non_side_effecting',
      validationFailure: previousFailure.error?.validationFailure === true,
      requiresApproval: operationClass === 'state_changing',
      signal,
    });
    if (failure.terminalState) {
      const summary = failure.classification === 'protected_write'
        ? 'A state-changing operation failed or became uncertain; autonomous repair and retry were blocked.'
        : 'The failure is not eligible for automatic recovery; execution was stopped.';
      await transition(failure.terminalState, summary, { failureClassification: failure.classification, reasonCode: failure.code, iteration: iterations });
      if (onDecision) await onDecision({ outcome: failure.terminalState, failure, repairsUsed, iterations });
      throw terminalError(failure.terminalState, failure.code);
    }

    if (iterations >= SELF_HEALING_LIMITS.maxIterationsPerTask) {
      return await stop('BUDGET_EXHAUSTED', 'SELF_HEALING_ITERATION_LIMIT', 'The maximum self-healing iteration count was reached; no further repair or model call will start.');
    }
    const latestCounters = (await stateNow()).counters;
    if (repairsUsed >= SELF_HEALING_LIMITS.maxRepairsPerStep || latestCounters.repairAttempts >= SELF_HEALING_LIMITS.maxRepairsPerTask) {
      return await stop('BUDGET_EXHAUSTED', 'SELF_HEALING_REPAIR_LIMIT', 'The configured per-step or per-task automatic repair limit was reached; no additional proposal or execution will start.');
    }

    const repairAttempt = repairsUsed + 1;
    const failureId = `f_${crypto.randomUUID()}`;
    const costPerToken = Number(env?.NEXUS_OUTPUT_COST_PER_TOKEN);
    const estimatedCost = Number.isFinite(costPerToken) && costPerToken >= 0 ? Math.max(0, estimatedTokenBudget * costPerToken) : 0;
    proposal = createRepairProposal({ taskId, stepId, failureId, failure, repairAttempt, requiredTools, estimatedTokenBudget, estimatedExecutionCost: estimatedCost });
    const proposalCheck = validateRepairProposal(proposal, { taskId, stepId, repairAttempt });
    if (!failure.recoverable || !proposalCheck.ok) {
      await transition('FAILED', 'The repair proposal was rejected by deterministic policy validation.', { failureClassification: failure.classification, reasonCode: proposalCheck.code || failure.code, repairProposal: proposal, repairAttempt, iteration: iterations });
      throw terminalError('FAILED', proposalCheck.code || failure.code);
    }
    await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);
    await transition('REPAIR_PROPOSED', 'A bounded repair was proposed; it has not yet executed.', { failureClassification: failure.classification, repairProposal: proposal, repairAttempt, iteration: iterations });
    await enforceSelfHealingControl(env, taskId, fencingToken, stepId, signal, iterations);
    await transition('REPAIR_VALIDATED', 'The repair proposal passed strict schema, tool-permission and hard-limit validation.', { failureClassification: failure.classification, repairProposal: proposal, repairAttempt, iteration: iterations });
    const repairAdmission = await admitSelfHealingAction(env, taskId, fencingToken, 'repair', stepId);
    repairsUsed = repairAdmission.state.counters.repairAttemptsByStep[stepId] || repairAttempt;
    await transition('REPAIR_EXECUTING', 'NEXUS began the durably admitted bounded non-side-effecting repair.', { failureClassification: failure.classification, repairProposal: proposal, repairAttempt: repairsUsed, iteration: iterations });
    if (onDecision) await onDecision({ outcome: 'repair_started', failure, proposal, repairsUsed, iterations });
  }

  return await stop('BUDGET_EXHAUSTED', 'SELF_HEALING_ITERATION_LIMIT', 'The maximum self-healing iteration count was reached; no further repair will be attempted.');
}
