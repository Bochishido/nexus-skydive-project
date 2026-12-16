import { createHash } from 'node:crypto';
import { DurableStateError } from './durable-state-store.mjs';

function fail(code, message, status = 409) {
  throw new DurableStateError(code, message, status);
}

function stableJson(value) {
  if (value === null || typeof value === 'string' || typeof value === 'boolean') return JSON.stringify(value);
  if (typeof value === 'number') {
    if (!Number.isFinite(value)) fail('INVALID_ACTION', 'Action values must contain finite numbers.');
    return JSON.stringify(value);
  }
  if (Array.isArray(value)) return `[${value.map(stableJson).join(',')}]`;
  if (!value || typeof value !== 'object') fail('INVALID_ACTION', 'Action must be JSON-compatible.');
  const keys = Object.keys(value).sort();
  return `{${keys.map((key) => `${JSON.stringify(key)}:${stableJson(value[key])}`).join(',')}}`;
}

function hashAction(action) {
  return createHash('sha256').update(stableJson(action)).digest('hex');
}

/**
 * Binds the in-memory policy/driver gateway to the durable store. The store's
 * dispatch-start commit is awaited immediately before the driver is invoked;
 * completion is committed only after the gateway's post-action observation.
 */
export class DurableComputerUseCoordinator {
  #gateway;
  #store;
  #deviceId;
  #now;

  constructor({ gateway, store, deviceId, now = Date.now } = {}) {
    if (!gateway || typeof gateway.createSession !== 'function' || typeof gateway.observe !== 'function' || typeof gateway.execute !== 'function' || typeof gateway.inspectAction !== 'function' || typeof gateway.closeSession !== 'function' || typeof gateway.setActionTransitionHandler !== 'function') {
      fail('INVALID_CONFIGURATION', 'A ComputerUseGateway with durable transition support is required.', 400);
    }
    if (!store || typeof store.createSession !== 'function' || typeof store.reserveAction !== 'function' || typeof store.writeCheckpoint !== 'function') {
      fail('INVALID_CONFIGURATION', 'A DurableStateStore is required.', 400);
    }
    if (typeof deviceId !== 'string' || !/^[A-Za-z0-9._:-]{8,128}$/.test(deviceId)) fail('INVALID_CONFIGURATION', 'deviceId is invalid.', 400);
    if (typeof now !== 'function') fail('INVALID_CONFIGURATION', 'now must be a function.', 400);
    this.#gateway = gateway;
    this.#store = store;
    this.#deviceId = deviceId;
    this.#now = now;
    this.#gateway.setActionTransitionHandler((event) => this.#persistTransition(event));
  }

  async createSession(input) {
    const session = await this.#gateway.createSession(input);
    const ttlMs = Math.max(1_000, Math.min(24 * 60 * 60_000, session.expiresAt - session.createdAt));
    try {
      this.#store.createSession({
        deviceId: this.#deviceId,
        sessionId: session.id,
        surface: session.surface,
        ttlMs,
      });
      this.#store.writeCheckpoint({
        sessionId: session.id,
        deviceId: this.#deviceId,
        sequence: 1,
        state: {
          phase: 'session_opened',
          surface: session.surface,
          ownerId: input.ownerId,
          gatewayObservationSequence: session.observationSequence,
          createdAt: session.createdAt,
          expiresAt: session.expiresAt,
        },
      });
    } catch (error) {
      try { await this.#gateway.closeSession(session.id, 'durable_session_registration_failed'); } catch { /* preserve storage error */ }
      try { this.#store.closeSession({ sessionId: session.id, deviceId: this.#deviceId }); } catch { /* registration may not have committed */ }
      throw error;
    }
    return Object.freeze({ ...session, durable: true, checkpointSequence: 1 });
  }

  async observe(sessionId) {
    this.#assertOwnedActiveSession(sessionId);
    const observation = await this.#gateway.observe(sessionId);
    const durableSession = this.#store.getSession(sessionId, this.#deviceId);
    const checkpoint = this.#store.writeCheckpoint({
      sessionId,
      deviceId: this.#deviceId,
      sequence: durableSession.lastSequence + 1,
      state: {
        phase: 'observation_captured',
        surface: observation.surface,
        context: observation.context,
        gatewayObservationSequence: observation.sequence,
        observedAt: observation.observedAt,
        width: observation.width,
        height: observation.height,
        targetIds: observation.targets.map((target) => target.id),
        untrustedPageContentPersisted: false,
      },
    });
    return Object.freeze({ ...observation, durableCheckpointSequence: checkpoint.sequence });
  }

  async captureScreenshot(sessionId) {
    this.#assertOwnedActiveSession(sessionId);
    const screenshot = await this.#gateway.captureScreenshot(sessionId);
    const durableSession = this.#store.getSession(sessionId, this.#deviceId);
    const checkpoint = this.#store.writeCheckpoint({
      sessionId,
      deviceId: this.#deviceId,
      sequence: durableSession.lastSequence + 1,
      state: {
        phase: 'screenshot_captured',
        mimeType: screenshot.mimeType,
        width: screenshot.width,
        height: screenshot.height,
        byteLength: screenshot.bytes.byteLength,
        capturedAt: this.#now(),
        imageBytesPersisted: false,
      },
    });
    return Object.freeze({ ...screenshot, durableCheckpointSequence: checkpoint.sequence });
  }

  async execute(sessionId, proposal, options = {}) {
    this.#assertOwnedActiveSession(sessionId);
    const requestHash = hashAction(proposal);
    const reservation = this.#store.reserveAction({
      sessionId,
      deviceId: this.#deviceId,
      idempotencyKey: proposal.idempotencyKey,
      requestHash,
    });
    if (reservation.replay && ['completed', 'failed'].includes(reservation.state)) return reservation.result;
    if (['recovery_required', 'cancelled_before_dispatch'].includes(reservation.state)) {
      fail('ACTION_RECOVERY_REQUIRED', `Action is ${reservation.state}; it will not be dispatched again without explicit reconciliation.`);
    }
    try {
      if (!reservation.replay) this.#gateway.inspectAction(sessionId, proposal);
      const result = await this.#gateway.execute(sessionId, proposal, options);
      const durableSession = this.#store.getSession(sessionId, this.#deviceId);
      this.#store.writeCheckpoint({
        sessionId,
        deviceId: this.#deviceId,
        sequence: durableSession.lastSequence + 1,
        state: {
          phase: 'action_result_observed',
          idempotencyKey: proposal.idempotencyKey,
          status: result.status,
          actionType: result.actionType,
          observationSequence: result.observationSequence ?? null,
          completedAt: result.completedAt ?? this.#now(),
        },
      });
      return result;
    } catch (error) {
      // Errors before the gateway's dispatch barrier leave a reservation only.
      // Mark it terminal so the same key cannot be silently reinterpreted.
      try {
        this.#store.failReservedAction({
          sessionId,
          deviceId: this.#deviceId,
          idempotencyKey: proposal.idempotencyKey,
          result: { status: 'failed', errorCode: error?.code ?? 'PRE_DISPATCH_ERROR', recordedAt: this.#now() },
        });
      } catch { /* already dispatched/completed, or storage is unavailable */ }
      throw error;
    }
  }

  getRecoveryState(sessionId) {
    return this.#store.getRecoveryState({ sessionId, deviceId: this.#deviceId });
  }

  recoverDurableState(sessionId) {
    const recovery = this.#store.recoverSession({ sessionId, deviceId: this.#deviceId });
    return Object.freeze({
      ...recovery,
      driverSessionRestored: false,
      actionReplayAllowed: false,
      nextStep: 'Create a fresh consented driver session; do not reuse the previous browser or desktop process.',
    });
  }

  async closeSession(sessionId, reason = 'closed') {
    const stored = this.#store.getSession(sessionId, this.#deviceId);
    if (!stored) fail('SESSION_NOT_FOUND', 'Durable session was not found.', 404);
    try { await this.#gateway.closeSession(sessionId, reason); } catch { /* the in-memory driver may already be gone */ }
    if (stored.state === 'active' || stored.state === 'interrupted') return this.#store.closeSession({ sessionId, deviceId: this.#deviceId });
    return Object.freeze({ sessionId, state: stored.state, alreadyClosed: true });
  }

  #assertOwnedActiveSession(sessionId) {
    const stored = this.#store.getSession(sessionId, this.#deviceId);
    if (!stored) fail('SESSION_NOT_FOUND', 'Durable session was not found.', 404);
    if (stored.state !== 'active') fail('SESSION_STATE_INVALID', `Durable session is ${stored.state}.`);
    return stored;
  }

  #persistTransition(event) {
    const session = this.#store.getSession(event.sessionId, this.#deviceId);
    if (!session) fail('SESSION_NOT_FOUND', 'Durable session disappeared during an action transition.', 404);
    const common = {
      sessionId: event.sessionId,
      deviceId: this.#deviceId,
      idempotencyKey: event.idempotencyKey,
    };
    switch (event.stage) {
      case 'dispatch_started':
        this.#store.markDispatchStarted(common);
        return;
      case 'completed':
        this.#store.completeAction({ ...common, result: event.result });
        return;
      case 'failed':
        this.#store.failReservedAction({ ...common, result: event.result });
        return;
      case 'recovery_required':
        this.#store.markActionRecoveryRequired({ ...common, result: event.result });
        return;
      default:
        fail('INVALID_DURABLE_TRANSITION', `Unknown action transition: ${event.stage}.`, 500);
    }
  }
}
