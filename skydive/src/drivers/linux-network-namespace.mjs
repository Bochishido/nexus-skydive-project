import { chmod, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { readlinkSync } from 'node:fs';
import { spawn, spawnSync } from 'node:child_process';

function shellQuote(value) {
  return `'${String(value).replaceAll("'", "'\\''")}'`;
}

function executable(pathname, label) {
  if (typeof pathname !== 'string' || !path.isAbsolute(pathname)) throw new TypeError(`${label} must be an absolute executable path.`);
  return pathname;
}

/**
 * Probe the kernel's unprivileged user+network namespace support. This is a
 * capability probe only; no host network or firewall configuration is changed.
 */
export function probeLinuxNetworkNamespace({ unsharePath = '/usr/bin/unshare', ipPath = '/usr/sbin/ip', timeoutMs = 5_000 } = {}) {
  executable(unsharePath, 'unsharePath');
  executable(ipPath, 'ipPath');
  const script = `set -eu\n${shellQuote(ipPath)} link set lo up\ninterfaces=$(${shellQuote(ipPath)} -o link show | wc -l)\ntest "$interfaces" = 1\nroutes=$(${shellQuote(ipPath)} route show)\ntest -z "$routes"\nip6routes=$(${shellQuote(ipPath)} -6 route show)\ntest -z "$ip6routes"\nprintf 'NAMESPACE_OK\\n'`;
  const result = spawnSync(unsharePath, ['--user', '--map-root-user', '--net', '--fork', '/bin/sh', '-c', script], { encoding: 'utf8', timeout: timeoutMs, maxBuffer: 16 * 1024 });
  return Object.freeze({
    supported: result.status === 0 && result.stdout.includes('NAMESPACE_OK'),
    status: result.status,
    signal: result.signal,
    stdout: result.stdout ?? '',
    stderr: result.stderr ?? '',
    error: result.error?.message ?? null,
  });
}

/**
 * Build an executable wrapper suitable for Playwright's chromium.executablePath.
 * The browser and namespace-local CONNECT bridge share a fresh network
 * namespace containing loopback only. Its only upstream is the host proxy's
 * private UDS. Browser descendants inherit the namespace.
 */
export async function createLinuxNetworkNamespaceExecutable({
  socketPath,
  port = 3128,
  tempRoot = os.tmpdir(),
  unsharePath = '/usr/bin/unshare',
  ipPath = '/usr/sbin/ip',
  nodePath = process.execPath,
  bridgePath = new URL('./linux-network-namespace-proxy-bridge.mjs', import.meta.url).pathname,
} = {}) {
  executable(unsharePath, 'unsharePath');
  executable(ipPath, 'ipPath');
  executable(nodePath, 'nodePath');
  executable(bridgePath, 'bridgePath');
  if (typeof socketPath !== 'string' || !path.isAbsolute(socketPath) || socketPath.length > 100) throw new TypeError('socketPath must be an absolute Unix socket path under 100 characters.');
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw new TypeError('port must be an integer between 1 and 65535.');

  const directory = await mkdtemp(path.join(tempRoot, 'nexus-netns-'));
  await chmod(directory, 0o700);
  const executablePath = path.join(directory, 'launch-browser');
  const markerPath = path.join(directory, 'namespace-id');
  const hostNamespace = readlinkSync('/proc/self/ns/net');
  const innerScript = [
    'set -eu',
    `${shellQuote(ipPath)} link set lo up`,
    `readlink /proc/self/ns/net > ${shellQuote(markerPath)}`,
    `chmod 600 ${shellQuote(markerPath)}`,
    `${shellQuote(nodePath)} ${shellQuote(bridgePath)} --worker ${shellQuote(socketPath)} ${port} &`,
    'bridge_pid=$!',
    'browser_pid=',
    'cleanup() {',
    '  if [ -n "$browser_pid" ]; then kill -TERM "$browser_pid" 2>/dev/null || true; fi',
    '  kill -TERM "$bridge_pid" 2>/dev/null || true',
    '  wait "$bridge_pid" 2>/dev/null || true',
    '}',
    "trap cleanup EXIT HUP INT TERM",
    'ready=0',
    'i=0',
    'while [ "$i" -lt 50 ]; do',
    `  if ${shellQuote(nodePath)} -e 'const n=require("node:net");const s=n.connect(${port},"127.0.0.1",()=>{s.end();process.exit(0)});s.on("error",()=>process.exit(1));setTimeout(()=>process.exit(1),100)' >/dev/null 2>&1; then ready=1; break; fi`,
    '  kill -0 "$bridge_pid" 2>/dev/null || exit 70',
    '  i=$((i + 1))',
    '  sleep 0.1',
    'done',
    '[ "$ready" -eq 1 ] || exit 71',
    '"$@" &',
    'browser_pid=$!',
    'set +e',
    'wait "$browser_pid"',
    'status=$?',
    'set -e',
    'browser_pid=',
    'exit "$status"',
  ].join('\n');
  const wrapper = [
    '#!/bin/sh',
    'set -eu',
    `${shellQuote(unsharePath)} --user --map-root-user --net --fork /bin/sh -c ${shellQuote(innerScript)} nexus-netns "$@"`,
  ].join('\n') + '\n';

  try {
    await writeFile(executablePath, wrapper, { mode: 0o700, flag: 'wx' });
    await chmod(executablePath, 0o700);
  } catch (error) {
    await rm(directory, { recursive: true, force: true });
    throw error;
  }

  let closed = false;
  return Object.freeze({
    executablePath,
    markerPath,
    async verifyIsolation() {
      try {
        const namespace = (await readFile(markerPath, 'utf8')).trim();
        return /^net:\[\d+\]$/.test(namespace) && namespace !== hostNamespace;
      } catch { return false; }
    },
    async close() {
      if (closed) return;
      closed = true;
      await rm(directory, { recursive: true, force: true });
    },
  });
}

/** Launch one command via the network-isolated browser wrapper. */
export function spawnInLinuxNetworkNamespace(executablePath, args = [], options = {}) {
  executable(executablePath, 'executablePath');
  if (!Array.isArray(args) || args.some((arg) => typeof arg !== 'string')) throw new TypeError('args must be an array of strings.');
  return spawn(executablePath, args, { ...options, stdio: options.stdio ?? 'inherit' });
}
