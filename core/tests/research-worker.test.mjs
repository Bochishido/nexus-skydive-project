import test from 'node:test';
import assert from 'node:assert/strict';
import worker, { __test } from '../worker/index.js';
import { STRUCTURED_OUTPUT_TOOL } from '../src/adapters/cloudflare-workers-ai.mjs';
import { createControlPlaneHarness } from '../integrations/agent-workflow-0.16.1/tests/helpers/control-plane-harness.mjs';

const withControlPlane = env => createControlPlaneHarness(env).env;

const TOKEN = 'nexus-private-test-token-that-is-long-enough';
const sourceHtml = `<!doctype html><html><head><title>Research Source</title></head><body><main><p>This source documents an approach to agent memory and research workflow evaluation. It describes how a benchmark can compare repeated tasks with and without retrieved procedural memory, along with limitations and reproducibility requirements.</p></main></body></html>`;
const validBrief = {
  title: 'Agent memory evidence brief',
  executive_summary: 'The supplied source describes a repeatable way to evaluate memory retrieval on recurring agent tasks.',
  findings: [{
    claim: 'Memory retrieval can be evaluated by comparing repeated tasks with and without retrieval.',
    source_ids: ['S1'],
    citations: [{ source_id: 'S1', reference: 'https://developers.openai.com/research/memory', quote: 'a benchmark can compare repeated tasks with and without retrieved procedural memory' }],
    confidence: 'medium',
    analysis: 'The source explicitly describes a comparative evaluation design; it does not prove that memory always improves performance.'
  }],
  agreements: [],
  disagreements: [],
  unknowns: ['The magnitude of any performance gain is unknown.'],
  experiments: [{
    hypothesis: 'Verified memory retrieval improves repeated-task pass rate.',
    method: 'Run a paired benchmark with identical tasks and randomized memory availability.',
    success_metric: 'Difference in independently verified task pass rate.'
  }],
  limitations: ['Only one source was retrieved.']
};

function researchRequest({ token = TOKEN, urls = ['https://developers.openai.com/research/memory'], objective = 'Evaluate memory-based improvement in autonomous AI agents.' } = {}) {
  return new Request('https://nexus.example/api/research', {
    method: 'POST',
    headers: { 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}) },
    body: JSON.stringify({ objective, urls })
  });
}

function successfulFetch(url, options) {
  assert.equal(options.redirect, 'manual');
  return Promise.resolve(new Response(sourceHtml, { status: 200, headers: { 'content-type': 'text/html; charset=utf-8' } }));
}

test('research route requires authentication before fetching any source', async () => {
  let fetchCalls = 0;
  const response = await __test.handleResearch(researchRequest({ token: '' }), {
    NEXUS_ACCESS_TOKEN: TOKEN,
    AI: { run: async () => ({ tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: validBrief }] }) }
  }, async () => { fetchCalls += 1; });
  assert.equal(response.status, 401);
  assert.equal(fetchCalls, 0);
});

test('research route rejects unapproved sources before network or model access', async () => {
  let fetchCalls = 0;
  let modelCalls = 0;
  const response = await __test.handleResearch(researchRequest({ urls: ['https://example.com/article'] }), withControlPlane({
    NEXUS_ACCESS_TOKEN: TOKEN,
    AI: { run: async () => { modelCalls += 1; return { response: validBrief }; } }
  }), async () => { fetchCalls += 1; });
  const data = await response.json();
  assert.equal(response.status, 400);
  assert.equal(data.error.code, 'SOURCE_HOST_NOT_ALLOWED');
  assert.equal(fetchCalls, 0);
  assert.equal(modelCalls, 0);
});

test('research route fetches supplied sources, sends evidence to model, validates citations and returns provenance', async () => {
  let modelRequest;
  const env = withControlPlane({
    NEXUS_ACCESS_TOKEN: TOKEN,
    AI: { run: async (model, input) => { modelRequest = { model, input }; return { tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: validBrief }], usage: { prompt_tokens: 410, completion_tokens: 190, total_tokens: 600 } }; } }
  });
  const response = await __test.handleResearch(researchRequest(), env, successfulFetch);
  const data = await response.json();
  assert.equal(response.status, 200);
  assert.equal(data.ok, true);
  assert.equal(data.executed, false);
  assert.equal(data.model, __test.MODEL_ID);
  assert.equal(data.sources.length, 1);
  assert.equal(data.sources[0].id, 'S1');
  assert.equal(data.sources[0].title, 'Research Source');
  assert.match(data.sources[0].contentHash, /^[a-f0-9]{64}$/);
  assert.equal('modelText' in data.sources[0], false);
  assert.ok(modelRequest.input.messages[1].content.includes('SOURCE S1'));
  assert.ok(modelRequest.input.messages[1].content.includes('UNTRUSTED SOURCE TEXT START'));
  assert.equal(data.citationStatus.includes('human review'), true);
  assert.equal(data.usage.totalTokens, 600);
  assert.equal(data.runManifest.schemaVersion, 'nexus-research-run/v1');
  assert.equal(data.runManifest.runId, data.requestId);
  assert.equal(data.runManifest.execution.executed, false);
  assert.equal(data.runManifest.validation.structuralOutput, 'PASS');
  assert.equal(data.runManifest.validation.quotePresence, 'PASS');
  assert.equal(data.runManifest.validation.semanticEntailment, 'NOT_RUN');
  assert.equal(data.runManifest.validation.humanReview, 'REQUIRED');
  assert.equal(data.runManifest.sources[0].id, 'S1');
  assert.equal(data.runManifest.sources[0].reference, 'https://developers.openai.com/research/memory');
  assert.match(data.runManifest.manifestSha256, /^[a-f0-9]{64}$/);
  assert.equal(JSON.stringify(data.runManifest).includes(sourceHtml), false);
});

test('research route blocks source redirects and does not invoke model', async () => {
  let modelCalls = 0;
  const env = withControlPlane({ NEXUS_ACCESS_TOKEN: TOKEN, AI: { run: async () => { modelCalls += 1; return { response: validBrief }; } } });
  const response = await __test.handleResearch(researchRequest(), env, async () => new Response('', {
    status: 302, headers: { location: 'https://127.0.0.1/admin' }
  }));
  const data = await response.json();
  assert.equal(response.status, 422);
  assert.equal(data.error.code, 'SOURCE_REDIRECT_BLOCKED');
  assert.equal(modelCalls, 0);
});

test('research route rejects model findings that cite unknown source IDs', async () => {
  const invalid = structuredClone(validBrief);
  invalid.findings[0].source_ids = ['S9'];
  const env = withControlPlane({ NEXUS_ACCESS_TOKEN: TOKEN, AI: { run: async () => ({ tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: invalid }] }) } });
  const response = await __test.handleResearch(researchRequest(), env, successfulFetch);
  const data = await response.json();
  assert.equal(response.status, 502);
  assert.equal(data.error.code, 'INVALID_RESEARCH_OUTPUT');
});

test('research route requires an AI binding after authentication', async () => {
  const response = await __test.handleResearch(researchRequest(), withControlPlane({ NEXUS_ACCESS_TOKEN: TOKEN }), successfulFetch);
  const data = await response.json();
  assert.equal(response.status, 503);
  assert.equal(data.error.code, 'AI_BINDING_MISSING');
});

test('router exposes research endpoint and health metadata', async () => {
  const health = await worker.fetch(new Request('https://nexus.example/api/health'), {});
  const healthData = await health.json();
  assert.equal(healthData.researchEndpointEnabled, true);
  assert.equal(healthData.sourcePolicy, 'allowlisted-explicit-urls-only');
  const missingAuth = await worker.fetch(researchRequest({ token: '' }), { NEXUS_ACCESS_TOKEN: TOKEN });
  assert.equal(missingAuth.status, 401);
});
