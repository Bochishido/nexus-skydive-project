/**
 * NEXUS Core 0.2 — provider-neutral model adapter contract.
 * No provider credentials, network requests, or tool execution belong here.
 */

export class AdapterError extends Error {
  constructor(code, message, retryable = false, metadata = {}) {
    super(message);
    this.name = 'AdapterError';
    this.code = code;
    this.retryable = retryable;
    this.metadata = metadata;
  }
}

export class ModelAdapter {
  constructor({ provider, model }) {
    if (!provider || !model) throw new TypeError('provider and model are required');
    this.provider = provider;
    this.model = model;
  }

  /** Implementations return a normalized NEXUSResponse. */
  async generate(_request) {
    throw new AdapterError('NOT_IMPLEMENTED', 'Adapter.generate() must be implemented');
  }
}

export function validateRequest(request) {
  if (!request || typeof request !== 'object') throw new AdapterError('INVALID_REQUEST', 'Request must be an object');
  if (typeof request.taskId !== 'string' || !request.taskId.trim()) throw new AdapterError('INVALID_REQUEST', 'taskId is required');
  if (!Array.isArray(request.messages) || request.messages.length === 0) throw new AdapterError('INVALID_REQUEST', 'At least one message is required');
  for (const message of request.messages) {
    if (!message || !['system', 'developer', 'user', 'assistant', 'tool'].includes(message.role) || typeof message.content !== 'string') {
      throw new AdapterError('INVALID_REQUEST', 'Each message needs a supported role and string content');
    }
  }
  if (request.tools !== undefined && !Array.isArray(request.tools)) throw new AdapterError('INVALID_REQUEST', 'tools must be an array');
  return true;
}

export function normalizeResponse(raw) {
  if (!raw || typeof raw !== 'object') throw new AdapterError('INVALID_RESPONSE', 'Provider response must be an object');
  const calls = Array.isArray(raw.toolCalls) ? raw.toolCalls : [];
  const toolCalls = calls.map((call, index) => {
    if (!call || typeof call !== 'object' || typeof call.name !== 'string' || !call.name.trim()) {
      throw new AdapterError('INVALID_RESPONSE', `Tool call ${index} has no valid name`);
    }
    let args = call.arguments ?? {};
    if (typeof args === 'string') {
      try { args = JSON.parse(args); }
      catch { throw new AdapterError('INVALID_TOOL_ARGUMENTS', `Tool call ${index} arguments are not valid JSON`); }
    }
    if (!args || typeof args !== 'object' || Array.isArray(args)) {
      throw new AdapterError('INVALID_TOOL_ARGUMENTS', `Tool call ${index} arguments must be a JSON object`);
    }
    return { id: String(call.id || `call-${index}`), name: call.name, arguments: args };
  });
  const usage = raw.usage && typeof raw.usage === 'object'
    ? {
        inputTokens: Number.isFinite(Number(raw.usage.inputTokens)) ? Number(raw.usage.inputTokens) : null,
        outputTokens: Number.isFinite(Number(raw.usage.outputTokens)) ? Number(raw.usage.outputTokens) : null,
      }
    : null;
  return {
    provider: String(raw.provider || 'unknown'),
    model: String(raw.model || 'unknown'),
    text: typeof raw.text === 'string' ? raw.text : '',
    toolCalls,
    usage,
    finishReason: String(raw.finishReason || 'unknown'),
    requestId: raw.requestId ? String(raw.requestId) : null,
  };
}

/**
 * This checks only an allowlist and argument shape. Actual JSON Schema validation,
 * permission checks, idempotency, and execution belong in the separate tool gateway.
 */
export function preflightToolCall(call, { allowlist = [], allowed = true } = {}) {
  if (!allowed) return { ok: false, reason: 'POLICY_BLOCKED' };
  if (!call || typeof call.name !== 'string' || !allowlist.includes(call.name)) {
    return { ok: false, reason: 'TOOL_NOT_ALLOWLISTED' };
  }
  if (!call.arguments || typeof call.arguments !== 'object' || Array.isArray(call.arguments)) {
    return { ok: false, reason: 'INVALID_ARGUMENT_SHAPE' };
  }
  return { ok: true, reason: 'PREFLIGHT_ONLY' };
}

export class OfflineDemoAdapter extends ModelAdapter {
  constructor() { super({ provider: 'nexus-offline-demo', model: 'template-engine-0.2' }); }

  async generate(request) {
    validateRequest(request);
    const userText = request.messages.filter(message => message.role === 'user').at(-1)?.content || '';
    return normalizeResponse({
      provider: this.provider,
      model: this.model,
      text: [
        'OFFLINE DEMONSTRATION ONLY',
        `Objective received: ${userText.slice(0, 500)}`,
        'The adapter accepted the request shape. No language model, live search, or external tool was used.',
      ].join('\n'),
      toolCalls: [],
      usage: { inputTokens: 0, outputTokens: 0 },
      finishReason: 'stop',
      requestId: `demo-${Date.now()}`,
    });
  }
}

/** Availability-only selection. It is deliberately not a quality ranking. */
export function selectAvailableAdapter(adapters, requirements = {}) {
  const candidates = adapters.filter(adapter => adapter && adapter.available === true);
  const compatible = candidates.filter(adapter =>
    (!requirements.modality || adapter.modalities?.includes(requirements.modality)) &&
    (!requirements.toolUse || adapter.capabilities?.includes('tool-use'))
  );
  return compatible[0] || null;
}
