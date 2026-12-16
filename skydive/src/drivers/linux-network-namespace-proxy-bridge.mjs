import net from 'node:net';
import path from 'node:path';

const DEFAULTS = Object.freeze({ maxHeaderBytes: 8_192, maxClients: 16, idleTimeoutMs: 15_000 });

function validSocketPath(value) {
  return typeof value === 'string' && path.isAbsolute(value) && value.length <= 100;
}

function reject(socket, status, reason) {
  if (!socket.destroyed) socket.end(`HTTP/1.1 ${status} ${reason}\r\nConnection: close\r\nContent-Length: 0\r\n\r\n`);
}

function parseRequest(header) {
  if (!Buffer.isBuffer(header) || header.length > DEFAULTS.maxHeaderBytes) return null;
  const text = header.toString('latin1');
  if (/[^\x09\x0a\x0d\x20-\x7e]/.test(text)) return null;
  const lines = text.split('\r\n');
  const request = /^CONNECT ([^\s]+) HTTP\/1\.1$/.exec(lines[0] ?? '');
  if (!request) return null;
  const authority = request[1];
  if (authority.length < 3 || authority.length > 300 || /[\s/@?#\\]/.test(authority)) return null;
  // The bridge intentionally discards all incoming headers (including any
  // attacker-supplied Proxy-Authorization, Host, forwarding or framing fields).
  return authority;
}

/**
 * A namespace-local CONNECT-only front end. It has no external route: its only
 * upstream is a filesystem-protected host-side Unix-domain socket. The host
 * OriginEgressProxy remains the sole component that resolves names, validates
 * public A/AAAA records, pins an address and opens an external TCP connection.
 */
export function startNetworkNamespaceProxyBridge({ socketPath, host = '127.0.0.1', port = 3128, maxHeaderBytes = DEFAULTS.maxHeaderBytes, maxClients = DEFAULTS.maxClients, idleTimeoutMs = DEFAULTS.idleTimeoutMs } = {}) {
  if (!validSocketPath(socketPath)) throw new TypeError('A valid absolute host proxy socketPath is required.');
  if (host !== '127.0.0.1') throw new TypeError('The bridge may bind only to 127.0.0.1.');
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw new TypeError('port must be an integer between 1 and 65535.');
  if (!Number.isInteger(maxHeaderBytes) || maxHeaderBytes < 512 || maxHeaderBytes > DEFAULTS.maxHeaderBytes) throw new TypeError('maxHeaderBytes is outside the supported range.');
  if (!Number.isInteger(maxClients) || maxClients < 1 || maxClients > 128) throw new TypeError('maxClients is outside the supported range.');
  if (!Number.isInteger(idleTimeoutMs) || idleTimeoutMs < 100 || idleTimeoutMs > 120_000) throw new TypeError('idleTimeoutMs is outside the supported range.');

  const clients = new Set();
  let closing = false;
  const server = net.createServer((client) => {
    if (closing || clients.size >= maxClients) {
      reject(client, 503, 'Service Unavailable');
      return;
    }
    clients.add(client);
    client.once('close', () => clients.delete(client));
    client.setTimeout(idleTimeoutMs, () => client.destroy());

    let buffered = Buffer.alloc(0);
    let connected = false;
    let upstream;
    const fail = (status = 502, reason = 'Bad Gateway') => {
      if (upstream && !upstream.destroyed) upstream.destroy();
      reject(client, status, reason);
    };

    const onData = (chunk) => {
      if (connected) return;
      buffered = Buffer.concat([buffered, chunk]);
      if (buffered.length > maxHeaderBytes) {
        client.off('data', onData);
        fail(431, 'Request Header Fields Too Large');
        return;
      }
      const end = buffered.indexOf('\r\n\r\n');
      if (end < 0) return;
      client.off('data', onData);
      const header = buffered.subarray(0, end + 4);
      const trailing = buffered.subarray(end + 4);
      const authority = parseRequest(header);
      if (!authority) {
        fail(405, 'Method Not Allowed');
        return;
      }
      connected = true;
      upstream = net.createConnection({ path: socketPath });
      upstream.setTimeout(idleTimeoutMs, () => upstream.destroy());
      upstream.once('error', () => fail(502, 'Bad Gateway'));
      upstream.once('connect', () => {
        if (client.destroyed || closing) { upstream.destroy(); return; }
        // Reconstruct a minimal request; never forward user-supplied headers.
        upstream.write(`CONNECT ${authority} HTTP/1.1\r\nHost: ${authority}\r\nConnection: keep-alive\r\n\r\n`);
        if (trailing.length) upstream.write(trailing);
        client.setTimeout(0);
        upstream.setTimeout(0);
        client.pipe(upstream);
        upstream.pipe(client);
      });
      client.once('close', () => upstream?.destroy());
    };
    client.on('data', onData);
  });

  server.maxConnections = maxClients;
  server.on('clientError', (_error, socket) => reject(socket, 400, 'Bad Request'));
  server.listen(port, host);
  return Object.freeze({
    server,
    address: `http://${host}:${port}`,
    get activeClients() { return clients.size; },
    async close() {
      if (closing) return;
      closing = true;
      for (const client of clients) client.destroy();
      clients.clear();
      if (server.listening) await new Promise((resolve) => server.close(() => resolve()));
    },
  });
}

if (process.argv[1] && path.resolve(process.argv[1]) === path.resolve(new URL(import.meta.url).pathname) && process.argv[2] === '--worker') {
  const socketPath = process.argv[3];
  const port = Number(process.argv[4] ?? 3128);
  const bridge = startNetworkNamespaceProxyBridge({ socketPath, port });
  const close = async () => { await bridge.close(); process.exit(0); };
  process.once('SIGTERM', close);
  process.once('SIGINT', close);
}
