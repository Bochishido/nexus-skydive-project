const MAX_REQUEST_BYTES = 16 * 1024;
const MAX_RESPONSE_BYTES = 1024 * 1024;

export class NexusCoreApiError extends Error {
  constructor(code, message, status = 502, details = undefined) {
    super(message);
    this.name = 'NexusCoreApiError';
    this.code = code;
    this.status = status;
    if (details !== undefined) this.details = details;
  }
}

/** Authenticated, bounded client for NEXUS Core's public computer-use API. */
export class NexusCoreClient {
  #baseUrl;
  #accessToken;
  #fetch;
  #timeoutMs;

  constructor({ baseUrl, accessToken, fetchImpl = globalThis.fetch, timeoutMs = 8_000 } = {}) {
    let parsed;
    try { parsed = new URL(baseUrl); } catch { throw new TypeError('NEXUS_CORE_BASE_URL_INVALID'); }
    if (parsed.protocol !== 'https:' || parsed.username || parsed.password || parsed.search || parsed.hash || parsed.pathname !== '/') {
      throw new TypeError('NEXUS_CORE_REQUIRES_HTTPS_ORIGIN');
    }
    if (typeof accessToken !== 'string' || accessToken.length < 24 || accessToken.length > 4_096) throw new TypeError('NEXUS_CORE_ACCESS_TOKEN_INVALID');
    if (typeof fetchImpl !== 'function') throw new TypeError('NEXUS_CORE_FETCH_UNAVAILABLE');
    if (!Number.isSafeInteger(timeoutMs) || timeoutMs < 250 || timeoutMs > 30_000) throw new TypeError('NEXUS_CORE_TIMEOUT_INVALID');
    this.#baseUrl = parsed;
    this.#accessToken = accessToken;
    this.#fetch = fetchImpl;
    this.#timeoutMs = timeoutMs;
  }

  async #request(path, { method = 'GET', body = undefined, signal = undefined } = {}) {
    if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('//')) throw new TypeError('NEXUS_CORE_PATH_INVALID');
    let encoded;
    if (body !== undefined) {
      encoded = JSON.stringify(body);
      if (Buffer.byteLength(encoded, 'utf8') > MAX_REQUEST_BYTES) throw new NexusCoreApiError('REQUEST_TOO_LARGE', 'NEXUS Core request exceeds its local byte limit.', 413);
    }
    const controller = new AbortController();
    const parentAbort = () => controller.abort(signal?.reason ?? 'caller_cancelled');
    if (signal?.aborted) parentAbort();
    else signal?.addEventListener('abort', parentAbort, { once: true });
    const timer = setTimeout(() => controller.abort('core_request_timeout'), this.#timeoutMs);
    try {
      const response = await this.#fetch(new URL(path, this.#baseUrl), {
        method,
        headers: {
          authorization: `Bearer ${this.#accessToken}`,
          accept: 'application/json',
          ...(encoded !== undefined ? { 'content-type': 'application/json' } : {}),
        },
        body: encoded,
        redirect: 'error',
        signal: controller.signal,
      });
      const bytes = new Uint8Array(await response.arrayBuffer());
      if (bytes.byteLength > MAX_RESPONSE_BYTES) throw new NexusCoreApiError('RESPONSE_TOO_LARGE', 'NEXUS Core response exceeded its byte limit.', 502);
      let data;
      try { data = JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(bytes)); }
      catch { throw new NexusCoreApiError('INVALID_CORE_RESPONSE', 'NEXUS Core returned invalid JSON.', 502); }
      if (!response.ok || data?.ok === false) {
        const code = typeof data?.error?.code === 'string' ? data.error.code : typeof data?.error === 'string' ? data.error : 'CORE_REQUEST_FAILED';
        const message = typeof data?.error?.message === 'string' ? data.error.message : code;
        throw new NexusCoreApiError(code, message, response.status, data);
      }
      return data;
    } catch (error) {
      if (error instanceof NexusCoreApiError) throw error;
      if (controller.signal.aborted) {
        const reason = String(controller.signal.reason ?? '');
        throw new NexusCoreApiError(reason === 'core_request_timeout' ? 'CORE_REQUEST_TIMEOUT' : 'CORE_REQUEST_ABORTED', 'NEXUS Core request was interrupted.', reason === 'core_request_timeout' ? 504 : 499);
      }
      throw new NexusCoreApiError('CORE_TRANSPORT_ERROR', 'NEXUS Core could not be reached over the configured HTTPS endpoint.', 502, { causeCode: error?.cause?.code ?? error?.code ?? 'NETWORK_ERROR' });
    } finally {
      clearTimeout(timer);
      signal?.removeEventListener('abort', parentAbort);
    }
  }

  createComputerUseTask(input, options = {}) { return this.#request('/api/computer-use/tasks', { method: 'POST', body: input, ...options }); }
  cancelComputerUseTask(input, options = {}) { return this.#request('/api/computer-use/tasks/cancel', { method: 'POST', body: input, ...options }); }
  proposeTool(input, options = {}) { return this.#request('/api/tools/propose', { method: 'POST', body: input, ...options }); }
  approveTool(input, options = {}) { return this.#request('/api/tools/approve', { method: 'POST', body: input, ...options }); }
  startTool(input, options = {}) { return this.#request('/api/tools/start', { method: 'POST', body: input, ...options }); }
  commitTool(input, options = {}) { return this.#request('/api/tools/commit', { method: 'POST', body: input, ...options }); }
  reconcileTool(input, options = {}) { return this.#request('/api/tools/reconcile', { method: 'POST', body: input, ...options }); }
  listRecoverableTools(options = {}) { return this.#request('/api/tools/recoverable', options); }
  getDurableTaskResume(taskId, options = {}) {
    if (typeof taskId !== 'string' || !/^[A-Za-z0-9_-]{3,160}$/.test(taskId)) throw new TypeError('NEXUS_CORE_TASK_ID_INVALID');
    const query = new URLSearchParams({ taskId });
    return this.#request(`/api/durable/tasks/resume?${query}`, options);
  }
  getExecutionEvents(taskId, options = {}) {
    const query = new URLSearchParams({ taskId });
    return this.#request(`/api/execution/events?${query}`, options);
  }
}
