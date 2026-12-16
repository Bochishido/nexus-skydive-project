import test, { before, after } from 'node:test';
import assert from 'node:assert/strict';
import { spawn, spawnSync, execFileSync } from 'node:child_process';
import { mkdtemp, rm, writeFile, chmod } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { randomBytes, generateKeyPairSync } from 'node:crypto';
import worker from '../../../core/integrations/agent-workflow-0.16.1/worker/index.js';
import { createSqliteControlPlaneHarness } from '../../../core/integrations/agent-workflow-0.16.1/tests/helpers/control-plane-harness.mjs';
import { LinuxX11DesktopDriver } from '../../src/drivers/linux-x11-desktop-driver.mjs';
import { DurableStateStore, hashPairingCode } from '../../src/durable/durable-state-store.mjs';
import { CoreSkydiveBridge } from '../../src/integration/core-skydive-bridge.mjs';
import { NexusCoreClient } from '../../src/integration/nexus-core-client.mjs';

const TOKEN = 'nexus-core-skydive-live-x11-integration-token-0123456789';
const OWNER_ID = 'nexus-live-x11-owner';
const DEVICE_ID = 'nexus-live-x11-device-01';
const ROOT = path.resolve(new URL('../..', import.meta.url).pathname);
const fixture = path.join(ROOT, 'test/fixtures/x11-desktop-fixture.py');
let workdir;
let displayName;
let xAuthority;
let xvfb;
let wm;
let app;
let skipped = false;

function wait(ms) { return new Promise(resolve => setTimeout(resolve, ms)); }
function waitForProcessLine(child, expected, timeoutMs = 5_000) {
  return new Promise((resolve, reject) => {
    let buffer = '';
    const timer = setTimeout(() => reject(new Error(`Timed out waiting for ${expected}; output=${buffer}`)), timeoutMs);
    child.stdout?.on('data', chunk => {
      buffer += chunk.toString();
      if (buffer.includes(expected)) { clearTimeout(timer); resolve(buffer); }
    });
    child.once('exit', code => { clearTimeout(timer); reject(new Error(`Process exited ${code} before ${expected}; output=${buffer}`)); });
    child.once('error', error => { clearTimeout(timer); reject(error); });
  });
}
async function stopChild(child) {
  if (!child || child.exitCode !== null || child.signalCode !== null) return;
  let settled = false;
  const exited = new Promise(resolve => child.once('exit', () => { settled = true; resolve(); }));
  child.kill('SIGTERM');
  await Promise.race([exited, wait(750)]);
  if (!settled && child.exitCode === null && child.signalCode === null) {
    child.kill('SIGKILL');
    await Promise.race([exited, wait(500)]);
  }
}

before(async () => {
  for (const command of ['Xvfb', 'xauth', 'openbox', 'python3', 'scrot']) {
    const found = spawnSync('sh', ['-c', `command -v ${command}`], { encoding: 'utf8' });
    if (found.status !== 0) { skipped = true; return; }
  }
  workdir = await mkdtemp(path.join(tmpdir(), 'nexus-core-skydive-live-'));
  displayName = `:${820 + (process.pid % 170)}`;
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

after(async () => {
  for (const child of [app, wm, xvfb]) await stopChild(child);
  if (workdir) await rm(workdir, { recursive: true, force: true });
});

test('real Core approvals gate a live X11 action and both systems preserve recovery evidence', async t => {
  if (skipped) return t.skip('Xvfb/xauth/openbox/scrot/Python Xlib are not installed.');
  const databaseDir = await mkdtemp(path.join(tmpdir(), 'nexus-core-skydive-db-'));
  const databasePath = path.join(databaseDir, 'skydive.sqlite');
  const harness = createSqliteControlPlaneHarness({ NEXUS_ACCESS_TOKEN: TOKEN });
  let store = new DurableStateStore({ databasePath });
  const approvalRequests = [];
  const { publicKey } = generateKeyPairSync('ed25519');
  try {
    const pairingCode = randomBytes(32).toString('base64url');
    store.addPairingCode(hashPairingCode(pairingCode), Date.now() + 60_000);
    store.pairDevice({
      codeHash: hashPairingCode(pairingCode), deviceId: DEVICE_ID,
      deviceName: 'NEXUS Core–Skydive X11 end-to-end fixture',
      publicKeyDer: publicKey.export({ format: 'der', type: 'spki' }),
    });

    const coreClient = new NexusCoreClient({
      baseUrl: 'https://nexus.core-skydive.integration', accessToken: TOKEN,
      fetchImpl: (input, init) => worker.fetch(new Request(input, init), harness.env), timeoutMs: 5_000,
    });
    const driver = new LinuxX11DesktopDriver({
      display: displayName, xAuthority,
      displayAccessCheck: async ({ ownerId, allowlist }) => ({
        granted: ownerId === OWNER_ID && allowlist.includes('Nexusfixture'),
        dedicatedDisplay: ownerId === OWNER_ID,
      }),
      commandTimeoutMs: 5_000,
    });
    let bridge = CoreSkydiveBridge.create({
      coreClient, drivers: { desktop: driver }, store, deviceId: DEVICE_ID, ownerId: OWNER_ID,
      requestApproval: async request => { approvalRequests.push(request); return true; },
    });

    const session = await bridge.openSession({
      surface: 'desktop', allowlist: ['Nexusfixture'],
      consent: { granted: true, scope: 'Dedicated authenticated Xvfb test desktop only.' },
      maxActions: 5, maxDurationMs: 60_000,
    });
    assert.equal(session.coreManaged, true);
    assert.ok(session.taskId);
    assert.equal(session.surface, 'desktop');
    assert.equal(approvalRequests[0].kind, 'computer-use-session-open');

    // A separately created session is canceled while Core's emergency stop is on.
    // The ordinary Core close operation must fail closed, but cancellation must
    // still terminate the local driver process and close its durable state.
    const cancellationSession = await bridge.openSession({
      surface: 'desktop', allowlist: ['Nexusfixture'],
      consent: { granted: true, scope: 'Dedicated authenticated Xvfb cancellation fixture only.' },
      maxActions: 2, maxDurationMs: 60_000,
    });
    const stopOn = await worker.fetch(new Request('https://nexus.core-skydive.integration/api/control/emergency-stop', {
      method: 'POST', headers: { authorization: `Bearer ${TOKEN}`, 'content-type': 'application/json' }, body: JSON.stringify({ enabled: true }),
    }), harness.env);
    assert.equal(stopOn.status, 200);
    const cancellation = await bridge.cancelSession(cancellationSession.id, 'emergency-stop cancellation test');
    assert.equal(cancellation.cancelled, true);
    assert.equal(store.getSession(cancellationSession.id, DEVICE_ID).state, 'closed');
    await assert.rejects(() => bridge.observe(cancellationSession.id), /session is cancelled/);
    const stopOff = await worker.fetch(new Request('https://nexus.core-skydive.integration/api/control/emergency-stop', {
      method: 'POST', headers: { authorization: `Bearer ${TOKEN}`, 'content-type': 'application/json' }, body: JSON.stringify({ enabled: false }),
    }), harness.env);
    assert.equal(stopOff.status, 200);

    const observation = await bridge.observe(session.id);
    assert.ok(observation.targets.length > 0);
    assert.ok(observation.targets.every(target => target.untrustedLabel === true));
    const target = observation.targets.find(item => item.role === 'window');
    assert.ok(target, 'the live X11 fixture must be exposed as a safe target descriptor');
    assert.ok(observation.checkpointSequence >= 2);

    const action = {
      idempotencyKey: 'core_skydive_live_click_0001', observationSequence: observation.sequence,
      type: 'click', targetId: target.id,
    };
    const executed = await bridge.execute(session.id, action);
    assert.equal(executed.status, 'completed');
    assert.equal(executed.evidence.driver, 'linux-x11');
    assert.equal(executed.evidence.driverVerified, true);
    assert.equal(approvalRequests.at(-1).kind, 'computer-use-action');
    assert.ok(executed.coreCheckpointSequence >= 3);

    const replay = await bridge.execute(session.id, action);
    assert.equal(replay.replayed, true, 'Core idempotency must return the committed result without a second X11 dispatch');

    const audit = await bridge.getAudit(session.taskId);
    const eventTypes = new Set(audit.events.map(event => event.eventType));
    for (const event of ['APPROVAL_VERIFIED', 'OPERATION_STARTED', 'OPERATION_COMPLETED', 'CHECKPOINT_SAVED']) assert.ok(eventTypes.has(event), `missing Core audit event ${event}`);
    const observeEvent = audit.events.find(event => event.eventType === 'OPERATION_COMPLETED' && (event.toolName === 'computer-use-observe' || event.summary?.includes('computer-use-observe') || JSON.stringify(event).includes('computer-use-observe')));
    assert.ok(observeEvent, JSON.stringify(audit.events));
    assert.equal(JSON.stringify(audit.events).includes(target.name), false, 'untrusted target labels must not be persisted into Core audit records');

    // Simulate an uncertain in-flight operation in Core. Recovery must quarantine it;
    // no second driver dispatch or automatic reconciliation is permitted.
    const recoveryObservation = await bridge.observe(session.id);
    const recoveryTarget = recoveryObservation.targets.find(item => item.id === target.id) || recoveryObservation.targets.find(item => item.role === 'window');
    assert.ok(recoveryTarget, 'a fresh post-action observation must still expose the X11 fixture');
    const uncertainAction = {
      idempotencyKey: 'core_skydive_uncertain_0002', observationSequence: recoveryObservation.sequence,
      type: 'click', targetId: recoveryTarget.id,
    };
    const uncertainProposal = await coreClient.proposeTool({
      taskId: session.taskId, toolName: 'computer-use-action',
      arguments: { sessionId: session.id, action: uncertainAction }, idempotencyKey: uncertainAction.idempotencyKey,
    });
    await coreClient.approveTool({ taskId: session.taskId, operationId: uncertainProposal.operation.operationId,
      arguments: { sessionId: session.id, action: uncertainAction }, checkpointVersion: uncertainProposal.operation.checkpointVersion });
    await coreClient.startTool({ taskId: session.taskId, operationId: uncertainProposal.operation.operationId });
    const quarantined = await coreClient.reconcileTool({ taskId: session.taskId, operationId: uncertainProposal.operation.operationId, confirmed: false });
    assert.equal(quarantined.status, 'RECOVERY_REQUIRED');

    // Force SQLite process-restart recovery while the local session is still active.
    // The old driver session is never restored
    // and a fresh driver session is required; uncertain UI operations stay quarantined.
    store.close();
    store = new DurableStateStore({ databasePath });
    const recoveredDriver = new LinuxX11DesktopDriver({
      display: displayName, xAuthority,
      displayAccessCheck: async ({ ownerId, allowlist }) => ({ granted: ownerId === OWNER_ID && allowlist.includes('Nexusfixture'), dedicatedDisplay: ownerId === OWNER_ID }),
    });
    const recoveryBridge = CoreSkydiveBridge.create({
      coreClient, drivers: { desktop: recoveredDriver }, store, deviceId: DEVICE_ID, ownerId: OWNER_ID,
      requestApproval: async () => false,
    });
    const recovered = await recoveryBridge.recoverSession({ taskId: session.taskId, sessionId: session.id });
    assert.equal(recovered.local.state, 'active');
    assert.equal(recovered.local.driverSessionRestored, false);
    assert.equal(recovered.local.actionReplayAllowed, false);
    assert.equal(recovered.driverSessionRestored, false);
    assert.equal(recovered.actionReplayAllowed, false);
    assert.ok(recovered.recoverableOperations.some(item => item.operationId === uncertainProposal.operation.operationId && item.status === 'RECOVERY_REQUIRED'));
    assert.ok(recovered.auditEventCount > 0);
    assert.equal(store.getSession(session.id, DEVICE_ID).state, 'active');
    assert.equal(recovered.local.checkpoint.state.phase, 'observation_captured');
  } finally {
    try { store.close(); } catch {}
    harness.close();
    await rm(databaseDir, { recursive: true, force: true });
  }
});
