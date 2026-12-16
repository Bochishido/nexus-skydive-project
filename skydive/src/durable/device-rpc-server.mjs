import { createHash, createPublicKey, randomBytes, verify } from 'node:crypto';
import { createServer } from 'node:http';
import { createServer as createHttpsServer } from 'node:https';
import { createSecureContext } from 'node:tls';
import { DurableStateError, hashPairingCode } from './durable-state-store.mjs';

const LOOPBACK_HOSTS = new Set(['127.0.0.1', '::1', 'localhost']);
const DEVICE_ID = /^[A-Za-z0-9._:-]{8,128}$/;
const SESSION_ID = /^[A-Za-z0-9._:-]{8,128}$/;
const ACTION_KEY = /^[A-Za-z0-9._:-]{8,128}$/;

function fail(code, message, status = 400) {
  throw new DurableStateError(code, message, status);
}

function isRecord(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function sha256(value) {
  return createHash('sha256').update(value).digest('hex');
}

function send(response, status, value) {
  if (response.headersSent || response.destroyed) return;
  const data = Buffer.from(JSON.stringify(value));
  response.writeHead(status, {
    'content-type': 'application/json; charset=utf-8',
    'content-length': data.length,
    'cache-control': 'no-store',
    'x-content-type-options': 'nosniff',
    'referrer-policy': 'no-referrer',
  });
  response.end(data);
}

async function readBody(request, limit) {
  const chunks = [];
  let size = 0;
  for await (const chunk of request) {
    size += chunk.length;
    if (size > limit) fail('REQUEST_TOO_LARGE', `Request body exceeds ${limit} bytes.`, 413);
    chunks.push(chunk);
  }
  return Buffer.concat(chunks, size);
}

function parseJson(body, { required = true } = {}) {
  if (body.length === 0 && !required) return {};
  let value;
  try { value = JSON.parse(body.toString('utf8')); } catch { fail('INVALID_JSON', 'Request body must be valid JSON.'); }
  if (!isRecord(value)) fail('INVALID_JSON', 'Request body must be a JSON object.');
  return value;
}

function assertExactKeys(value, allowed, required = []) {
  for (const key of Object.keys(value)) if (!allowed.includes(key)) fail('INVALID_ARGUMENT', `Unexpected field: ${key}`);
  for (const key of required) if (!(key in value)) fail('INVALID_ARGUMENT', `Missing field: ${key}`);
}

function header(request, name) {
  const value = request.headers[name];
  if (typeof value !== 'string' || value.length === 0) fail('RPC_AUTH_REQUIRED', `Missing ${name} header.`, 401);
  return value;
}

export class DeviceRpcServer {
  #store;
  #server;
  #host;
  #port;
  #now;
  #maxBodyBytes;
  #maxClockSkewMs;
  #nonceTtlMs;
  #requestTimeoutMs;
  #tlsKeyPem;
  #tlsCertPem;

  constructor({ store, host = '127.0.0.1', port = 0, now = Date.now, maxBodyBytes = 256 * 1024, maxClockSkewMs = 45_000, nonceTtlMs = 120_000, requestTimeoutMs = 10_000, allowRemote = false, tlsKeyPem, tlsCertPem } = {}) {
    if (!store || typeof store.pairDevice !== 'function' || typeof store.consumeRpcNonce !== 'function') fail('INVALID_CONFIGURATION', 'A durable state store is required.');
    if (typeof host !== 'string' || host.length === 0 || host.length > 255) fail('INVALID_CONFIGURATION', 'host must be a non-empty hostname or IP address.');
    const remoteBinding = !LOOPBACK_HOSTS.has(host);
    const hasTlsKey = typeof tlsKeyPem === 'string' || Buffer.isBuffer(tlsKeyPem);
    const hasTlsCert = typeof tlsCertPem === 'string' || Buffer.isBuffer(tlsCertPem);
    if (hasTlsKey !== hasTlsCert) fail('TLS_CONFIGURATION_INVALID', 'TLS key and certificate must be supplied together.');
    if (remoteBinding && allowRemote !== true) fail('REMOTE_BINDING_DISABLED', 'Remote RPC binding requires explicit allowRemote: true.', 403);
    if ((remoteBinding || allowRemote === true) && !hasTlsKey) fail('TLS_REQUIRED_FOR_REMOTE', 'Remote RPC requires TLS; plaintext remote binding is prohibited.', 403);
    if (hasTlsKey) {
      try { createSecureContext({ key: tlsKeyPem, cert: tlsCertPem, minVersion: 'TLSv1.3' }); }
      catch { fail('TLS_CONFIGURATION_INVALID', 'TLS key and certificate could not be loaded or do not match.'); }
    }
    if (!Number.isSafeInteger(port) || port < 0 || port > 65_535) fail('INVALID_CONFIGURATION', 'port must be 0–65535.');
    if (typeof now !== 'function') fail('INVALID_CONFIGURATION', 'now must be a function.');
    if (!Number.isSafeInteger(maxBodyBytes) || maxBodyBytes < 1_024 || maxBodyBytes > 2 * 1024 * 1024) fail('INVALID_CONFIGURATION', 'maxBodyBytes must be 1024–2097152.');
    if (!Number.isSafeInteger(maxClockSkewMs) || maxClockSkewMs < 1_000 || maxClockSkewMs > 5 * 60_000) fail('INVALID_CONFIGURATION', 'maxClockSkewMs must be 1000–300000.');
    if (!Number.isSafeInteger(nonceTtlMs) || nonceTtlMs < maxClockSkewMs || nonceTtlMs > 10 * 60_000) fail('INVALID_CONFIGURATION', 'nonceTtlMs must be at least maxClockSkewMs and at most 600000.');
    if (!Number.isSafeInteger(requestTimeoutMs) || requestTimeoutMs < 100 || requestTimeoutMs > 120_000) fail('INVALID_CONFIGURATION', 'requestTimeoutMs must be 100–120000.');
    this.#store = store;
    this.#host = host === 'localhost' ? '127.0.0.1' : host;
    this.#port = port;
    this.#now = now;
    this.#maxBodyBytes = maxBodyBytes;
    this.#maxClockSkewMs = maxClockSkewMs;
    this.#nonceTtlMs = nonceTtlMs;
    this.#requestTimeoutMs = requestTimeoutMs;
    this.#tlsKeyPem = tlsKeyPem;
    this.#tlsCertPem = tlsCertPem;
  }

  get address() {
    const value = this.#server?.address();
    return value && typeof value === 'object' ? Object.freeze({ host: value.address, port: value.port, family: value.family }) : null;
  }

  issuePairingCode({ ttlMs = 120_000 } = {}) {
    if (!Number.isSafeInteger(ttlMs) || ttlMs < 10_000 || ttlMs > 5 * 60_000) fail('INVALID_PAIRING_TTL', 'Pairing code TTL must be 10000–300000 ms.');
    const code = randomBytes(24).toString('base64url');
    const expiresAt = this.#now() + ttlMs;
    this.#store.addPairingCode(hashPairingCode(code), expiresAt);
    return Object.freeze({ code, expiresAt });
  }

  async start() {
    if (this.#server) fail('SERVER_ALREADY_STARTED', 'Device RPC server is already started.', 409);
    const handler = (request, response) => {
      request.setTimeout(this.#requestTimeoutMs, () => request.destroy(new Error('RPC_REQUEST_TIMEOUT')));
      void this.#handle(request, response);
    };
    const server = this.#tlsKeyPem
      ? createHttpsServer({ key: this.#tlsKeyPem, cert: this.#tlsCertPem, minVersion: 'TLSv1.3' }, handler)
      : createServer(handler);
    server.maxConnections = 128;
    this.#server = server;
    await new Promise((resolve, reject) => {
      const onError = (error) => { server.off('listening', onListening); reject(error); };
      const onListening = () => { server.off('error', onError); resolve(); };
      server.once('error', onError);
      server.once('listening', onListening);
      server.listen(this.#port, this.#host);
    });
    return this.address;
  }

  async #authenticate(request, body) {
    const deviceId = header(request, 'x-nexus-device-id');
    if (!DEVICE_ID.test(deviceId)) fail('DEVICE_UNAUTHORIZED', 'Device identifier is invalid.', 401);
    const timestampText = header(request, 'x-nexus-timestamp');
    if (!/^[0-9]{10,16}$/.test(timestampText)) fail('RPC_TIMESTAMP_INVALID', 'Request timestamp is invalid.', 401);
    const timestamp = Number(timestampText);
    const now = this.#now();
    if (!Number.isSafeInteger(timestamp) || Math.abs(now - timestamp) > this.#maxClockSkewMs) fail('RPC_TIMESTAMP_EXPIRED', 'Request timestamp is outside the allowed clock window.', 401);
    const nonce = header(request, 'x-nexus-nonce');
    if (!/^[A-Za-z0-9_-]{16,128}$/.test(nonce)) fail('INVALID_NONCE', 'RPC nonce is invalid.', 401);
    const signatureText = header(request, 'x-nexus-signature');
    if (!/^[A-Za-z0-9_-]{80,200}$/.test(signatureText)) fail('RPC_SIGNATURE_INVALID', 'Request signature encoding is invalid.', 401);
    const device = this.#store.getDevice(deviceId);
    if (!device || device.revokedAt !== null) fail('DEVICE_UNAUTHORIZED', 'Device is not paired or has been revoked.', 401);
    let publicKey;
    try { publicKey = createPublicKey({ key: device.publicKeyDer, format: 'der', type: 'spki' }); } catch { fail('DEVICE_KEY_INVALID', 'Stored device key is invalid.', 401); }
    const canonical = Buffer.from(`${request.method.toUpperCase()}\n${request.url}\n${timestamp}\n${nonce}\n${sha256(body)}`, 'utf8');
    let signature;
    try { signature = Buffer.from(signatureText, 'base64url'); } catch { fail('RPC_SIGNATURE_INVALID', 'Request signature encoding is invalid.', 401); }
    let valid = false;
    try { valid = verify(null, canonical, publicKey, signature); } catch { valid = false; }
    if (!valid) fail('RPC_SIGNATURE_INVALID', 'Request signature verification failed.', 401);
    this.#store.consumeRpcNonce(deviceId, nonce, now + this.#nonceTtlMs);
    return deviceId;
  }

  async #handle(request, response) {
    let body = Buffer.alloc(0);
    try {
      body = await readBody(request, this.#maxBodyBytes);
      const url = new URL(request.url, 'http://127.0.0.1');
      if (request.method === 'POST' && url.pathname === '/v1/pair') {
        const input = parseJson(body);
        assertExactKeys(input, ['code', 'deviceId', 'deviceName', 'publicKey'], ['code', 'deviceId', 'deviceName', 'publicKey']);
        if (typeof input.publicKey !== 'string' || input.publicKey.length > 1_400 || !/^[A-Za-z0-9_-]+$/.test(input.publicKey)) fail('INVALID_DEVICE_KEY', 'publicKey must be base64url DER.');
        let publicKeyDer;
        let publicKey;
        try {
          publicKeyDer = Buffer.from(input.publicKey, 'base64url');
          publicKey = createPublicKey({ key: publicKeyDer, format: 'der', type: 'spki' });
        } catch { fail('INVALID_DEVICE_KEY', 'publicKey is not valid DER SubjectPublicKeyInfo.'); }
        if (publicKey.asymmetricKeyType !== 'ed25519') fail('INVALID_DEVICE_KEY', 'Only Ed25519 device keys are supported.');
        const device = this.#store.pairDevice({ codeHash: hashPairingCode(input.code), deviceId: input.deviceId, deviceName: input.deviceName, publicKeyDer });
        send(response, 201, { ok: true, device });
        return;
      }

      const deviceId = await this.#authenticate(request, body);
      if (request.method === 'GET' && url.pathname === '/v1/devices/self') {
        const device = this.#store.getDevice(deviceId);
        if (!device || device.revokedAt !== null) fail('DEVICE_UNAUTHORIZED', 'Device is not paired or has been revoked.', 401);
        send(response, 200, { ok: true, device: { deviceId: device.deviceId, deviceName: device.deviceName, createdAt: device.createdAt, lastSeenAt: device.lastSeenAt } });
        return;
      }

      if (request.method === 'POST' && url.pathname === '/v1/sessions') {
        const input = parseJson(body);
        assertExactKeys(input, ['surface', 'ttlMs'], ['surface']);
        send(response, 201, { ok: true, session: this.#store.createSession({ deviceId, surface: input.surface, ...(input.ttlMs === undefined ? {} : { ttlMs: input.ttlMs }) }) });
        return;
      }

      const sessionMatch = /^\/v1\/sessions\/([A-Za-z0-9._:-]{8,128})(?:\/(.*))?$/.exec(url.pathname);
      if (sessionMatch) {
        const sessionId = sessionMatch[1];
        const operation = sessionMatch[2] ?? '';
        if (request.method === 'GET' && operation === '') {
          const session = this.#store.getSession(sessionId, deviceId);
          if (!session) fail('SESSION_NOT_FOUND', 'Session does not exist for this device.', 404);
          send(response, 200, { ok: true, session });
          return;
        }
        if (request.method === 'GET' && operation === 'recovery') {
          send(response, 200, { ok: true, recovery: this.#store.getRecoveryState({ sessionId, deviceId }) });
          return;
        }
        if (request.method === 'GET' && operation === 'checkpoints/latest') {
          send(response, 200, { ok: true, checkpoint: this.#store.readLatestCheckpoint({ sessionId, deviceId }) });
          return;
        }
        if (request.method === 'POST' && operation === 'checkpoints') {
          const input = parseJson(body);
          assertExactKeys(input, ['sequence', 'state'], ['sequence', 'state']);
          send(response, 201, { ok: true, checkpoint: this.#store.writeCheckpoint({ sessionId, deviceId, sequence: input.sequence, state: input.state }) });
          return;
        }
        if (request.method === 'POST' && operation === 'recover') {
          const input = parseJson(body, { required: false });
          assertExactKeys(input, []);
          send(response, 200, { ok: true, recovery: this.#store.recoverSession({ sessionId, deviceId }) });
          return;
        }
        if (request.method === 'POST' && operation === 'close') {
          const input = parseJson(body, { required: false });
          assertExactKeys(input, []);
          send(response, 200, { ok: true, session: this.#store.closeSession({ sessionId, deviceId }) });
          return;
        }
        const actionMatch = /^actions\/([A-Za-z0-9._:-]{8,128})(?:\/(dispatch|complete|reconcile))?$/.exec(operation);
        if (actionMatch && request.method === 'POST') {
          const [, idempotencyKey, transition] = actionMatch;
          const input = parseJson(body, { required: transition === undefined || transition === 'complete' || transition === 'reconcile' });
          if (!transition) {
            assertExactKeys(input, ['requestHash'], ['requestHash']);
            send(response, 201, { ok: true, action: this.#store.reserveAction({ sessionId, deviceId, idempotencyKey, requestHash: input.requestHash }) });
            return;
          }
          if (transition === 'dispatch') {
            assertExactKeys(input, []);
            send(response, 200, { ok: true, action: this.#store.markDispatchStarted({ sessionId, deviceId, idempotencyKey }) });
            return;
          }
          if (transition === 'complete') {
            assertExactKeys(input, ['result'], ['result']);
            send(response, 200, { ok: true, action: this.#store.completeAction({ sessionId, deviceId, idempotencyKey, result: input.result }) });
            return;
          }
          assertExactKeys(input, ['outcome', 'result', 'reviewedBy'], ['outcome', 'reviewedBy']);
          send(response, 200, { ok: true, action: this.#store.reconcileAction({ sessionId, deviceId, idempotencyKey, outcome: input.outcome, result: input.result ?? {}, reviewedBy: input.reviewedBy }) });
          return;
        }
      }
      fail('ROUTE_NOT_FOUND', 'RPC route does not exist.', 404);
    } catch (error) {
      if (response.destroyed || response.headersSent) return;
      const status = error instanceof DurableStateError ? error.status : 500;
      const code = error instanceof DurableStateError ? error.code : 'INTERNAL_ERROR';
      const message = error instanceof DurableStateError ? error.message : 'Request could not be completed.';
      send(response, status, { ok: false, error: { code, message } });
    }
  }

  async close() {
    const server = this.#server;
    this.#server = undefined;
    if (!server?.listening) return;
    await new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve()));
  }
}
