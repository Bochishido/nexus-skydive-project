import test from 'node:test';
import assert from 'node:assert/strict';
import { ComputerUseGateway, ComputerUseError } from '../src/computer-use-gateway.mjs';

class FakeClock {
  value = 1_800_000_000_000;
  now = () => this.value;
  advance(ms) { this.value += ms; }
}

class FakeDriver {
  constructor({ surface = 'browser', context = 'https://example.test', now = () => Date.now() } = {}) {
    this.surface = surface;
    this.context = context;
    this.now = now;
    this.sequence = 1;
    this.calls = [];
    this.closed = [];
    this.targets = [
      { id: 'search-input', kind: 'element', role: 'textbox', name: 'Search', sensitive: false },
      { id: 'safe-button', kind: 'element', role: 'button', name: 'Open panel', sensitive: false },
      { id: 'send-button', kind: 'element', role: 'button', name: 'Send message', consequence: 'send' },
      { id: 'submit-button', kind: 'element', role: 'button', name: 'Continue', consequence: 'form_submission' },
      { id: 'password-field', kind: 'element', role: 'textbox', name: 'Password', sensitive: true },
    ];
  }
  async openSession(input) { this.calls.push(['open', input.sessionId]); }
  async closeSession(input) { this.closed.push(input); }
  async getContext() { return this.surface === 'browser' ? { origin: this.context } : { appId: this.context }; }
  async observe() {
    return {
      sequence: this.sequence,
      observedAt: this.now(),
      origin: this.surface === 'browser' ? this.context : undefined,
      appId: this.surface === 'browser' ? undefined : this.context,
      width: 1080,
      height: 2400,
      targets: this.targets,
      hasUntrustedContent: true,
      screenshotBytes: Buffer.from('do-not-log'),
    };
  }
  async execute(input) {
    this.calls.push(['execute', input.action.type, input.action.idempotencyKey, input.action.text]);
    this.sequence += 1;
    return { status: 'completed', evidence: { driver: 'fake', verified: true } };
  }
}

function setup({ surface = 'browser', context, policy, authorizeApproval, approvalAuthorizationTimeoutMs, maxActions = 40, maxDurationMs = 300_000 } = {}) {
  const clock = new FakeClock();
  const defaultContext = surface === 'browser' ? 'https://example.test' : 'com.example.app';
  const driver = new FakeDriver({ surface, context: context ?? defaultContext, now: clock.now });
  let ids = 0;
  const gateway = new ComputerUseGateway({ drivers: { [surface]: driver }, now: clock.now, id: () => `id-${++ids}-abcdefgh`, policy: policy ?? (() => 'allow'), verifyConsent: () => true, authorizeApproval: authorizeApproval ?? (({ approverId, ownerId }) => approverId === ownerId), ...(approvalAuthorizationTimeoutMs === undefined ? {} : { approvalAuthorizationTimeoutMs }) });
  const allowlist = surface === 'browser' ? ['https://example.test'] : ['com.example.app'];
  const consent = { granted: true, scope: 'user-visible session with observe and action permissions' };
  const start = () => gateway.createSession({ surface, allowlist, consent, ownerId: 'user-1', maxActions, maxDurationMs });
  const proposal = (changes = {}) => ({ idempotencyKey: 'action-0001', observationSequence: 1, type: surface === 'android' ? 'tap' : 'click', targetId: 'safe-button', ...changes });
  return { clock, driver, gateway, start, proposal, allowlist, consent };
}

async function expectCode(promise, code) {
  await assert.rejects(promise, (error) => error instanceof ComputerUseError && error.code === code);
}

test('fails closed when no NEXUS policy callback is supplied', async () => {
  const clock = new FakeClock();
  const driver = new FakeDriver({ now: clock.now });
  let ids = 0;
  const gateway = new ComputerUseGateway({ drivers: { browser: driver }, now: clock.now, id: () => `id-${++ids}-abcdefgh`, verifyConsent: () => true });
  const session = await gateway.createSession({ surface: 'browser', allowlist: ['https://example.test'], consent: { granted: true, scope: 'user-visible session' }, ownerId: 'user-1' });
  const action = { idempotencyKey: 'action-0001', observationSequence: 1, type: 'click', targetId: 'safe-button' };
  await expectCode(gateway.execute(session.id, action), 'POLICY_DENIED');
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 0);
});

test('requires explicit consent before creating a session', async () => {
  const { gateway, driver } = setup();
  await expectCode(gateway.createSession({ surface: 'browser', allowlist: ['https://example.test'], ownerId: 'user-1', consent: { granted: false, scope: 'test scope' } }), 'CONSENT_REQUIRED');
  assert.equal(driver.calls.length, 0);
});

test('does not trust a caller-created consent object without a NEXUS verifier', async () => {
  const unverified = new ComputerUseGateway({
    drivers: { browser: new FakeDriver() },
    now: () => 1_800_000_000_000,
  });
  await expectCode(unverified.createSession({
    surface: 'browser',
    allowlist: ['https://example.test'],
    consent: { granted: true, scope: 'caller says it is approved' },
    ownerId: 'user-1',
  }), 'CONSENT_NOT_AUTHENTICATED');
});

test('rejects browser allowlists that are not exact HTTPS origins', async () => {
  const { gateway } = setup();
  await expectCode(gateway.createSession({ surface: 'browser', allowlist: ['http://example.test'], ownerId: 'user-1', consent: { granted: true, scope: 'user session' } }), 'INVALID_SCOPE');
});

test('opens a consented browser session and exposes a redacted observation', async () => {
  const { start } = setup();
  const session = await start();
  assert.equal(session.state, 'ACTIVE');
  assert.equal(session.observationSequence, 1);
});

test('blocks a foreground context outside the allowlist', async () => {
  const { start } = setup({ context: 'https://evil.test' });
  await expectCode(start(), 'OUT_OF_SCOPE');
});

test('rechecks the live origin immediately before dispatch', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  driver.context = 'https://evil.test';
  const result = await gateway.execute(session.id, proposal());
  assert.equal(result.status, 'failed');
  assert.equal(result.errorCode, 'OUT_OF_SCOPE');
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 0);
});

test('fails closed when the driver cannot report the current context', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  driver.getContext = async () => undefined;
  const result = await gateway.execute(session.id, proposal());
  assert.equal(result.status, 'failed');
  assert.equal(result.errorCode, 'OUT_OF_SCOPE');
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 0);
});

test('rejects a missing or stale observation sequence', async () => {
  const { gateway, start, proposal } = setup();
  const session = await start();
  await expectCode(gateway.execute(session.id, proposal({ observationSequence: 0 })), 'INVALID_ACTION');
  await expectCode(gateway.execute(session.id, proposal({ observationSequence: 2 })), 'STALE_OBSERVATION');
});

test('rejects an action target not present in latest observation', async () => {
  const { gateway, start, proposal } = setup();
  const session = await start();
  await expectCode(gateway.execute(session.id, proposal({ targetId: 'made-up-target' })), 'UNKNOWN_TARGET');
});

test('rejects observations older than the configured freshness window', async () => {
  const { gateway, clock, driver, start, proposal } = setup();
  const session = await start();
  clock.advance(5_001);
  await expectCode(gateway.execute(session.id, proposal()), 'STALE_OBSERVATION');
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 0);
});

test('new observation invalidates old proposals', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  driver.sequence = 2;
  await gateway.observe(session.id);
  await expectCode(gateway.execute(session.id, proposal()), 'STALE_OBSERVATION');
});

test('a stale observation cannot replace the existing target index', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  driver.targets = [{ id: 'different-target', role: 'button', name: 'Different' }];
  await expectCode(gateway.observe(session.id), 'STALE_OBSERVATION');
  const result = await gateway.execute(session.id, proposal());
  assert.equal(result.status, 'completed');
});

test('rejects unsupported action types and additional model fields', async () => {
  const { gateway, start, proposal } = setup();
  const session = await start();
  await expectCode(gateway.execute(session.id, proposal({ type: 'shell' })), 'ACTION_NOT_ALLOWED');
  await expectCode(gateway.execute(session.id, proposal({ risk: 'low' })), 'INVALID_ACTION');
  await expectCode(gateway.execute(session.id, proposal({ text: 'unexpected-field-on-click' })), 'INVALID_ACTION');
});

test('executes a normal action once and verifies using a fresh observation', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  const result = await gateway.execute(session.id, proposal());
  assert.equal(result.status, 'completed');
  assert.equal(result.observationSequence, 2);
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 1);
});

test('prevents a duplicate idempotency key from repeating a completed action', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  const action = proposal();
  const first = await gateway.execute(session.id, action);
  const second = await gateway.execute(session.id, action);
  assert.equal(first.status, 'completed');
  assert.deepEqual(second, first);
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 1);
});

test('rejects reuse of an idempotency key with a different action', async () => {
  const { gateway, start, proposal } = setup();
  const session = await start();
  const action = proposal();
  await gateway.execute(session.id, action);
  await expectCode(gateway.execute(session.id, proposal({ targetId: 'search-input' })), 'IDEMPOTENCY_CONFLICT');
});

test('requires exact-action approval for send-like controls', async () => {
  const { gateway, start, proposal } = setup();
  const session = await start();
  const action = proposal({ targetId: 'send-button' });
  const assessment = gateway.inspectAction(session.id, action);
  assert.equal(assessment.requiresApproval, true);
  await expectCode(gateway.execute(session.id, action), 'APPROVAL_REQUIRED');
});


test('requires exact-action approval for form submission controls even when their label looks harmless', async () => {
  const { gateway, start, proposal } = setup();
  const session = await start();
  const action = proposal({ targetId: 'submit-button' });
  assert.equal(gateway.inspectAction(session.id, action).requiresApproval, true);
  await expectCode(gateway.execute(session.id, action), 'APPROVAL_REQUIRED');
});

test('requires exact-action approval for Enter, Delete and Space keyboard activation', async () => {
  const { gateway, start } = setup();
  const session = await start();
  for (const key of ['ENTER', 'DELETE', 'SPACE']) {
    const action = { idempotencyKey: `key-${key.toLowerCase()}-0001`, observationSequence: 1, type: 'keypress', key };
    assert.equal(gateway.inspectAction(session.id, action).requiresApproval, true, `${key} must require approval`);
    await expectCode(gateway.execute(session.id, action), 'APPROVAL_REQUIRED');
  }
});

test('approval is separate from execution and is bound to exact action hash', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  const action = proposal({ targetId: 'send-button' });
  const ticket = await gateway.approveAction(session.id, action, { approverId: 'user-1' });
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 0);
  const result = await gateway.execute(session.id, action, { approvalTicketId: ticket.id });
  assert.equal(result.status, 'completed');
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 1);
});

test('does not trust an approver ID without the NEXUS approval verifier', async () => {
  const clock = new FakeClock();
  const driver = new FakeDriver({ now: clock.now });
  let ids = 0;
  const gateway = new ComputerUseGateway({
    drivers: { browser: driver },
    now: clock.now,
    id: () => `id-${++ids}-abcdefgh`,
    policy: () => 'allow',
    verifyConsent: () => true,
    authorizeApproval: () => false,
  });
  const session = await gateway.createSession({
    surface: 'browser', allowlist: ['https://example.test'],
    consent: { granted: true, scope: 'user-visible session' }, ownerId: 'user-1',
  });
  const action = { idempotencyKey: 'action-0001', observationSequence: 1, type: 'click', targetId: 'send-button' };
  await expectCode(gateway.approveAction(session.id, action, { approverId: 'user-1' }), 'APPROVER_NOT_AUTHENTICATED');
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 0);
});

test('does not issue an approval ticket when the session is cancelled during external approval authentication', async () => {
  let resolveAuthorization;
  const authorization = new Promise((resolve) => { resolveAuthorization = resolve; });
  let approvalSignal;
  const { gateway, start, proposal } = setup({ authorizeApproval: ({ signal }) => { approvalSignal = signal; return authorization; } });
  const session = await start();
  const pending = gateway.approveAction(session.id, proposal({ targetId: 'send-button' }), { approverId: 'user-1' });
  await new Promise((resolve) => setImmediate(resolve));
  await gateway.cancelSession(session.id, { actor: 'user_takeover', reason: 'physical_input_detected' });
  assert.equal(approvalSignal.aborted, true);
  resolveAuthorization(true);
  await expectCode(pending, 'SESSION_NOT_ACTIVE');
  assert.equal(gateway.getAuditLog().some((item) => item.type === 'approval_granted'), false);
});

test('times out a hung approval verifier, aborts it and does not issue an approval ticket', async () => {
  let approvalSignal;
  const { gateway, start, proposal } = setup({
    approvalAuthorizationTimeoutMs: 100,
    authorizeApproval: ({ signal }) => { approvalSignal = signal; return new Promise(() => {}); },
  });
  const session = await start();
  await expectCode(gateway.approveAction(session.id, proposal({ targetId: 'send-button' }), { approverId: 'user-1' }), 'APPROVAL_AUTH_TIMEOUT');
  assert.equal(approvalSignal.aborted, true);
  assert.equal(gateway.getAuditLog().some((item) => item.type === 'approval_granted'), false);
  await gateway.cancelSession(session.id, { actor: 'test', reason: 'cleanup' });
});

test('rechecks the live NEXUS policy after approval authentication completes', async () => {
  let policyCalls = 0;
  let resolveAuthorization;
  const authorization = new Promise((resolve) => { resolveAuthorization = resolve; });
  const { gateway, start, proposal } = setup({
    policy: () => (++policyCalls === 1 ? 'allow' : 'deny'),
    authorizeApproval: () => authorization,
  });
  const session = await start();
  const pending = gateway.approveAction(session.id, proposal({ targetId: 'send-button' }), { approverId: 'user-1' });
  await new Promise((resolve) => setImmediate(resolve));
  resolveAuthorization(true);
  await expectCode(pending, 'POLICY_DENIED');
  assert.equal(gateway.getAuditLog().some((item) => item.type === 'approval_granted'), false);
});

test('does not issue an approval ticket for an observation invalidated while authentication is pending', async () => {
  let resolveAuthorization;
  const authorization = new Promise((resolve) => { resolveAuthorization = resolve; });
  const { gateway, driver, start, proposal } = setup({ authorizeApproval: () => authorization });
  const session = await start();
  const pending = gateway.approveAction(session.id, proposal({ targetId: 'send-button' }), { approverId: 'user-1' });
  await new Promise((resolve) => setImmediate(resolve));
  driver.sequence = 2;
  await gateway.observe(session.id);
  resolveAuthorization(true);
  await expectCode(pending, 'STALE_OBSERVATION');
  assert.equal(gateway.getAuditLog().some((item) => item.type === 'approval_granted'), false);
});

test('approval cannot be reused after an uncertain dispatch', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  const action = proposal({ targetId: 'send-button' });
  const ticket = await gateway.approveAction(session.id, action, { approverId: 'user-1' });
  driver.execute = async () => { throw new Error('driver lost acknowledgement after dispatch began'); };
  const first = await gateway.execute(session.id, action, { approvalTicketId: ticket.id });
  assert.equal(first.status, 'recovery_required');
  await expectCode(gateway.execute(session.id, { ...action, idempotencyKey: 'action-0002' }, { approvalTicketId: ticket.id }), 'APPROVAL_REPLAY_BLOCKED');
});

test('approval tickets expire before execution', async () => {
  const { gateway, clock, start, proposal } = setup();
  const session = await start();
  const action = proposal({ targetId: 'send-button' });
  const ticket = await gateway.approveAction(session.id, action, { approverId: 'user-1', ttlMs: 1_000 });
  clock.advance(1_001);
  await expectCode(gateway.execute(session.id, action, { approvalTicketId: ticket.id }), 'APPROVAL_EXPIRED');
});

test('approval cannot be transferred to a modified action', async () => {
  const { gateway, start, proposal } = setup();
  const session = await start();
  const action = proposal({ targetId: 'send-button' });
  const ticket = await gateway.approveAction(session.id, action, { approverId: 'user-1' });
  await expectCode(gateway.execute(session.id, proposal({ targetId: 'send-button', text: 'different payload', type: 'type' }), { approvalTicketId: ticket.id }), 'APPROVAL_MISMATCH');
});

test('sensitive text entry is refused and never reaches the audit log', async () => {
  const { gateway, start } = setup();
  const session = await start();
  const action = { idempotencyKey: 'password-0001', observationSequence: 1, type: 'type', targetId: 'password-field', text: 'example-not-a-real-secret' };
  await expectCode(Promise.resolve().then(() => gateway.inspectAction(session.id, action)), 'USER_INPUT_REQUIRED');
  await expectCode(gateway.execute(session.id, action), 'USER_INPUT_REQUIRED');
  const serializedAudit = JSON.stringify(gateway.getAuditLog());
  assert.equal(serializedAudit.includes(action.text), false);
});

test('navigation is limited to allowlisted HTTPS origins', async () => {
  const { gateway, start } = setup();
  const session = await start();
  await expectCode(gateway.execute(session.id, { idempotencyKey: 'navigate-0001', observationSequence: 1, type: 'navigate', url: 'https://evil.test' }), 'OUT_OF_SCOPE');
});

test('app launch is limited to explicitly allowlisted Android package names', async () => {
  const { gateway, start } = setup({ surface: 'android' });
  const session = await start();
  await expectCode(gateway.execute(session.id, { idempotencyKey: 'launch-0001', observationSequence: 1, type: 'launch_app', packageName: 'com.other.app' }), 'OUT_OF_SCOPE');
});

test('rejects credentials and unsafe protocols in navigation', async () => {
  const { gateway, start } = setup();
  const session = await start();
  await expectCode(gateway.execute(session.id, { idempotencyKey: 'navigate-0001', observationSequence: 1, type: 'navigate', url: 'https://user:pass@example.test' }), 'NAVIGATION_BLOCKED');
  await expectCode(gateway.execute(session.id, { idempotencyKey: 'navigate-0002', observationSequence: 1, type: 'navigate', url: 'javascript:alert(1)' }), 'NAVIGATION_BLOCKED');
});

test('applies action budget before driver execution', async () => {
  const { gateway, driver, start, proposal } = setup({ maxActions: 1 });
  const session = await start();
  await gateway.execute(session.id, proposal());
  await expectCode(gateway.execute(session.id, proposal({ idempotencyKey: 'action-0002', observationSequence: 2 })), 'ACTION_BUDGET_EXCEEDED');
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 1);
});

test('expired session aborts work and tears down its driver', async () => {
  const { gateway, clock, driver, start, proposal } = setup({ maxDurationMs: 1_000 });
  const session = await start();
  clock.advance(1_001);
  await expectCode(gateway.execute(session.id, proposal()), 'SESSION_EXPIRED');
  await new Promise((resolve) => setImmediate(resolve));
  assert.equal(driver.closed.some((entry) => entry.reason === 'session_expired'), true);
});

test('user takeover aborts the session and blocks new actions', async () => {
  const { gateway, start, proposal } = setup();
  const session = await start();
  const takenOver = await gateway.cancelSession(session.id, { actor: 'user_takeover', reason: 'physical_input_detected' });
  assert.equal(takenOver.state, 'TAKEN_OVER');
  await expectCode(gateway.execute(session.id, proposal()), 'SESSION_NOT_ACTIVE');
});

test('takeover during dispatch prevents post-action automation and marks outcome uncertain', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  let release;
  const waiting = new Promise((resolve) => { release = resolve; });
  driver.execute = async () => { await waiting; return { status: 'completed' }; };
  const running = gateway.execute(session.id, proposal());
  await new Promise((resolve) => setImmediate(resolve));
  await gateway.cancelSession(session.id, { actor: 'user_takeover', reason: 'physical_touch' });
  release();
  const result = await running;
  assert.equal(result.status, 'recovery_required');
  assert.equal(gateway.getAuditLog().some((item) => item.type === 'user_takeover'), true);
});

test('driver uncertainty after dispatch enters recovery_required and is not retried', async () => {
  const clock = new FakeClock();
  let ids = 0;
  const driver = new FakeDriver({ now: clock.now });
  driver.observe = async function () {
    if (this.sequence > 1) throw new Error('post-action observation unavailable');
    return { sequence: this.sequence, observedAt: this.now(), origin: this.context, targets: this.targets };
  };
  const gateway = new ComputerUseGateway({ drivers: { browser: driver }, now: clock.now, id: () => `id-${++ids}-abcdefgh`, policy: () => 'allow', verifyConsent: () => true });
  const session = await gateway.createSession({ surface: 'browser', allowlist: ['https://example.test'], consent: { granted: true, scope: 'user-visible test session' }, ownerId: 'user-1' });
  const action = { idempotencyKey: 'uncertain-0001', observationSequence: 1, type: 'click', targetId: 'safe-button' };
  const first = await gateway.execute(session.id, action);
  const second = await gateway.execute(session.id, action);
  assert.equal(first.status, 'recovery_required');
  assert.deepEqual(second, first);
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 1);
});

test('audit log records action hashes and no typed text or screenshot bytes', async () => {
  const { gateway, driver, start } = setup();
  const session = await start();
  const secretLikeText = 'do-not-persist-this-text';
  await gateway.execute(session.id, { idempotencyKey: 'typing-0001', observationSequence: 1, type: 'type', targetId: 'search-input', text: secretLikeText });
  const audit = JSON.stringify(gateway.getAuditLog());
  assert.equal(audit.includes(secretLikeText), false);
  assert.equal(audit.includes('do-not-log'), false);
  assert.ok(audit.includes('actionHash'));
});

test('policy can deny an otherwise low-impact action', async () => {
  const { start, proposal, gateway: unused } = setup({ policy: () => 'deny' });
  const session = await start();
  await expectCode(unused.execute(session.id, proposal()), 'POLICY_DENIED');
});

test('concurrent identical requests coalesce into one driver dispatch', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  let release;
  const waiting = new Promise((resolve) => { release = resolve; });
  const original = driver.execute.bind(driver);
  driver.execute = async (input) => { await waiting; return original(input); };
  const action = proposal();
  const first = gateway.execute(session.id, action);
  const second = gateway.execute(session.id, action);
  release();
  const [a, b] = await Promise.all([first, second]);
  assert.equal(a.status, 'completed');
  assert.deepEqual(b, a);
  assert.equal(driver.calls.filter((call) => call[0] === 'execute').length, 1);
});

test('concurrent actions are serialized by a per-session busy guard', async () => {
  const { gateway, driver, start, proposal } = setup();
  const session = await start();
  let release;
  const waiting = new Promise((resolve) => { release = resolve; });
  const original = driver.execute.bind(driver);
  driver.execute = async (input) => { await waiting; return original(input); };
  const first = gateway.execute(session.id, proposal());
  await new Promise((resolve) => setImmediate(resolve));
  await expectCode(gateway.execute(session.id, proposal({ idempotencyKey: 'action-0002' })), 'SESSION_BUSY');
  release();
  assert.equal((await first).status, 'completed');
});


test('captures a bounded ephemeral screenshot through the consented gateway and records metadata only', async () => {
  const { gateway, driver, start } = setup({ surface: 'desktop' });
  const screenshotBytes = Buffer.alloc(24);
  Buffer.from('89504e470d0a1a0a', 'hex').copy(screenshotBytes, 0);
  screenshotBytes.writeUInt32BE(640, 16);
  screenshotBytes.writeUInt32BE(480, 20);
  driver.captureScreenshot = async () => ({ mimeType: 'image/png', width: 640, height: 480, bytes: screenshotBytes });
  const session = await start();
  const screenshot = await gateway.captureScreenshot(session.id);
  assert.equal(screenshot.mimeType, 'image/png');
  assert.equal(screenshot.width, 640);
  assert.equal(screenshot.height, 480);
  assert.notEqual(screenshot.bytes, screenshotBytes, 'gateway copies the driver-owned buffer');
  const audit = gateway.getAuditLog().filter((event) => event.type === 'screenshot_captured');
  assert.equal(audit.length, 1);
  assert.equal(audit[0].byteLength, 24);
  assert.equal(Object.hasOwn(audit[0], 'bytes'), false);
});

test('rejects screenshot capture when the foreground context changes during capture', async () => {
  const { gateway, driver, start } = setup({ surface: 'desktop' });
  driver.captureScreenshot = async () => {
    driver.context = 'com.attacker.application';
    const bytes = Buffer.alloc(24);
    Buffer.from('89504e470d0a1a0a', 'hex').copy(bytes, 0);
    bytes.writeUInt32BE(1, 16);
    bytes.writeUInt32BE(1, 20);
    return { mimeType: 'image/png', width: 1, height: 1, bytes };
  };
  const session = await start();
  await expectCode(gateway.captureScreenshot(session.id), 'OUT_OF_SCOPE');
  assert.equal(gateway.getAuditLog().some((event) => event.type === 'screenshot_captured'), false);
});
