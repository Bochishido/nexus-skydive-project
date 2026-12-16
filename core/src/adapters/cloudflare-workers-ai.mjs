/**
 * NEXUS Core 0.22 — Cloudflare Workers AI structured-output adapter.
 *
 * Uses a currently listed Gemma 4 model and a forced, single function call to
 * return structured data. The function is an output envelope only: NEXUS does
 * not execute model-requested actions from this adapter.
 */
export const CLOUDFLARE_WORKERS_AI_MODEL = '@cf/google/gemma-4-26b-a4b-it';
export const STRUCTURED_OUTPUT_TOOL = 'nexus_return_structured_output';

function isPlainObject(value) {
  return !!value && typeof value === 'object' && !Array.isArray(value) &&
    (Object.getPrototypeOf(value) === Object.prototype || Object.getPrototypeOf(value) === null);
}

function parseToolArguments(argumentsValue) {
  let value = argumentsValue;
  if (typeof value === 'string') {
    try { value = JSON.parse(value); }
    catch { throw new Error('MODEL_TOOL_ARGUMENTS_INVALID_JSON'); }
  }
  if (!isPlainObject(value)) throw new Error('MODEL_TOOL_ARGUMENTS_NOT_OBJECT');
  return value;
}

/**
 * Request one forced function call from Workers AI and normalize its arguments
 * to the `{ response, usage }` contract already consumed by NEXUS validators.
 * The model cannot select a destination, action or external tool: the only
 * advertised function is the schema-shaped data envelope below.
 */
function abortError(signal) {
  const reason = signal?.reason;
  if (reason instanceof Error) return reason;
  return new DOMException(typeof reason === 'string' ? reason : 'The operation was aborted', 'AbortError');
}

// The native Workers AI binding documents rejectIfBusy/gateway options, but not
// AbortSignal support. Race the binding promise against task cancellation so
// NEXUS stops awaiting/starting subsequent steps without passing an unsupported
// option or falsely claiming the upstream inference itself was cancelled.
function awaitWithAbort(promise, signal) {
  if (!signal) return promise;
  if (signal.aborted) return Promise.reject(abortError(signal));
  let onAbort;
  const aborted = new Promise((_, reject) => {
    onAbort = () => reject(abortError(signal));
    signal.addEventListener('abort', onAbort, { once: true });
  });
  return Promise.race([promise, aborted]).finally(() => {
    signal.removeEventListener('abort', onAbort);
  });
}

export async function generateStructuredPlan(ai, {
  systemPrompt,
  userPrompt,
  schema,
  maxTokens = 850,
  temperature = 0.2,
  model = CLOUDFLARE_WORKERS_AI_MODEL,
  signal = null,
} = {}) {
  if (!ai || typeof ai.run !== 'function') throw new TypeError('AI_BINDING_MISSING');
  if (typeof systemPrompt !== 'string' || !systemPrompt.trim() ||
      typeof userPrompt !== 'string' || !userPrompt.trim() ||
      !isPlainObject(schema)) {
    throw new TypeError('INVALID_ADAPTER_REQUEST');
  }
  if (!Number.isInteger(maxTokens) || maxTokens < 1 || maxTokens > 850) {
    throw new RangeError('INVALID_OUTPUT_LIMIT');
  }
  if (typeof temperature !== 'number' || !Number.isFinite(temperature) || temperature < 0 || temperature > 1) {
    throw new RangeError('INVALID_TEMPERATURE');
  }

  if (signal?.aborted) throw abortError(signal);
  const inference = Promise.resolve().then(() => ai.run(model, {
    messages: [
      { role: 'system', content: systemPrompt },
      { role: 'user', content: userPrompt },
    ],
    tools: [{
      name: STRUCTURED_OUTPUT_TOOL,
      description: 'Return the requested NEXUS result as structured data. This function is an output format only; do not claim to execute actions.',
      parameters: schema,
    }],
    tool_choice: 'required',
    parallel_tool_calls: false,
    max_completion_tokens: maxTokens,
    temperature,
  }, { rejectIfBusy: true }));
  const raw = await awaitWithAbort(inference, signal);

  const calls = raw?.tool_calls;
  if (!Array.isArray(calls) || calls.length !== 1) throw new Error('MODEL_TOOL_CALL_MISSING');
  const call = calls[0];
  if (!isPlainObject(call) || call.name !== STRUCTURED_OUTPUT_TOOL) {
    throw new Error('MODEL_TOOL_CALL_UNEXPECTED');
  }
  const response = parseToolArguments(call.arguments);
  return {
    response,
    usage: isPlainObject(raw.usage) ? raw.usage : null,
  };
}
