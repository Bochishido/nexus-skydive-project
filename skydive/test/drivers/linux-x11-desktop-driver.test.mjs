import test, { before, after } from 'node:test';
import assert from 'node:assert/strict';
import { spawn, spawnSync } from 'node:child_process';
import { execFileSync } from 'node:child_process';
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
let driver;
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
  workdir = await mkdtemp(path.join(tmpdir(), 'nexus-x11-'));
  displayName = `:${110 + (process.pid % 700)}`;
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
  driver = new LinuxX11DesktopDriver({
    display: displayName,
    xAuthority,
    displayAccessCheck: async () => ({ granted: true, dedicatedDisplay: true }),
    commandTimeoutMs: 5_000,
  });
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

test('runs a real authenticated X11 window session, captures a screenshot and dispatches an approved click', async (t) => {
  if (skipped) return t.skip('Xvfb/xauth/openbox/scrot/Python Xlib are not installed.');
  await driver.openSession({ sessionId: 'x11-session-0001', allowlist: ['Nexusfixture'] });
  const first = await driver.observe({ sessionId: 'x11-session-0001' });
  assert.equal(first.appId, 'Nexusfixture');
  assert.ok(first.targets.some((target) => target.role === 'window' && target.name.includes('Ready')));
  const screenshot = await driver.captureScreenshot({ sessionId: 'x11-session-0001' });
  assert.equal(screenshot.mimeType, 'image/png');
  assert.equal(screenshot.width, 1280);
  assert.equal(screenshot.height, 800);
  assert.equal(screenshot.bytes.subarray(0, 8).toString('hex'), '89504e470d0a1a0a');
  const window = first.targets.find((target) => target.role === 'window');
  const result = await driver.execute({ sessionId: 'x11-session-0001', action: { type: 'click', targetId: window.id }, target: window });
  assert.equal(result.status, 'completed');
  assert.equal(result.evidence.driver, 'linux-x11');
  assert.equal(result.evidence.verified, true);
  let afterClick;
  for (let attempt = 0; attempt < 20; attempt += 1) {
    await wait(50);
    afterClick = await driver.observe({ sessionId: 'x11-session-0001' });
    if (afterClick.targets.some((target) => target.name.includes('Clicked 1'))) break;
  }
  assert.ok(afterClick.targets.some((target) => target.name.includes('Clicked 1')), 'window title proves the button callback executed');
  await driver.execute({ sessionId: 'x11-session-0001', action: { type: 'keypress', key: 'ENTER', modifiers: [] } });
  await driver.closeSession({ sessionId: 'x11-session-0001' });
  await assert.rejects(() => driver.observe({ sessionId: 'x11-session-0001' }), /X11_SESSION_NOT_FOUND/);
});

test('fails closed when the owner has not granted this display', async (t) => {
  if (skipped) return t.skip('Xvfb/xauth/openbox/scrot/Python Xlib are not installed.');
  const denied = new LinuxX11DesktopDriver({ display: displayName, xAuthority, displayAccessCheck: async () => ({ granted: false, dedicatedDisplay: false }) });
  await assert.rejects(() => denied.openSession({ sessionId: 'denied-session-01', allowlist: ['Nexusfixture'] }), /X11_DISPLAY_ACCESS_DENIED/);
});

test('refuses arbitrary text entry, including potentially sensitive fields', async (t) => {
  if (skipped) return t.skip('Xvfb/xauth/openbox/scrot/Python Xlib are not installed.');
  await driver.openSession({ sessionId: 'x11-session-0002', allowlist: ['Nexusfixture'] });
  const observation = await driver.observe({ sessionId: 'x11-session-0002' });
  const target = observation.targets[0];
  await assert.rejects(() => driver.execute({
    sessionId: 'x11-session-0002', target,
    action: { type: 'type', targetId: target.id, text: 'not sent' },
  }), /X11_TEXT_ENTRY_DISABLED/);
  await driver.closeSession({ sessionId: 'x11-session-0002' });
});


test('integrates live desktop actions with the shared consent, policy, observation and cancellation gateway', async (t) => {
  if (skipped) return t.skip('Xvfb/xauth/openbox/scrot/Python Xlib are not installed.');
  const gateway = new ComputerUseGateway({
    drivers: { desktop: driver },
    verifyConsent: async ({ ownerId, surface, allowlist }) => ownerId === 'desktop-owner' && surface === 'desktop' && allowlist.includes('Nexusfixture'),
    policy: ({ surface, actionType }) => surface === 'desktop' && actionType === 'click' ? 'allow' : 'deny',
    authorizeApproval: async ({ approverId, ownerId }) => approverId === ownerId,
  });
  const session = await gateway.createSession({
    surface: 'desktop', allowlist: ['Nexusfixture'], ownerId: 'desktop-owner',
    consent: { granted: true, scope: 'Dedicated authenticated X11 test display only' },
  });
  let observation = await gateway.observe(session.id);
  const screenshot = await gateway.captureScreenshot(session.id);
  assert.equal(screenshot.mimeType, 'image/png');
  assert.equal(screenshot.width, 1280);
  assert.equal(screenshot.height, 800);
  observation = await gateway.observe(session.id);
  const window = observation.targets.find((target) => target.role === 'window');
  assert.ok(window);
  const proposal = {
    idempotencyKey: 'desktop-click-0001', observationSequence: observation.sequence,
    type: 'click', targetId: window.id,
  };
  const approval = await gateway.approveAction(session.id, proposal, { approverId: 'desktop-owner' });
  const result = await gateway.execute(session.id, proposal, { approvalTicketId: approval.id });
  assert.equal(result.status, 'completed');
  const afterAction = await gateway.observe(session.id);
  assert.ok(afterAction.targets.some((target) => target.name.includes('Clicked 2')), 'shared gateway click reaches the actual desktop fixture');
  await gateway.cancelSession(session.id, { actor: 'test-user', reason: 'desktop acceptance teardown' });
  await assert.rejects(() => gateway.observe(session.id));
});


