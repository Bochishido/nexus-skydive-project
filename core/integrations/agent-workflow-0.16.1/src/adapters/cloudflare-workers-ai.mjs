/**
 * NEXUS Core 0.16 — Cloudflare Workers AI server-side adapter.
 *
 * The previous Llama 3.1 model was retired by Cloudflare. This adapter now uses
 * Gemma 4 26B A4B and a single forced function call as a structured-output
 * transport. It never executes the model-selected function: it only validates
 * and returns its arguments as data for NEXUS's own validators.
 */

export const CLOUDFLARE_WORKERS_AI_MODEL = '@cf/google/gemma-4-26b-a4b-it';
export const CLOUDFLARE_STRUCTURED_OUTPUT_TOOL = 'nexus_emit_structured_result';

function parseToolArguments(value) {
  if (typeof value === 'string') {
    try { value = JSON.parse(value); }
    catch { throw new Error('MODEL_OUTPUT_NOT_JSON'); }
  }
  if (!value || typeof value !== 'object' || Array.isArray(value)) {
    throw new Error('MODEL_OUTPUT_NOT_OBJECT');
  }
  return value;
}

/**
 * Normalize the documented Workers AI tool-call envelope to {response, usage}.
 * Only the one expected tool is accepted; no returned function is executed.
 */
export function extractForcedStructuredToolCall(result) {
  if (!result || typeof result !== 'object' || Array.isArray(result)) {
    throw new Error('EMPTY_MODEL_RESULT');
  }
  const toolCalls = result.tool_calls ?? result.response?.tool_calls ?? result.choices?.[0]?.message?.tool_calls;
  if (!Array.isArray(toolCalls) || toolCalls.length !== 1) {
    throw new Error('MODEL_TOOL_CALL_REQUIRED');
  }
  const call = toolCalls[0];
  const name = call?.name ?? call?.function?.name;
  const args = call?.arguments ?? call?.function?.arguments;
  if (name !== CLOUDFLARE_STRUCTURED_OUTPUT_TOOL) {
    throw new Error('UNEXPECTED_MODEL_TOOL');
  }
  return {
    response: parseToolArguments(args),
    ...(result.usage && typeof result.usage === 'object' ? { usage: result.usage } : {}),
  };
}

/**
 * Request one schema-constrained structured result via forced function calling.
 * The tool is a serialization mechanism only; this function never invokes it.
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
  if (!ai || typeof ai.run !== 'function') {
    throw new TypeError('AI_BINDING_MISSING');
  }
  if (typeof systemPrompt !== 'string' || !systemPrompt.trim() ||
      typeof userPrompt !== 'string' || !userPrompt.trim() ||
      !schema || typeof schema !== 'object' || Array.isArray(schema)) {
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
    max_completion_tokens: maxTokens,
    temperature,
    tools: [{
      name: CLOUDFLARE_STRUCTURED_OUTPUT_TOOL,
      description: 'Return the complete structured result matching the supplied JSON schema. This is a data-formatting tool; do not describe an external action.',
      parameters: schema,
    }],
    tool_choice: 'required',
    parallel_tool_calls: false,
  }, { rejectIfBusy: true }));
  const raw = await awaitWithAbort(inference, signal);
  return extractForcedStructuredToolCall(raw);
}
