import { resolve4 as dnsResolve4, resolve6 as dnsResolve6, Resolver } from 'node:dns/promises';
import { randomBytes, timingSafeEqual } from 'node:crypto';
import { createServer } from 'node:http';
import { chmod, lstat, unlink } from 'node:fs/promises';
import path from 'node:path';
import net from 'node:net';

const DEFAULTS = Object.freeze({
  connectTimeoutMs: 5_000,
  dnsTimeoutMs: 4_000,
  maxTunnels: 16,
  maxHeaderBytes: 8_192,
});

function exactHttpsOrigin(value) {
  try {
    const url = new URL(value);
    return url.protocol === 'https:' && !url.username && !url.password &&
      url.origin === value && url.pathname === '/' && !url.search && !url.hash;
  } catch {
    return false;
  }
}

function ipv4Parts(address) {
  if (net.isIP(address) !== 4) return null;
  const parts = address.split('.').map(Number);
  return parts.length === 4 && parts.every((item) => Number.isInteger(item) && item >= 0 && item <= 255) ? parts : null;
}

function ipv6Value(address) {
  if (net.isIP(address) !== 6 || address.includes('%')) return null;
  let source = address.toLowerCase();
  // Convert a dotted IPv4 tail into the final two 16-bit words.
  if (source.includes('.')) {
    const splitAt = source.lastIndexOf(':');
    const octets = ipv4Parts(source.slice(splitAt + 1));
    if (!octets) return null;
    const high = ((octets[0] << 8) | octets[1]).toString(16);
    const low = ((octets[2] << 8) | octets[3]).toString(16);
    source = `${source.slice(0, splitAt)}:${high}:${low}`;
  }
  const halves = source.split('::');
  if (halves.length > 2) return null;
  const left = halves[0] ? halves[0].split(':') : [];
  const right = halves.length === 2 && halves[1] ? halves[1].split(':') : [];
  const missing = 8 - left.length - right.length;
  if ((halves.length === 1 && missing !== 0) || (halves.length === 2 && missing < 1)) return null;
  const words = [...left, ...Array(missing).fill('0'), ...right];
  if (words.length !== 8 || words.some((word) => !/^[0-9a-f]{1,4}$/.test(word))) return null;
  return words.reduce((value, word) => (value << 16n) | BigInt(`0x${word}`), 0n);
}

function ipv6InPrefix(value, prefix, length) {
  const base = ipv6Value(prefix);
  if (value === null || base === null || !Number.isInteger(length) || length < 0 || length > 128) return false;
  const shift = BigInt(128 - length);
  return (value >> shift) === (base >> shift);
}

const IPV6_GLOBAL_EXCEPTIONS = Object.freeze([
  ['2001:1::1', 128], ['2001:1::2', 128], ['2001:1::3', 128],
  ['2001:3::', 32], ['2001:4:112::', 48], ['2001:20::', 28],
  ['2001:30::', 28], ['2620:4f:8000::', 48],
]);

/**
 * Accepts IPv6 global-unicast addresses and the IANA special-purpose entries
 * explicitly marked globally reachable. Non-global ranges and unallocated
 * address classes fail closed. Registry snapshot: IANA, 2025-10-09.
 */
export function isPublicIPv6(address) {
  const value = ipv6Value(address);
  if (value === null || !ipv6InPrefix(value, '2000::', 3)) return false;

  // 2001::/23 is non-global by default. Permit only the more-specific
  // allocations explicitly marked Globally Reachable by IANA.
  if (ipv6InPrefix(value, '2001::', 23)) {
    return IPV6_GLOBAL_EXCEPTIONS.some(([prefix, length]) => ipv6InPrefix(value, prefix, length));
  }

  // 6to4 and documentation space are deliberately denied even where older
  // transition mechanisms report ambiguous or N/A global-reachability data.
  if (ipv6InPrefix(value, '2001:db8::', 32)) return false;
  if (ipv6InPrefix(value, '2002::', 16)) return false;
  if (ipv6InPrefix(value, '3fff::', 20)) return false;
  return true;
}

/** Conservative IPv4 public-address predicate; all non-global/reserved ranges fail closed. */
export function isPublicIPv4(address) {
  const p = ipv4Parts(address);
  if (!p) return false;
  const [a, b, c] = p;
  if (a === 0 || a === 10 || a === 127 || a >= 224) return false;
  if (a === 100 && b >= 64 && b <= 127) return false; // RFC 6598 shared address space.
  if (a === 169 && b === 254) return false;
  if (a === 172 && b >= 16 && b <= 31) return false;
  if (a === 192 && ((b === 0 && (c === 0 || c === 2)) || b === 168)) return false;
  if (a === 192 && b === 88 && c === 99) return false; // Deprecated 6to4 relay anycast.
  if (a === 198 && (b === 18 || b === 19 || (b === 51 && c === 100))) return false;
  if (a === 203 && b === 0 && c === 113) return false;
  return true;
}

function parseBasicProxyAuthorization(request) {
  const rawHeaders = Array.isArray(request.rawHeaders) ? request.rawHeaders : [];
  const values = [];
  for (let index = 0; index + 1 < rawHeaders.length; index += 2) {
    if (String(rawHeaders[index]).toLowerCase() === 'proxy-authorization') values.push(rawHeaders[index + 1]);
  }
  if (values.length !== 1 || typeof values[0] !== 'string') return null;
  const match = /^Basic ([A-Za-z0-9+/]+={0,2})$/i.exec(values[0]);
  if (!match) return null;
  const decoded = Buffer.from(match[1], 'base64');
  // Buffer.from(base64) is intentionally permissive. Require canonical
  // encoding so malformed or concatenated credentials cannot be accepted.
  if (decoded.toString('base64') !== match[1]) return null;
  return decoded;
}

function rejectSocket(socket, status = 403, reason = 'Forbidden') {
  if (!socket.destroyed) {
    try {
      const challenge = status === 407 ? 'Proxy-Authenticate: Basic realm=\"NEXUS-Origin-Egress\"\r\n' : '';
      socket.end(`HTTP/1.1 ${status} ${reason}\r\n${challenge}Connection: close\r\nContent-Length: 0\r\n\r\n`);
    } catch {
      socket.destroy();
    }
  }
}

function parseConnectAuthority(authority) {
  if (typeof authority !== 'string' || authority.length < 3 || authority.length > 300 || /[\s/@?#\\]/.test(authority)) return null;
  let url;
  try { url = new URL(`https://${authority}`); } catch { return null; }
  if (url.protocol !== 'https:' || url.username || url.password || url.pathname !== '/' || url.search || url.hash) return null;
  const hostname = url.hostname.toLowerCase();
  // URL.hostname keeps brackets around IPv6 literals, which net.isIP does not
  // accept. Reject bracketed literals explicitly before any resolver call.
  if (!hostname || hostname.startsWith('[') || net.isIP(hostname) !== 0 || hostname.endsWith('.') || hostname.includes('%')) return null;
  const port = Number(url.port || 443);
  if (!Number.isInteger(port) || port < 1 || port > 65535) return null;
  return Object.freeze({ hostname, port, origin: url.origin });
}

/**
 * Per-session HTTP CONNECT proxy. TLS remains end-to-end; this proxy sees only the
 * CONNECT authority and enforces exact HTTPS origins before opening a TCP tunnel.
 * DNS A and AAAA records are resolved here, every address is validated, and
 * the socket connects to one pinned IPv4/IPv6 address without a second lookup.
 */
export class OriginEgressProxy {
  #allowedOrigins;
  #resolve4;
  #resolve6;
  #connect;
  #proxyUsername;
  #proxyPassword;
  #proxyAuthorization;
  #connectTimeoutMs;
  #dnsTimeoutMs;
  #maxTunnels;
  #server;
  #socketPath = null;
  #clientSockets = new Set();
  #upstreamSockets = new Set();
  #resolvers = new Set();
  #closing = false;

  constructor({ allowlist, resolve4 = (host) => dnsResolve4(host), resolve6 = (host) => dnsResolve6(host), connect = (options) => net.createConnection(options), connectTimeoutMs = DEFAULTS.connectTimeoutMs, dnsTimeoutMs = DEFAULTS.dnsTimeoutMs, maxTunnels = DEFAULTS.maxTunnels } = {}) {
    if (!Array.isArray(allowlist) || allowlist.length < 1 || allowlist.length > 50 || allowlist.some((item) => !exactHttpsOrigin(item))) {
      throw new TypeError('OriginEgressProxy requires 1–50 exact HTTPS origins.');
    }
    if (typeof resolve4 !== 'function' || typeof resolve6 !== 'function' || typeof connect !== 'function') throw new TypeError('resolve4, resolve6 and connect must be functions.');
    if (!Number.isSafeInteger(connectTimeoutMs) || connectTimeoutMs < 100 || connectTimeoutMs > 30_000) throw new TypeError('connectTimeoutMs must be 100–30000.');
    if (!Number.isSafeInteger(dnsTimeoutMs) || dnsTimeoutMs < 100 || dnsTimeoutMs > 30_000) throw new TypeError('dnsTimeoutMs must be 100–30000.');
    if (!Number.isSafeInteger(maxTunnels) || maxTunnels < 1 || maxTunnels > 128) throw new TypeError('maxTunnels must be 1–128.');
    this.#allowedOrigins = new Set(allowlist);
    this.#proxyUsername = randomBytes(18).toString('base64url');
    this.#proxyPassword = randomBytes(32).toString('base64url');
    this.#proxyAuthorization = Buffer.from(`${this.#proxyUsername}:${this.#proxyPassword}`).toString('base64');
    this.#resolve4 = resolve4;
    this.#resolve6 = resolve6;
    this.#connect = connect;
    this.#connectTimeoutMs = connectTimeoutMs;
    this.#dnsTimeoutMs = dnsTimeoutMs;
    this.#maxTunnels = maxTunnels;
  }

  async start({ socketPath = null } = {}) {
    if (this.#server) throw new Error('EGRESS_PROXY_ALREADY_STARTED');
    if (this.#closing) throw new Error('EGRESS_PROXY_CLOSED');
    const server = createServer({ maxHeaderSize: DEFAULTS.maxHeaderBytes }, (request, response) => {
      response.writeHead(405, { connection: 'close', 'content-length': '0' });
      response.end();
    });
    server.maxHeadersCount = 32;
    server.headersTimeout = 5_000;
    server.requestTimeout = 10_000;
    server.keepAliveTimeout = 1_000;
    server.on('connect', (request, clientSocket, head) => {
      void this.#handleConnect(request, clientSocket, head);
    });
    server.on('upgrade', (_request, socket) => socket.destroy());
    server.on('clientError', (_error, socket) => rejectSocket(socket, 400, 'Bad Request'));
    this.#server = server;
    if (socketPath !== null) {
      if (typeof socketPath !== 'string' || !path.isAbsolute(socketPath) || socketPath.length > 100) { this.#server = null; throw new TypeError('socketPath must be an absolute Unix socket path under 100 characters.'); }
      try { await lstat(socketPath); throw new Error('EGRESS_PROXY_SOCKET_PATH_EXISTS'); } catch (error) { if (error?.code !== 'ENOENT') { this.#server = null; throw error; } }
      const parent = await lstat(path.dirname(socketPath));
      if (!parent.isDirectory() || parent.isSymbolicLink() || (parent.mode & 0o077) !== 0 || (typeof process.getuid === 'function' && parent.uid !== process.getuid())) {
        this.#server = null;
        throw new Error('EGRESS_PROXY_SOCKET_PARENT_NOT_PRIVATE');
      }
      this.#socketPath = socketPath;
    }
    await new Promise((resolve, reject) => {
      const onError = (error) => { server.off('listening', onListening); reject(error); };
      const onListening = () => { server.off('error', onError); resolve(); };
      server.once('error', onError);
      server.once('listening', onListening);
      if (socketPath) server.listen(socketPath);
      else server.listen(0, '127.0.0.1');
    }).catch((error) => { this.#server = null; this.#socketPath = null; throw error; });
    if (socketPath) {
      try { await chmod(socketPath, 0o600); } catch (error) { await this.close(); throw error; }
      return Object.freeze({ server: `unix:${socketPath}`, username: this.#proxyUsername, password: this.#proxyPassword, socketPath });
    }
    const address = server.address();
    if (!address || typeof address === 'string') {
      await this.close();
      throw new Error('EGRESS_PROXY_ADDRESS_UNAVAILABLE');
    }
    return Object.freeze({ server: `http://127.0.0.1:${address.port}`, username: this.#proxyUsername, password: this.#proxyPassword });
  }

  get activeTunnels() {
    return this.#clientSockets.size;
  }

  get activeDnsLookups() {
    return this.#resolvers.size;
  }

  async close() {
    if (this.#closing) return;
    this.#closing = true;
    for (const socket of this.#clientSockets) socket.destroy();
    for (const socket of this.#upstreamSockets) socket.destroy();
    for (const resolver of this.#resolvers) resolver.cancel();
    this.#clientSockets.clear();
    this.#upstreamSockets.clear();
    this.#resolvers.clear();
    const server = this.#server;
    this.#server = null;
    if (server?.listening) {
      await new Promise((resolve) => server.close(() => resolve()));
    }
    if (this.#socketPath) { try { await unlink(this.#socketPath); } catch (error) { if (error?.code !== 'ENOENT') throw error; } this.#socketPath = null; }
    this.#proxyUsername = '';
    this.#proxyPassword = '';
    this.#proxyAuthorization = '';
  }

  async #handleConnect(request, clientSocket, head) {
    if (this.#closing || this.#clientSockets.size >= this.#maxTunnels) {
      rejectSocket(clientSocket, 503, 'Service Unavailable');
      return;
    }
    if (!this.#socketPath) {
      const supplied = parseBasicProxyAuthorization(request);
      const expected = Buffer.from(this.#proxyAuthorization, 'base64');
      if (!supplied || supplied.length !== expected.length || !timingSafeEqual(supplied, expected)) {
        rejectSocket(clientSocket, 407, 'Proxy Authentication Required');
        return;
      }
    }
    const target = parseConnectAuthority(request.url);
    if (!target || !this.#allowedOrigins.has(target.origin)) {
      rejectSocket(clientSocket, 403, 'Forbidden');
      return;
    }
    // Track the client before the first asynchronous operation. Otherwise a
    // stalled DNS lookup could leave an untracked socket that makes close()
    // wait forever while server.close() drains connections.
    this.#clientSockets.add(clientSocket);
    clientSocket.once('close', () => this.#clientSockets.delete(clientSocket));
    let upstream;
    try {
      // A fresh Resolver per CONNECT lets session teardown cancel only this
      // connection's in-flight A/AAAA lookups. Injected resolvers remain
      // supported for deterministic tests, but share the same deadline.
      const resolver = new Resolver({ timeout: this.#dnsTimeoutMs + 1_000, tries: 1 });
      this.#resolvers.add(resolver);
      const dnsAbortController = new AbortController();
      const cancelDns = () => {
        if (!dnsAbortController.signal.aborted) dnsAbortController.abort();
        resolver.cancel();
      };
      let dnsTimer;
      let rejectClientClosed;
      let dnsClientEnded = false;
      const clientClosed = new Promise((_, reject) => { rejectClientClosed = reject; });
      const onDnsClientClose = () => {
        if (dnsClientEnded) return;
        dnsClientEnded = true;
        cancelDns();
        rejectClientClosed(new Error('EGRESS_CLIENT_CLOSED'));
        if (!clientSocket.destroyed) clientSocket.destroy();
      };
      // A CONNECT socket can emit `end` while remaining half-open; listen to
      // both end and close so a peer disconnect cancels DNS immediately.
      clientSocket.once('end', onDnsClientClose);
      clientSocket.once('close', onDnsClientClose);
      const resolveFamily = async (injectedResolver, nativeResolver) => {
        try {
          const result = await (injectedResolver
            ? injectedResolver(target.hostname, { signal: dnsAbortController.signal })
            : nativeResolver(target.hostname));
          if (!Array.isArray(result)) throw new Error('EGRESS_DNS_INVALID');
          return result;
        } catch (error) {
          if (error?.code === 'ENODATA' || error?.code === 'EAI_NODATA') return [];
          throw error;
        }
      };
      let v4Records;
      let v6Records;
      try {
        const dnsPromise = Promise.all([
          resolveFamily(this.#resolve4, resolver.resolve4.bind(resolver)),
          resolveFamily(this.#resolve6, resolver.resolve6.bind(resolver)),
        ]);
        const dnsDeadline = new Promise((_, reject) => {
          dnsTimer = setTimeout(() => {
            cancelDns();
            const error = new Error('EGRESS_DNS_TIMEOUT');
            error.code = 'EGRESS_DNS_TIMEOUT';
            reject(error);
          }, this.#dnsTimeoutMs);
        });
        try {
          [v4Records, v6Records] = await Promise.race([dnsPromise, dnsDeadline, clientClosed]);
        } catch (error) {
          // If one family fails, stop its sibling lookup rather than leaving an
          // outstanding DNS request after Promise.all has already rejected.
          cancelDns();
          throw error;
        }
      } finally {
        clearTimeout(dnsTimer);
        clientSocket.off('end', onDnsClientClose);
        clientSocket.off('close', onDnsClientClose);
        this.#resolvers.delete(resolver);
      }
      const records = [
        ...v6Records.map((record) => ({ record, family: 6 })),
        ...v4Records.map((record) => ({ record, family: 4 })),
      ];
      if (records.length < 1 || records.length > 32) throw new Error('EGRESS_DNS_INVALID');
      const addresses = records.map(({ record, family }) => {
        const address = typeof record === 'string' ? record : record?.address;
        const actualFamily = net.isIP(address);
        if (actualFamily !== family) return null;
        return { address, family };
      });
      // Reject malformed, mixed-family, private and special-purpose answers.
      if (addresses.some((item) => !item || (item.family === 4 ? !isPublicIPv4(item.address) : !isPublicIPv6(item.address)))) {
        throw new Error('EGRESS_DNS_NONPUBLIC');
      }
      if (clientSocket.destroyed || this.#closing) return;
      const { address, family } = addresses[0];
      clientSocket.setTimeout(this.#connectTimeoutMs, () => clientSocket.destroy());
      upstream = this.#connect({ host: address, port: target.port, family });
      let tunnelEstablished = false;
      let failureSent = false;
      const failBeforeTunnel = () => {
        if (tunnelEstablished || failureSent || clientSocket.destroyed) return;
        failureSent = true;
        rejectSocket(clientSocket, 502, 'Bad Gateway');
      };
      this.#upstreamSockets.add(upstream);
      upstream.once('close', () => {
        this.#upstreamSockets.delete(upstream);
        failBeforeTunnel();
      });
      clientSocket.once('close', () => upstream.destroy());
      upstream.setTimeout?.(this.#connectTimeoutMs, () => upstream.destroy());
      upstream.once('error', failBeforeTunnel);
      upstream.once('connect', () => {
        if (clientSocket.destroyed || this.#closing) { upstream.destroy(); return; }
        tunnelEstablished = true;
        clientSocket.setTimeout(0);
        upstream.setTimeout?.(0);
        clientSocket.write('HTTP/1.1 200 Connection Established\r\nProxy-Agent: NEXUS-Origin-Egress\r\n\r\n');
        if (head?.length) upstream.write(head);
        clientSocket.pipe(upstream);
        upstream.pipe(clientSocket);
      });
    } catch (error) {
      upstream?.destroy();
      if (!clientSocket.destroyed) {
        if (error?.code === 'EGRESS_DNS_TIMEOUT') rejectSocket(clientSocket, 504, 'Gateway Timeout');
        else if (error?.code !== 'EGRESS_CLIENT_CLOSED') rejectSocket(clientSocket, 403, 'Forbidden');
      }
    }
  }
}
