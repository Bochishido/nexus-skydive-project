# NEXUS Core — Changelog

## 0.33.2 — Phase 6.2 independent audit qualification candidate

### Security and consistency corrections
- Confirmed reconciliation now requires the operation to be durably `RECOVERY_REQUIRED`; a forged or premature `confirmed: true` request from `RUNNING` is rejected without storing a result.
- Tool-journal success and Durable Object operation/checkpoint/history commit are performed inside one SQLite `transactionSync` boundary. A recovery-state race can no longer leave the durable operation committed while the tool journal remains unresolved.
- Generic public durable-operation begin/commit routes reject the reserved `tool:` operation-key namespace. Tool operations are created and committed only by the Controlled Tool Gateway path.
- Updated the browser error-recovery path to explicitly transition into `RECOVERY_REQUIRED` before submitting a locally read-back result.

### Verification
- Added four focused adversarial tests: premature confirmed reconciliation, recovery-vs-commit atomicity race, generic durable-operation route bypass, and forced SQLite transaction rollback consistency.
- Root full check: 359 JavaScript, 79 native-model and 46 v0.19 tests passed.
- Integrated Agent Workflow check: 158/158 tests passed.
- Combined distinct local tests: 642.
- Chromium runtime qualification remains blocked; Cloudflare staging and production remain not verified.

### Release boundary
- This is a separate 0.33.2 qualification candidate. The supplied 0.33.0 and prior 0.33.1 archives are preserved unchanged.
- No Durable Object schema migration was added; schema marker `0.32.0` remains unchanged.
- No Cloudflare deployment was performed. Production readiness is **NOT VERIFIED**.

## 0.33.1 — Phase 6.1 independent audit patch candidate

### Security corrections
- Closed the HIGH-severity recovery-state transition defect: ordinary `/api/tools/commit` requests can commit only `RUNNING` operations. `RECOVERY_REQUIRED` can transition to success only through the explicit confirmed reconciliation path.
- Explicitly cancel request bodies rejected early from declared oversized or malformed `Content-Length` headers in the API Workers and Durable Object stream parser. Actual streamed-byte accounting remains authoritative.

### Adversarial acceptance coverage
- Added actual API/SQLite regression proving public commit cannot falsely complete an uncertain write, and confirmed reconciliation remains available.
- Added exact-limit/one-byte-over, invalid UTF-8, interrupted stream, early-declared-size cancellation, repeated/concurrent oversized stream, and concurrent single-use write-approval tests.
- Phase 6.1 focused tests: 14/14; patched Agent Workflow suite: independently rerun separately. See `docs/NEXUS_CORE_0.33.1_PHASE6.1_AUDIT_PATCH.md`.

### Release boundary
- This is a separately versioned audit patch candidate. The supplied `0.33.0` archive remains unchanged and is **REJECTED** as a release candidate because of the recovery defect.
- No Durable Object schema migration was added; schema marker `0.32.0` remains intentionally unchanged. Staging/production qualification remains **NOT VERIFIED**.


## 0.33.0 — Phase 6 Production Acceptance Candidate

### Fixed
- Corrected Agent API CORS preflight to advertise the implemented memory `PUT` and `DELETE` methods while rejecting `null` and untrusted origins.
- Added bounded streaming reads in the SQLite Durable Object so actual request bytes are checked before buffering; oversized streams are cancelled and rejected.
- Aligned the artifact-version route's 132 KiB limit with the API and corrected plan/research 413 messages to 12,000/24,000 bytes.
- Updated application/export/health metadata and PWA cache namespace to 0.33.0.

### Added
- Eight Phase 6 acceptance regression tests and a standalone read-only-by-default live deployment smoke script.
- Source-derived environment, deployment, rollback/incident and acceptance documents.

### Preserved and release boundary
- Phase 1–5 execution authority, approval, idempotency, budget, integrity, recovery and write-safety rules are unchanged.
- No new Durable Object class, binding or migration; the existing `nexus-control-plane-v1` lineage and `0.32.0` storage schema marker remain.
- Local suites pass; staging/production deployment and live acceptance are **NOT VERIFIED**.

## 0.32.0 — Bounded Self-Healing Execution and Independent Verification

### Added
- Controller-owned `PLAN → EXECUTE → INSPECT → REPAIR → VERIFY` lifecycle for the Agent Workflow plan-generation and research-synthesis model steps, with explicit state transitions and fail-closed unknown-error classification.
- Strict versioned repair proposal schema; registered tool permissions and idempotency classifications are checked server-side, and the model cannot execute a proposal or change policy.
- Durable repair counters and hard limits: 2 automatic repairs per step, 10 per task, 12 repair-cycle iterations per task, 100 tool calls per task and 30 workflow steps. Existing stricter Phase 2 budgets and existing lower ControlPlane operation/checkpoint limits remain in effect.
- SQLite Durable Object lease fencing, atomic admission and stop checks, immutable HMAC-chained self-healing checkpoint history, restart validation and fail-closed recovery for ambiguous prepared model operations.
- Independent plan/research validators; success is committed only after deterministic validation against the immutable task inputs.
- Bounded user-safe decision summaries in the existing execution transparency flow.
- 23 focused Phase 5 controller and Durable Object tests.

### Preserved
- Phase 1–4 security, strict schemas, model routing, circuit breakers, token/cost/deadline budgets, durable task/checkpoint state, HMAC approval binding, single-use approval, operation journal, Controlled Tool Gateway, signed artifacts, HTML sandboxing and execution transparency.
- Existing Project Vault tools remain proposal/review/approval gated; no alternate executor or autonomous Project Vault write path was added.

### Scope and deployment boundary
- Automatic repair currently applies to non-side-effecting plan-generation and research-synthesis model outputs. The workflow does not yet autonomously dispatch repair tool calls or perform automatic read-only Project Vault recovery. Tool proposals remain human-reviewed.
- There is no agent child-task delegation API in this baseline, so inherited budgets across model-created child tasks are not applicable or implemented.
- Emergency stop uses the existing shared control-plane stop; cancellation remains task scoped. No separate per-task emergency-stop registry was added.
- HMAC key-version metadata is recorded, but multi-key rotation is not implemented; keep the configured secret stable.
- Local SQLite harness verification is not a Cloudflare production deployment test.

## 0.31.0 — Controlled Tool Gateway, Secure Artifacts and Execution Transparency

### Added
- Central server-side allowlist for the four existing Project Vault tools, with strict argument/result schemas, request/result byte caps, explicit permission classifications and tool budgets.
- RFC 8785-compatible canonical argument binding and single-use HMAC-SHA-256 approvals tied to tool, arguments, principal, task, checkpoint, nonce, expiry and operation identity.
- SQLite-backed tool operation journal, durable before/after checkpoints, idempotency, concurrent start serialization, lease expiry detection, and explicit recovery reconciliation for uncertain outcomes.
- Recovery-list API and browser UI action. Read-only operations may be re-read; create-only draft writes are verified against OPFS bytes and metadata and are never automatically repeated. Browser IndexedDB schema v3 stores a pre-write draft intent so a crash between OPFS commit and file-manifest persistence can be reconciled without replaying the write.
- HMAC-signed artifact storage with append-only versions, integrity verification on listing/reading, and a responsive artifact workspace.
- Sanitized Markdown/HTML static previews with deny-by-default CSP and a sandboxed iframe with no script or same-origin permissions.
- HMAC-verified, collapsible execution transparency events, including artifact-version creation events. The UI distinguishes proposals from committed operations and does not expose private model reasoning; public workflow summaries are capped to 200 recent events while the signed journal retains its configured history.
- Regression tests for registry parity, approval binding/replay, concurrent operation starts, uncertain-operation recovery, artifact versions, iframe security and safe trace rendering.

### Preserved
- Phase 1 input/authentication hardening, Phase 2 circuit breakers/budgets/model routing/cancellation and the Phase 3 SQLite task/checkpoint database, signed memory, grounded citations and existing control-plane migration.
- Existing browser-local Project Vault OPFS/IndexedDB storage and the four registered tools; server-side gateway records are the authorization and audit boundary, while actual file reads/writes remain in the browser.

### Deployment boundary
- Reuses `NEXUS_CONTROL_PLANE` and `nexus-control-plane-v1`; no new Wrangler binding or migration.
- Requires the existing `NEXUS_ACCESS_TOKEN` and `NEXUS_CHECKPOINT_HMAC_SECRET` secrets to be configured on the relevant Workers.
- Single-principal authentication remains in effect. Production deployment and browser/device acceptance must be performed separately.

---

# NEXUS Core 0.27.0 — Changelog

## 0.27.0 — Local Agent Workspace and verified project operations

### Added
- A browser-local Agent Workspace built on the existing policy-gated Agent Runtime.
- Four explicitly registered Project Vault tools: list projects, search an indexed project, read a small verified text/code file, and create a new local Markdown review draft.
- Persisted IndexedDB agent-run checkpoints, a bounded 30-run history, recovery marking for interrupted steps, and checkpoint export.
- Explicit, exact-step approval for the only write operation. The write is create-only below `NEXUS_Artifacts/`; source files cannot be overwritten or deleted by the tool.
- Project search/read/write results are bounded, path-checked and tied to Project Vault verification. Draft content is read back from OPFS and SHA-256 checked after commit.
- An end-to-end test for registered local search, checkpoint reload, exact approval, create-only write and persisted result evidence.

### Fixed
- Isolated inlined agent-tool helper scope to prevent top-level name collisions in the generated single-file app.
- Fail-closed Agent Workspace controls until IndexedDB checkpoint storage is ready.
- Clear guidance for file-manager/opaque preview contexts that cannot access durable IndexedDB/OPFS.
- Corrected legacy release tests that still expected the 0.26.0 cache namespace and six Studio panels.

### Preserved
- 500 MB Project Vault, local text/code indexing, Unicode/Burmese-aware lexical retrieval, verified Ask/Task Lab evidence handoff, workspace backup, Task Lab, Simulation Lab, Cloudflare adapter and experimental native-model workbench.

### Scope boundary
This is a useful local-operation milestone, not production autonomous execution. It does not provide a server-side durable queue, model-directed unrestricted tool execution, shell access, phone control, background execution, or external side effects. The native NEXUS model remains experimental.
