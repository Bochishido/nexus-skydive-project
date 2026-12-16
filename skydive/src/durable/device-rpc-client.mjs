import { createHash, generateKeyPairSync, randomBytes, sign, timingSafeEqual } from 'node:crypto';
import { request as httpsRequest } from 'node:https';
import { checkServerIdentity } from 'node:tls';
import { isIP } from 'node:net';
import { canonicalRequest } from './durable-state-store.mjs';

export class DeviceRpcError extends Error {
  constructor(code, message, status = 500) {
    super(message);
    this.name = 'DeviceRpcError';
    this.code = code;
    this.status = status;
  }
}

function parseRpcBaseUrl(value, { tlsCaPem, tlsServerCertificateSha256 } = {}) {
  let url;
  try { url = new URL(value); } catch { throw new DeviceRpcError('INVALID_RPC_URL', 'RPC base URL is invalid.', 400); }
  if (url.username || url.password || url.pathname !== '/' || url.search || url.hash) {
    throw new DeviceRpcError('INVALID_RPC_URL', 'RPC base URL must not contain credentials, a path, query or fragment.', 400);
  }
  if (url.protocol === 'http:') {
    if (!['127.0.0.1', 'localhost', '[::1]'].includes(url.hostname)) {
      throw new DeviceRpcError('REMOTE_RPC_DISABLED', 'Plaintext RPC is restricted to loopback. Use HTTPS with an explicitly trusted and pinned certificate for remote transport.', 403);
    }
    if (tlsCaPem !== undefined || tlsServerCertificateSha256 !== undefined) {
      throw new DeviceRpcError('TLS_CONFIGURATION_INVALID', 'TLS options cannot be used with an HTTP endpoint.', 400);
    }
    return { url, secure: false };
  }
  if (url.protocol !== 'https:') throw new DeviceRpcError('INVALID_RPC_URL', 'RPC transport must use loopback HTTP or certificate-pinned HTTPS.', 400);
  if (!(typeof tlsCaPem === 'string' || Buffer.isBuffer(tlsCaPem)) || tlsCaPem.length < 32) {
    throw new DeviceRpcError('TLS_CA_REQUIRED', 'HTTPS RPC requires an explicit trusted CA certificate.');
  }
  if (typeof tlsServerCertificateSha256 !== 'string' || !/^[a-fA-F0-9]{64}$/.test(tlsServerCertificateSha256)) {
    throw new DeviceRpcError('TLS_CERTIFICATE_PIN_REQUIRED', 'HTTPS RPC requires the SHA-256 fingerprint of the exact server certificate.');
  }
  return { url, secure: true };
}

export class DeviceRpcClient {
  #baseUrl;
  #privateKey;
  #publicKeyDer;
  #deviceId;
  #deviceName;
  #now;
  #timeoutMs;
  #paired = false;
  #url;
  #tlsCaPem;
  #tlsCertificatePin;

  constructor({ baseUrl, deviceId, deviceName = 'NEXUS Skydive device', now = Date.now, timeoutMs = 10_000, keyPair = undefined, tlsCaPem, tlsServerCertificateSha256 } = {}) {
    const transport = parseRpcBaseUrl(baseUrl, { tlsCaPem, tlsServerCertificateSha256 });
    this.#url = transport.url;
    this.#baseUrl = transport.url.origin;
    this.#tlsCaPem = tlsCaPem;
    this.#tlsCertificatePin = tlsServerCertificateSha256?.toLowerCase();
    if (typeof deviceId !== 'string' || !/^[A-Za-z0-9._:-]{8,128}$/.test(deviceId)) throw new DeviceRpcError('INVALID_DEVICE_ID', 'deviceId must contain 8–128 safe characters.', 400);
    if (typeof deviceName !== 'string' || deviceName.trim().length < 1 || deviceName.length > 120) throw new DeviceRpcError('INVALID_DEVICE_NAME', 'deviceName must contain 1–120 characters.', 400);
    if (typeof now !== 'function') throw new DeviceRpcError('INVALID_CLOCK', 'now must be a function.', 400);
    if (!Number.isSafeInteger(timeoutMs) || timeoutMs < 100 || timeoutMs > 120_000) throw new DeviceRpcError('INVALID_TIMEOUT', 'timeoutMs must be 100–120000.', 400);
    const pair = keyPair ?? generateKeyPairSync('ed25519');
    if (!pair.privateKey || !pair.publicKey || pair.publicKey.asymmetricKeyType !== 'ed25519' || pair.privateKey.asymmetricKeyType !== 'ed25519') {
      throw new DeviceRpcError('INVALID_KEY_PAIR', 'An Ed25519 key pair is required.', 400);
    }
    this.#privateKey = pair.privateKey;
    this.#publicKeyDer = pair.publicKey.export({ format: 'der', type: 'spki' });
    this.#deviceId = deviceId;
    this.#deviceName = deviceName.trim();
    this.#now = now;
    this.#timeoutMs = timeoutMs;
  }

  get deviceId() { return this.#deviceId; }
  get paired() { return this.#paired; }
  get publicKeyDer() { return Buffer.from(this.#publicKeyDer); }

  static async fromIdentityVault({ vaultPath, passphrase, ...options } = {}) {
    const { DeviceIdentityVault } = await import('./device-identity-vault.mjs');
    const identity = await DeviceIdentityVault.load({ path: vaultPath, passphrase });
    return new DeviceRpcClient({ ...options, deviceId: identity.deviceId, deviceName: identity.deviceName, keyPair: identity.keyPair });
  }

  async pair(code, { signal } = {}) {
    if (this.#paired) throw new DeviceRpcError('ALREADY_PAIRED', 'Device is already paired.', 409);
    const body = Buffer.from(JSON.stringify({
      code,
      deviceId: this.#deviceId,
      deviceName: this.#deviceName,
      publicKey: this.#publicKeyDer.toString('base64url'),
    }));
    const response = await this.#fetch('/v1/pair', 'POST', body, {}, signal);
    this.#paired = true;
    return response.device;
  }

  /** Reattach a previously paired identity after the caller restores its private key from secure storage. */
  async resumeExistingPairing({ signal } = {}) {
    if (this.#paired) throw new DeviceRpcError('ALREADY_PAIRED', 'Device is already paired.', 409);
    this.#paired = true;
    try {
      const response = await this.request('GET', '/v1/devices/self', {}, { signal });
      return response.device;
    } catch (error) {
      this.#paired = false;
      throw error;
    }
  }

  async request(method, requestPath, body = {}, { signal } = {}) {
    if (!this.#paired) throw new DeviceRpcError('DEVICE_NOT_PAIRED', 'Device must complete one-time pairing before RPC.', 401);
    if (!['GET', 'POST'].includes(method)) throw new DeviceRpcError('METHOD_NOT_ALLOWED', 'Only GET and POST are supported.', 405);
    if (typeof requestPath !== 'string' || !requestPath.startsWith('/v1/') || requestPath.includes('#')) throw new DeviceRpcError('INVALID_RPC_PATH', 'RPC path must be an absolute /v1/ path.', 400);
    const payload = method === 'GET' ? Buffer.alloc(0) : Buffer.from(JSON.stringify(body));
    const timestamp = this.#now();
    if (!Number.isSafeInteger(timestamp)) throw new DeviceRpcError('CLOCK_ERROR', 'Client clock must return an integer timestamp.', 500);
    const nonce = randomBytes(24).toString('base64url');
    const canonical = canonicalRequest({ method, path: requestPath, timestamp, nonce, body: payload });
    const signature = sign(null, canonical, this.#privateKey).toString('base64url');
    const headers = {
      'x-nexus-device-id': this.#deviceId,
      'x-nexus-timestamp': String(timestamp),
      'x-nexus-nonce': nonce,
      'x-nexus-signature': signature,
    };
    if (method !== 'GET') headers['content-type'] = 'application/json';
    return this.#fetch(requestPath, method, payload, headers, signal);
  }

  async #fetch(requestPath, method, body, headers, signal) {
    const timeoutSignal = AbortSignal.timeout(this.#timeoutMs);
    const combinedSignal = signal ? AbortSignal.any([signal, timeoutSignal]) : timeoutSignal;
    try {
      if (this.#url.protocol === 'https:') {
        const response = await new Promise((resolve, reject) => {
          const hostname = this.#url.hostname.replace(/^\[|\]$/g, '');
          const options = {
            protocol: 'https:',
            hostname,
            port: this.#url.port ? Number(this.#url.port) : 443,
            method,
            path: requestPath,
            headers: { ...headers, ...(method === 'GET' ? {} : { 'content-length': String(body.length) }) },
            ca: this.#tlsCaPem,
            minVersion: 'TLSv1.3',
            rejectUnauthorized: true,
            signal: combinedSignal,
            checkServerIdentity: (host, certificate) => {
              const identityError = checkServerIdentity(host, certificate);
              if (identityError) return identityError;
              if (!certificate.raw) return new Error('TLS_CERTIFICATE_RAW_UNAVAILABLE');
              const actual = createHash('sha256').update(certificate.raw).digest();
              const expected = Buffer.from(this.#tlsCertificatePin, 'hex');
              if (!timingSafeEqual(actual, expected)) return new Error('TLS_CERTIFICATE_PIN_MISMATCH');
              return undefined;
            },
          };
          if (!isIP(hostname)) options.servername = hostname;
          const request = httpsRequest(options, (incoming) => {
            const chunks = [];
            let size = 0;
            incoming.on('data', (chunk) => {
              size += chunk.length;
              if (size > 4 * 1024 * 1024) {
                incoming.destroy(new Error('RPC_RESPONSE_TOO_LARGE'));
                return;
              }
              chunks.push(chunk);
            });
            incoming.once('error', reject);
            incoming.once('end', () => resolve({ status: incoming.statusCode ?? 502, bytes: Buffer.concat(chunks, size) }));
          });
          request.setTimeout(this.#timeoutMs, () => request.destroy(new Error('RPC_TIMEOUT')));
          request.once('error', reject);
          request.end(method === 'GET' ? undefined : body);
        });
        return this.#parseResponse(response.status, response.bytes);
      }

      const response = await fetch(`${this.#baseUrl}${requestPath}`, {
        method,
        headers,
        body: method === 'GET' ? undefined : body,
        redirect: 'error',
        cache: 'no-store',
        signal: combinedSignal,
      });
      const bytes = Buffer.from(await response.arrayBuffer());
      if (bytes.length > 4 * 1024 * 1024) throw new DeviceRpcError('RPC_RESPONSE_TOO_LARGE', 'RPC response exceeds 4 MiB.', 502);
      return this.#parseResponse(response.status, bytes);
    } catch (error) {
      if (error instanceof DeviceRpcError) throw error;
      if (signal?.aborted) throw new DeviceRpcError('RPC_CANCELLED', 'RPC request was cancelled.', 499);
      if (timeoutSignal.aborted || error?.message === 'RPC_TIMEOUT') throw new DeviceRpcError('RPC_TIMEOUT', 'RPC request exceeded its timeout.', 504);
      if (String(error?.message ?? '').includes('TLS_CERTIFICATE_PIN_MISMATCH')) throw new DeviceRpcError('TLS_CERTIFICATE_PIN_MISMATCH', 'RPC server certificate fingerprint does not match the configured pin.', 495);
      const reason = typeof error?.code === 'string' ? error.code : (typeof error?.message === 'string' ? error.message.slice(0, 100) : 'network_error');
      throw new DeviceRpcError('RPC_TRANSPORT_ERROR', `RPC transport failed (${reason}).`, 503);
    }
  }

  #parseResponse(status, bytes) {
    let payload;
    try { payload = JSON.parse(bytes.toString('utf8')); } catch { throw new DeviceRpcError('RPC_INVALID_RESPONSE', 'RPC server returned invalid JSON.', 502); }
    if (status < 200 || status >= 300 || payload?.ok !== true) {
      const detail = payload?.error;
      throw new DeviceRpcError(typeof detail?.code === 'string' ? detail.code : 'RPC_ERROR', typeof detail?.message === 'string' ? detail.message : 'RPC request failed.', status);
    }
    return payload;
  }
}
