# NEXUS Core 0.32.0 — Phase 5 engineering and operating notes

## Release scope

Phase 5 introduces a deterministic, server-controlled self-healing controller to the existing Agent Workflow plan-generation and research-synthesis stages. The controller owns valid lifecycle transitions, repair admission, durable counters, restart behavior, fencing and success status. A model response is untrusted input and cannot increase limits, change permissions, mark work successful or invoke tools.

This is an integrated continuation of the supplied Phase 0.31.0 Phase 4 patch chain, not a new application. The existing Controlled Tool Gateway remains authoritative for registered tool execution. Phase 5 adds no competing executor and does not relax approval requirements.

## Actual execution lifecycle

For a plan or research synthesis step, the controller initializes or loads the task's signed state, obtains a new fencing token, confirms task status/deadline/emergency-stop state and admits the workflow step and model operation against durable counters. It then invokes the existing Phase 2 metered model path. The model result is parsed and validated by the workflow's deterministic schema/context validator.

On a permitted correctable structured-output failure, the controller writes an inspection event and creates a versioned repair proposal. The proposal is checked for exact keys, parent task/step, failure identity, attempt number and allowed action. The controller, not the model, enforces the registry classification and only allows non-side-effecting repair paths. It re-admits the next model call through the existing token/cost/deadline controls and persists the result. An independent validator checks the same immutable task criteria. Only then does the controller write `SUCCEEDED`.

Transient read-only failure classification is implemented, but the current Agent Workflow has no autonomous Project Vault read executor. Consequently, the production workflow currently uses automatic regeneration of non-side-effecting plan/research model outputs; tool proposals are saved for human review. This should not be confused with an autonomous tool-repair agent.

## Hard limits and metering

Server-owned initial ceilings are:

| Limit | Maximum |
|---|---:|
| Automatic repairs per step | 2 |
| Automatic repairs per task | 10 |
| Repair-cycle iterations per task | 12 |
| Tool calls per task | 100 |
| Workflow steps per task | 30 |

The durable counter admissions are serialized in the same SQLite Durable Object and are not restored from model output. The ControlPlane clamps configured task timeouts to a 24-hour maximum; its default is 10 minutes unless the validated deployment setting overrides it. Existing stricter Phase 2 token, cost, deadline, circuit-breaker and retry controls remain authoritative. Existing lower ControlPlane operation/checkpoint caps (24 operations and 48 checkpoints per task) also remain in force. Each plan/research model attempt is metered through `runModelWithControls`; deterministic local inspection and validation do not issue additional model calls. A proposal's estimated token/cost fields are estimates, not grants or budget reservations.

The current product has no model-controlled child-task/delegation API. There is therefore no new child-task budget inheritance mechanism in this release; a future delegation feature must define and enforce parent-linked budgets before it is exposed.

## Write-safety and approvals

The existing registered tool registry remains authoritative. The known `project-save-draft` operation is `local_write` and requires Phase 4's fresh single-use HMAC approval bound to task, operation, tool, exact arguments hash, checkpoint, principal, nonce and expiry. The gateway/ControlPlane does not trust a model-provided action label. Approval is consumed atomically with operation start after a fresh stop/task/deadline/checkpoint/tool-call check. A previous approval cannot authorize a changed operation or later retry.

The self-healing workflow currently does not dispatch tool proposals. It cannot auto-retry or auto-repair a state-changing tool. A protected or uncertain write is classified as requiring recovery; the controller does not infer failure or success and does not start another write. Existing read-only reconciliation can be used only where the Phase 4 browser operation recovery contract permits it, and any new write still needs fresh approval.

## Cancellation and emergency stop

Task cancellation and the shared emergency-stop state are checked before each self-healing iteration and again at ControlPlane tool-start. The tool-start transaction also checks durable task status, cancellation reason, deadline, checkpoint version, operation status and the hard tool-call ceiling before consuming approval and marking the operation running. A newly claimed self-healing lease increments its fencing token, invalidating a stale worker.

The release reuses the existing shared emergency stop; it does not add an independent per-task emergency-stop table. Existing in-flight operations cannot necessarily be rolled back. An interrupted or uncertain operation remains unresolved rather than being automatically compensated with another write.

## Durable history and recovery

Self-healing state and history live in additive SQLite tables in the existing `NexusControlPlane` Durable Object. Each revision binds task identity, state, revision, prior digest, canonical checkpoint, HMAC signature and integrity-key-version label. Append uses transaction/expected revision/fencing-token checks. The history update trigger rejects in-place update; recovery verifies event order, previous-digest continuity, signatures, latest run-state head and consistency with the durable state/checkpoint history. A mismatch fails closed.

The key-version field is metadata only. The current installation uses the configured `NEXUS_CHECKPOINT_HMAC_SECRET` stable key; automatic old/new key rotation and key-ring verification are not implemented. Rotating the secret without a reviewed migration will make old signed records unverifiable and trigger fail-closed recovery.

If a worker stops after a model operation was prepared but before the durable operation result is committed, the controller does not blindly repeat that model request. It moves to recovery-required because completion and billing cannot be established safely. If it stopped during verification, the controller can replay only an already committed journal result; replay-only mode cannot create or execute a missing operation.

## Transparency

The existing execution transparency path is extended with bounded, user-safe decision summaries and explicit repair/verification state. It explains observable decisions and outcomes; it does not publish private chain-of-thought, secrets, HMAC material or authentication context. A repair proposal and an executed/validated repair remain distinct states.

## Deployment and verification boundary

No new Durable Object binding or D1 database is introduced. The Phase 5 DO schema extension is additive to the existing `NEXUS_CONTROL_PLANE` binding/class. Deploy the DO owner Worker before the API/Workflow Worker, retain the existing access/HMAC secrets and origin configuration, and follow `NEXUS_CORE_0.31.0_PHASE4_DEPLOYMENT.md` for Phase 4 deployment order. Do not rotate the HMAC secret as part of this upgrade.

The included verification uses Node's SQLite Durable Object harness and deterministic mocked model/tool responses. It is not a live Cloudflare deployment, real provider inference, multi-region consistency test, or physical Android/browser storage test. Production rollout still needs a disposable Cloudflare task for cancellation, lease races, tool approval, signed history and uncertain-write recovery.

## Known limitations

- Automatic repair is currently wired to non-side-effecting plan/research structured outputs, not a general repair-capable autonomous tool executor.
- Agent Workflow currently persists tool proposals for human review; it does not run automatic read-only Project Vault repairs.
- Task delegation/child tasks are not supported, so delegated budget inheritance is not implemented.
- Emergency stop reuses the shared control-plane stop; per-task emergency-stop isolation is not implemented.
- HMAC key version is recorded, but key-ring rotation is not implemented.
- Cloudflare production deployment and Android/browser acceptance remain untested by this local archive build. The task timeout defaults to 10 minutes and can be configured up to, but not beyond, 24 hours.
