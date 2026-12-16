import { chmod, mkdtemp, rm } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { OriginEgressProxy } from './origin-egress-proxy.mjs';
import { createLinuxNetworkNamespaceExecutable } from './linux-network-namespace.mjs';

function abortIfNeeded(signal) {
  if (signal?.aborted) throw new Error('SESSION_ABORTED');
}

/**
 * Create a browserFactory for PlaywrightBrowserDriver. Each session receives a
 * separate Chromium process, network namespace, private host-side UDS proxy,
 * and exact-origin egress policy. The returned close method tears down Chromium,
 * the namespace wrapper/bridge, the host proxy and the private socket directory.
 *
 * Pass Playwright's chromium export as `chromium`; this module has no hard
 * Playwright dependency and remains testable with a compatible launch adapter.
 */
export function createIsolatedPlaywrightBrowserFactory({ chromium, launchOptions = {}, tempRoot = os.tmpdir(), proxyPort = 3128 } = {}) {
  if (!chromium || typeof chromium.launch !== 'function') throw new TypeError('A Playwright chromium launcher is required.');
  if (!launchOptions || typeof launchOptions !== 'object' || Array.isArray(launchOptions)) throw new TypeError('launchOptions must be an object.');
  if (!Number.isInteger(proxyPort) || proxyPort < 1 || proxyPort > 65535) throw new TypeError('proxyPort must be between 1 and 65535.');

  return async ({ sessionId, allowlist, signal }) => {
    abortIfNeeded(signal);
    if (typeof sessionId !== 'string' || sessionId.length < 1 || sessionId.length > 128) throw new TypeError('sessionId is invalid.');
    if (!Array.isArray(allowlist) || allowlist.length < 1 || allowlist.length > 50) throw new TypeError('allowlist is invalid.');
    const directory = await mkdtemp(path.join(tempRoot, 'nexus-browser-'));
    await chmod(directory, 0o700);
    const socketPath = path.join(directory, 'egress.sock');
    const proxy = new OriginEgressProxy({ allowlist });
    let wrapper;
    let browser;
    let closed = false;
    const close = async () => {
      if (closed) return;
      closed = true;
      try { await browser?.close(); } finally {
        try { await proxy.close(); } finally {
          try { await wrapper?.close(); } finally { await rm(directory, { recursive: true, force: true }); }
        }
      }
    };
    try {
      await proxy.start({ socketPath });
      abortIfNeeded(signal);
      wrapper = await createLinuxNetworkNamespaceExecutable({ socketPath, port: proxyPort, tempRoot: directory });
      browser = await chromium.launch({ ...launchOptions, executablePath: wrapper.executablePath });
      abortIfNeeded(signal);
      if (!(await wrapper.verifyIsolation())) throw new Error('PLAYWRIGHT_NETWORK_NAMESPACE_PROOF_FAILED');
      return Object.freeze({
        browser,
        networkIsolationVerified: true,
        proxyConfig: Object.freeze({ server: `http://127.0.0.1:${proxyPort}`, transport: 'linux-netns-private-uds' }),
        async close() { await close(); },
      });
    } catch (error) {
      try { await close(); } catch { /* preserve the launch/proof failure */ }
      throw error;
    }
  };
}
