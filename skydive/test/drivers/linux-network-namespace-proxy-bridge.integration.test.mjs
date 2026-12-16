import test from 'node:test';
import assert from 'node:assert/strict';
import net from 'node:net';
import dgram from 'node:dgram';
import { Resolver } from 'node:dns/promises';
import { mkdtemp, chmod, rm } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { OriginEgressProxy } from '../../src/drivers/origin-egress-proxy.mjs';
import { createLinuxNetworkNamespaceExecutable, probeLinuxNetworkNamespace } from '../../src/drivers/linux-network-namespace.mjs';
import { createIsolatedPlaywrightBrowserFactory } from '../../src/drivers/isolated-playwright-browser-factory.mjs';

const TEST_SCRIPT = String.raw`
const assert = require('node:assert/strict');
const net = require('node:net');
const dgram = require('node:dgram');
const os = require('node:os');
const { Resolver } = require('node:dns');

function tcpFailure(host, family) {
  return new Promise((resolve) => {
    const socket = net.createConnection({ host, port: 443, family });
    const timer = setTimeout(() => { socket.destroy(); resolve('TIMEOUT'); }, 1200);
    socket.once('error', (error) => { clearTimeout(timer); resolve(error.code || error.name); });
    socket.once('connect', () => { clearTimeout(timer); socket.destroy(); resolve('CONNECTED'); });
  });
}
function udpFailure(type, host) {
  return new Promise((resolve) => {
    let socket;
    try { socket = dgram.createSocket(type); } catch (error) { resolve(error.code || error.name); return; }
    const timer = setTimeout(() => { socket.close(); resolve('TIMEOUT_OR_SENT'); }, 900);
    socket.once('error', (error) => { clearTimeout(timer); try { socket.close(); } catch {} resolve(error.code || error.name); });
    socket.send(Buffer.from([0x12,0x34,0x01,0x00]), 53, host, (error) => {
      if (error) { clearTimeout(timer); try { socket.close(); } catch {} resolve(error.code || error.name); }
      else { setTimeout(() => { clearTimeout(timer); try { socket.close(); } catch {} resolve('SENT_NO_ROUTE_ERROR'); }, 150); }
    });
  });
}
function proxyRequest(raw, expectStatus, echoPayload = null) {
  return new Promise((resolve, reject) => {
    const socket = net.createConnection({ host: '127.0.0.1', port: 3128 });
    let buffer = Buffer.alloc(0);
    let headerDone = false;
    const timer = setTimeout(() => { socket.destroy(); reject(new Error('proxy request timed out')); }, 5000);
    socket.once('error', (error) => { clearTimeout(timer); reject(error); });
    socket.once('connect', () => socket.write(raw));
    socket.on('data', (chunk) => {
      buffer = Buffer.concat([buffer, chunk]);
      if (!headerDone) {
        const end = buffer.indexOf('\r\n\r\n');
        if (end < 0) return;
        const head = buffer.subarray(0, end + 4).toString('latin1');
        const status = Number(/^HTTP\/1\.1 (\d+)/.exec(head)?.[1]);
        if (status !== expectStatus) { clearTimeout(timer); socket.destroy(); reject(new Error('unexpected proxy status: ' + head)); return; }
        headerDone = true;
        buffer = buffer.subarray(end + 4);
        if (echoPayload) socket.write(echoPayload);
        else { clearTimeout(timer); socket.end(); resolve({ status, body: '' }); return; }
      }
      if (echoPayload && buffer.includes(Buffer.from(echoPayload))) {
        clearTimeout(timer); socket.end(); resolve({ status: expectStatus, body: buffer.toString('utf8') });
      }
    });
  });
}
(async () => {
  const interfaces = Object.keys(os.networkInterfaces()).sort();
  assert.deepEqual(interfaces, ['lo'], 'namespace must expose loopback only');
  const direct4 = await tcpFailure('93.184.216.34', 4);
  const direct6 = await tcpFailure('2606:4700:4700::1111', 6);
  assert.notEqual(direct4, 'CONNECTED', 'direct IPv4 TCP must not escape');
  assert.notEqual(direct6, 'CONNECTED', 'direct IPv6 TCP must not escape');
  const udp4 = await udpFailure('udp4', '8.8.8.8');
  const udp6 = await udpFailure('udp6', '2001:4860:4860::8888');
  assert.notEqual(udp4, 'SENT_NO_ROUTE_ERROR', 'IPv4 DNS/WebRTC UDP must not escape');
  assert.notEqual(udp6, 'SENT_NO_ROUTE_ERROR', 'IPv6 DNS/WebRTC UDP must not escape');
  const resolver = new Resolver({ timeout: 600, tries: 1 });
  resolver.setServers(['8.8.8.8']);
  const dns = await new Promise((resolve) => {
    const timer = setTimeout(() => { resolver.cancel(); resolve('TIMEOUT'); }, 1600);
    resolver.resolve4('nexus-egress-test.invalid', (error) => { clearTimeout(timer); resolve(error?.code || 'RESOLVED'); });
  });
  assert.notEqual(dns, 'RESOLVED', 'external DNS must not resolve');

  const allowed = await proxyRequest('CONNECT approved.example:443 HTTP/1.1\r\nHost: approved.example:443\r\nProxy-Authorization: Basic attacker\r\nX-Forwarded-For: 127.0.0.1\r\n\r\n', 200, 'nexus-proxy-echo');
  assert.equal(allowed.body, 'nexus-proxy-echo', 'approved CONNECT traffic must reach the controlled upstream');
  await proxyRequest('CONNECT evil.example:443 HTTP/1.1\r\nHost: evil.example:443\r\n\r\n', 403);
  await proxyRequest('GET http://approved.example/ HTTP/1.1\r\nHost: approved.example\r\n\r\n', 405);
  process.stdout.write(JSON.stringify({ interfaces, direct4, direct6, udp4, udp6, dns, approvedProxyStatus: 200, deniedProxyStatus: 403, nonConnectStatus: 405 }) + '\n');
})().catch((error) => { console.error(error.stack || error); process.exit(1); });
`;

function runWrapper(executablePath) {
  return new Promise((resolve, reject) => {
    const child = spawn(executablePath, [process.execPath, '-e', TEST_SCRIPT], { stdio: ['ignore', 'pipe', 'pipe'] });
    let stdout = '';
    let stderr = '';
    child.stdout.setEncoding('utf8').on('data', (chunk) => { stdout += chunk; });
    child.stderr.setEncoding('utf8').on('data', (chunk) => { stderr += chunk; });
    const timer = setTimeout(() => { child.kill('SIGKILL'); reject(new Error(`network namespace fixture timed out\n${stderr}`)); }, 20_000);
    child.once('error', (error) => { clearTimeout(timer); reject(error); });
    child.once('exit', (code, signal) => {
      clearTimeout(timer);
      if (code !== 0) reject(new Error(`network namespace fixture failed code=${code} signal=${signal}\nstdout=${stdout}\nstderr=${stderr}`));
      else resolve({ stdout, stderr });
    });
  });
}

test('Linux network namespace denies direct TCP/DNS/UDP bypass and permits only approved CONNECT via protected host proxy', { timeout: 30_000 }, async (t) => {
  const probe = probeLinuxNetworkNamespace();
  if (!probe.supported) {
    t.skip(`unprivileged user/network namespaces unavailable: ${probe.stderr || probe.error || probe.status}`);
    return;
  }

  const parent = await mkdtemp(path.join(os.tmpdir(), 'nexus-egress-host-'));
  await chmod(parent, 0o700);
  const socketPath = path.join(parent, 'egress.sock');
  const echo = net.createServer((socket) => socket.pipe(socket));
  await new Promise((resolve, reject) => { echo.once('error', reject); echo.listen(0, '127.0.0.1', resolve); });
  const upstreamPort = echo.address().port;
  const proxy = new OriginEgressProxy({
    allowlist: ['https://approved.example'],
    resolve4: async () => ['93.184.216.34'],
    resolve6: async () => [],
    // Deterministic test-only upstream. It never contacts the public IP above.
    connect: () => net.createConnection({ host: '127.0.0.1', port: upstreamPort }),
  });
  let wrapper;
  try {
    const endpoint = await proxy.start({ socketPath });
    assert.equal(endpoint.socketPath, socketPath);
    wrapper = await createLinuxNetworkNamespaceExecutable({ socketPath, port: 3128, tempRoot: parent });
    const result = await runWrapper(wrapper.executablePath);
    assert.equal(await wrapper.verifyIsolation(), true, 'wrapper must prove a distinct network namespace');
    const payload = result.stdout.trim().split('\n').filter(Boolean).at(-1);
    const report = JSON.parse(payload);
    assert.deepEqual(report.interfaces, ['lo']);
    assert.notEqual(report.direct4, 'CONNECTED');
    assert.notEqual(report.direct6, 'CONNECTED');
    assert.notEqual(report.udp4, 'SENT_NO_ROUTE_ERROR');
    assert.notEqual(report.udp6, 'SENT_NO_ROUTE_ERROR');
    assert.notEqual(report.dns, 'RESOLVED');
    assert.equal(report.approvedProxyStatus, 200);
    assert.equal(report.deniedProxyStatus, 403);
    assert.equal(report.nonConnectStatus, 405);
    assert.equal((await (await import('node:fs/promises')).stat(socketPath)).mode & 0o777, 0o600);
  } finally {
    await wrapper?.close();
    await proxy.close();
    await new Promise((resolve) => echo.close(resolve));
    await rm(parent, { recursive: true, force: true });
  }
});


test('isolated Playwright factory starts a per-session namespace and verifies its child process proof', { timeout: 20_000 }, async (t) => {
  const probe = probeLinuxNetworkNamespace();
  if (!probe.supported) {
    t.skip(`unprivileged user/network namespaces unavailable: ${probe.stderr || probe.error || probe.status}`);
    return;
  }
  let child;
  let closed = false;
  const chromium = {
    async launch(options) {
      assert.match(options.executablePath, /launch-browser$/);
      const directory = path.dirname(options.executablePath);
      const markerPath = path.join(directory, 'namespace-id');
      const childPidPath = path.join(directory, 'fixture-browser.pid');
      child = spawn(options.executablePath, [process.execPath, '-e', `require('node:fs').writeFileSync(${JSON.stringify(childPidPath)}, String(process.pid)); setInterval(() => {}, 1000)`], { stdio: 'ignore' });
      const deadline = Date.now() + 5000;
      while (Date.now() < deadline) {
        try {
          const marker = (await (await import('node:fs/promises')).readFile(markerPath, 'utf8')).trim();
          assert.match(marker, /^net:\[\d+\]$/);
          const pidValue = (await (await import('node:fs/promises')).readFile(childPidPath, 'utf8')).trim();
          assert.match(pidValue, /^\d+$/);
          return {
            async newContext() { throw new Error('context not used in launch-factory smoke test'); },
            async close() {
              closed = true;
              const pid = Number(await (await import('node:fs/promises')).readFile(childPidPath, 'utf8'));
              process.kill(pid, 'SIGTERM');
              await new Promise((resolve) => child.once('exit', resolve));
            },
          };
        } catch (error) {
          if (error?.code !== 'ENOENT') throw error;
          await new Promise((resolve) => setTimeout(resolve, 25));
        }
      }
      child.kill('SIGKILL');
      throw new Error('namespace marker was not created by browser wrapper');
    },
  };
  const browserFactory = createIsolatedPlaywrightBrowserFactory({ chromium, tempRoot: os.tmpdir(), proxyPort: 3129 });
  const session = await browserFactory({ sessionId: 'factory-smoke', allowlist: ['https://approved.example'] });
  assert.equal(session.networkIsolationVerified, true);
  assert.equal(session.proxyConfig.server, 'http://127.0.0.1:3129');
  assert.equal(session.proxyConfig.transport, 'linux-netns-private-uds');
  await session.close();
  assert.equal(closed, true);
});
