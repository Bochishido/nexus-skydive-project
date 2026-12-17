import test from 'node:test';
import assert from 'node:assert/strict';
import worker, { __test } from '../worker/index.js';
import { createControlPlaneHarness, createSqliteControlPlaneHarness, hasNativeTestSqlite } from './helpers/control-plane-harness.mjs';

const TOKEN = 'nexus-test-token-0123456789abcdef';
const withControlPlane = env => createControlPlaneHarness(env).env;
const toolResult = (args, usage = undefined) => ({ tool_calls: [{ name: 'nexus_emit_structured_result', arguments: args }], ...(usage ? { usage } : {}) });
const validPlan = {
  title: 'Test plan',
  summary: 'A bounded test plan.',
  assumptions: ['The test environment is available.'],
  steps: [
    { title: 'Step one', action: 'Inspect the fixture.', acceptance_criteria: 'Fixture is understood.', risk: 'Low risk.' },
    { title: 'Step two', action: 'Run the check.', acceptance_criteria: 'Check result is captured.', risk: 'Low risk.' },
    { title: 'Step three', action: 'Review the result.', acceptance_criteria: 'Conclusion matches the observation.', risk: 'Low risk.' }
  ],
  verification: ['Repeat the check.'],
  unknowns: ['External runtime behavior is not tested.'],
  human_approval_required: false,
  approval_reason: 'No high-impact action is proposed.'
};

function req(path, { method = 'GET', body, token } = {}) {
  const headers = new Headers();
  if (body !== undefined) headers.set('content-type', 'application/json');
  if (token) headers.set('authorization', `Bearer ${token}`);
  return new Request(`https://nexus.example${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : typeof body === 'string' ? body : JSON.stringify(body)
  });
}

function pcm16MonoWav(durationMs = 1_000, sampleRateHz = 16_000) {
  const dataBytes = durationMs * 32;
  const wav = new Uint8Array(44 + dataBytes);
  const view = new DataView(wav.buffer);
  const write = (offset, value) => {
    for (let index = 0; index < value.length; index += 1) wav[offset + index] = value.charCodeAt(index);
  };
  write(0, 'RIFF');
  view.setUint32(4, wav.length - 8, true);
  write(8, 'WAVE');
  write(12, 'fmt ');
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, 1, true);
  view.setUint32(24, sampleRateHz, true);
  view.setUint32(28, sampleRateHz * 2, true);
  view.setUint16(32, 2, true);
  view.setUint16(34, 16, true);
  write(36, 'data');
  view.setUint32(40, dataBytes, true);
  return wav;
}

const base64Audio = durationMs => Buffer.from(pcm16MonoWav(durationMs)).toString('base64');

test('token comparison accepts equal values and rejects mismatches', () => {
  assert.equal(__test.secureTokenEquals(TOKEN, TOKEN), true);
  assert.equal(__test.secureTokenEquals(TOKEN, TOKEN + 'x'), false);
  assert.equal(__test.secureTokenEquals('', TOKEN), false);
});

test('input validator accepts bounded plan request', () => {
  const result = __test.validateInput({ objective: 'Design a reproducible research test.', taskType: 'research' });
  assert.equal(result.ok, true);
  assert.equal(result.value.taskType, 'research');
});

test('input validator rejects short objective and unknown task type', () => {
  assert.equal(__test.validateInput({ objective: 'short' }).code, 'INVALID_OBJECTIVE');
  assert.equal(__test.validateInput({ objective: 'A sufficiently long objective', taskType: 'unknown' }).code, 'INVALID_TASK_TYPE');
});

test('input validator enforces context and criteria limits', () => {
  assert.equal(__test.validateInput({ objective: 'A sufficiently long objective', context: 'x'.repeat(2001) }).code, 'INPUT_TOO_LARGE');
  assert.equal(__test.validateInput({ objective: 'A sufficiently long objective', successCriteria: 'x'.repeat(1001) }).code, 'INPUT_TOO_LARGE');
});

test('extractor accepts a JSON string result', () => {
  assert.deepEqual(__test.extractPlan({ response: JSON.stringify(validPlan) }), validPlan);
});

test('extractor accepts schema object result', () => {
  assert.deepEqual(__test.extractPlan({ response: validPlan }), validPlan);
});

test('plan validator accepts the valid plan and rejects short plans', () => {
  assert.equal(__test.validatePlan(validPlan), true);
  assert.equal(__test.validatePlan({ ...validPlan, steps: validPlan.steps.slice(0, 2) }), false);
});

test('OPTIONS returns exact-origin CORS preflight headers', async () => {
  const request = new Request('https://nexus.example/api/plan', {
    method: 'OPTIONS', headers: { origin: 'https://nexus.example' }
  });
  const response = await worker.fetch(request, { NEXUS_ALLOWED_ORIGINS: 'https://nexus.example' });
  assert.equal(response.status, 204);
  assert.equal(response.headers.get('access-control-allow-origin'), 'https://nexus.example');
  assert.equal(response.headers.get('vary'), 'Origin');
});

test('health endpoint reports missing binding without exposing secrets', async () => {
  const response = await worker.fetch(req('/api/health'), { NEXUS_ACCESS_TOKEN: TOKEN });
  const data = await response.json();
  assert.equal(response.status, 200);
  assert.equal(data.status, 'AI_BINDING_MISSING');
  assert.equal(JSON.stringify(data).includes(TOKEN), false);
});

test('unauthorized request is rejected before model inference', async () => {
  let calls = 0;
  const env = { NEXUS_ACCESS_TOKEN: TOKEN, AI: { run: async () => { calls += 1; return toolResult(validPlan); } } };
  const response = await worker.fetch(req('/api/plan', { method: 'POST', body: { objective: 'Create a bounded research plan.' } }), env);
  assert.equal(response.status, 401);
  assert.equal(calls, 0);
});

test('request with invalid access secret configuration fails closed', async () => {
  let calls = 0;
  const env = { NEXUS_ACCESS_TOKEN: 'too-short', AI: { run: async () => { calls += 1; return toolResult(validPlan); } } };
  const response = await worker.fetch(req('/api/plan', { method: 'POST', body: { objective: 'Create a bounded research plan.' }, token: 'too-short' }), env);
  assert.equal(response.status, 401);
  assert.equal(calls, 0);
});

test('authorized request invokes only fixed model and returns validated plan', async () => {
  let observedModel;
  let observedInput;
  const env = {
    NEXUS_ACCESS_TOKEN: TOKEN,
    AI: { run: async (model, input) => { observedModel = model; observedInput = input; return toolResult(validPlan, { prompt_tokens: 100, completion_tokens: 200, total_tokens: 300 }); } }
  };
  const response = await worker.fetch(req('/api/plan', { method: 'POST', body: { objective: 'Design a memory evaluation experiment.', taskType: 'science' }, token: TOKEN }), withControlPlane(env));
  const data = await response.json();
  assert.equal(response.status, 200);
  assert.equal(observedModel, __test.MODEL_ID);
  assert.equal(observedInput.messages[0].role, 'system');
  assert.equal(observedInput.tool_choice, 'required');
  assert.equal(observedInput.tools[0].name, 'nexus_emit_structured_result');
  assert.equal(observedInput.response_format, undefined);
  assert.equal(data.ok, true);
  assert.equal(data.executed, false);
  assert.deepEqual(data.plan, validPlan);
  assert.equal(data.usage.totalTokens, 300);
});

test('oversized request body is rejected before inference', async () => {
  let calls = 0;
  const env = { NEXUS_ACCESS_TOKEN: TOKEN, AI: { run: async () => { calls += 1; return toolResult(validPlan); } } };
  const response = await worker.fetch(req('/api/plan', { method: 'POST', body: ' '.repeat(12001), token: TOKEN }), withControlPlane(env));
  assert.equal(response.status, 413);
  assert.equal(calls, 0);
});

test('invalid model output fails closed and does not claim execution', async () => {
  const env = { NEXUS_ACCESS_TOKEN: TOKEN, AI: { run: async () => toolResult({ title: 'Incomplete' }) } };
  const response = await worker.fetch(req('/api/plan', { method: 'POST', body: { objective: 'Create a bounded research plan.' }, token: TOKEN }), withControlPlane(env));
  const data = await response.json();
  assert.equal(response.status, 502);
  assert.equal(data.error.code, 'INVALID_STRUCTURED_OUTPUT');
  assert.equal(data.executed, undefined);
});


test('missing model tool call is classified as invalid model output', async () => {
  const env = { NEXUS_ACCESS_TOKEN: TOKEN, AI: { run: async () => ({ tool_calls: [] }) } };
  const response = await worker.fetch(req('/api/plan', { method: 'POST', body: { objective: 'Create a bounded research plan.' }, token: TOKEN }), withControlPlane(env));
  const data = await response.json();
  assert.equal(response.status, 502);
  assert.equal(data.error.code, 'INVALID_MODEL_OUTPUT');
});

test('unknown API routes return JSON 404', async () => {
  const response = await worker.fetch(req('/api/admin'), {});
  assert.equal(response.status, 404);
  assert.equal((await response.json()).error.code, 'NOT_FOUND');
});

test('wrong method on plan route returns 404 without inference', async () => {
  let calls = 0;
  const response = await worker.fetch(req('/api/plan', { method: 'GET' }), { AI: { run: async () => { calls += 1; } } });
  assert.equal(response.status, 404);
  assert.equal(calls, 0);
});

test('input validator rejects non-string optional fields and task profile', () => {
  assert.equal(__test.validateInput({ objective: 'A sufficiently long objective', taskType: { name: 'research' } }).code, 'INVALID_TASK_TYPE');
  assert.equal(__test.validateInput({ objective: 'A sufficiently long objective', context: ['not', 'text'] }).code, 'INVALID_INPUT_TYPE');
  assert.equal(__test.validateInput({ objective: 'A sufficiently long objective', successCriteria: 123 }).code, 'INVALID_INPUT_TYPE');
});

test('plan validator bounds string lengths and list sizes', () => {
  assert.equal(__test.validatePlan({ ...validPlan, title: 'x'.repeat(161) }), false);
  assert.equal(__test.validatePlan({ ...validPlan, assumptions: Array.from({ length: 9 }, () => 'Assumption') }), false);
  assert.equal(__test.validatePlan({ ...validPlan, steps: validPlan.steps.map((step, i) => i === 0 ? { ...step, action: 'x'.repeat(901) } : step) }), false);
});

test('persistent memory API requires the Phase 1 bearer token and supports list/create/update/forget', async t => {
  if (!hasNativeTestSqlite) { t.skip('SQLite Durable Object route integration requires Node 22+'); return; }
  const harness = createSqliteControlPlaneHarness({ NEXUS_ACCESS_TOKEN: TOKEN });
  t.after(() => harness.close());
  const env = harness.env;
  const denied = await worker.fetch(req('/api/memories'), env);
  assert.equal(denied.status, 401);
  const created = await worker.fetch(req('/api/memories', { method: 'POST', token: TOKEN, body: {
    kind: 'context', title: 'Current project', content: 'NEXUS Core development.', tags: ['project'], includeInContext: true,
  } }), env);
  assert.equal(created.status, 201);
  const memory = (await created.json()).memory;
  const listed = await worker.fetch(req('/api/memories', { token: TOKEN }), env);
  assert.equal((await listed.json()).memories.length, 1);
  const updated = await worker.fetch(req(`/api/memories/${memory.id}`, { method: 'PUT', token: TOKEN, body: { content: 'NEXUS Core 0.30 development.' } }), env);
  assert.equal(updated.status, 200);
  const context = await worker.fetch(req('/api/memories/context', { token: TOKEN }), env);
  assert.match((await context.json()).text, /NEXUS Core 0.30 development/);
  const forgotten = await worker.fetch(req(`/api/memories/${memory.id}`, { method: 'DELETE', token: TOKEN }), env);
  assert.equal(forgotten.status, 200);
  assert.equal((await forgotten.json()).forgotten, true);
});

test('authenticated durable-task resume creates a new Workflow instance while preserving the logical task ID', async t => {
  if (!hasNativeTestSqlite) { t.skip('SQLite Durable Object route integration requires Node 22+'); return; }
  const harness = createSqliteControlPlaneHarness({ NEXUS_ACCESS_TOKEN: TOKEN });
  t.after(() => harness.close());
  const taskId = 'r_12345678-1234-4234-8234-123456789abc';
  await harness.instance.fetch(new Request('https://control/v1/tasks/ensure', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId }) }));
  await harness.instance.fetch(new Request('https://control/v1/durable/tasks/create', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId, payload: { mode: 'research', objective: 'Resume this bounded research task.' }, workflowInstanceId: taskId }) }));
  await harness.instance.fetch(new Request('https://control/v1/tasks/finish', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId, status: 'failed', reason: 'simulated interruption' }) }));
  await harness.instance.fetch(new Request('https://control/v1/durable/tasks/status', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ taskId, status: 'failed', reason: 'simulated interruption' }) }));
  let created;
  harness.env.NEXUS_AGENT_WORKFLOW = { async create(input) { created = input; return { async status() { return { status: 'queued' }; } }; }, async get() { throw new Error('not found'); } };
  const response = await worker.fetch(req('/api/durable/tasks/resume', { method: 'POST', token: TOKEN, body: { taskId } }), harness.env);
  const result = await response.json();
  assert.equal(response.status, 202);
  assert.equal(result.taskId, taskId);
  assert.match(result.workflowInstanceId, new RegExp(`^${taskId}_r_[0-9a-f]{32}$`));
  assert.equal(created.params.__nexusTaskId, taskId);
  assert.equal(created.params.mode, 'research');
});

test('persistent API rejects unsupported methods without contacting the control plane', async () => {
  const env = withControlPlane({ NEXUS_ACCESS_TOKEN: TOKEN });
  const response = await worker.fetch(req('/api/memories', { method: 'PATCH', token: TOKEN }), env);
  assert.equal(response.status, 405);
});


test('audio transcription input accepts only canonical bounded PCM16 WAV chunks', () => {
  const wav = pcm16MonoWav(1_000);
  const valid = __test.validateAudioTranscriptionInput({
    audioBase64: Buffer.from(wav).toString('base64'),
    durationMs: 1_000,
  });
  assert.equal(valid.ok, true);
  assert.equal(valid.value.durationMs, 1_000);
  assert.equal(valid.value.wavBytes instanceof Uint8Array, true);

  assert.equal(__test.validateAudioTranscriptionInput({
    audioBase64: Buffer.from(pcm16MonoWav(1_000, 48_000)).toString('base64'),
    durationMs: 1_000,
  }).code, 'UNSUPPORTED_AUDIO_FORMAT');
  assert.equal(__test.validateAudioTranscriptionInput({
    audioBase64: Buffer.from(wav).toString('base64'),
    durationMs: 999,
  }).code, 'AUDIO_DURATION_MISMATCH');
  assert.equal(__test.validateAudioTranscriptionInput({
    audioBase64: Buffer.from(pcm16MonoWav(11_000)).toString('base64'),
    durationMs: 11_000,
  }).code, 'AUDIO_SIZE_OUT_OF_RANGE');
  assert.equal(__test.validateAudioTranscriptionInput({
    audioBase64: 'not-audio!',
    durationMs: 1_000,
  }).code, 'INVALID_AUDIO_ENCODING');
});

test('audio transcription requires authentication before checking the provider', async () => {
  let calls = 0;
  const env = {
    NEXUS_ACCESS_TOKEN: TOKEN,
    NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED: 'true',
    AI: { run: async () => { calls += 1; return { text: 'must not run' }; } },
  };
  const response = await worker.fetch(req('/api/audio/transcribe', {
    method: 'POST',
    body: { audioBase64: base64Audio(1_000), durationMs: 1_000 },
  }), withControlPlane(env));
  assert.equal(response.status, 401);
  assert.equal(calls, 0);
});

test('audio transcription fails closed until the Worker owner confirms the Free plan', async () => {
  let calls = 0;
  const env = withControlPlane({
    NEXUS_ACCESS_TOKEN: TOKEN,
    NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED: 'false',
    AI: { run: async () => { calls += 1; return { text: 'must not run' }; } },
  });
  const response = await worker.fetch(req('/api/audio/transcribe', {
    method: 'POST',
    token: TOKEN,
    body: { audioBase64: base64Audio(1_000), durationMs: 1_000 },
  }), env);
  const data = await response.json();
  assert.equal(response.status, 503);
  assert.equal(data.error.code, 'CLOUDFLARE_FREE_PLAN_CONFIRMATION_REQUIRED');
  assert.equal(calls, 0);
});

test('audio transcription verifies the actual format and calls only the fixed Whisper model', async () => {
  let observedModel;
  let observedAudio;
  const env = withControlPlane({
    NEXUS_ACCESS_TOKEN: TOKEN,
    NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED: 'true',
    AI: {
      run: async (model, audio) => {
        observedModel = model;
        observedAudio = audio;
        return { text: 'NEXUS audio test transcript', words: [] };
      },
    },
  });
  const response = await worker.fetch(req('/api/audio/transcribe', {
    method: 'POST',
    token: TOKEN,
    body: { audioBase64: base64Audio(1_000), durationMs: 1_000 },
  }), env);
  const data = await response.json();
  assert.equal(response.status, 200);
  assert.equal(data.ok, true);
  assert.equal(data.transcript, 'NEXUS audio test transcript');
  assert.equal(data.durationMs, 1_000);
  assert.equal(data.model, '@cf/openai/whisper');
  assert.equal(data.audioPersisted, false);
  assert.equal(observedModel, '@cf/openai/whisper');
  assert.equal(observedAudio instanceof Uint8Array, true);
  assert.equal(String.fromCharCode(...observedAudio.subarray(0, 4)), 'RIFF');
});

test('audio transcription rejects WAV chunks over 10 seconds before provider invocation', async () => {
  let calls = 0;
  const env = withControlPlane({
    NEXUS_ACCESS_TOKEN: TOKEN,
    NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED: 'true',
    AI: { run: async () => { calls += 1; return { text: 'must not run' }; } },
  });
  // 10.5 seconds exceeds the WAV policy but remains below the independent
  // 460 KB JSON request ceiling, so the WAV validator must reject it.
  const response = await worker.fetch(req('/api/audio/transcribe', {
    method: 'POST',
    token: TOKEN,
    body: { audioBase64: base64Audio(10_500), durationMs: 10_500 },
  }), env);
  const data = await response.json();
  assert.equal(response.status, 400);
  assert.equal(data.error.code, 'AUDIO_SIZE_OUT_OF_RANGE');
  assert.equal(calls, 0);
});

test('health response exposes only the configured audio attestation state', async () => {
  const enabled = await worker.fetch(req('/api/health'), {
    AI: { run: async () => ({ text: '' }) },
    NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED: 'true',
  });
  assert.equal((await enabled.json()).audioTranscriptionEnabled, true);
  const disabled = await worker.fetch(req('/api/health'), {
    AI: { run: async () => ({ text: '' }) },
    NEXUS_CLOUDFLARE_FREE_PLAN_CONFIRMED: 'false',
  });
  assert.equal((await disabled.json()).audioTranscriptionEnabled, false);
});
