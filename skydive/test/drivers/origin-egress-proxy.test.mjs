import test from 'node:test';
import assert from 'node:assert/strict';
import net from 'node:net';
import { EventEmitter } from 'node:events';
import { OriginEgressProxy, isPublicIPv4, isPublicIPv6 } from '../../src/drivers/origin-egress-proxy.mjs';

async function listen(server) {
  await new Promise((resolve, reject) => {
    server.once('error', reject);
    server.listen(0, '127.0.0.1', resolve);
  });
  return server.address().port;
}

function nextData(socket, timeoutMs = 2_000) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => { cleanup(); reject(new Error('SOCKET_DATA_TIMEOUT')); }, timeoutMs);
    const onData = (data) => { cleanup(); resolve(data); };
    const onError = (error) => { cleanup(); reject(error); };
    const cleanup = () => {
      clearTimeout(timer);
      socket.off('data', onData);
      socket.off('error', onError);
    };
    socket.once('data', onData);
    socket.once('error', onError);
  });
}

function clientFor(proxy) {
  const url = new URL(proxy.server);
  return net.createConnection({ host: url.hostname, port: Number(url.port) });
}

async function connectTunnel(proxy, authority = 'example.test:443', { authorization = true, authorizationValue = undefined, additionalAuthorizationHeaders = [] } = {}) {
  const client = clientFor(proxy);
  await new Promise((resolve, reject) => {
    client.once('connect', resolve);
    client.once('error', reject);
  });
  const headers = [
    `CONNECT ${authority} HTTP/1.1`,
    `Host: ${authority}`,
  ];
  if (authorization) headers.push(`Proxy-Authorization: ${authorizationValue ?? `Basic ${Buffer.from(`${proxy.username}:${proxy.password}`).toString('base64')}`}`);
  for (const value of additionalAuthorizationHeaders) headers.push(`Proxy-Authorization: ${value}`);
  client.write(`${headers.join('\r\n')}\r\n\r\n`);
  const response = (await nextData(client)).toString('latin1');
  return { client, response };
}

const allowlist = ['https://example.test'];

test('allows a CONNECT tunnel only after authenticated, exact-origin, public IPv4 resolution', async (t) => {
  const echoServer = net.createServer((socket) => socket.pipe(socket));
  let proxy;
  let client;
  t.after(async () => {
    client?.destroy();
    await proxy?.close();
    if (echoServer.listening) await new Promise((resolve) => echoServer.close(() => resolve()));
  });
  const echoPort = await listen(echoServer);
  let connectedTo;
  proxy = new OriginEgressProxy({
    allowlist,
    resolve4: async (host) => {
      assert.equal(host, 'example.test');
      return ['93.184.216.34'];
    },
    resolve6: async () => [],
    connect: (options) => {
      connectedTo = options;
      return net.createConnection({ host: '127.0.0.1', port: echoPort });
    },
  });
  const credentials = await proxy.start();

  const tunnel = await connectTunnel(credentials);
  client = tunnel.client;
  const { response } = tunnel;
  assert.match(response, /^HTTP\/1\.1 200 Connection Established/);
  assert.deepEqual(connectedTo, { host: '93.184.216.34', port: 443, family: 4 });
  client.write('nexus-egress-ping');
  assert.equal((await nextData(client)).toString(), 'nexus-egress-ping');
  assert.equal(proxy.activeTunnels, 1);
});

test('rejects CONNECT without proxy authentication', async (t) => {
  const proxy = new OriginEgressProxy({ allowlist, resolve4: async () => ['93.184.216.34'], resolve6: async () => [] });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const { client, response } = await connectTunnel(credentials, 'example.test:443', { authorization: false });
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 407 Proxy Authentication Required/);
  assert.match(response, /Proxy-Authenticate: Basic realm=\"NEXUS-Origin-Egress\"/i);
});

test('requires the Basic scheme even when the caller knows the credential bytes', async (t) => {
  const proxy = new OriginEgressProxy({ allowlist, resolve4: async () => ['93.184.216.34'], resolve6: async () => [] });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const rawCredential = Buffer.from(`${credentials.username}:${credentials.password}`).toString('base64');
  const { client, response } = await connectTunnel(credentials, 'example.test:443', { authorizationValue: rawCredential });
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 407 Proxy Authentication Required/);
});

test('rejects non-canonical Basic credentials and duplicate proxy authorization headers', async (t) => {
  const proxy = new OriginEgressProxy({ allowlist, resolve4: async () => ['93.184.216.34'], resolve6: async () => [] });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const token = Buffer.from(`${credentials.username}:${credentials.password}`).toString('base64');
  const malformed = await connectTunnel(credentials, 'example.test:443', { authorizationValue: `Basic ${token}!!` });
  t.after(() => malformed.client.destroy());
  assert.match(malformed.response, /^HTTP\/1\.1 407 Proxy Authentication Required/);
  const duplicate = await connectTunnel(credentials, 'example.test:443', {
    authorization: true,
    additionalAuthorizationHeaders: [`Basic ${token}`],
  });
  t.after(() => duplicate.client.destroy());
  assert.match(duplicate.response, /^HTTP\/1\.1 407 Proxy Authentication Required/);
});

test('rejects a disallowed origin before DNS resolution', async (t) => {
  let dnsCalled = false;
  const proxy = new OriginEgressProxy({ allowlist, resolve4: async () => { dnsCalled = true; return ['93.184.216.34']; }, resolve6: async () => [] });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const { client, response } = await connectTunnel(credentials, 'evil.test:443');
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 403 Forbidden/);
  assert.equal(dnsCalled, false);
});

test('rejects IP literals and non-default ports unless the exact HTTPS origin is approved', async (t) => {
  const proxy = new OriginEgressProxy({ allowlist, resolve4: async () => ['93.184.216.34'], resolve6: async () => [] });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const ip = await connectTunnel(credentials, '93.184.216.34:443');
  t.after(() => ip.client.destroy());
  assert.match(ip.response, /^HTTP\/1\.1 403 Forbidden/);
  const port = await connectTunnel(credentials, 'example.test:444');
  t.after(() => port.client.destroy());
  assert.match(port.response, /^HTTP\/1\.1 403 Forbidden/);
});

test('rejects IPv6 address literals before DNS resolution, including bracketed URL hostnames', async (t) => {
  let dnsCalled = false;
  const literalAllowlist = ['https://[2606:4700:4700::1111]'];
  const proxy = new OriginEgressProxy({
    allowlist: literalAllowlist,
    resolve4: async () => { dnsCalled = true; return ['93.184.216.34']; },
    resolve6: async () => { dnsCalled = true; return ['2606:4700:4700::1111']; },
  });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const { client, response } = await connectTunnel(credentials, '[2606:4700:4700::1111]:443');
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 403 Forbidden/);
  assert.equal(dnsCalled, false);
});

test('rejects mixed or private DNS answers instead of selecting a public address from them', async (t) => {
  const proxy = new OriginEgressProxy({ allowlist, resolve4: async () => ['93.184.216.34', '127.0.0.1'], resolve6: async () => [] });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const { client, response } = await connectTunnel(credentials);
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 403 Forbidden/);
});

test('returns 502 and closes cleanly when the pinned upstream connection fails before a tunnel exists', async (t) => {
  const upstream = new EventEmitter();
  upstream.setTimeout = () => {};
  upstream.destroyed = false;
  upstream.destroy = () => {
    if (upstream.destroyed) return;
    upstream.destroyed = true;
    queueMicrotask(() => upstream.emit('close'));
  };
  const proxy = new OriginEgressProxy({
    allowlist,
    resolve4: async () => ['93.184.216.34'], resolve6: async () => [],
    connect: () => {
      queueMicrotask(() => upstream.emit('error', new Error('ECONNREFUSED')));
      return upstream;
    },
  });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const { client, response } = await connectTunnel(credentials);
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 502 Bad Gateway/);
});

test('fails closed on DNS errors and empty DNS answers', async (t) => {
  for (const resolve4 of [async () => { throw new Error('NXDOMAIN'); }, async () => []]) {
    const proxy = new OriginEgressProxy({ allowlist, resolve4, resolve6: async () => [] });
    const credentials = await proxy.start();
    const { client, response } = await connectTunnel(credentials);
    client.destroy();
    assert.match(response, /^HTTP\/1\.1 403 Forbidden/);
    await proxy.close();
  }
});

test('returns a bounded gateway timeout when an A or AAAA resolver stalls', async (t) => {
  const proxy = new OriginEgressProxy({
    allowlist,
    resolve4: async () => new Promise(() => {}),
    resolve6: async () => [],
    dnsTimeoutMs: 120,
  });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const { client, response } = await connectTunnel(credentials);
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 504 Gateway Timeout/);
  assert.equal(proxy.activeDnsLookups, 0);
});

test('cancels the sibling DNS family when the other resolver fails', async (t) => {
  let siblingAborted = false;
  const proxy = new OriginEgressProxy({
    allowlist,
    resolve4: async () => {
      const error = new Error('temporary resolver failure');
      error.code = 'EAI_AGAIN';
      throw error;
    },
    resolve6: async (_host, { signal }) => new Promise((resolve, reject) => {
      if (signal.aborted) {
        siblingAborted = true;
        reject(new Error('DNS_ABORTED'));
        return;
      }
      signal.addEventListener('abort', () => {
        siblingAborted = true;
        reject(new Error('DNS_ABORTED'));
      }, { once: true });
    }),
  });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const { client, response } = await connectTunnel(credentials);
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 403 Forbidden/);
  assert.equal(siblingAborted, true);
  assert.equal(proxy.activeDnsLookups, 0);
});

test('cancels an in-flight DNS operation when a CONNECT client disconnects', async (t) => {
  let signalDnsStarted;
  let resolveDns;
  const dnsStarted = new Promise((resolve) => { signalDnsStarted = resolve; });
  const pendingDns = new Promise((resolve) => { resolveDns = resolve; });
  const proxy = new OriginEgressProxy({
    allowlist,
    resolve4: async () => { signalDnsStarted(); return pendingDns; },
    resolve6: async () => [],
    dnsTimeoutMs: 2_000,
  });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const client = clientFor(credentials);
  await new Promise((resolve, reject) => { client.once('connect', resolve); client.once('error', reject); });
  const token = Buffer.from(`${credentials.username}:${credentials.password}`).toString('base64');
  client.write(`CONNECT example.test:443 HTTP/1.1\r\nHost: example.test:443\r\nProxy-Authorization: Basic ${token}\r\n\r\n`);
  await dnsStarted;
  assert.equal(proxy.activeDnsLookups, 1);
  client.destroy();
  await new Promise((resolve, reject) => {
    const deadline = setTimeout(() => reject(new Error('DNS_LOOKUP_NOT_CANCELLED_AFTER_CLIENT_CLOSE')), 300);
    const poll = () => {
      if (proxy.activeDnsLookups === 0) { clearTimeout(deadline); resolve(); }
      else setTimeout(poll, 5);
    };
    poll();
  });
  resolveDns(['93.184.216.34']);
  assert.equal(proxy.activeDnsLookups, 0);
  assert.equal(proxy.activeTunnels, 0);
});

test('rejects ordinary HTTP proxy requests and does not expose an open HTTP forward proxy', async (t) => {
  const proxy = new OriginEgressProxy({ allowlist });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const client = clientFor(credentials);
  await new Promise((resolve, reject) => { client.once('connect', resolve); client.once('error', reject); });
  client.write('GET https://example.test/ HTTP/1.1\r\nHost: example.test\r\n\r\n');
  const response = (await nextData(client)).toString('latin1');
  client.destroy();
  assert.match(response, /^HTTP\/1\.1 405 Method Not Allowed/);
});

test('closes a pending CONNECT socket while DNS resolution is stalled', async (t) => {
  let signalDnsStarted;
  let resolveDns;
  const dnsStarted = new Promise((resolve) => { signalDnsStarted = resolve; });
  const pendingDns = new Promise((resolve) => { resolveDns = resolve; });
  const proxy = new OriginEgressProxy({
    allowlist,
    resolve4: async () => { signalDnsStarted(); return pendingDns; },
    resolve6: async () => [],
  });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const client = clientFor(credentials);
  await new Promise((resolve, reject) => { client.once('connect', resolve); client.once('error', reject); });
  const token = Buffer.from(`${credentials.username}:${credentials.password}`).toString('base64');
  client.write(`CONNECT example.test:443 HTTP/1.1\r\nHost: example.test:443\r\nProxy-Authorization: Basic ${token}\r\n\r\n`);
  await dnsStarted;
  let closeWatchdog;
  try {
    await Promise.race([
      proxy.close(),
      new Promise((_, reject) => { closeWatchdog = setTimeout(() => reject(new Error('PROXY_CLOSE_DID_NOT_DRAIN_PENDING_DNS_SOCKET')), 500); }),
    ]);
  } finally {
    clearTimeout(closeWatchdog);
  }
  assert.equal(proxy.activeTunnels, 0);
  resolveDns(['93.184.216.34']);
  client.destroy();
});

test('closes active tunnels and the listener during session teardown', async (t) => {
  const echoServer = net.createServer((socket) => socket.pipe(socket));
  const echoPort = await listen(echoServer);
  const proxy = new OriginEgressProxy({
    allowlist,
    resolve4: async () => ['93.184.216.34'], resolve6: async () => [],
    connect: () => net.createConnection({ host: '127.0.0.1', port: echoPort }),
  });
  const credentials = await proxy.start();
  const { client, response } = await connectTunnel(credentials);
  assert.match(response, /^HTTP\/1\.1 200/);
  assert.equal(proxy.activeTunnels, 1);
  await proxy.close();
  assert.equal(proxy.activeTunnels, 0);
  assert.equal(proxy.activeDnsLookups, 0);
  await new Promise((resolve) => {
    if (client.destroyed) resolve();
    else client.once('close', resolve);
  });
  if (echoServer.listening) await new Promise((resolve) => echoServer.close(() => resolve()));
  await assert.rejects(proxy.start(), /EGRESS_PROXY_CLOSED/);
});

test('classifies private, loopback, documentation, multicast and reserved ranges as non-public', () => {
  for (const ip of ['0.1.2.3', '10.0.0.1', '100.64.0.1', '127.0.0.1', '169.254.1.1', '172.16.0.1', '192.0.0.1', '192.0.2.1', '192.168.1.1', '198.18.0.1', '198.51.100.1', '203.0.113.1', '224.0.0.1', '240.0.0.1', '::1']) {
    assert.equal(isPublicIPv4(ip), false, ip);
  }
  for (const ip of ['8.8.8.8', '1.1.1.1', '93.184.216.34', '192.0.1.1', '192.31.196.1', '192.52.193.1', '192.175.48.1']) assert.equal(isPublicIPv4(ip), true, ip);
});

test('fails closed across IANA IPv4 non-global special-purpose prefixes and their boundaries', () => {
  const denied = [
    '0.0.0.0', '0.255.255.255',
    '10.0.0.0', '10.255.255.255',
    '100.64.0.0', '100.127.255.255',
    '127.0.0.0', '127.255.255.255',
    '169.254.0.0', '169.254.255.255',
    '172.16.0.0', '172.31.255.255',
    '192.0.0.0', '192.0.0.9', '192.0.0.10', '192.0.0.170', '192.0.0.255',
    '192.0.2.0', '192.0.2.255',
    '192.88.99.0', '192.88.99.2', '192.88.99.255',
    '192.168.0.0', '192.168.255.255',
    '198.18.0.0', '198.19.255.255',
    '198.51.100.0', '198.51.100.255',
    '203.0.113.0', '203.0.113.255',
    '224.0.0.0', '239.255.255.255',
    '240.0.0.0', '255.255.255.255',
  ];
  for (const ip of denied) assert.equal(isPublicIPv4(ip), false, ip);

  // These adjacent ranges and the IANA special-use prefixes marked globally reachable
  // remain eligible for explicit-origin destinations; they are not blanket-blocked.
  const allowed = [
    '9.255.255.255', '11.0.0.0', '100.63.255.255', '100.128.0.0',
    '126.255.255.255', '128.0.0.0', '169.253.255.255', '169.255.0.0',
    '172.15.255.255', '172.32.0.0', '192.0.1.0', '192.0.3.0',
    '192.31.196.0', '192.31.196.255', '192.52.193.0', '192.175.48.255',
    '192.89.0.0', '192.167.255.255', '192.169.0.0',
    '198.17.255.255', '198.20.0.0', '198.51.99.255', '198.51.101.0',
    '203.0.112.255', '203.0.114.0', '223.255.255.255',
  ];
  for (const ip of allowed) assert.equal(isPublicIPv4(ip), true, ip);
});


test('classifies IPv6 global-unicast and special-purpose ranges using the IANA registry', () => {
  const denied = [
    '::', '::1', '::ffff:8.8.8.8', '64:ff9b:1::1', '100::1', '100:0:0:1::1',
    '2001::1', '2001:0:1::1', '2001:1::4', '2001:2::1', '2001:db8::1', '2002::1',
    '3fff::1', '3fff:0fff:ffff:ffff:ffff:ffff:ffff:ffff', '5f00::1', 'fc00::1', 'fe80::1', 'ff02::1',
    '4000::1', '2606:4700:4700::1111%eth0',
  ];
  for (const address of denied) assert.equal(isPublicIPv6(address), false, address);

  const allowed = [
    '2000::1', '2001:1::1', '2001:1::2', '2001:1::3',
    '2001:3::1', '2001:4:112::1', '2001:20::1', '2001:30::1',
    '2001:4860:4860::8888', '2606:4700:4700::1111', '2620:4f:8000::1', '3fff:1000::1',
  ];
  for (const address of allowed) assert.equal(isPublicIPv6(address), true, address);
});

test('uses a pinned IPv6 address for AAAA-only DNS names', async (t) => {
  const echoServer = net.createServer((socket) => socket.pipe(socket));
  let proxy;
  let client;
  try {
    const echoPort = await new Promise((resolve, reject) => {
      echoServer.once('error', reject);
      echoServer.listen(0, '::1', () => resolve(echoServer.address().port));
    });
    let connectedTo;
    proxy = new OriginEgressProxy({
      allowlist,
      resolve4: async () => { const error = new Error('no A record'); error.code = 'ENODATA'; throw error; },
      resolve6: async (host) => { assert.equal(host, 'example.test'); return ['2606:4700:4700::1111']; },
      connect: (options) => {
        connectedTo = options;
        return net.createConnection({ host: '::1', port: echoPort, family: 6 });
      },
    });
    const credentials = await proxy.start();
    const tunnel = await connectTunnel(credentials);
    client = tunnel.client;
    assert.match(tunnel.response, /^HTTP\/1\.1 200 Connection Established/);
    assert.deepEqual(connectedTo, { host: '2606:4700:4700::1111', port: 443, family: 6 });
    client.write('nexus-ipv6-ping');
    assert.equal((await nextData(client)).toString(), 'nexus-ipv6-ping');
  } catch (error) {
    if (error?.code === 'EADDRNOTAVAIL' || error?.code === 'EAFNOSUPPORT' || error?.code === 'EACCES') {
      t.skip(`IPv6 loopback is unavailable in this environment: ${error.code}`);
    } else {
      throw error;
    }
  } finally {
    client?.destroy();
    await proxy?.close();
    if (echoServer.listening) await new Promise((resolve) => echoServer.close(() => resolve()));
  }
});

test('rejects mixed public IPv4 and non-global IPv6 DNS answers', async (t) => {
  const proxy = new OriginEgressProxy({
    allowlist,
    resolve4: async () => ['93.184.216.34'],
    resolve6: async () => ['fd00::1'],
  });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const { client, response } = await connectTunnel(credentials);
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 403 Forbidden/);
});

test('rejects malformed IPv6 resolver records rather than treating them as IPv4', async (t) => {
  const proxy = new OriginEgressProxy({
    allowlist,
    resolve4: async () => [],
    resolve6: async () => ['93.184.216.34'],
  });
  const credentials = await proxy.start();
  t.after(() => proxy.close());
  const { client, response } = await connectTunnel(credentials);
  t.after(() => client.destroy());
  assert.match(response, /^HTTP\/1\.1 403 Forbidden/);
});
