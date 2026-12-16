import test from 'node:test';
import assert from 'node:assert/strict';
import {
  CLOUDFLARE_WORKERS_AI_MODEL,
  CLOUDFLARE_STRUCTURED_OUTPUT_TOOL,
  extractForcedStructuredToolCall,
  generateStructuredPlan,
} from '../src/adapters/cloudflare-workers-ai.mjs';

const input = {
  systemPrompt: 'You are a bounded planner.',
  userPrompt: 'Plan a testable research task.',
  schema: { type: 'object', properties: { title: { type: 'string' } }, required: ['title'] },
};
const modelResult = (args = { title: 'ok' }, usage = undefined) => ({
  tool_calls: [{ name: CLOUDFLARE_STRUCTURED_OUTPUT_TOOL, arguments: args }],
  ...(usage ? { usage } : {}),
});

test('Cloudflare adapter pins a current Gemma 4 model with documented function calling', () => {
  assert.equal(CLOUDFLARE_WORKERS_AI_MODEL, '@cf/google/gemma-4-26b-a4b-it');
  assert.equal(CLOUDFLARE_STRUCTURED_OUTPUT_TOOL, 'nexus_emit_structured_result');
});

test('Cloudflare adapter calls only the server-provided AI binding with one forced schema tool', async () => {
  let captured;
  const usage = { prompt_tokens: 12, completion_tokens: 7, total_tokens: 19 };
  const binding = { run: async (model, request) => { captured = { model, request }; return modelResult({ title: 'ok' }, usage); } };
  const result = await generateStructuredPlan(binding, input);
  assert.deepEqual(result, { response: { title: 'ok' }, usage });
  assert.equal(captured.model, CLOUDFLARE_WORKERS_AI_MODEL);
  assert.deepEqual(captured.request.messages, [
    { role: 'system', content: input.systemPrompt },
    { role: 'user', content: input.userPrompt },
  ]);
  assert.equal(captured.request.max_completion_tokens, 850);
  assert.equal(captured.request.temperature, 0.2);
  assert.equal(captured.request.tool_choice, 'required');
  assert.equal(captured.request.parallel_tool_calls, false);
  assert.equal(captured.request.tools.length, 1);
  assert.equal(captured.request.tools[0].name, CLOUDFLARE_STRUCTURED_OUTPUT_TOOL);
  assert.deepEqual(captured.request.tools[0].parameters, input.schema);
  assert.equal('response_format' in captured.request, false, 'Qwen is not in Cloudflare’s published JSON Mode model list');
});

test('Cloudflare adapter stops awaiting model inference on cancellation without claiming provider abort', async () => {
  const controller = new AbortController();
  let capturedOptions;
  let resolveInference;
  const binding = {
    run: (_model, _request, options) => {
      capturedOptions = options;
      return new Promise((resolve) => { resolveInference = resolve; });
    }
  };
  const pending = generateStructuredPlan(binding, { ...input, signal: controller.signal });
  await new Promise((resolve) => setImmediate(resolve));
  assert.equal(capturedOptions.rejectIfBusy, true);
  assert.equal('signal' in capturedOptions, false, 'native Workers AI binding does not document AbortSignal in run options');
  controller.abort(new Error('task cancelled'));
  await assert.rejects(pending, /task cancelled/);
  // The binding-owned inference promise is not cancellable through the documented API.
  resolveInference(modelResult({ title: 'upstream-finished-after-cancel' }));
});

test('adapter accepts documented function.arguments string and nested chat-completions tool-call shapes', () => {
  assert.deepEqual(extractForcedStructuredToolCall({
    response: { tool_calls: [{ function: { name: CLOUDFLARE_STRUCTURED_OUTPUT_TOOL, arguments: '{"title":"nested"}' } }] },
  }), { response: { title: 'nested' } });
  assert.deepEqual(extractForcedStructuredToolCall({
    choices: [{ message: { tool_calls: [{ function: { name: CLOUDFLARE_STRUCTURED_OUTPUT_TOOL, arguments: { title: 'choice' } } }] } }],
  }), { response: { title: 'choice' } });
});

test('adapter rejects absent, multiple, or unexpected tool calls', () => {
  assert.throws(() => extractForcedStructuredToolCall({ response: { title: 'not a tool call' } }), /MODEL_TOOL_CALL_REQUIRED/);
  assert.throws(() => extractForcedStructuredToolCall({ tool_calls: [] }), /MODEL_TOOL_CALL_REQUIRED/);
  assert.throws(() => extractForcedStructuredToolCall({ tool_calls: [
    { name: CLOUDFLARE_STRUCTURED_OUTPUT_TOOL, arguments: { title: 'one' } },
    { name: CLOUDFLARE_STRUCTURED_OUTPUT_TOOL, arguments: { title: 'two' } },
  ] }), /MODEL_TOOL_CALL_REQUIRED/);
  assert.throws(() => extractForcedStructuredToolCall({ tool_calls: [{ name: 'external_action', arguments: {} }] }), /UNEXPECTED_MODEL_TOOL/);
  assert.throws(() => extractForcedStructuredToolCall({ tool_calls: [{ name: CLOUDFLARE_STRUCTURED_OUTPUT_TOOL, arguments: '{bad' }] }), /MODEL_OUTPUT_NOT_JSON/);
  assert.throws(() => extractForcedStructuredToolCall({ tool_calls: [{ name: CLOUDFLARE_STRUCTURED_OUTPUT_TOOL, arguments: [] }] }), /MODEL_OUTPUT_NOT_OBJECT/);
});

test('Cloudflare adapter fails closed when AI binding is missing', async () => {
  await assert.rejects(() => generateStructuredPlan(null, input), /AI_BINDING_MISSING/);
});

test('Cloudflare adapter rejects malformed prompts or schema', async () => {
  const binding = { run: async () => modelResult() };
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, userPrompt: '  ' }), /INVALID_ADAPTER_REQUEST/);
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, schema: [] }), /INVALID_ADAPTER_REQUEST/);
});

test('Cloudflare adapter caps output tokens', async () => {
  const binding = { run: async () => modelResult() };
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, maxTokens: 851 }), /INVALID_OUTPUT_LIMIT/);
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, maxTokens: 0 }), /INVALID_OUTPUT_LIMIT/);
});

test('Cloudflare adapter rejects invalid temperature', async () => {
  const binding = { run: async () => modelResult() };
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, temperature: 1.1 }), /INVALID_TEMPERATURE/);
});
