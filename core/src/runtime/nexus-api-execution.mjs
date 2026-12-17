import {
  ensureControlTask,
  createTaskExecutionSignal,
  finishControlTask,
} from './nexus-control-plane-client.mjs';

export async function executeManagedRequest(env, request, taskId, operation) {
  const registration = await ensureControlTask(env, {
    taskId,
    taskTimeoutMs: env?.NEXUS_TASK_TIMEOUT_MS,
  });
  const deadlineAt = Number(registration?.task?.deadline_at) || null;
  const execution = await createTaskExecutionSignal(env, taskId, {
    parentSignal: request?.signal || null,
    deadlineAt,
  });
  let taskStatus = 'failed';
  let reason = null;
  try {
    const response = await operation({ taskId, signal: execution.signal, deadlineAt });
    taskStatus = response instanceof Response && response.ok ? 'complete' : 'failed';
    if (taskStatus !== 'complete') reason = 'REQUEST_FAILED';
    return response;
  } catch (error) {
    reason = typeof error?.code === 'string' ? error.code.slice(0, 120) : 'REQUEST_FAILED';
    throw error;
  } finally {
    await finishControlTask(env, taskId, taskStatus, reason).catch(() => {});
    await execution.dispose();
  }
}

export function controlPlaneErrorResponse(error, json) {
  const code = String(error?.code || error?.message || 'CONTROL_PLANE_UNAVAILABLE');
  const status = Number(error?.status) || (
    ['GLOBAL_CONCURRENCY_LIMIT', 'PRINCIPAL_CONCURRENCY_LIMIT', 'TASK_TOKEN_BUDGET_EXCEEDED', 'GLOBAL_TOKEN_BUDGET_EXCEEDED', 'TASK_COST_BUDGET_EXCEEDED', 'GLOBAL_COST_BUDGET_EXCEEDED', 'IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST', 'AI_DAILY_ADMISSION_LIMIT', 'AI_CONCURRENCY_LIMIT', 'AI_CALL_ALREADY_RESERVED', 'AI_CALL_ALREADY_CONSUMED'].includes(code) ? 429 :
    code === 'TASK_DEADLINE_EXCEEDED' ? 408 : 503
  );
  const messages = {
    NEXUS_CONTROL_PLANE_BINDING_MISSING: 'The NEXUS_CONTROL_PLANE Durable Object binding is not configured on this Worker.',
    EMERGENCY_STOP_ACTIVE: 'NEXUS emergency stop is active. No new model or research work may start.',
    GLOBAL_CONCURRENCY_LIMIT: 'NEXUS has reached its global active-task limit. Retry after a task finishes.',
    PRINCIPAL_CONCURRENCY_LIMIT: 'The single NEXUS principal has reached its active-task limit.',
    TASK_TOKEN_BUDGET_EXCEEDED: 'This task would exceed its configured token budget.',
    GLOBAL_TOKEN_BUDGET_EXCEEDED: 'NEXUS has reached its configured aggregate token budget for this budget window.',
    TASK_COST_BUDGET_EXCEEDED: 'This task would exceed its configured cost budget.',
    GLOBAL_COST_BUDGET_EXCEEDED: 'NEXUS has reached its configured aggregate cost budget.',
    AI_DAILY_ADMISSION_LIMIT: 'NEXUS has reached its server-enforced daily provider-attempt cap. Provider quota reset timing can vary; check the Cloudflare account dashboard before retrying. No paid fallback is attempted.',
    AI_CONCURRENCY_LIMIT: 'NEXUS has reached its active inference limit. Retry when another request finishes.',
    TASK_DEADLINE_EXCEEDED: 'The task execution deadline has expired.',
    CIRCUIT_OPEN: 'The upstream service circuit breaker is open. Retry after its cooldown.',
    CIRCUIT_PROBE_IN_PROGRESS: 'A circuit-breaker recovery probe is already in progress.',
    TASK_CANCELLED: 'The task was cancelled before it could continue.',
  };
  return json({ ok: false, error: { code, message: messages[code] || 'NEXUS could not start or coordinate this operation safely.' } }, status);
}
