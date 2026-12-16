# NEXUS Core 0.32.0 — Phase 5 Implementation Report

**Release status:** locally verified Phase 5 release candidate. The self-healing controller is implemented and integrated into the existing Agent Workflow plan-generation and research-synthesis stages. It is not yet a general-purpose autonomous tool-repair executor; see the explicit limitations below.

## Baseline and provenance

The two supplied archives did not contain a standalone, complete 0.31.0 source checkout. The 0.31.0 working tree was reconstructed from the supplied 0.27.0 source-and-tests archive, the consolidated 0.30.0 Phase 3 patch, the required PWA rebuild, and the 0.31.0 Phase 4 patch. The source archive and patch hashes were checked: 0.27.0 source ZIP `06285a2e2cdb5ce94bff898ebae51c049302b5d0fc968213b15cfcdf13dfb9e3`, consolidated Phase 3 patch `ef0783a7b693c97961ab2a99a3f0f2b813b1d22132fe469e1ba5f7c4f97fe187`, and Phase 4 patch `458f03a41b403c8ec3ed0b7c8ef5c67b4b155286382a4ebe382a4a50007fd89e`. Both patch applications completed cleanly. The reconstructed `package.json` reported `0.31.0` before Phase 5 edits. This is a reconstruction from the supplied artifacts, not an independently cloned upstream Git repository; upstream branches/tags and production deployment history were not available in these archives.

Fresh baseline runs before Phase 5 changes passed: root `npm run check:full` (358 JavaScript tests, 79 Python native-model tests, 46 Python v0.19 tests) and Agent Workflow `npm run check` (116 tests). The Phase 4 upload's 358/116 test counts were therefore corroborated by this reconstructed source. Its separate 29-test security figure was a reported result; the final combined focused gateway/control-plane suite run for this release is 31 tests.

## A. Implementation summary

Added `src/runtime/self-healing-engine.mjs` as the deterministic controller and integrated it with the existing Agent Workflow and `NexusControlPlane`. The controller owns explicit state transitions, failure classification, repair proposal validation, loop/repair limits, independent verification, and task success status. The Durable Object owns durable counters, lease/fencing tokens, stop/deadline checks, checkpoint revisions and HMAC-chained history.

Model requests continue through Phase 2 `runModelWithControls`, with a reserved/committed token and cost budget, deadline checks and circuit-breaker controls. That wrapper sets `retryLimit: 0` for model calls; each autonomous correction is a separate controller-admitted, durable operation and separately metered model request. Tool execution remains behind the Phase 4 Controlled Tool Gateway.

## B. Changed files relative to reconstructed 0.31.0

### Added

- `PHASE5_IMPLEMENTATION_REPORT.md`
- `docs/NEXUS_CORE_0.32.0_PHASE5_ENGINEERING.md`
- `integrations/agent-workflow-0.16.1/tests/self-healing.test.mjs`
- `src/runtime/self-healing-engine.mjs`

### Modified

- `CHANGELOG.md`
- `README.md`
- `index.html` (generated application bundle)
- `index.template.html`
- `integrations/agent-workflow-0.16.1/README.md`
- `integrations/agent-workflow-0.16.1/src/runtime/agent-task-workflow.mjs`
- `integrations/agent-workflow-0.16.1/tests/agent-task-workflow.test.mjs`
- `integrations/agent-workflow-0.16.1/tests/controlled-tool-gateway.test.mjs`
- `integrations/agent-workflow-0.16.1/tests/helpers/control-plane-harness.mjs`
- `integrations/agent-workflow-0.16.1/worker/agent-workflow.js`
- `integrations/agent-workflow-0.16.1/worker/dashboard-worker.js` (generated Agent Worker bundle)
- `integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js`
- `package.json`
- `pwa-site/PWA_README.txt` (generated upload directory)
- `pwa-site/index.html` (generated upload directory)
- `pwa-site/sw.js` (generated upload directory)
- `scripts/build-pwa-site.mjs`
- `src/gateway/controlled-tool-gateway.mjs`
- `src/runtime/nexus-control-plane-client.mjs`
- `sw.js`
- `tests/project-import-ui.test.mjs`
- `tests/release-docs.test.mjs`
- `tests/simulation-ui.test.mjs`
- `tests/source-build-inputs.test.mjs`
- `tests/task-ui-build.test.mjs`
- `tests/ui-v020.test.mjs`
- `worker/dashboard-worker.js` (generated root Worker bundle)

No files were removed. The exact file comparison was made against a fresh reconstruction of the 0.31.0 Phase 4 baseline, excluding Git metadata and Python cache files.

## C. Actual execution lifecycle

For the plan-generation and research-synthesis workflow steps, the controller initializes or validates signed state, acquires a new fencing token, checks cancellation/emergency stop/task status/deadline, and atomically admits the workflow step and model call against durable counters. The existing Phase 2 metered model path then runs. Output parsing and the original step validator are deterministic and preserve the original task context and source set.

A permitted structured-output validation failure is classified and checkpointed as `INSPECTING`. The controller creates a strict `nexus-repair-proposal-0.32` object, validates its exact fields, task/step/failure identity and attempt number, verifies registered tool metadata and rejects any write-capable tool. The controller admits the correction as a new metered model call, records `REPAIR_EXECUTING`/`VERIFYING`, and calls a separate deterministic validator. Only validator success allows `SUCCEEDED`.

On restart, `REPAIR_PROPOSED` and `REPAIR_VALIDATED` restore the exact signed proposal without resetting counters. If an external model request was prepared but not durably committed, the engine fails closed as `RECOVERY_REQUIRED` rather than issuing a possible duplicate paid request. Restart during verification uses replay-only mode: it can read an already committed operation result, but it cannot create or execute a missing request.

## D. Write-safety audit

`project-save-draft` remains registered as `local_write` and requires approval. The gateway reads the actual registry descriptor; a model description cannot rename a write tool as read-only. Repair proposal validation only accepts registered `read_only` tools with `requiresApproval === false` and `idempotency === 'read_safe'`. The current Agent Workflow does not execute any model-proposed tools; tool proposals remain for human review.

Gateway operation start rechecks the emergency-stop flag, control-task cancellation/status/deadline, current checkpoint version, operation state and durable 100-call ceiling inside the same transaction that consumes the single-use approval and starts the operation. Approval remains bound to task, operation, tool, idempotency key, exact argument hash, checkpoint version, principal, nonce and expiry. If stop/cancellation prevents start, the approval is not consumed and the operation is not marked running.

Protected writes are never retried or replaced by the self-healing loop. An uncertain write is not labelled failed or succeeded based on guesswork; it remains in recovery/reconciliation. Any new write execution must use a new operation and fresh exact approval. Existing Phase 4 OPFS readback reconciliation remains a separate, human-supervised browser recovery contract.

## E. Budget and cancellation audit

Initial controller ceilings are hard-coded server policy: 2 repairs per step, 10 repairs per task, 12 iterations per task, 100 model calls per task, 100 tool calls per task and 30 workflow steps. The ControlPlane clamps the configured task timeout to a maximum of 24 hours; the default task timeout is 10 minutes unless overridden by the validated deployment setting. Existing stricter limits remain effective: Phase 4 ControlPlane caps of 24 operations and 48 checkpoints per task can stop execution before the newer nominal ceilings. Existing Phase 2 token/cost/deadline budgets and circuit breakers remain in the request path. Repair estimate fields are informational; they do not grant budget or bypass reservations.

Counter admission uses an expected revision and an atomic SQLite transaction. Duplicate/concurrent admissions cannot spend the same remaining slot. Counters persist across Worker restarts and workflow resumption. Each explicit new lease claim increments the fencing token, including a duplicate claim with the same holder ID; stale workers cannot write a new checkpoint. Parent/child delegation is not supported by the current Agent Workflow API, so model-created child tasks and inherited child budgets are not implemented.

Task cancellation and the existing shared emergency stop are checked before each self-healing iteration and at the actual gateway operation-start boundary. Cancellation is task scoped. Emergency stop is shared at the control-plane scope; this release does not add a separate per-task emergency-stop registry. In-flight external operations cannot necessarily be rolled back; their outcome remains subject to the existing operation recovery rules.

## F. Independent verification

Plan output is re-validated with `validatePlanOutput`; research synthesis is re-validated with `validateResearchBrief` and its supplied source-reference constraints. The verifier callback is separate from the execute callback and the model's claim of success is not sufficient. Schema-invalid output cannot reach `SUCCEEDED`. A failed verification may cause another bounded structured-output correction only if the controller still has repair and budget capacity. A verification timeout or inability to replay an already committed result ends in `RECOVERY_REQUIRED`.

## G. HMAC and checkpoint integrity

The Durable Object adds `nexus_self_healing_runs`, `nexus_self_healing_history` and `nexus_task_execution_counters`. Every transition/admission appends a canonical checkpoint, prior digest, SHA-256 digest and HMAC record, along with a signed execution event referencing the checkpoint digest. Expected revision, history head, event head and fencing token are checked in an atomic transaction. An update trigger rejects in-place edits to self-healing history. Reads verify the HMAC chain, sequence continuity, current head, event-to-checkpoint binding and existing Phase 3 durable checkpoint history. Tampering, gaps, reordering or inconsistency fail closed.

`integrityKeyVersion` is metadata. The current implementation uses the configured `NEXUS_CHECKPOINT_HMAC_SECRET` as one stable secret; it does not provide multi-key rotation. Rotate neither the secret nor the version label without a separately reviewed migration and key-ring verification implementation.

## H. Test results

| Test category | Result | Evidence |
|---|---|---|
| Existing Phase 1–4 regression | PASS | Fresh reconstructed baseline: root 358 JS + 79 Python + 46 v0.19; Agent 116. Current full suites remain green. |
| Successful self-healing | PASS | 24 focused Phase 5 tests; malformed output repaired and independently verified. |
| Repair-bound enforcement | PASS | Per-step 2, per-task 10, iteration 12 and 30 workflow-step limits tested against SQLite Durable Object. |
| Budget enforcement | PASS | 100 model-call and 100 tool-call caps; Phase 2 token/cost/deadline stop paths; task-timeout clamp of 24 hours (10-minute default); 24-operation/48-checkpoint ControlPlane caps; circuit-breaker regression. |
| Cancellation and emergency stop | PASS | Before/during-loop tests plus gateway atomic start-boundary tests; no new operation starts when stop is active. |
| Write-safety invariants | PASS | No-approval write rejection, HMAC approval binding/replay tests, stop-before-start with approval unconsumed, and uncertain-write recovery regression. |
| Independent verification | PASS | Valid repair, invalid output, model-declared success rejection and verifier-timeout recovery tests. |
| HMAC and checkpoint integrity | PASS | Valid chain, immutable history, missing/reordered event, altered HMAC and legacy durable checkpoint tampering tests. |
| Durable Objects | PASS (local harness) | SQLite Durable Object control-plane tests run in the Agent suite; not a Cloudflare production test. |
| Python tests | PASS | 79 native-model tests and 46 v0.19 tests. |
| Node checks | PASS | `node --check` on 8 changed/runtime/Worker files; root and Agent checks also run their configured syntax checks. |
| Bundle reproducibility | PASS | Root build repeated twice and compared by SHA-256 for 15 files; Agent integration build repeated twice and compared the same 15 generated artifacts. |

Actual final commands and results:

- `npm run check:full` (repository root): exit 0; 359/359 JavaScript tests, 79/79 Python native-model tests, 46/46 Python v0.19 tests.
- `npm run check` (`integrations/agent-workflow-0.16.1`): exit 0; 140/140 tests.
- `node --test tests/self-healing.test.mjs` (Agent Workflow): exit 0; 24/24 Phase 5 tests.
- `node --test tests/controlled-tool-gateway.test.mjs tests/nexus-control-plane.test.mjs` (Agent Workflow): exit 0; 31/31 tests.
- Eight targeted `node --check` commands: all exit 0.
- Two consecutive root builds and two consecutive Agent integration builds: SHA-256 manifests identical within each pair (15 generated files each).

The local Node runtime emits its standard experimental warning for `node:sqlite`; the test runs themselves passed.

## I. Release archive

The complete 0.32.0 project archive is delivered separately as `NEXUS_Core_0.32.0_Phase5_Consolidated.zip`. Its size, SHA-256, ZIP integrity result and secret-scan result are provided with the release link in the accompanying delivery message and checksum sidecar.

## J. Remaining limitations

1. Automatic repair currently targets non-side-effecting structured model output in plan generation and research synthesis. There is no autonomous repair-capable tool executor.
2. Automatic read-only Project Vault tool repair is not wired into the Agent Workflow. Tool proposals remain for human review; this is deliberate under the present architecture.
3. There is no task delegation/child-task API, so inherited budgets for model-created child tasks are not implemented.
4. Emergency stop reuses the existing shared stop. Per-task emergency-stop isolation is not implemented.
5. HMAC key-version labeling exists, but multi-key/key-ring rotation is not implemented.
6. Tests use Node's SQLite Durable Object harness and mocked model responses. Cloudflare production deployment, real provider inference, production multi-worker scheduling, and browser/Android OPFS/IndexedDB acceptance remain unverified.
7. Existing stricter operation/checkpoint ceilings may terminate work before the new nominal Phase 5 tool/iteration limits are reached. The task timeout defaults to 10 minutes and is configurable only up to a hard 24-hour maximum; the 24-hour value is a ceiling, not the default.

This release is not claimed to be bug-free or production-deployed. It is a tested local Phase 5 implementation with explicit, documented scope boundaries.
