# NEXUS Core 0.33.1 — Phase 6.1 audit patch record

**Status: NOT VERIFIED for production.** This document accompanies a separately versioned audit patch candidate. It does not supersede or alter the original supplied `NEXUS_Core_0.33.0_Production_Acceptance.zip`.

## Finding in original 0.33.0

Independent inspection and an API-level SQLite-harness reproduction found a HIGH-severity state-transition defect in `integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js`, method `commitTool(body, recovered = false)`. The original implementation accepted both `RUNNING` and `RECOVERY_REQUIRED` for ordinary commits. The authenticated public `/api/tools/commit` route invokes the ordinary (`recovered = false`) path. Consequently, a caller could submit a matching result after a write had entered `RECOVERY_REQUIRED`, and the journal could be marked `SUCCEEDED` without going through confirmed reconciliation. The original 0.33.0 archive is therefore **REJECTED**.

## Correction in 0.33.1

Ordinary commits are now restricted to `RUNNING`. The `RECOVERY_REQUIRED` state is accepted only when the internal reconciliation path supplies `recovered === true`, which is invoked only after the explicit confirmed-reconciliation gate. The fix is applied at both the initial and fresh in-transaction state checks.

The regression drives the authenticated Agent API route, checks HTTP 409 for an ordinary commit, inspects the SQLite operation journal to confirm `RECOVERY_REQUIRED` remains with no result, and then verifies confirmed reconciliation can record the matching result.

## Additional request-stream hardening

In the root API Worker, integrated Agent API Worker, and Durable Object parser, bodies rejected before stream acquisition due to malformed or declared over-limit `Content-Length` are now explicitly cancelled. Actual byte counting remains based on bytes read from the stream, not the header. Regression coverage checks exact 64 KiB acceptance, one-byte-over rejection, early declared-over-limit cancellation, invalid UTF-8, aborted streams, and repeated/concurrent oversized bodies.

## Approval and concurrency evidence

An additional adversarial test issues one valid approval for a state-changing `project-save-draft` proposal and submits two concurrent `/api/tools/start` requests. Exactly one succeeds; the other receives 409. SQLite evidence confirms the approval is consumed once, the operation has one `RUNNING` state, and the per-task tool-call counter increments once. No filesystem side effect is invoked by this test.

## Test evidence and qualification boundary

The Phase 6.1 focused acceptance file contains 14 tests. The independent test report records the separately executed root JavaScript, Python, and Agent Workflow suite counts. The root `npm run check:full` wrapper timed out at the execution boundary despite the underlying suites reporting successful summaries; those suites were then invoked separately. The build and browser checks have their own qualifications in the full independent audit report.

No Wrangler deploy, staging migration, production request, or live smoke test against Cloudflare was performed. The archive does not define an isolated staging Worker/DO resource set, account access and Wrangler CLI are unavailable in this audit environment, and browser-based iframe penetration testing did not complete. Accordingly, the patched candidate remains **NOT VERIFIED** for production.

The application version is `0.33.1`; the Agent Workflow integration remains `0.16.1`; the Durable Object schema marker remains `0.32.0` because the patch does not change persistent schema.
