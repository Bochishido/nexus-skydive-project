import test from 'node:test';
import assert from 'node:assert/strict';
import dashboardWorker, { __test } from '../worker/dashboard-worker.js';
import { STRUCTURED_OUTPUT_TOOL } from '../src/adapters/cloudflare-workers-ai.mjs';
import { createControlPlaneHarness } from '../integrations/agent-workflow-0.16.1/tests/helpers/control-plane-harness.mjs';

const withControlPlane = env => createControlPlaneHarness(env).env;

test('single-file dashboard bundle includes the pinned model adapter', () => {
  assert.equal(__test.MODEL_ID, '@cf/google/gemma-4-26b-a4b-it');
});

test('single-file dashboard bundle serves a non-sensitive health result', async () => {
  const request = new Request('https://nexus-test.workers.dev/api/health');
  const response = await dashboardWorker.fetch(request, {});
  const body = await response.json();
  assert.equal(response.status, 200);
  assert.equal(body.status, 'AI_BINDING_MISSING');
  assert.equal(body.authenticationRequired, true);
  assert.equal(body.planExecutionEnabled, false);
  assert.equal(JSON.stringify(body).includes('NEXUS_ACCESS_TOKEN'), false);
});

test('single-file dashboard bundle rejects unauthenticated plan requests', async () => {
  const request = new Request('https://nexus-test.workers.dev/api/plan', {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ objective: 'Build a bounded research plan', taskType: 'research' }),
  });
  let inferenceCalls = 0;
  const response = await dashboardWorker.fetch(request, {
    NEXUS_ACCESS_TOKEN: 'a-private-test-token-which-is-long-enough',
    AI: { run: async () => { inferenceCalls += 1; return {}; } },
  });
  assert.equal(response.status, 401);
  assert.equal(inferenceCalls, 0);
});

test('single-file dashboard bundle accepts authenticated mock inference and marks it unexecuted', async () => {
  const plan = {
    title: 'Bundle test plan',
    summary: 'Mocked inference for bundle-level integration testing.',
    assumptions: ['Test-only assumption'],
    steps: [1, 2, 3].map(i => ({ title: `Step ${i}`, action: 'Perform a bounded test.', acceptance_criteria: 'Observe expected output.', risk: 'Low' })),
    verification: ['Check result'],
    unknowns: ['Live provider quality is not tested'],
    human_approval_required: false,
    approval_reason: 'No high-impact action is part of this mock plan.',
  };
  let invokedModel;
  const request = new Request('https://nexus-test.workers.dev/api/plan', {
    method: 'POST',
    headers: {
      'content-type': 'application/json',
      authorization: 'Bearer a-private-test-token-which-is-long-enough',
    },
    body: JSON.stringify({ objective: 'Evaluate a reusable skill memory design', taskType: 'research' }),
  });
  const response = await dashboardWorker.fetch(request, withControlPlane({
    NEXUS_ACCESS_TOKEN: 'a-private-test-token-which-is-long-enough',
    AI: { run: async (model, options) => { invokedModel = { model, options }; return { tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: plan }] }; } },
  }));
  const body = await response.json();
  assert.equal(response.status, 200);
  assert.equal(invokedModel.model, '@cf/google/gemma-4-26b-a4b-it');
  assert.equal(body.ok, true);
  assert.equal(body.executed, false);
  assert.equal(body.plan.title, 'Bundle test plan');
});


test('single-file dashboard bundle includes bounded research retrieval policy', () => {
  assert.ok(__test.ALLOWED_RESEARCH_HOSTS.includes('developers.openai.com'));
  assert.equal(__test.validateResearchRequest({
    objective: 'Research autonomous agent evaluation',
    urls: ['https://developers.openai.com/api/docs/guides/agent-evals']
  }).ok, true);
});

test('single-file dashboard bundle runs authenticated source-grounded research', async () => {
  const brief = {
    title: 'Bundled research brief',
    executive_summary: 'A mocked source-grounded synthesis for bundle testing.',
    findings: [{ claim: 'The source describes repeatable agent evaluation.', source_ids: ['S1'], citations: [{ source_id: 'S1', reference: 'https://developers.openai.com/api/docs/guides/agent-evals', quote: 'repeatable evaluation workflows and trace inspection for agent runs' }], confidence: 'medium', analysis: 'This is only a test assertion.' }],
    agreements: [], disagreements: [], unknowns: ['Real model quality is not tested.'],
    experiments: [], limitations: ['Mocked fetch and mocked inference.']
  };
  const request = new Request('https://nexus-test.workers.dev/api/research', {
    method: 'POST',
    headers: {
      'content-type': 'application/json',
      authorization: 'Bearer a-private-test-token-which-is-long-enough'
    },
    body: JSON.stringify({
      objective: 'Research autonomous agent evaluation',
      urls: ['https://developers.openai.com/api/docs/guides/agent-evals']
    })
  });
  const env = withControlPlane({
    NEXUS_ACCESS_TOKEN: 'a-private-test-token-which-is-long-enough',
    AI: { run: async () => ({ tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: brief }] }) }
  });
  const mockFetch = async () => new Response('<html><head><title>Agent Evaluation</title></head><body><p>This source describes repeatable evaluation workflows and trace inspection for agent runs. It recommends turning observed failures into test cases to prevent regressions.</p></body></html>', {
    status: 200,
    headers: { 'content-type': 'text/html' }
  });
  const response = await __test.handleResearch(request, env, mockFetch);
  const data = await response.json();
  assert.equal(response.status, 200);
  assert.equal(data.ok, true);
  assert.equal(data.brief.title, 'Bundled research brief');
  assert.equal(data.sources[0].id, 'S1');
  assert.equal(data.executed, false);
});


test('single-file dashboard bundle authenticates its connection diagnostic without inference', async () => {
  const token = 'a-private-test-token-which-is-long-enough';
  const request = new Request('https://nexus-test.workers.dev/api/connection', {
    headers: { authorization: `Bearer ${token}` }
  });
  const response = await dashboardWorker.fetch(request, {
    NEXUS_ACCESS_TOKEN: token,
    AI: { run: async () => { throw new Error('connection check must not call inference'); } }
  });
  const body = await response.json();
  assert.equal(response.status, 200);
  assert.equal(body.authenticated, true);
  assert.equal(body.status, 'AI_BINDING_READY');
  assert.equal(body.model, '@cf/google/gemma-4-26b-a4b-it');
});


test('single-file dashboard bundle runs the authenticated model inference smoke test', async () => {
  const token = 'a-private-test-token-which-is-long-enough';
  let calls = 0;
  const request = new Request('https://nexus-test.workers.dev/api/connection/test-inference', {
    method: 'POST', headers: { authorization: `Bearer ${token}` }
  });
  const response = await dashboardWorker.fetch(request, withControlPlane({
    NEXUS_ACCESS_TOKEN: token,
    AI: { run: async () => {
      calls += 1;
      return { tool_calls: [{ name: STRUCTURED_OUTPUT_TOOL, arguments: { status: 'ready', confirmation: 'Model answered.' } }], usage: { total_tokens: 7 } };
    } }
  }));
  const body = await response.json();
  assert.equal(response.status, 200);
  assert.equal(calls, 1);
  assert.equal(body.inferencePerformed, true);
  assert.equal(body.validated, true);
  assert.equal(body.model, '@cf/google/gemma-4-26b-a4b-it');
});

test('single-file dashboard bundle never emits wildcard CORS', async () => {
  const response = await dashboardWorker.fetch(new Request('https://nexus-test.workers.dev/api/health'), {});
  assert.equal(response.headers.get('access-control-allow-origin'), null);
});
