#!/usr/bin/env node
/**
 * Read-only-by-default smoke checks for the Phase 6 NEXUS Agent API Worker.
 * Mutating probes are intentionally unavailable unless the API grows a distinct,
 * server-enforced smoke namespace. This script never toggles emergency stop.
 */
import { randomBytes } from 'node:crypto';

const DEFAULT_TIMEOUT_MS = 8_000;
const AGENT_TASK_MAX_BODY_BYTES = 12_000;

function usage() {
  return `NEXUS Core live deployment verification\n\nUsage:\n  NEXUS_ACCESS_TOKEN=<token> node scripts/verify-live-deployment.mjs --api-url <https://worker.example> [options]\n\nOptions:\n  --api-url <url>                 Deployed API Worker base URL (required)\n  --origin <origin>               Exact configured browser origin for CORS checks\n  --timeout-ms <milliseconds>    Per-request timeout (default: ${DEFAULT_TIMEOUT_MS})\n  --enable-test-mutations        Request optional test memory round-trip (currently fail-closed)\n  --test-namespace <namespace>  Dedicated namespace identifier (required with mutation flag)\n  --smoke-id <unique-id>         Unique test identifier (required with mutation flag)\n  --help                         Show this help\n\nEnvironment:\n  NEXUS_ACCESS_TOKEN             API bearer token; never printed or sent to stdout\n\nThe script never activates emergency stop, creates ordinary memories, submits model tasks,\nor retries requests. Idempotency and memory round-trip probes remain skipped/not configured\nuntil the deployed API provides a server-enforced isolated test namespace and safe dry-run.\n`;
}

function parseArgs(argv) {
  const args = {
    apiUrl: null,
    origin: null,
    timeoutMs: DEFAULT_TIMEOUT_MS,
    enableTestMutations: false,
    testNamespace: null,
    smokeId: null,
    help: false,
  };
  const valueOptions = new Map([
    ['--api-url', 'apiUrl'], ['--origin', 'origin'], ['--timeout-ms', 'timeoutMs'],
    ['--test-namespace', 'testNamespace'], ['--smoke-id', 'smokeId'],
  ]);
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    if (arg === '--help' || arg === '-h') { args.help = true; continue; }
    if (arg === '--enable-test-mutations') { args.enableTestMutations = true; continue; }
    const key = valueOptions.get(arg);
    if (!key) throw new Error('Unknown argument.');
    const value = argv[i + 1];
    if (!value || value.startsWith('--')) throw new Error(`Missing value for ${arg}`);
    args[key] = key === 'timeoutMs' ? Number(value) : value;
    i += 1;
  }
  return args;
}

function isLoopback(hostname) {
  return hostname === 'localhost' || hostname === '127.0.0.1' || hostname === '[::1]' || hostname === '::1';
}

function validateUrl(value, label, { origin = false } = {}) {
  let parsed;
  try { parsed = new URL(value); } catch { throw new Error(`${label} must be a valid absolute URL.`); }
  if (parsed.username || parsed.password || parsed.hash) throw new Error(`${label} must not contain credentials or a fragment.`);
  if (origin) {
    if (parsed.pathname !== '/' || parsed.search) throw new Error('--origin must be an origin only, without a path or query.');
    if (parsed.protocol !== 'https:' && !(parsed.protocol === 'http:' && isLoopback(parsed.hostname))) {
      throw new Error('--origin must use HTTPS except for localhost development.');
    }
    if (parsed.origin !== value) throw new Error('--origin must be an exact serialized origin (no trailing path or slash).');
  } else {
    if (parsed.pathname !== '/' || parsed.search) throw new Error('--api-url must be a Worker base URL without a path or query.');
    if (parsed.protocol !== 'https:' && !(parsed.protocol === 'http:' && isLoopback(parsed.hostname))) {
      throw new Error('--api-url must use HTTPS except for localhost development.');
    }
  }
  return parsed;
}

function safeRequestId(headers) {
  for (const key of ['cf-ray', 'x-request-id', 'request-id']) {
    const value = headers.get(key);
    if (value && /^[A-Za-z0-9._:-]{1,100}$/.test(value)) return value;
  }
  return null;
}

function hasVaryOrigin(headers) {
  return (headers.get('vary') || '').split(',').some(value => value.trim().toLowerCase() === 'origin');
}

function hasToken(values, expected) {
  const set = new Set(values.toLowerCase().split(',').map(value => value.trim()).filter(Boolean));
  return set.has(expected.toLowerCase());
}

const results = [];
function record(name, status, detail = '') {
  results.push({ name, status, detail });
  const suffix = detail ? ` — ${detail}` : '';
  process.stdout.write(`${status.padEnd(17)} ${name}${suffix}\n`);
}

async function main() {
  let args;
  try { args = parseArgs(process.argv.slice(2)); }
  catch (error) { process.stderr.write(`Argument error: ${error.message}\nUse --help for usage.\n`); return 2; }
  if (args.help) { process.stdout.write(usage()); return 0; }
  if (!args.apiUrl) { process.stderr.write('Configuration error: --api-url is required.\nUse --help for usage.\n'); return 2; }
  if (!Number.isSafeInteger(args.timeoutMs) || args.timeoutMs < 500 || args.timeoutMs > 60_000) {
    process.stderr.write('Configuration error: --timeout-ms must be an integer from 500 to 60000.\n'); return 2;
  }
  let api;
  let allowedOrigin = null;
  try {
    api = validateUrl(args.apiUrl, '--api-url');
    if (args.origin) allowedOrigin = validateUrl(args.origin, '--origin', { origin: true }).origin;
  } catch (error) { process.stderr.write(`Configuration error: ${error.message}\n`); return 2; }

  const token = process.env.NEXUS_ACCESS_TOKEN;
  if (typeof token !== 'string' || token.length < 24) {
    process.stderr.write('Configuration error: NEXUS_ACCESS_TOKEN must be set to the configured API token (minimum 24 characters).\n');
    return 2;
  }
  if (args.enableTestMutations) {
    if (!args.testNamespace || !/^[A-Za-z0-9][A-Za-z0-9._:-]{0,63}$/.test(args.testNamespace)) {
      process.stderr.write('Configuration error: --enable-test-mutations requires --test-namespace with 1–64 safe characters.\n'); return 2;
    }
    if (!args.smokeId || !/^[A-Za-z0-9][A-Za-z0-9._:-]{7,127}$/.test(args.smokeId)) {
      process.stderr.write('Configuration error: --enable-test-mutations requires a unique --smoke-id (8–128 safe characters).\n'); return 2;
    }
  } else if (args.testNamespace || args.smokeId) {
    process.stderr.write('Configuration error: --test-namespace and --smoke-id require --enable-test-mutations.\n'); return 2;
  }

  const base = api.origin;
  const controllers = new Set();
  let interrupted = false;
  const onAbort = () => {
    interrupted = true;
    for (const controller of controllers) controller.abort();
  };
  process.once('SIGINT', onAbort);
  async function request(path, { method = 'GET', headers = {}, body, stream = false } = {}) {
    if (interrupted) throw new DOMException('Smoke test interrupted.', 'AbortError');
    const controller = new AbortController();
    controllers.add(controller);
    const timer = setTimeout(() => controller.abort(), args.timeoutMs);
    try {
      const init = { method, headers, signal: controller.signal, redirect: 'error' };
      if (body !== undefined) {
        init.body = body;
        if (stream) init.duplex = 'half';
      }
      return await fetch(new URL(path, `${base}/`), init);
    } finally {
      clearTimeout(timer);
      controllers.delete(controller);
    }
  }
  async function jsonBody(response) {
    try { return await response.json(); } catch { return null; }
  }
  function requestDetail(response, extra = '') {
    const id = safeRequestId(response.headers);
    return [extra, id ? `request-id=${id}` : ''].filter(Boolean).join('; ');
  }
  function expect(name, condition, response, detail) {
    record(name, condition ? 'PASS' : 'FAIL', response ? requestDetail(response, detail) : detail);
  }

  process.stdout.write(`NEXUS live smoke test: ${api.origin}\n`);
  process.stdout.write('Mode: read-only checks plus a bounded invalid-body streaming probe; no task/memory write is issued.\n');

  let health = null;
  let healthResponse = null;
  try {
    healthResponse = await request('/api/health');
    health = await jsonBody(healthResponse);
    const ready = healthResponse.status === 200 && health?.ok === true && health?.status === 'AI_BINDING_READY' && health?.durableAgentTasksEnabled === true;
    expect('Health and required bindings', ready, healthResponse,
      ready ? 'AI and durable Workflow bindings report ready' : `HTTP ${healthResponse.status}; required readiness fields are unavailable or not ready`);
  } catch {
    record('Health and required bindings', 'FAIL', 'network error or request timeout');
  }

  // Authentication checks use the read-only status endpoint. The invalid token is random and never printed.
  try {
    const missing = await request('/api/control/status');
    expect('Authentication rejects missing token', missing.status === 401, missing, `HTTP ${missing.status}; expected 401`);
  } catch { record('Authentication rejects missing token', 'FAIL', 'network error or request timeout'); }
  try {
    const invalid = await request('/api/control/status', { headers: { authorization: `Bearer ${randomBytes(32).toString('hex')}` } });
    expect('Authentication rejects invalid token', invalid.status === 401, invalid, `HTTP ${invalid.status}; expected 401`);
  } catch { record('Authentication rejects invalid token', 'FAIL', 'network error or request timeout'); }
  let controlResponse = null;
  try {
    controlResponse = await request('/api/control/status', { headers: { authorization: `Bearer ${token}` } });
    const control = await jsonBody(controlResponse);
    const schemaOk = controlResponse.status === 200 && control?.ok === true && typeof control.emergencyStop === 'boolean';
    expect('Authenticated control-plane status', schemaOk, controlResponse,
      schemaOk ? (control.emergencyStop ? 'emergency stop is active' : 'emergency stop is inactive') : `HTTP ${controlResponse.status}; status schema unavailable`);
    if (schemaOk && control.emergencyStop) record('Operational emergency-stop state', 'FAIL', 'emergency stop is active; script did not change it');
    else if (schemaOk) record('Operational emergency-stop state', 'PASS', 'inactive; no state change performed');
  } catch {
    record('Authenticated control-plane status', 'FAIL', 'network error or request timeout');
    record('Operational emergency-stop state', 'NOT CONFIGURED', 'control-plane status could not be read');
  }

  if (allowedOrigin) {
    try {
      const response = await request('/api/health', { headers: { origin: allowedOrigin } });
      expect('CORS allows the configured origin', response.status === 200 && response.headers.get('access-control-allow-origin') === allowedOrigin && hasVaryOrigin(response.headers), response,
        `HTTP ${response.status}; exact ACAO and Vary: Origin required`);
    } catch { record('CORS allows the configured origin', 'FAIL', 'network error or request timeout'); }

    for (const [label, origin] of [['untrusted origin', 'https://nexus-phase6-invalid.invalid'], ['null origin', 'null']]) {
      try {
        const response = await request('/api/health', { headers: { origin } });
        expect(`CORS rejects ${label}`, response.status === 403 && response.headers.get('access-control-allow-origin') === null, response,
          `HTTP ${response.status}; expected 403 with no ACAO reflection`);
      } catch { record(`CORS rejects ${label}`, 'FAIL', 'network error or request timeout'); }
    }

    try {
      const response = await request('/api/memories/smoke-placeholder', {
        method: 'OPTIONS',
        headers: {
          origin: allowedOrigin,
          'access-control-request-method': 'DELETE',
          'access-control-request-headers': 'authorization,content-type',
        },
      });
      const methods = response.headers.get('access-control-allow-methods') || '';
      const headers = response.headers.get('access-control-allow-headers') || '';
      const ok = response.status === 204 && response.headers.get('access-control-allow-origin') === allowedOrigin &&
        hasVaryOrigin(response.headers) && hasToken(methods, 'PUT') && hasToken(methods, 'DELETE') &&
        hasToken(headers, 'authorization') && hasToken(headers, 'content-type');
      expect('CORS preflight permits implemented memory methods', ok, response,
        `HTTP ${response.status}; PUT, DELETE, exact ACAO, Vary and required headers required`);
    } catch { record('CORS preflight permits implemented memory methods', 'FAIL', 'network error or request timeout'); }

    try {
      const response = await request('/api/memories', { method: 'OPTIONS', headers: { origin: 'https://nexus-phase6-invalid.invalid', 'access-control-request-method': 'DELETE' } });
      expect('CORS rejects untrusted preflight', response.status === 403 && response.headers.get('access-control-allow-origin') === null, response,
        `HTTP ${response.status}; expected 403 without ACAO`);
    } catch { record('CORS rejects untrusted preflight', 'FAIL', 'network error or request timeout'); }
  } else {
    record('CORS origin allowlist checks', 'SKIPPED', '--origin not supplied');
  }

  // This body is deliberately malformed JSON and one byte over the source-defined task limit.
  // Correct behavior is an early 413 before JSON parsing, idempotency, task or Workflow creation.
  if (health?.durableAgentTasksEnabled === true) {
    let sent = 0;
    const oversizedBody = new ReadableStream({
      pull(controller) {
        if (sent >= AGENT_TASK_MAX_BODY_BYTES + 1) { controller.close(); return; }
        const size = Math.min(2_048, AGENT_TASK_MAX_BODY_BYTES + 1 - sent);
        controller.enqueue(new Uint8Array(size).fill(120));
        sent += size;
      },
    });
    try {
      const response = await request('/api/agent/tasks', {
        method: 'POST',
        headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' },
        body: oversizedBody,
        stream: true,
      });
      expect('Streaming request-size guard (12,001 bytes, no Content-Length)', response.status === 413, response,
        `HTTP ${response.status}; expected 413 for ${AGENT_TASK_MAX_BODY_BYTES + 1} streamed bytes`);
    } catch { record('Streaming request-size guard (12,001 bytes, no Content-Length)', 'FAIL', 'network error or request timeout'); }
  } else {
    record('Streaming request-size guard (12,001 bytes, no Content-Length)', 'NOT CONFIGURED', 'durable Workflow binding is not ready; probe was not sent');
  }

  record('Live idempotency probe', 'SKIPPED', 'task creation schedules a durable Workflow; isolated API tests cover duplicate and key-mismatch behavior');
  if (args.enableTestMutations) {
    record('Isolated memory round-trip', 'NOT CONFIGURED', `namespace=${args.testNamespace}; smoke-id=${args.smokeId}; API has no server-enforced namespace parameter, so no write was attempted`);
  } else {
    record('Isolated memory round-trip', 'SKIPPED', 'mutation mode not enabled; ordinary memory records are never touched');
  }

  process.removeListener('SIGINT', onAbort);
  if (interrupted) {
    process.stderr.write('Smoke test interrupted by SIGINT; in-flight requests were aborted. No mutating probe was issued.\n');
    return 130;
  }
  const failures = results.filter(item => item.status === 'FAIL' || item.status === 'NOT CONFIGURED').length;
  const passed = results.filter(item => item.status === 'PASS').length;
  const skipped = results.filter(item => item.status === 'SKIPPED').length;
  process.stdout.write(`\nSummary: ${passed} PASS, ${failures} FAIL/NOT CONFIGURED, ${skipped} SKIPPED.\n`);
  return failures === 0 ? 0 : 1;
}

main().then(code => { process.exitCode = code; }).catch(() => {
  // Do not emit exception text: URL, request, or runtime details could contain sensitive values.
  process.stderr.write('Smoke test aborted by an unexpected local error. Review safe diagnostics above.\n');
  process.exitCode = 1;
});
