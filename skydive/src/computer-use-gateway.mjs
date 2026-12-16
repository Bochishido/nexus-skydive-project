import { createHmac, randomBytes, randomUUID } from 'node:crypto';

const SURFACES = new Set(['browser', 'android', 'desktop']);
const ACTIONS_BY_SURFACE = Object.freeze({
  browser: new Set(['click', 'type', 'keypress', 'scroll', 'navigate', 'back']),
  android: new Set(['tap', 'type', 'keypress', 'scroll', 'back', 'home', 'launch_app']),
  desktop: new Set(['click', 'type', 'keypress', 'scroll', 'back']),
});
const CONSEQUENCE_WORDS = /\b(send|submit|publish|delete|remove|purchase|buy|pay|payment|transfer|share|grant|permission|security|account|confirm|checkout|order)\b/i;
const MAX_SCREENSHOT_BYTES = 32 * 1024 * 1024;
const MAX_SCREENSHOTS_PER_SESSION = 20;
const ALLOWED_KEYS = new Set([
  'ENTER', 'TAB', 'ESC', 'ESCAPE', 'BACKSPACE', 'DELETE', 'SPACE',
  'ARROWUP', 'ARROWDOWN', 'ARROWLEFT', 'ARROWRIGHT',
  'HOME', 'END', 'PAGEUP', 'PAGEDOWN',
]);
const DEFAULTS = Object.freeze({
  maxActions: 40,
  maxDurationMs: 5 * 60_000,
  approvalTtlMs: 60_000,
  approvalAuthorizationTimeoutMs: 15_000,
  maxTextLength: 2_000,
  maxScrollDelta: 1_200,
  maxObservationAgeMs: 5_000,
});

export class ComputerUseError extends Error {
  constructor(code, message, details = undefined) {
    super(message);
    this.name = 'ComputerUseError';
    this.code = code;
    if (details !== undefined) this.details = details;
  }
}

function fail(code, message, details) {
  throw new ComputerUseError(code, message, details);
}

function isRecord(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function assertRecord(value, code, message) {
  if (!isRecord(value)) fail(code, message);
}

function assertNoExtraKeys(value, allowed, code = 'INVALID_ARGUMENT') {
  const extras = Object.keys(value).filter((key) => !allowed.has(key));
  if (extras.length) fail(code, `Unexpected field(s): ${extras.join(', ')}`);
}

function stableStringify(value) {
  if (value === null || typeof value === 'string' || typeof value === 'boolean') return JSON.stringify(value);
  if (typeof value === 'number') {
    if (!Number.isFinite(value)) fail('INVALID_ARGUMENT', 'Numbers must be finite.');
    return JSON.stringify(value);
  }
  if (Array.isArray(value)) return `[${value.map(stableStringify).join(',')}]`;
  if (!isRecord(value)) fail('INVALID_ARGUMENT', 'Only JSON-compatible values are accepted.');
  const keys = Object.keys(value).sort();
  return `{${keys.map((key) => `${JSON.stringify(key)}:${stableStringify(value[key])}`).join(',')}}`;
}

function actionHashForSession(session, action) {
  return createHmac('sha256', session.hashKey).update(stableStringify(action)).digest('hex');
}

function safeDriverEvidence(value) {
  const evidence = { verifiedBy: 'post_action_observation' };
  if (!isRecord(value)) return Object.freeze(evidence);
  if (typeof value.driver === 'string' && /^[A-Za-z0-9._-]{1,64}$/.test(value.driver)) evidence.driver = value.driver;
  if (typeof value.verified === 'boolean') evidence.driverVerified = value.verified;
  if (typeof value.stateChanged === 'boolean') evidence.stateChanged = value.stateChanged;
  return Object.freeze(evidence);
}

function normalizeAllowlist(surface, allowlist) {
  if (!Array.isArray(allowlist) || allowlist.length === 0 || allowlist.length > 50) {
    fail('INVALID_SCOPE', 'Provide between 1 and 50 explicit allowed origins or app identifiers.');
  }
  const normalized = [...new Set(allowlist.map((item) => {
    if (typeof item !== 'string' || item.trim().length === 0 || item.length > 300) {
      fail('INVALID_SCOPE', 'Every allowlist entry must be a non-empty string of at most 300 characters.');
    }
    if (surface === 'browser') {
      let url;
      try { url = new URL(item); } catch { fail('INVALID_SCOPE', `Browser allowlist entry must be an https origin: ${item}`); }
      if (url.protocol !== 'https:' || url.origin !== item || url.username || url.password || url.pathname !== '/' || url.search || url.hash) {
        fail('INVALID_SCOPE', `Browser allowlist entries must be exact https origins: ${item}`);
      }
      return url.origin;
    }
    if (!/^[A-Za-z0-9._:-]{2,300}$/.test(item)) fail('INVALID_SCOPE', 'App identifiers contain unsupported characters.');
    return item;
  }))];
  return normalized;
}

function publicObservation(raw, surface, allowedTargets) {
  assertRecord(raw, 'DRIVER_PROTOCOL_ERROR', 'Driver observation must be an object.');
  if (!Number.isSafeInteger(raw.sequence) || raw.sequence < 1) fail('DRIVER_PROTOCOL_ERROR', 'Observation sequence must be a positive safe integer.');
  if (!Number.isFinite(raw.observedAt) || raw.observedAt <= 0) fail('DRIVER_PROTOCOL_ERROR', 'Observation timestamp is invalid.');
  if (!Array.isArray(raw.targets) || raw.targets.length > 500) fail('DRIVER_PROTOCOL_ERROR', 'Observation targets must be an array with at most 500 entries.');
  const targets = raw.targets.map((target) => {
    assertRecord(target, 'DRIVER_PROTOCOL_ERROR', 'Target must be an object.');
    if (typeof target.id !== 'string' || !/^[A-Za-z0-9._:-]{1,160}$/.test(target.id)) fail('DRIVER_PROTOCOL_ERROR', 'Target ID is invalid.');
    if (allowedTargets.has(target.id)) fail('DRIVER_PROTOCOL_ERROR', 'Observation contains duplicate target IDs.');
    const descriptor = {
      id: target.id,
      kind: target.kind === 'point' ? 'point' : 'element',
      role: typeof target.role === 'string' ? target.role.slice(0, 80) : '',
      name: typeof target.name === 'string' ? target.name.slice(0, 240) : '',
      sensitive: target.sensitive === true,
      consequence: typeof target.consequence === 'string' ? target.consequence.slice(0, 80) : '',
      untrustedLabel: true,
    };
    allowedTargets.set(descriptor.id, descriptor);
    return descriptor;
  });
  const context = surface === 'browser' ? raw.origin : raw.appId;
  if (typeof context !== 'string' || context.length === 0 || context.length > 300) {
    fail('DRIVER_PROTOCOL_ERROR', surface === 'browser' ? 'Browser observation omitted origin.' : 'Device observation omitted appId.');
  }
  return Object.freeze({
    sequence: raw.sequence,
    observedAt: raw.observedAt,
    surface,
    context,
    width: Number.isSafeInteger(raw.width) && raw.width > 0 ? raw.width : null,
    height: Number.isSafeInteger(raw.height) && raw.height > 0 ? raw.height : null,
    // Page/app text is untrusted. It is not copied into policy inputs or audit logs.
    targets: Object.freeze(targets),
    hasUntrustedContent: raw.hasUntrustedContent !== false,
  });
}

function validateProposal(proposal, session) {
  assertRecord(proposal, 'INVALID_ACTION', 'Action proposal must be an object.');
  const required = new Set(['idempotencyKey', 'observationSequence', 'type']);
  for (const key of required) if (!(key in proposal)) fail('INVALID_ACTION', `Missing action field: ${key}`);
  if (typeof proposal.idempotencyKey !== 'string' || !/^[A-Za-z0-9._:-]{8,128}$/.test(proposal.idempotencyKey)) {
    fail('INVALID_ACTION', 'idempotencyKey must contain 8–128 safe characters.');
  }
  if (!Number.isSafeInteger(proposal.observationSequence) || proposal.observationSequence < 1) {
    fail('INVALID_ACTION', 'observationSequence must be a positive integer.');
  }
  if (typeof proposal.type !== 'string' || !ACTIONS_BY_SURFACE[session.surface].has(proposal.type)) {
    fail('ACTION_NOT_ALLOWED', `Action is not supported on ${session.surface}.`);
  }
  const fieldsByType = {
    click: new Set(['idempotencyKey', 'observationSequence', 'type', 'targetId']),
    tap: new Set(['idempotencyKey', 'observationSequence', 'type', 'targetId']),
    type: new Set(['idempotencyKey', 'observationSequence', 'type', 'targetId', 'text']),
    keypress: new Set(['idempotencyKey', 'observationSequence', 'type', 'key', 'modifiers']),
    scroll: new Set(['idempotencyKey', 'observationSequence', 'type', 'direction', 'delta', 'targetId']),
    navigate: new Set(['idempotencyKey', 'observationSequence', 'type', 'url']),
    launch_app: new Set(['idempotencyKey', 'observationSequence', 'type', 'packageName']),
    back: new Set(['idempotencyKey', 'observationSequence', 'type']),
    home: new Set(['idempotencyKey', 'observationSequence', 'type']),
  };
  assertNoExtraKeys(proposal, fieldsByType[proposal.type], 'INVALID_ACTION');

  const clean = {
    idempotencyKey: proposal.idempotencyKey,
    observationSequence: proposal.observationSequence,
    type: proposal.type,
  };
  if (['click', 'tap', 'type'].includes(clean.type)) {
    if (typeof proposal.targetId !== 'string' || !/^[A-Za-z0-9._:-]{1,160}$/.test(proposal.targetId)) fail('INVALID_ACTION', 'This action requires a valid observed targetId.');
    clean.targetId = proposal.targetId;
  }
  if (clean.type === 'type') {
    if (typeof proposal.text !== 'string' || proposal.text.length === 0 || proposal.text.length > DEFAULTS.maxTextLength) fail('INVALID_ACTION', `Text must contain 1–${DEFAULTS.maxTextLength} characters.`);
    clean.text = proposal.text;
  }
  if (clean.type === 'keypress') {
    if (typeof proposal.key !== 'string' || !ALLOWED_KEYS.has(proposal.key.toUpperCase())) fail('INVALID_ACTION', 'Key is not in the approved key set.');
    clean.key = proposal.key.toUpperCase();
    if (proposal.modifiers !== undefined) {
      if (!Array.isArray(proposal.modifiers) || proposal.modifiers.some((item) => !['CTRL', 'ALT', 'SHIFT', 'META'].includes(item))) fail('INVALID_ACTION', 'Unsupported key modifier.');
      clean.modifiers = [...new Set(proposal.modifiers)];
    } else clean.modifiers = [];
  }
  if (clean.type === 'scroll') {
    if (!['up', 'down', 'left', 'right'].includes(proposal.direction)) fail('INVALID_ACTION', 'Scroll direction must be up, down, left or right.');
    if (!Number.isSafeInteger(proposal.delta) || proposal.delta < 1 || proposal.delta > DEFAULTS.maxScrollDelta) fail('INVALID_ACTION', `Scroll delta must be 1–${DEFAULTS.maxScrollDelta}.`);
    clean.direction = proposal.direction;
    clean.delta = proposal.delta;
    if (proposal.targetId !== undefined) {
      if (typeof proposal.targetId !== 'string' || !/^[A-Za-z0-9._:-]{1,160}$/.test(proposal.targetId)) fail('INVALID_ACTION', 'targetId is invalid.');
      clean.targetId = proposal.targetId;
    }
  }
  if (clean.type === 'navigate') {
    if (typeof proposal.url !== 'string' || proposal.url.length > 2_048) fail('INVALID_ACTION', 'navigate requires a URL of at most 2,048 characters.');
    let url;
    try { url = new URL(proposal.url); } catch { fail('INVALID_ACTION', 'Navigation URL is invalid.'); }
    if (url.protocol !== 'https:' || url.username || url.password) fail('NAVIGATION_BLOCKED', 'Only credential-free HTTPS navigation is permitted.');
    clean.url = url.href;
  }
  if (clean.type === 'launch_app') {
    if (typeof proposal.packageName !== 'string' || !/^[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*){1,15}$/.test(proposal.packageName)) fail('INVALID_ACTION', 'launch_app requires a valid Android package name.');
    clean.packageName = proposal.packageName;
  }
  return Object.freeze(clean);
}

function consequenceFor(proposal, target, surface) {
  if (surface === 'desktop' && ['click', 'keypress', 'scroll', 'back'].includes(proposal.type)) return 'opaque_desktop_control';
  if (target?.sensitive) return 'sensitive_input';
  // Enter/Delete/Space can submit forms, send messages, or activate destructive controls.
  // The focused element is intentionally not trusted unless it is separately observed.
  if (proposal.type === 'keypress' && ['ENTER', 'DELETE', 'SPACE'].includes(proposal.key)) return 'keyboard_submission_or_activation';
  const descriptor = `${target?.consequence ?? ''} ${target?.role ?? ''} ${target?.name ?? ''}`;
  if (target?.consequence === 'form_submission' || CONSEQUENCE_WORDS.test(descriptor)) return 'consequential_ui_action';
  if (proposal.type === 'navigate') return 'navigation';
  if (proposal.type === 'launch_app') return 'app_launch';
  return 'routine_ui_action';
}

function isHighImpact(consequence) {
  return ['sensitive_input', 'consequential_ui_action', 'keyboard_submission_or_activation', 'opaque_desktop_control'].includes(consequence);
}

export class ComputerUseGateway {
  #drivers;
  #sessions = new Map();
  #approvalTickets = new Map();
  #idempotency = new Map();
  #audit = [];
  #now;
  #id;
  #policy;
  #verifyConsent;
  #authorizeApproval;
  #approvalAuthorizationTimeoutMs;
  #maxAuditEvents;
  #maxObservationAgeMs;
  #onActionTransition;

  constructor({ drivers, now = () => Date.now(), id = randomUUID, policy = undefined, verifyConsent = undefined, authorizeApproval = undefined, approvalAuthorizationTimeoutMs = DEFAULTS.approvalAuthorizationTimeoutMs, maxAuditEvents = 2_000, maxObservationAgeMs = DEFAULTS.maxObservationAgeMs, onActionTransition = undefined } = {}) {
    if (!isRecord(drivers)) fail('INVALID_CONFIGURATION', 'Provide a driver map for browser, android and/or desktop.');
    for (const [surface, driver] of Object.entries(drivers)) {
      if (!SURFACES.has(surface) || !driver || typeof driver.openSession !== 'function' || typeof driver.observe !== 'function' || typeof driver.execute !== 'function' || typeof driver.getContext !== 'function' || typeof driver.closeSession !== 'function') {
        fail('INVALID_CONFIGURATION', `Driver for ${surface} must implement openSession, observe, execute, getContext and closeSession.`);
      }
    }
    if (typeof now !== 'function' || typeof id !== 'function' || (policy !== undefined && typeof policy !== 'function') || (verifyConsent !== undefined && typeof verifyConsent !== 'function') || (authorizeApproval !== undefined && typeof authorizeApproval !== 'function') || (onActionTransition !== undefined && typeof onActionTransition !== 'function')) fail('INVALID_CONFIGURATION', 'now, id, policy and authorization callbacks must be functions when supplied.');
    if (!Number.isSafeInteger(approvalAuthorizationTimeoutMs) || approvalAuthorizationTimeoutMs < 100 || approvalAuthorizationTimeoutMs > 60_000) fail('INVALID_CONFIGURATION', 'approvalAuthorizationTimeoutMs must be 100–60000.');
    if (!Number.isSafeInteger(maxAuditEvents) || maxAuditEvents < 100 || maxAuditEvents > 100_000) fail('INVALID_CONFIGURATION', 'maxAuditEvents must be 100–100000.');
    if (!Number.isSafeInteger(maxObservationAgeMs) || maxObservationAgeMs < 100 || maxObservationAgeMs > 60_000) fail('INVALID_CONFIGURATION', 'maxObservationAgeMs must be 100–60000.');
    this.#drivers = drivers;
    this.#now = now;
    this.#id = id;
    this.#policy = policy ?? (() => 'deny');
    this.#verifyConsent = verifyConsent ?? (() => false);
    this.#authorizeApproval = authorizeApproval ?? (() => false);
    this.#approvalAuthorizationTimeoutMs = approvalAuthorizationTimeoutMs;
    this.#maxAuditEvents = maxAuditEvents;
    this.#maxObservationAgeMs = maxObservationAgeMs;
    this.#onActionTransition = onActionTransition;
  }

  setActionTransitionHandler(handler) {
    if (typeof handler !== 'function') fail('INVALID_CONFIGURATION', 'Action transition handler must be a function.');
    if (this.#sessions.size > 0 || this.#onActionTransition) fail('DURABLE_HANDLER_LOCKED', 'Durable action handler must be configured before the first session and only once.');
    this.#onActionTransition = handler;
  }

  async createSession(input) {
    assertRecord(input, 'INVALID_ARGUMENT', 'Session input must be an object.');
    assertNoExtraKeys(input, new Set(['surface', 'allowlist', 'consent', 'ownerId', 'maxActions', 'maxDurationMs']), 'INVALID_ARGUMENT');
    if (!SURFACES.has(input.surface)) fail('INVALID_SURFACE', 'surface must be browser, android or desktop.');
    const driver = this.#drivers[input.surface];
    if (!driver) fail('ADAPTER_UNAVAILABLE', `No ${input.surface} driver is configured.`);
    if (!isRecord(input.consent) || input.consent.granted !== true || typeof input.consent.scope !== 'string' || input.consent.scope.trim().length < 3 || input.consent.scope.length > 500) {
      fail('CONSENT_REQUIRED', 'A user-granted, scoped consent record is required before opening a session.');
    }
    if (typeof input.ownerId !== 'string' || input.ownerId.trim().length === 0 || input.ownerId.length > 128) fail('INVALID_ARGUMENT', 'ownerId is required.');
    const allowlist = normalizeAllowlist(input.surface, input.allowlist);
    let consentVerified = false;
    try {
      consentVerified = await this.#verifyConsent(Object.freeze({
        ownerId: input.ownerId,
        surface: input.surface,
        allowlist: Object.freeze([...allowlist]),
        scope: input.consent.scope,
        consent: Object.freeze({ ...input.consent }),
      })) === true;
    } catch {
      consentVerified = false;
    }
    if (!consentVerified) fail('CONSENT_NOT_AUTHENTICATED', 'NEXUS did not authenticate the user consent record.');
    const maxActions = input.maxActions ?? DEFAULTS.maxActions;
    const maxDurationMs = input.maxDurationMs ?? DEFAULTS.maxDurationMs;
    if (!Number.isSafeInteger(maxActions) || maxActions < 1 || maxActions > 200) fail('INVALID_BUDGET', 'maxActions must be 1–200.');
    if (!Number.isSafeInteger(maxDurationMs) || maxDurationMs < 1_000 || maxDurationMs > 30 * 60_000) fail('INVALID_BUDGET', 'maxDurationMs must be 1,000–1,800,000.');

    this.#pruneSessions();
    const sessionId = this.#id();
    if (this.#sessions.size >= 1_000) fail('SESSION_CAPACITY_REACHED', 'Too many retained session records.');
    if (typeof sessionId !== 'string' || sessionId.length < 8 || sessionId.length > 200 || this.#sessions.has(sessionId)) fail('INVALID_SESSION_ID', 'Session ID factory returned an invalid or duplicate ID.');
    const controller = new AbortController();
    const session = {
      id: sessionId,
      surface: input.surface,
      ownerId: input.ownerId,
      allowlist,
      consentScope: input.consent.scope,
      createdAt: this.#now(),
      expiresAt: this.#now() + maxDurationMs,
      maxActions,
      actionsStarted: 0,
      state: 'OPENING',
      controller,
      observation: null,
      busy: false,
      screenshotBusy: false,
      screenshotsCaptured: 0,
      targetIndex: new Map(),
      hashKey: randomBytes(32),
    };
    this.#sessions.set(sessionId, session);
    try {
      await driver.openSession({ sessionId, surface: session.surface, ownerId: session.ownerId, allowlist: [...allowlist], consentScope: session.consentScope, signal: controller.signal });
      this.#assertSessionLive(session);
      const captured = await this.#observe(session);
      this.#assertContextAllowed(session, captured.observation.context);
      session.observation = captured.observation;
      session.targetIndex = captured.targetIndex;
      session.state = 'ACTIVE';
      this.#record('session_opened', { sessionId, surface: session.surface, ownerId: session.ownerId });
      return this.#sessionView(session);
    } catch (error) {
      session.state = 'CLOSED';
      controller.abort('session_open_failed');
      try { await driver.closeSession({ sessionId, reason: 'session_open_failed' }); } catch { /* preserve original failure */ }
      this.#scrubSession(session);
      throw error;
    }
  }

  async observe(sessionId) {
    const session = this.#getSession(sessionId);
    this.#assertSessionLive(session);
    if (session.busy || session.screenshotBusy) fail('SESSION_BUSY', 'A computer action or screenshot capture is in progress.');
    const captured = await this.#observe(session);
    this.#assertContextAllowed(session, captured.observation.context);
    if (session.observation && captured.observation.sequence <= session.observation.sequence) fail('STALE_OBSERVATION', 'Driver observation sequence did not advance.');
    session.observation = captured.observation;
    session.targetIndex = captured.targetIndex;
    return this.#observationView(captured.observation);
  }

  /**
   * Capture an ephemeral screenshot only through an active, consented session.
   * Context is checked on both sides of the capture; image bytes are returned
   * to the caller but never copied into gateway audit events or checkpoints.
   */
  async captureScreenshot(sessionId) {
    const session = this.#getSession(sessionId);
    this.#assertSessionLive(session);
    if (session.busy || session.screenshotBusy) fail('SESSION_BUSY', 'A computer action or screenshot capture is in progress.');
    if (session.screenshotsCaptured >= MAX_SCREENSHOTS_PER_SESSION) fail('SCREENSHOT_BUDGET_EXCEEDED', 'The screenshot budget for this session is exhausted.');
    const driver = this.#drivers[session.surface];
    if (typeof driver.captureScreenshot !== 'function') fail('SCREENSHOT_UNAVAILABLE', 'This driver does not provide screenshot capture.');
    session.screenshotBusy = true;
    try {
      const before = await driver.getContext({ sessionId, signal: session.controller.signal });
      this.#assertSessionLive(session);
      this.#assertContextAllowed(session, session.surface === 'browser' ? before?.origin : before?.appId);
      const capture = await driver.captureScreenshot({ sessionId, signal: session.controller.signal });
      this.#assertSessionLive(session);
      const after = await driver.getContext({ sessionId, signal: session.controller.signal });
      this.#assertContextAllowed(session, session.surface === 'browser' ? after?.origin : after?.appId);
      if (!isRecord(capture) || capture.mimeType !== 'image/png' || !Number.isSafeInteger(capture.width) || !Number.isSafeInteger(capture.height) ||
        capture.width < 1 || capture.width > 8192 || capture.height < 1 || capture.height > 8192 ||
        !(Buffer.isBuffer(capture.bytes) || capture.bytes instanceof Uint8Array) || capture.bytes.byteLength < 24 || capture.bytes.byteLength > MAX_SCREENSHOT_BYTES) {
        fail('DRIVER_PROTOCOL_ERROR', 'Driver returned an invalid or oversized PNG screenshot.');
      }
      const bytes = Buffer.from(capture.bytes);
      if (bytes.subarray(0, 8).toString('hex') !== '89504e470d0a1a0a' || bytes.readUInt32BE(16) !== capture.width || bytes.readUInt32BE(20) !== capture.height) {
        fail('DRIVER_PROTOCOL_ERROR', 'Screenshot PNG signature or dimensions are inconsistent.');
      }
      session.screenshotsCaptured += 1;
      this.#record('screenshot_captured', { sessionId, surface: session.surface, mimeType: capture.mimeType, width: capture.width, height: capture.height, byteLength: bytes.byteLength });
      return Object.freeze({ mimeType: capture.mimeType, width: capture.width, height: capture.height, bytes });
    } finally {
      session.screenshotBusy = false;
    }
  }

  inspectAction(sessionId, proposal) {
    const session = this.#getSession(sessionId);
    this.#assertSessionLive(session);
    const action = validateProposal(proposal, session);
    this.#assertFreshObservation(session, action);
    this.#assertTarget(session, action);
    this.#assertActionScope(session, action);
    const target = action.targetId ? session.targetIndex.get(action.targetId) : undefined;
    if (action.type === 'type' && target?.sensitive) fail('USER_INPUT_REQUIRED', 'The assistant cannot type into a password, one-time-code or payment-credential field. Enter that value yourself.');
    const consequence = consequenceFor(action, target, session.surface);
    const decision = this.#policy({
      ownerId: session.ownerId,
      consentScope: session.consentScope,
      surface: session.surface,
      actionType: action.type,
      targetId: action.targetId ?? null,
      consequence,
      scope: [...session.allowlist],
      // Third-party page/app text is intentionally not included here.
    });
    if (!['allow', 'deny', 'require_approval'].includes(decision)) fail('POLICY_ERROR', 'Policy returned an invalid decision.');
    if (decision === 'deny') fail('POLICY_DENIED', 'The computer-use policy denied this action.');
    const requiresApproval = isHighImpact(consequence) || decision === 'require_approval';
    return Object.freeze({
      actionHash: actionHashForSession(session, action),
      actionType: action.type,
      consequence,
      requiresApproval,
      observationSequence: action.observationSequence,
      target: target ? { id: target.id, role: target.role, name: target.name, sensitive: target.sensitive } : null,
    });
  }

  async approveAction(sessionId, proposal, { approverId, ttlMs = DEFAULTS.approvalTtlMs } = {}) {
    const session = this.#getSession(sessionId);
    this.#assertSessionLive(session);
    if (typeof approverId !== 'string' || approverId.length === 0 || approverId.length > 128) fail('INVALID_APPROVER', 'A named approver is required.');
    if (!Number.isSafeInteger(ttlMs) || ttlMs < 1_000 || ttlMs > 5 * 60_000) fail('INVALID_APPROVAL_TTL', 'Approval lifetime must be 1,000–300,000 ms.');
    const action = validateProposal(proposal, session);
    this.#assertFreshObservation(session, action);
    this.#assertTarget(session, action);
    this.#assertActionScope(session, action);
    const target = action.targetId ? session.targetIndex.get(action.targetId) : undefined;
    if (action.type === 'type' && target?.sensitive) fail('USER_INPUT_REQUIRED', 'The assistant cannot type into a password, one-time-code or payment-credential field. Enter that value yourself.');
    const consequence = consequenceFor(action, target, session.surface);
    const policyDecision = this.#policy({ ownerId: session.ownerId, consentScope: session.consentScope, surface: session.surface, actionType: action.type, targetId: action.targetId ?? null, consequence, scope: [...session.allowlist] });
    if (!['allow', 'deny', 'require_approval'].includes(policyDecision)) fail('POLICY_ERROR', 'Policy returned an invalid decision.');
    if (policyDecision === 'deny') fail('POLICY_DENIED', 'The computer-use policy denied this action.');
    if (!isHighImpact(consequence) && policyDecision !== 'require_approval') fail('APPROVAL_NOT_REQUIRED', 'This action does not require an approval ticket.');
    const actionHash = actionHashForSession(session, action);
    const approvalAbortController = new AbortController();
    let authorizationTimer;
    let authorizationAbortHandler;
    const authorizationOutcome = await new Promise((resolve) => {
      let settled = false;
      const finish = (outcome) => {
        if (settled) return;
        settled = true;
        clearTimeout(authorizationTimer);
        session.controller.signal.removeEventListener('abort', authorizationAbortHandler);
        resolve(outcome);
      };
      authorizationAbortHandler = () => {
        approvalAbortController.abort(session.controller.signal.reason ?? 'session_aborted');
        finish({ status: 'aborted' });
      };
      if (session.controller.signal.aborted) {
        authorizationAbortHandler();
        return;
      }
      session.controller.signal.addEventListener('abort', authorizationAbortHandler, { once: true });
      authorizationTimer = setTimeout(() => {
        approvalAbortController.abort('approval_authorization_timeout');
        finish({ status: 'timeout' });
      }, this.#approvalAuthorizationTimeoutMs);
      Promise.resolve().then(() => this.#authorizeApproval(Object.freeze({
        sessionId,
        ownerId: session.ownerId,
        approverId,
        surface: session.surface,
        actionHash,
        actionType: action.type,
        consequence,
        observationSequence: action.observationSequence,
        signal: approvalAbortController.signal,
      }))).then(
        (value) => finish({ status: 'completed', authorized: value === true }),
        () => finish({ status: 'error' }),
      );
    });
    // A session stop must win immediately, even if a remote verifier ignores AbortSignal.
    this.#assertSessionLive(session);
    if (authorizationOutcome.status === 'timeout') fail('APPROVAL_AUTH_TIMEOUT', 'NEXUS approval authentication exceeded its configured time limit.');
    if (authorizationOutcome.status !== 'completed' || authorizationOutcome.authorized !== true) {
      fail('APPROVER_NOT_AUTHENTICATED', 'NEXUS did not authenticate this approval actor.');
    }

    // Approval authentication may cross a process or network boundary. The
    // session and observation can change while it is pending, so revalidate
    // every action precondition before issuing a usable ticket.
    this.#assertSessionLive(session);
    this.#assertFreshObservation(session, action);
    this.#assertTarget(session, action);
    this.#assertActionScope(session, action);
    const currentPolicyDecision = this.#policy({
      ownerId: session.ownerId,
      consentScope: session.consentScope,
      surface: session.surface,
      actionType: action.type,
      targetId: action.targetId ?? null,
      consequence,
      scope: [...session.allowlist],
    });
    if (!['allow', 'deny', 'require_approval'].includes(currentPolicyDecision)) fail('POLICY_ERROR', 'Policy returned an invalid decision.');
    if (currentPolicyDecision === 'deny') fail('POLICY_DENIED', 'The computer-use policy denied this action.');
    if (!isHighImpact(consequence) && currentPolicyDecision !== 'require_approval') fail('APPROVAL_NOT_REQUIRED', 'This action no longer requires an approval ticket.');

    const ticketId = this.#id();
    if (typeof ticketId !== 'string' || ticketId.length < 8 || ticketId.length > 200 || this.#approvalTickets.has(ticketId)) fail('INVALID_APPROVAL_ID', 'Approval ID factory returned an invalid or duplicate ID.');
    const ticket = {
      id: ticketId,
      sessionId,
      ownerId: session.ownerId,
      approverId,
      actionHash,
      observationSequence: action.observationSequence,
      createdAt: this.#now(),
      expiresAt: this.#now() + ttlMs,
      used: false,
    };
    this.#approvalTickets.set(ticketId, ticket);
    this.#record('approval_granted', { sessionId, ticketId, approverId, actionHash });
    return Object.freeze({ id: ticketId, actionHash, expiresAt: ticket.expiresAt, singleUse: true });
  }

  async execute(sessionId, proposal, { approvalTicketId = undefined } = {}) {
    const session = this.#getSession(sessionId);
    this.#assertSessionLive(session, { checkBudget: false });
    const action = validateProposal(proposal, session);
    const actionHash = actionHashForSession(session, action);
    const idemKey = `${sessionId}:${action.idempotencyKey}`;
    const prior = this.#idempotency.get(idemKey);
    if (prior) {
      if (prior.actionHash !== actionHash) fail('IDEMPOTENCY_CONFLICT', 'The idempotency key was already used for a different action.');
      if (prior.promise) return prior.promise;
      return prior.result;
    }
    this.#assertSessionLive(session);
    if (session.busy || session.screenshotBusy) fail('SESSION_BUSY', 'A computer action or screenshot capture is already in progress for this session.');
    this.#assertFreshObservation(session, action);
    this.#assertTarget(session, action);
    this.#assertActionScope(session, action);
    const target = action.targetId ? session.targetIndex.get(action.targetId) : undefined;
    if (action.type === 'type' && target?.sensitive) fail('USER_INPUT_REQUIRED', 'The assistant cannot type into a password, one-time-code or payment-credential field. Enter that value yourself.');
    const consequence = consequenceFor(action, target, session.surface);
    const policyDecision = this.#policy({ ownerId: session.ownerId, consentScope: session.consentScope, surface: session.surface, actionType: action.type, targetId: action.targetId ?? null, consequence, scope: [...session.allowlist] });
    if (!['allow', 'deny', 'require_approval'].includes(policyDecision)) fail('POLICY_ERROR', 'Policy returned an invalid decision.');
    if (policyDecision === 'deny') fail('POLICY_DENIED', 'The computer-use policy denied this action.');
    const needsApproval = isHighImpact(consequence) || policyDecision === 'require_approval';
    let ticket;
    if (needsApproval) {
      ticket = this.#approvalTickets.get(approvalTicketId);
      if (!ticket || ticket.sessionId !== sessionId || ticket.ownerId !== session.ownerId) fail('APPROVAL_REQUIRED', 'A matching user approval ticket is required.');
      if (ticket.used) fail('APPROVAL_REPLAY_BLOCKED', 'Approval tickets are single-use.');
      if (ticket.expiresAt < this.#now()) fail('APPROVAL_EXPIRED', 'Approval ticket has expired.');
      if (ticket.actionHash !== actionHash || ticket.observationSequence !== action.observationSequence) fail('APPROVAL_MISMATCH', 'Approval does not match this exact action and observation.');
    } else if (approvalTicketId !== undefined) {
      fail('APPROVAL_NOT_REQUIRED', 'An approval ticket was supplied for an action that does not require one.');
    }

    session.busy = true;
    session.actionsStarted += 1;
    const startedAt = this.#now();
    if (ticket) ticket.used = true;
    this.#record('action_started', { sessionId, idempotencyKey: action.idempotencyKey, actionHash, actionType: action.type, observationSequence: action.observationSequence });
    const entry = { actionHash, promise: null, result: null };
    const operation = (async () => {
      let invokedDriver = false;
      try {
        this.#assertSessionLive(session, { checkBudget: false });
        const driver = this.#drivers[session.surface];
        const context = await driver.getContext({ sessionId, signal: session.controller.signal });
        this.#assertContextAllowed(session, session.surface === 'browser' ? context?.origin : context?.appId);
        this.#assertSessionLive(session, { checkBudget: false });
        this.#assertFreshObservation(session, action);
        await this.#onActionTransition?.({ stage: 'dispatch_started', sessionId, idempotencyKey: action.idempotencyKey, actionType: action.type, actionHash, observationSequence: action.observationSequence });
        invokedDriver = true;
        const driverResult = await driver.execute({ sessionId, action, target: target ? { ...target } : null, signal: session.controller.signal });
        this.#assertSessionLive(session, { checkBudget: false });
        if (!isRecord(driverResult) || driverResult.status !== 'completed') fail('DRIVER_ACTION_FAILED', 'Driver did not return a completed action result.');
        const captured = await this.#observe(session);
        this.#assertContextAllowed(session, captured.observation.context);
        if (captured.observation.sequence <= action.observationSequence) fail('DRIVER_PROTOCOL_ERROR', 'Post-action observation did not advance.');
        session.observation = captured.observation;
        session.targetIndex = captured.targetIndex;
        const result = Object.freeze({
          status: 'completed',
          actionType: action.type,
          actionHash,
          observationSequence: captured.observation.sequence,
          startedAt,
          completedAt: this.#now(),
          evidence: safeDriverEvidence(driverResult.evidence),
        });
        await this.#onActionTransition?.({ stage: 'completed', sessionId, idempotencyKey: action.idempotencyKey, actionType: action.type, actionHash, observationSequence: captured.observation.sequence, result });
        entry.result = result;
        this.#record('action_completed', { sessionId, idempotencyKey: action.idempotencyKey, actionHash, actionType: action.type, observationSequence: captured.observation.sequence });
        return result;
      } catch (error) {
        const uncertain = invokedDriver;
        const result = Object.freeze({
          status: uncertain ? 'recovery_required' : 'failed',
          actionType: action.type,
          actionHash,
          errorCode: error instanceof ComputerUseError ? error.code : 'DRIVER_ERROR',
          startedAt,
          completedAt: this.#now(),
        });
        try {
          await this.#onActionTransition?.({ stage: uncertain ? 'recovery_required' : 'failed', sessionId, idempotencyKey: action.idempotencyKey, actionType: action.type, actionHash, result });
        } catch { /* preserve the execution result; a dispatch-started row is recovered as uncertain after restart */ }
        entry.result = result;
        this.#record(uncertain ? 'action_recovery_required' : 'action_failed', { sessionId, idempotencyKey: action.idempotencyKey, actionHash, actionType: action.type, errorCode: result.errorCode });
        return result;
      } finally {
        session.busy = false;
      }
    })();
    entry.promise = operation;
    this.#idempotency.set(idemKey, entry);
    return operation;
  }

  async cancelSession(sessionId, { actor = 'user', reason = 'cancelled' } = {}) {
    const session = this.#getSession(sessionId, { allowInactive: true });
    if (['CLOSED', 'CANCELLED', 'TAKEN_OVER'].includes(session.state)) return this.#sessionView(session);
    session.state = actor === 'user_takeover' ? 'TAKEN_OVER' : 'CANCELLED';
    session.controller.abort(reason);
    this.#record(actor === 'user_takeover' ? 'user_takeover' : 'session_cancelled', { sessionId, reason });
    try { await this.#drivers[session.surface].closeSession({ sessionId, reason, actor }); } catch { /* cancellation state remains authoritative */ }
    const view = this.#sessionView(session);
    this.#scrubSession(session);
    return view;
  }

  async closeSession(sessionId, reason = 'closed') {
    const session = this.#getSession(sessionId, { allowInactive: true });
    if (['CLOSED', 'CANCELLED', 'TAKEN_OVER'].includes(session.state)) return this.#sessionView(session);
    session.state = 'CLOSED';
    session.controller.abort(reason);
    const view = this.#sessionView(session);
    try { await this.#drivers[session.surface].closeSession({ sessionId, reason }); } finally {
      this.#record('session_closed', { sessionId, reason });
      this.#scrubSession(session);
    }
    return view;
  }

  getAuditLog() {
    return Object.freeze(this.#audit.map((event) => Object.freeze({ ...event })));
  }

  #getSession(sessionId, { allowInactive = false } = {}) {
    const session = this.#sessions.get(sessionId);
    if (!session) fail('SESSION_NOT_FOUND', 'Computer-use session was not found.');
    if (!allowInactive && session.state !== 'ACTIVE') fail('SESSION_NOT_ACTIVE', `Session is ${session.state.toLowerCase()}.`);
    return session;
  }

  #assertSessionLive(session, { checkBudget = true } = {}) {
    if (session.state !== 'ACTIVE' && session.state !== 'OPENING') fail('SESSION_NOT_ACTIVE', `Session is ${session.state.toLowerCase()}.`);
    if (this.#now() > session.expiresAt) {
      if (!['CLOSED', 'CANCELLED', 'TAKEN_OVER'].includes(session.state)) {
        session.state = 'CANCELLED';
        session.controller.abort('session_expired');
        this.#record('session_expired', { sessionId: session.id });
        const driver = this.#drivers[session.surface];
        // Initiate adapter teardown immediately; AbortSignal is the synchronous stop path.
        Promise.resolve().then(() => driver.closeSession({ sessionId: session.id, reason: 'session_expired', actor: 'system' }))
          .catch(() => undefined)
          .finally(() => this.#scrubSession(session));
      }
      fail('SESSION_EXPIRED', 'Computer-use session expired.');
    }
    if (checkBudget && session.actionsStarted >= session.maxActions) fail('ACTION_BUDGET_EXCEEDED', 'Computer-use action budget exhausted.');
    if (session.controller.signal.aborted) fail('SESSION_CANCELLED', 'Computer-use session was cancelled.');
  }

  #assertFreshObservation(session, action) {
    if (!session.observation || action.observationSequence !== session.observation.sequence) fail('STALE_OBSERVATION', 'Action was not based on the latest observed screen state. Observe again before acting.');
    const ageMs = this.#now() - session.observation.observedAt;
    if (ageMs < -1_000 || ageMs > this.#maxObservationAgeMs) fail('STALE_OBSERVATION', 'Screen observation is too old or has an invalid clock. Observe again before acting.');
  }

  #assertTarget(session, action) {
    if (action.targetId && !session.targetIndex.has(action.targetId)) fail('UNKNOWN_TARGET', 'Target was not present in the latest driver observation.');
  }

  #assertActionScope(session, action) {
    if (session.surface === 'browser' && action.type === 'navigate') {
      const origin = new URL(action.url).origin;
      if (!session.allowlist.includes(origin)) fail('OUT_OF_SCOPE', `Navigation to ${origin} is outside the session allowlist.`);
    }
    if (session.surface === 'android' && action.type === 'launch_app' && !session.allowlist.includes(action.packageName)) {
      fail('OUT_OF_SCOPE', 'App launch target is outside the session allowlist.');
    }
  }

  #assertContextAllowed(session, context) {
    if (typeof context !== 'string' || !session.allowlist.includes(context)) fail('OUT_OF_SCOPE', 'Current browser origin or foreground app is outside the session allowlist.');
  }

  async #observe(session) {
    const driver = this.#drivers[session.surface];
    const raw = await driver.observe({ sessionId: session.id, signal: session.controller.signal });
    const targetIndex = new Map();
    const observation = publicObservation(raw, session.surface, targetIndex);
    return { observation, targetIndex };
  }

  #sessionView(session) {
    return Object.freeze({ id: session.id, surface: session.surface, state: session.state, createdAt: session.createdAt, expiresAt: session.expiresAt, maxActions: session.maxActions, actionsStarted: session.actionsStarted, screenshotsCaptured: session.screenshotsCaptured, observationSequence: session.observation?.sequence ?? null });
  }

  #observationView(observation) {
    return Object.freeze({ sequence: observation.sequence, observedAt: observation.observedAt, surface: observation.surface, context: observation.context, width: observation.width, height: observation.height, targets: observation.targets, hasUntrustedContent: observation.hasUntrustedContent });
  }

  #pruneSessions() {
    if (this.#sessions.size < 900) return;
    for (const [sessionId, session] of this.#sessions) {
      if (['CLOSED', 'CANCELLED', 'TAKEN_OVER'].includes(session.state)) {
        this.#sessions.delete(sessionId);
        if (this.#sessions.size < 900) break;
      }
    }
  }

  #scrubSession(session) {
    session.hashKey?.fill(0);
    session.targetIndex?.clear();
    session.observation = null;
    for (const [ticketId, ticket] of this.#approvalTickets) {
      if (ticket.sessionId === session.id) this.#approvalTickets.delete(ticketId);
    }
    const prefix = `${session.id}:`;
    for (const key of this.#idempotency.keys()) {
      if (key.startsWith(prefix)) this.#idempotency.delete(key);
    }
  }

  #record(type, data) {
    this.#audit.push(Object.freeze({ at: this.#now(), type, ...data }));
    if (this.#audit.length > this.#maxAuditEvents) this.#audit.splice(0, this.#audit.length - this.#maxAuditEvents);
  }
}
