import test, { before, after } from 'node:test';
import assert from 'node:assert/strict';
import { spawn, spawnSync, execFileSync } from 'node:child_process';
import { mkdtemp, rm, writeFile, chmod } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { randomBytes, generateKeyPairSync } from 'node:crypto';
import { LinuxX11DesktopDriver } from '../../src/drivers/linux-x11-desktop-driver.mjs';
import { ComputerUseGateway } from '../../src/computer-use-gateway.mjs';
import { DurableStateStore, hashPairingCode } from '../../src/durable/durable-state-store.mjs';
import { DurableComputerUseCoordinator } from '../../src/durable/durable-computer-use-coordinator.mjs';

const ROOT = path.resolve(new URL('../..', import.meta.url).pathname);
const fixture = path.join(ROOT, 'test/fixtures/x11-desktop-fixture.py');
let workdir;
let displayName;
let xAuthority;
let xvfb;
let wm;
let app;
let skipped = false;

function waitForProcessLine(child, expected, timeoutMs = 5_000) {
  return new Promise((resolve, reject) => {
    let buffer = '';
    const timer = setTimeout(() => reject(new Error(`Timed out waiting for ${expected}; output=${buffer}`)), timeoutMs);
    child.stdout?.on('data', (chunk) => {
      buffer += chunk.toString();
      if (buffer.includes(expected)) { clearTimeout(timer); resolve(buffer); }
    });
    child.once('exit', (code) => { clearTimeout(timer); reject(new Error(`Process exited ${code} before ${expected}; output=${buffer}`)); });
    child.once('error', (error) => { clearTimeout(timer); reject(error); });
  });
}

function wait(ms) { return new Promise((resolve) => setTimeout(resolve, ms)); }

before(async () => {
  for (const command of ['Xvfb', 'xauth', 'openbox', 'python3', 'scrot']) {
    const found = spawnSync('sh', ['-c', `command -v ${command}`], { encoding: 'utf8' });
    if (found.status !== 0) { skipped = true; return; }
  }
  workdir = await mkdtemp(path.join(tmpdir(), 'nexus-x11-durable-'));
  displayName = `:${810 + (process.pid % 180)}`;
  xAuthority = path.join(workdir, 'Xauthority');
  const cookie = randomBytes(16).toString('hex');
  await writeFile(xAuthority, '');
  await chmod(xAuthority, 0o600);
  execFileSync('xauth', ['-f', xAuthority, 'add', displayName, 'MIT-MAGIC-COOKIE-1', cookie], { stdio: 'ignore' });
  await chmod(xAuthority, 0o600);
  xvfb = spawn('Xvfb', [displayName, '-auth', xAuthority, '-screen', '0', '1280x800x24', '-nolisten', 'tcp'], { stdio: ['ignore', 'ignore', 'pipe'] });
  const env = { ...process.env, DISPLAY: displayName, XAUTHORITY: xAuthority };
  let ready = false;
  for (let attempt = 0; attempt < 60; attempt += 1) {
    const probe = spawnSync('python3', ['-c', 'from Xlib.display import Display; d=Display(); d.close()'], { env, encoding: 'utf8' });
    if (probe.status === 0) { ready = true; break; }
    if (xvfb.exitCode !== null) throw new Error(`Xvfb exited: ${probe.stderr}`);
    await wait(50);
  }
  if (!ready) throw new Error('Authenticated Xvfb display did not become available.');
  wm = spawn('openbox', [], { env, stdio: ['ignore', 'ignore', 'pipe'] });
  await wait(250);
  app = spawn('python3', [fixture], { env, stdio: ['ignore', 'pipe', 'pipe'] });
  await waitForProcessLine(app, 'READY');
  await wait(500);
});

async function stopChild(child) {
  if (!child || child.exitCode !== null || child.signalCode !== null) return;
  let settled = false;
  const exited = new Promise((resolve) => child.once('exit', () => { settled = true; resolve(); }));
  child.kill('SIGTERM');
  await Promise.race([exited, wait(750)]);
  if (!settled && child.exitCode === null && child.signalCode === null) {
    child.kill('SIGKILL');
    await Promise.race([exited, wait(500)]);
  }
}

after(async () => {
  for (const child of [app, wm, xvfb]) await stopChild(child);
  if (workdir) await rm(workdir, { recursive: true, force: true });
});

test('runs a live X11 action through the durable coordinator and restores its checkpoint after reopening SQLite', async (t) => {
  if (skipped) return t.skip('Xvfb/xauth/openbox/scrot/Python Xlib are not installed.');
  const workdir = await mkdtemp(path.join(tmpdir(), 'nexus-x11-durable-'));
  const databasePath = path.join(workdir, 'durable.sqlite');
  const ownerId = 'desktop-durable-owner';
  const deviceId = 'desktop-durable-device-01';
  const pairingCode = randomBytes(32).toString('base64url');
  const { publicKey } = generateKeyPairSync('ed25519');
  const integratedDriver = new LinuxX11DesktopDriver({
    display: displayName,
    xAuthority,
    displayAccessCheck: async ({ ownerId: requestedOwner, allowlist }) => ({
      granted: requestedOwner === ownerId && allowlist.includes('Nexusfixture'),
      dedicatedDisplay: requestedOwner === ownerId,
    }),
    commandTimeoutMs: 5_000,
  });
  let store = new DurableStateStore({ databasePath });
  try {
    store.addPairingCode(hashPairingCode(pairingCode), Date.now() + 60_000);
    store.pairDevice({
      codeHash: hashPairingCode(pairingCode),
      deviceId,
      deviceName: 'Linux X11 integration fixture',
      publicKeyDer: publicKey.export({ format: 'der', type: 'spki' }),
    });
    const makeGateway = () => new ComputerUseGateway({
      drivers: { desktop: integratedDriver },
      verifyConsent: async ({ ownerId: requestedOwner, surface, allowlist }) => requestedOwner === ownerId && surface === 'desktop' && allowlist.includes('Nexusfixture'),
      policy: ({ surface, actionType }) => surface === 'desktop' && actionType === 'click' ? 'allow' : 'deny',
      authorizeApproval: async ({ approverId, ownerId: requestedOwner }) => approverId === requestedOwner,
    });
    const gateway = makeGateway();
    const coordinator = new DurableComputerUseCoordinator({ gateway, store, deviceId });
    const session = await coordinator.createSession({
      surface: 'desktop',
      allowlist: ['Nexusfixture'],
      ownerId,
      consent: { granted: true, scope: 'Dedicated authenticated X11 display fixture only' },
      maxDurationMs: 60_000,
    });
    const observation = await coordinator.observe(session.id);
    const window = observation.targets.find((target) => target.role === 'window');
    assert.ok(window);
    const screenshot = await coordinator.captureScreenshot(session.id);
    assert.equal(screenshot.width, 1280);
    assert.equal(screenshot.height, 800);
    assert.equal(screenshot.durableCheckpointSequence, 3);
    const actionObservation = await coordinator.observe(session.id);
    const actionTarget = actionObservation.targets.find((target) => target.role === 'window');
    const proposal = {
      idempotencyKey: 'x11-durable-action-0001',
      observationSequence: actionObservation.sequence,
      type: 'click',
      targetId: actionTarget.id,
    };
    const approval = await gateway.approveAction(session.id, proposal, { approverId: ownerId });
    const result = await coordinator.execute(session.id, proposal, { approvalTicketId: approval.id });
    assert.equal(result.status, 'completed');
    assert.equal(result.evidence.driver, 'linux-x11');
    assert.equal(store.getRecoveryState({ sessionId: session.id, deviceId }).actions.length, 0);
    const checkpoint = store.readLatestCheckpoint({ sessionId: session.id, deviceId });
    assert.equal(checkpoint.sequence, 5);
    assert.equal(checkpoint.state.phase, 'action_result_observed');
    assert.equal(checkpoint.state.idempotencyKey, proposal.idempotencyKey);

    // A repeated durable request returns the stored result and cannot click again.
    const replay = await coordinator.execute(session.id, proposal);
    assert.deepEqual(replay, result);

    // Reopen the actual SQLite database, causing the active session to become interrupted.
    store.close();
    store = new DurableStateStore({ databasePath });
    const restartedCoordinator = new DurableComputerUseCoordinator({ gateway: makeGateway(), store, deviceId });
    const recovered = restartedCoordinator.recoverDurableState(session.id);
    assert.equal(recovered.state, 'active');
    assert.equal(recovered.driverSessionRestored, false);
    assert.equal(recovered.actionReplayAllowed, false);
    assert.equal(recovered.checkpoint.sequence, 5);
    assert.equal(recovered.checkpoint.state.phase, 'action_result_observed');
  } finally {
    try { store.close(); } catch { /* closed before simulated restart */ }
    await rm(workdir, { recursive: true, force: true });
  }
});
