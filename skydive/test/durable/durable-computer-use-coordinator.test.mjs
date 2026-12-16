import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { generateKeyPairSync } from 'node:crypto';
import { ComputerUseGateway } from '../../src/computer-use-gateway.mjs';
import { DurableStateStore, hashPairingCode } from '../../src/durable/durable-state-store.mjs';
import { DurableComputerUseCoordinator } from '../../src/durable/durable-computer-use-coordinator.mjs';

class Clock {
  value = 1_800_000_000_000;
  now = () => this.value;
}

class DesktopDriver {
  sequence = 0;
  calls = [];
  context = 'com.example.editor';
  beforeExecute = undefined;

  async openSession({ sessionId }) { this.calls.push(['open', sessionId]); }
  async getContext() { return { appId: this.context }; }
  async observe() {
    this.sequence += 1;
    return {
      sequence: this.sequence,
      observedAt: 1_800_000_000_000,
      appId: this.context,
      width: 1280,
      height: 800,
      targets: [{ id: `button-${this.sequence}`, kind: 'element', role: 'button', name: 'Safe control' }],
      hasUntrustedContent: true,
    };
  }
  async execute({ action }) {
    this.calls.push(['execute', action.type, action.idempotencyKey]);
    if (this.beforeExecute) await this.beforeExecute();
    return { status: 'completed', evidence: { driver: 'desktop-fixture', verified: true, stateChanged: true } };
  }
  async closeSession({ sessionId }) { this.calls.push(['close', sessionId]); }
}

function setup(t, { driver = new DesktopDriver() } = {}) {
  const clock = new Clock();
  const directory = mkdtempSync(path.join(tmpdir(), 'nexus-coordinator-test-'));
  const databasePath = path.join(directory, 'coordinator.sqlite');
  let store = new DurableStateStore({ databasePath, now: clock.now });
  const { publicKey } = generateKeyPairSync('ed25519');
  const deviceId = 'coordinator-device-01';
  const pairingCode = 'coordinator-test-pairing-code-with-sufficient-entropy';
  store.addPairingCode(hashPairingCode(pairingCode), clock.now() + 60_000);
  store.pairDevice({ codeHash: hashPairingCode(pairingCode), deviceId, deviceName: 'Coordinator test', publicKeyDer: publicKey.export({ format: 'der', type: 'spki' }) });
  const gateway = new ComputerUseGateway({
    drivers: { desktop: driver },
    now: clock.now,
    policy: () => 'allow',
    verifyConsent: () => true,
    authorizeApproval: ({ approverId, ownerId }) => approverId === ownerId,
  });
  const coordinator = new DurableComputerUseCoordinator({ gateway, store, deviceId, now: clock.now });
  t.after(() => {
    try { store?.close(); } catch { /* already closed */ }
    rmSync(directory, { recursive: true, force: true });
  });
  return {
    clock,
    driver,
    gateway,
    coordinator,
    deviceId,
    get store() { return store; },
    closeStore() { store?.close(); store = undefined; },
    reopenStore() { store = new DurableStateStore({ databasePath, now: clock.now }); return store; },
    start: () => coordinator.createSession({
      surface: 'desktop',
      allowlist: ['com.example.editor'],
      consent: { granted: true, scope: 'operator approved desktop control for the selected application' },
      ownerId: 'owner-01',
      maxDurationMs: 300_000,
    }),
  };
}

function action(session, { key = 'durable-action-0001', observationSequence = 1, targetId = 'button-1' } = {}) {
  return { idempotencyKey: key, observationSequence, type: 'click', targetId };
}

async function expectCode(promise, code) {
  await assert.rejects(promise, (error) => error?.code === code);
}

async function executeApproved(f, session, proposal) {
  const ticket = await f.gateway.approveAction(session.id, proposal, { approverId: 'owner-01' });
  return f.coordinator.execute(session.id, proposal, { approvalTicketId: ticket.id });
}

test('commits gateway dispatch and verified completion at the real driver boundary', async (t) => {
  const f = setup(t);
  const session = await f.start();
  assert.equal(session.durable, true);
  const initial = f.store.readLatestCheckpoint({ sessionId: session.id, deviceId: f.deviceId });
  assert.equal(initial.sequence, 1);
  assert.equal(initial.state.phase, 'session_opened');

  const observation = await f.coordinator.observe(session.id);
  assert.equal(observation.sequence, 2);
  assert.equal(observation.durableCheckpointSequence, 2);
  const proposal = action(session, { observationSequence: observation.sequence, targetId: 'button-2' });
  const result = await executeApproved(f, session, proposal);
  assert.equal(result.status, 'completed');
  assert.equal(f.driver.calls.filter((call) => call[0] === 'execute').length, 1);

  const replay = await f.coordinator.execute(session.id, proposal);
  assert.deepEqual(replay, result);
  assert.equal(f.driver.calls.filter((call) => call[0] === 'execute').length, 1);
  const checkpoint = f.store.readLatestCheckpoint({ sessionId: session.id, deviceId: f.deviceId });
  assert.equal(checkpoint.sequence, 3);
  assert.equal(checkpoint.state.phase, 'action_result_observed');
  const recovery = f.coordinator.getRecoveryState(session.id);
  assert.equal(recovery.actions.length, 0);
});

test('persists pre-dispatch failure without calling the driver', async (t) => {
  const driver = new DesktopDriver();
  driver.getContext = async () => { throw new Error('context unavailable'); };
  const f = setup(t, { driver });
  const session = await f.start();
  const proposal = action(session);
  const result = await executeApproved(f, session, proposal);
  assert.equal(result.status, 'failed');
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 0);
  const replay = await f.coordinator.execute(session.id, proposal);
  assert.deepEqual(replay, result);
});

test('marks uncertain driver failures for reviewed recovery and prevents duplicate dispatch', async (t) => {
  const driver = new DesktopDriver();
  driver.beforeExecute = async () => { throw new Error('lost driver acknowledgement'); };
  const f = setup(t, { driver });
  const session = await f.start();
  const proposal = action(session);
  const result = await executeApproved(f, session, proposal);
  assert.equal(result.status, 'recovery_required');
  const recovery = f.coordinator.getRecoveryState(session.id);
  assert.equal(recovery.actions[0].state, 'recovery_required');
  await expectCode(f.coordinator.execute(session.id, proposal), 'ACTION_RECOVERY_REQUIRED');
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 1);
});

test('distinguishes durable-state recovery from driver-process restoration', async (t) => {
  const f = setup(t);
  const session = await f.start();
  await f.coordinator.observe(session.id);
  f.closeStore();
  const recoveredStore = f.reopenStore();
  const restartedGateway = new ComputerUseGateway({ drivers: { desktop: new DesktopDriver() }, now: f.clock.now, policy: () => 'allow', verifyConsent: () => true });
  const restartedCoordinator = new DurableComputerUseCoordinator({ gateway: restartedGateway, store: recoveredStore, deviceId: f.deviceId, now: f.clock.now });
  const recovery = restartedCoordinator.recoverDurableState(session.id);
  assert.equal(recovery.state, 'active');
  assert.equal(recovery.driverSessionRestored, false);
  assert.equal(recovery.actionReplayAllowed, false);
  assert.match(recovery.nextStep, /fresh consented driver session/);
});

test('requires durable transition registration before the first gateway session', async (t) => {
  const driver = new DesktopDriver();
  const clock = new Clock();
  const gateway = new ComputerUseGateway({ drivers: { desktop: driver }, now: clock.now, verifyConsent: () => true, policy: () => 'allow' });
  await gateway.createSession({ surface: 'desktop', allowlist: ['com.example.editor'], consent: { granted: true, scope: 'explicit desktop session' }, ownerId: 'owner-01' });
  assert.throws(() => gateway.setActionTransitionHandler(() => {}), (error) => error.code === 'DURABLE_HANDLER_LOCKED');
});
