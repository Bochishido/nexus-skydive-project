import { createHash, randomUUID } from 'node:crypto';
import { ComputerUseGateway } from '../computer-use-gateway.mjs';
import { DurableComputerUseCoordinator } from '../durable/durable-computer-use-coordinator.mjs';

const COMPUTER_USE_TOOLS = new Set([
  'computer-use-session-open',
  'computer-use-observe',
  'computer-use-action',
  'computer-use-session-close',
]);

function fail(code, message, status = 409) {
  const error = new Error(message);
  error.name = 'NexusCoreBridgeError';
  error.code = code;
  error.status = status;
  throw error;
}

function stableJson(value) {
  if (value === null || typeof value === 'string' || typeof value === 'boolean') return JSON.stringify(value);
  if (typeof value === 'number' && Number.isFinite(value)) return JSON.stringify(Object.is(value, -0) ? 0 : value);
  if (Array.isArray(value)) return `[${value.map(stableJson).join(',')}]`;
  if (!value || typeof value !== 'object') fail('INVALID_CANONICAL_VALUE', 'Bridge data must be JSON-compatible.');
  const keys = Object.keys(value).sort();
  return `{${keys.map(key => `${JSON.stringify(key)}:${stableJson(value[key])}`).join(',')}}`;
}

function digest(value) {
  return createHash('sha256').update(stableJson(value)).digest('hex');
}

function sameStrings(left, right) {
  return Array.isArray(left) && Array.isArray(right) && left.length === right.length && left.every((value, index) => value === right[index]);
}

function safeId(prefix) { return `${prefix}_${randomUUID()}`; }

/**
 * Core-authoritative bridge between the real NEXUS Core tool/approval plane and
 * the existing Skydive computer-use gateway + SQLite durable coordinator.
 * It never retries an uncertain UI dispatch and never writes a result to Core
 * until Skydive has captured the post-action observation.
 */
export class CoreSkydiveBridge {
  #core;
  #gateway;
  #coordinator;
  #store;
  #deviceId;
  #ownerId;
  #requestApproval;
  #now;
  #sessions = new Map();
  #openingConsent = null;
  #approvalGrant = null;

  static create({ coreClient, drivers, store, deviceId, ownerId, requestApproval, now = Date.now } = {}) {
    if (!coreClient || typeof coreClient.createComputerUseTask !== 'function' || typeof coreClient.proposeTool !== 'function') fail('CORE_CLIENT_REQUIRED', 'A NexusCoreClient is required.', 400);
    if (!store || typeof store.createSession !== 'function' || typeof store.readLatestCheckpoint !== 'function') fail('DURABLE_STORE_REQUIRED', 'A persistent DurableStateStore is required.', 400);
    if (typeof ownerId !== 'string' || ownerId.trim().length < 1 || ownerId.length > 128) fail('OWNER_ID_REQUIRED', 'A stable ownerId is required.', 400);
    if (typeof requestApproval !== 'function') fail('HUMAN_APPROVAL_CALLBACK_REQUIRED', 'An explicit user-approval callback is required; automatic approval is prohibited.', 400);
    if (typeof now !== 'function') fail('INVALID_CLOCK', 'now must be a function.', 400);

    let bridge;
    const gateway = new ComputerUseGateway({
      drivers,
      now,
      policy: () => 'require_approval',
      verifyConsent: context => bridge ? bridge.#verifyConsent(context) : false,
      authorizeApproval: context => bridge ? bridge.#authorizeApproval(context) : false,
    });
    const coordinator = new DurableComputerUseCoordinator({ gateway, store, deviceId, now });
    bridge = new CoreSkydiveBridge({ coreClient, gateway, coordinator, store, deviceId, ownerId, requestApproval, now });
    return bridge;
  }

  constructor({ coreClient, gateway, coordinator, store, deviceId, ownerId, requestApproval, now }) {
    this.#core = coreClient;
    this.#gateway = gateway;
    this.#coordinator = coordinator;
    this.#store = store;
    this.#deviceId = deviceId;
    this.#ownerId = ownerId;
    this.#requestApproval = requestApproval;
    this.#now = now;
  }

  async openSession({ surface, allowlist, consent, maxActions = 40, maxDurationMs = 300_000, signal } = {}) {
    if (!consent || consent.granted !== true || typeof consent.scope !== 'string' || consent.scope.trim().length < 3 || consent.scope.length > 500) {
      fail('CONSENT_REQUIRED', 'A user-granted, bounded consent scope is required.', 400);
    }
    const taskId = safeId('cu');
    const taskInput = { taskId, surface, allowlist, scope: consent.scope, maxActions, maxDurationMs };
    await this.#core.createComputerUseTask(taskInput, { signal });
    const argumentsForCore = { surface, allowlist, scope: consent.scope, maxActions, maxDurationMs };
    const preview = Object.freeze({ kind: 'computer-use-session-open', ownerId: this.#ownerId, ...argumentsForCore });
    const accepted = await this.#requestApproval(preview, { signal });
    if (accepted !== true) {
      await this.#core.cancelComputerUseTask({ taskId, reason: 'USER_DECLINED_SESSION_OPEN' }).catch(() => {});
      fail('USER_DECLINED', 'The user declined to open the computer-use session.', 403);
    }
    const operation = await this.#startOperation({ taskId, toolName: 'computer-use-session-open', arguments: argumentsForCore, idempotencyKey: safeId('open'), requiresApproval: true, signal });
    if (operation.replayed) return operation.result;
    const allowlistHash = digest(allowlist);
    this.#openingConsent = { taskId, operationId: operation.operationId, ownerId: this.#ownerId, surface, allowlistHash, scope: consent.scope, expiresAt: this.#now() + 15_000, consumed: false };
    let session;
    try {
      session = await this.#coordinator.createSession({
        surface, allowlist, ownerId: this.#ownerId,
        consent: { granted: true, scope: consent.scope }, maxActions, maxDurationMs,
      });
    } catch (error) {
      this.#openingConsent = null;
      await this.#markRecoveryRequired(taskId, operation.operationId).catch(() => {});
      await this.#core.cancelComputerUseTask({ taskId, reason: 'COMPUTER_USE_SESSION_OPEN_FAILED' }).catch(() => {});
      throw error;
    }
    this.#openingConsent = null;
    const initialObservation = await this.#coordinator.observe(session.id);
    const initialTargetIds = [...new Set(initialObservation.targets.map(target => target.id).filter(id => typeof id === 'string' && /^[A-Za-z0-9._:-]{1,160}$/.test(id)))].slice(0, 100);
    const result = {
      sessionId: session.id,
      surface: session.surface,
      status: 'active',
      expiresAt: session.expiresAt,
      checkpointSequence: initialObservation.durableCheckpointSequence,
      observationSequence: initialObservation.sequence,
      targetIds: initialTargetIds,
    };
    try {
      await this.#core.commitTool({ taskId, operationId: operation.operationId, result }, { signal });
    } catch (error) {
      await this.#coordinator.closeSession(session.id, 'core_commit_failed').catch(() => {});
      await this.#markRecoveryRequired(taskId, operation.operationId).catch(() => {});
      throw error;
    }
    this.#sessions.set(session.id, { taskId, surface, state: 'active', openedAt: this.#now(), lastObservation: { sequence: initialObservation.sequence, checkpointSequence: initialObservation.durableCheckpointSequence } });
    return Object.freeze({ ...session, taskId, coreManaged: true });
  }

  async observe(sessionId, { signal } = {}) {
    const record = this.#requireSession(sessionId);
    const operation = await this.#startOperation({
      taskId: record.taskId, toolName: 'computer-use-observe', arguments: { sessionId },
      idempotencyKey: safeId('observe'), requiresApproval: false, signal,
    });
    if (operation.replayed) return operation.result;
    try {
      const observation = await this.#coordinator.observe(sessionId);
      const contextDigest = digest({
        surface: observation.surface,
        context: observation.context,
        width: observation.width ?? 0,
        height: observation.height ?? 0,
        targets: observation.targets.map(target => ({ id: target.id, role: target.role, name: target.name, sensitive: target.sensitive })),
      });
      const checkpointSequence = observation.durableCheckpointSequence;
      const targetIds = [...new Set(observation.targets.map(target => target.id).filter(id => typeof id === 'string' && /^[A-Za-z0-9._:-]{1,160}$/.test(id)))].slice(0, 100);
      const targetIdSet = new Set(targetIds);
      const result = {
        sessionId, sequence: observation.sequence, targetCount: observation.targets.length,
        contextDigest, width: observation.width ?? 0, height: observation.height ?? 0, checkpointSequence, targetIds,
      };
      await this.#core.commitTool({ taskId: record.taskId, operationId: operation.operationId, result }, { signal });
      record.lastObservation = { sequence: observation.sequence, contextDigest, checkpointSequence, targetIds };
      // Ephemeral untrusted labels stay in the local caller; Core receives only opaque target IDs.
      const targets = Object.freeze(observation.targets.filter(target => targetIdSet.has(target.id)).map(target => Object.freeze({
        id: target.id, role: target.role, name: target.name, sensitive: target.sensitive,
        consequence: target.consequence, untrustedLabel: true,
      })));
      return Object.freeze({ ...result, targets });
    } catch (error) {
      await this.#markRecoveryRequired(record.taskId, operation.operationId).catch(() => {});
      throw error;
    }
  }

  async execute(sessionId, action, { signal } = {}) {
    const record = this.#requireSession(sessionId);
    if (!action || typeof action !== 'object' || Array.isArray(action) || action.type === 'type') fail('ACTION_NOT_ALLOWED', 'Text entry is not exposed through the Core computer-use bridge. Enter sensitive or free-form text yourself.', 403);
    const argumentsForCore = { sessionId, action };
    // Query the Core idempotency ledger first. A previously committed action is
    // returned without re-checking (or dispatching) its now-stale observation.
    const proposed = await this.#core.proposeTool({
      taskId: record.taskId, toolName: 'computer-use-action', arguments: argumentsForCore,
      idempotencyKey: action.idempotencyKey,
    }, { signal });
    if (proposed.operation?.status === 'SUCCEEDED') {
      const replay = await this.#core.startTool({ taskId: record.taskId, operationId: proposed.operation.operationId }, { signal });
      if (replay.replayed && replay.result) return Object.freeze({ ...replay.result, replayed: true });
      fail('CORE_REPLAY_CONFLICT', 'NEXUS Core did not return the committed action result.', 409);
    }
    const inspection = this.#gateway.inspectAction(sessionId, action);
    const accepted = await this.#requestApproval(Object.freeze({
      kind: 'computer-use-action', ownerId: this.#ownerId, sessionId,
      action: Object.freeze({ ...action }),
      preview: inspection,
      approvalScope: 'exact action, target and observation sequence only',
    }), { signal });
    if (accepted !== true) fail('USER_DECLINED', 'The user declined this computer-use action.', 403);

    const operation = await this.#startOperation({
      taskId: record.taskId, toolName: 'computer-use-action', arguments: argumentsForCore,
      idempotencyKey: action.idempotencyKey, requiresApproval: true, signal, proposal: proposed,
    });
    if (operation.replayed) return operation.result;

    this.#approvalGrant = {
      taskId: record.taskId, operationId: operation.operationId, sessionId,
      ownerId: this.#ownerId, actionHash: inspection.actionHash,
      actionType: action.type, observationSequence: action.observationSequence,
      expiresAt: this.#now() + 15_000, consumed: false,
    };
    let approvalTicket;
    try {
      approvalTicket = await this.#gateway.approveAction(sessionId, action, { approverId: this.#ownerId });
    } finally {
      this.#approvalGrant = null;
    }

    try {
      const result = await this.#coordinator.execute(sessionId, action, { approvalTicketId: approvalTicket.id });
      if (result.status !== 'completed') {
        await this.#markRecoveryRequired(record.taskId, operation.operationId);
        return Object.freeze({ ...result, coreStatus: 'RECOVERY_REQUIRED' });
      }
      // Capture the post-action desktop/browser state separately so Core can
      // bind the next action to a concrete, fresh observation and its targets.
      const postActionObservation = await this.#coordinator.observe(sessionId);
      const targetIds = [...new Set(postActionObservation.targets.map(target => target.id).filter(id => typeof id === 'string' && /^[A-Za-z0-9._:-]{1,160}$/.test(id)))].slice(0, 100);
      const checkpoint = this.#store.readLatestCheckpoint({ sessionId, deviceId: this.#deviceId });
      const driver = result.evidence?.driver || 'unreported';
      const verified = result.evidence?.driverVerified === true;
      const stateChanged = result.evidence?.stateChanged === true;
      const evidenceDigest = digest({ actionHash: result.actionHash, driver, verified, stateChanged, observationSequence: result.observationSequence, postActionObservationSequence: postActionObservation.sequence, targetIds });
      const coreResult = {
        sessionId, status: 'completed', actionType: result.actionType,
        observationSequence: postActionObservation.sequence, driver, verified, stateChanged,
        evidenceDigest, checkpointSequence: checkpoint.sequence, targetIds,
      };
      await this.#core.commitTool({ taskId: record.taskId, operationId: operation.operationId, result: coreResult }, { signal });
      record.lastObservation = { sequence: postActionObservation.sequence, checkpointSequence: checkpoint.sequence, targetIds };
      return Object.freeze({ ...result, postActionObservationSequence: postActionObservation.sequence, coreCheckpointSequence: checkpoint.sequence, coreOperationId: operation.operationId });
    } catch (error) {
      await this.#markRecoveryRequired(record.taskId, operation.operationId).catch(() => {});
      throw error;
    }
  }

  async closeSession(sessionId, reason = 'closed', { signal } = {}) {
    const record = this.#requireSession(sessionId, { allowClosed: true });
    if (record.state === 'closed') return Object.freeze({ sessionId, status: 'closed', alreadyClosed: true });
    const operation = await this.#startOperation({
      taskId: record.taskId, toolName: 'computer-use-session-close', arguments: { sessionId, reason: String(reason).slice(0, 120) },
      idempotencyKey: safeId('close'), requiresApproval: false, signal,
    });
    if (operation.replayed) { record.state = 'closed'; return operation.result; }
    try {
      const closed = await this.#coordinator.closeSession(sessionId, reason);
      const result = { sessionId, status: 'closed', alreadyClosed: closed.alreadyClosed === true };
      await this.#core.commitTool({ taskId: record.taskId, operationId: operation.operationId, result }, { signal });
      record.state = 'closed';
      return Object.freeze(result);
    } catch (error) {
      await this.#markRecoveryRequired(record.taskId, operation.operationId).catch(() => {});
      throw error;
    }
  }

  async cancelSession(sessionId, reason = 'cancelled', { signal } = {}) {
    const record = this.#requireSession(sessionId, { allowClosed: true });
    if (record.state === 'active') {
      try {
        await this.closeSession(sessionId, reason, { signal });
      } catch {
        // Cancellation is a local safety control: even if Core is unreachable or
        // its emergency stop blocks the ordinary close operation, stop the driver
        // and close the durable session before requesting Core task cancellation.
        await this.#coordinator.closeSession(sessionId, reason).catch(() => {});
        record.state = 'closed';
      }
    }
    const cancellation = await this.#core.cancelComputerUseTask({ taskId: record.taskId, reason: String(reason).slice(0, 120) }, { signal });
    record.state = 'cancelled';
    return Object.freeze({ sessionId, taskId: record.taskId, cancelled: cancellation.cancelled === true });
  }

  async getAudit(taskId, { signal } = {}) { return this.#core.getExecutionEvents(taskId, { signal }); }

  /** Reconcile local durable state with Core after process death. This deliberately
   * restores no driver process and never authorizes automatic replay of uncertain UI actions. */
  async recoverSession({ taskId, sessionId, signal } = {}) {
    if (typeof taskId !== 'string' || !/^[A-Za-z0-9_-]{3,160}$/.test(taskId) || typeof sessionId !== 'string' || !/^[A-Za-z0-9._:-]{8,200}$/.test(sessionId)) {
      fail('RECOVERY_ID_INVALID', 'A valid Core taskId and local sessionId are required.', 400);
    }
    const local = this.#coordinator.recoverDurableState(sessionId);
    const [coreTask, recoverable, audit] = await Promise.all([
      this.#core.getDurableTaskResume(taskId, { signal }),
      this.#core.listRecoverableTools({ signal }),
      this.#core.getExecutionEvents(taskId, { signal }),
    ]);
    const operations = (recoverable.operations || []).filter(item => item.taskId === taskId && COMPUTER_USE_TOOLS.has(item.toolName));
    return Object.freeze({
      taskId, sessionId, local, coreTask,
      recoverableOperations: Object.freeze(operations.map(item => Object.freeze({ ...item }))),
      auditEventCount: Array.isArray(audit.events) ? audit.events.length : 0,
      driverSessionRestored: false, actionReplayAllowed: false,
      nextStep: 'Review the Core recovery-required operations, then create a fresh consented driver session. Never replay an uncertain UI action.',
    });
  }

  async getRecoverableOperations({ signal } = {}) {
    const result = await this.#core.listRecoverableTools({ signal });
    return Object.freeze((result.operations || []).filter(item => COMPUTER_USE_TOOLS.has(item.toolName)).map(item => Object.freeze({ ...item })));
  }

  #requireSession(sessionId, { allowClosed = false } = {}) {
    const record = this.#sessions.get(sessionId);
    if (!record) fail('SESSION_NOT_OWNED_BY_BRIDGE', 'The session is not owned by this Core–Skydive bridge.', 404);
    if (!allowClosed && record.state !== 'active') fail('SESSION_NOT_ACTIVE', `The computer-use session is ${record.state}.`, 409);
    return record;
  }

  #verifyConsent(context) {
    const grant = this.#openingConsent;
    if (!grant || grant.consumed || grant.expiresAt <= this.#now()) return false;
    const valid = context.ownerId === grant.ownerId && context.surface === grant.surface && context.scope === grant.scope && digest(context.allowlist) === grant.allowlistHash;
    if (valid) grant.consumed = true;
    return valid;
  }

  #authorizeApproval(context) {
    const grant = this.#approvalGrant;
    if (!grant || grant.consumed || grant.expiresAt <= this.#now()) return false;
    const valid = context.sessionId === grant.sessionId && context.ownerId === grant.ownerId && context.approverId === grant.ownerId &&
      context.actionHash === grant.actionHash && context.actionType === grant.actionType && context.observationSequence === grant.observationSequence;
    if (valid) grant.consumed = true;
    return valid;
  }

  async #startOperation({ taskId, toolName, arguments: args, idempotencyKey, requiresApproval, signal, proposal = null }) {
    const proposed = proposal || await this.#core.proposeTool({ taskId, toolName, arguments: args, idempotencyKey }, { signal });
    const operation = proposed.operation;
    if (!operation || operation.taskId !== taskId || operation.toolName !== toolName) fail('CORE_PROPOSAL_MISMATCH', 'NEXUS Core returned a mismatched tool proposal.', 502);
    if (operation.status === 'SUCCEEDED' && operation.result) return { replayed: true, result: operation.result, operationId: operation.operationId };
    if (requiresApproval !== operation.requiresApproval) fail('CORE_APPROVAL_POLICY_MISMATCH', 'NEXUS Core approval metadata does not match the registered tool contract.', 502);
    if (operation.status === 'PENDING' && operation.requiresApproval) {
      await this.#core.approveTool({ taskId, operationId: operation.operationId, arguments: args, checkpointVersion: operation.checkpointVersion }, { signal });
    } else if (operation.status !== 'PENDING' && operation.status !== 'AUTHORIZED') {
      fail('CORE_OPERATION_NOT_STARTABLE', `NEXUS Core operation is ${operation.status}.`, 409);
    }
    const started = await this.#core.startTool({ taskId, operationId: operation.operationId }, { signal });
    if (started.replayed) return { replayed: true, result: started.result, operationId: operation.operationId };
    if (!started.operation || started.operation.status !== 'RUNNING' || stableJson(started.operation.arguments) !== stableJson(args)) {
      await this.#markRecoveryRequired(taskId, operation.operationId).catch(() => {});
      fail('CORE_START_BINDING_MISMATCH', 'NEXUS Core start response did not match the approved arguments.', 502);
    }
    return { replayed: false, operationId: operation.operationId, checkpointVersion: operation.checkpointVersion };
  }

  async #markRecoveryRequired(taskId, operationId) {
    return this.#core.reconcileTool({ taskId, operationId, confirmed: false });
  }
}
