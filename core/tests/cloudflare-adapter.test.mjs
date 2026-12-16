import test from 'node:test';
import assert from 'node:assert/strict';
import { CLOUDFLARE_WORKERS_AI_MODEL, STRUCTURED_OUTPUT_TOOL, generateStructuredPlan } from '../src/adapters/cloudflare-workers-ai.mjs';

const input = {
  systemPrompt: 'You are a bounded planner.',
  userPrompt: 'Plan a testable research task.',
  schema: { type: 'object', properties: { title: { type: 'string' } }, required: ['title'] },
};

test('Cloudflare adapter pins the current Gemma 4 Workers AI model', () => {
  assert.equal(CLOUDFLARE_WORKERS_AI_MODEL, '@cf/google/gemma-4-26b-a4b-it');
});

test('Cloudflare adapter calls only the server-provided AI binding', async () => {
  let captured;
  const binding = { run: async (model, request, options) => { captured = { model, request, options }; return { tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: { title: 'ok' } }], usage: { prompt_tokens: 5, completion_tokens: 3, total_tokens: 8 } }; } };
  const result = await generateStructuredPlan(binding, input);
  assert.deepEqual(result, { response: { title: 'ok' }, usage: { prompt_tokens: 5, completion_tokens: 3, total_tokens: 8 } });
  assert.equal(captured.model, CLOUDFLARE_WORKERS_AI_MODEL);
  assert.deepEqual(captured.request.messages, [
    { role: 'system', content: input.systemPrompt },
    { role: 'user', content: input.userPrompt },
  ]);
  assert.equal(captured.request.max_completion_tokens, 850);
  assert.equal(captured.request.temperature, 0.2);
  assert.deepEqual(captured.request.tools, [{ name: STRUCTURED_OUTPUT_TOOL, description: 'Return the requested NEXUS result as structured data. This function is an output format only; do not claim to execute actions.', parameters: input.schema }]);
  assert.equal(captured.request.tool_choice, 'required');
  assert.equal(captured.request.parallel_tool_calls, false);
  assert.deepEqual(captured.options, { rejectIfBusy: true });
  assert.equal('response_format' in captured.request, false);
});

test('Cloudflare adapter fails closed when AI binding is missing', async () => {
  await assert.rejects(() => generateStructuredPlan(null, input), /AI_BINDING_MISSING/);
});

test('Cloudflare adapter rejects malformed prompts or schema', async () => {
  const binding = { run: async () => ({ tool_calls: [] }) };
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, userPrompt: '  ' }), /INVALID_ADAPTER_REQUEST/);
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, schema: [] }), /INVALID_ADAPTER_REQUEST/);
});

test('Cloudflare adapter caps output tokens', async () => {
  const binding = { run: async () => ({ tool_calls: [] }) };
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, maxTokens: 851 }), /INVALID_OUTPUT_LIMIT/);
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, maxTokens: 0 }), /INVALID_OUTPUT_LIMIT/);
});

test('Cloudflare adapter rejects invalid temperature', async () => {
  const binding = { run: async () => ({ tool_calls: [] }) };
  await assert.rejects(() => generateStructuredPlan(binding, { ...input, temperature: 1.1 }), /INVALID_TEMPERATURE/);
});


test('Cloudflare adapter rejects absent, multiple or unexpected tool calls', async () => {
  for (const payload of [
    { tool_calls: [] },
    { tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: { title: 'a' } }, { name: STRUCTURED_OUTPUT_TOOL, arguments: { title: 'b' } }] },
    { tool_calls: [{ name: 'unexpected_action', arguments: { title: 'x' } }] },
    { tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: 'not-json' }] },
    { tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: ['not', 'an', 'object'] }] },
  ]) {
    await assert.rejects(() => generateStructuredPlan({ run: async () => payload }, input));
  }
});
