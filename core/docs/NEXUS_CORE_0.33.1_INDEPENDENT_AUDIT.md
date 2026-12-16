# NEXUS Core 0.33.1 — Independent Engineering Audit

**Audit scope:** Independent examination of the supplied NEXUS Core 0.33.0 Phase 6 release candidate and a separately versioned 0.33.1 audit patch candidate.  
**Audit disposition:** Original 0.33.0 candidate **REJECTED**. Patched 0.33.1 candidate **NOT VERIFIED for production**.  
**Deployment:** No Cloudflare deployment or production mutation was performed.

## 1. Executive decision

The supplied `NEXUS_Core_0.33.0_Production_Acceptance.zip` was independently identified and its integrity matched the previously reported archive identity. Source inspection and an authenticated API/SQLite-harness reproduction found a HIGH-severity recovery-state transition defect. The public authenticated `/api/tools/commit` route could mark a write in `RECOVERY_REQUIRED` as `SUCCEEDED` without using the explicit confirmed-reconciliation path. Therefore the exact 0.33.0 candidate is **REJECTED**.

A minimal correction was applied only to a separate extracted audit copy and assigned a new product version, `0.33.1`. A regression test exercises the real Agent API route and durable SQLite journal. Additional request-body cancellation and concurrent one-use approval tests were added. The patched source passes the local suites listed below. This does **not** qualify the application for production: no isolated staging configuration or Cloudflare account access was available, Wrangler was not installed or pinned, a real deployed smoke test was not run, and browser-based artifact isolation testing did not complete. The 0.33.1 candidate is therefore **NOT VERIFIED** for production.

## 2. Evidence policy and audit scope

Evidence levels used in this report:

- **Source inspection:** actual source/configuration was read and traced.
- **Static check:** parser, syntax check, or deterministic bundle comparison completed.
- **Unit/integration:** actual application functions or Worker entrypoints ran under local test fixtures and SQLite harnesses.
- **Local HTTP fixture:** the standalone script called a local Worker-compatible HTTP server.
- **Cloudflare staging / production:** not performed.

The supplied ZIP contains no `.git` directory. The connected GitHub account did not expose a NEXUS repository, so commit history, tags, branches, remote PRs, and CI records could not be independently connected to this source snapshot. The audit prompt received in the conversation ends mid-sentence in Section 12.2; only the visible requirements could be assessed. The original archive was preserved read-only and never overwritten.

## 3. Archive identity — VERIFIED

| Property | Independently measured | Previously reported | Result |
|---|---:|---:|---|
| File size | 3,457,278 bytes | 3,457,278 bytes | Match |
| ZIP entries | 222 | 222 | Match |
| SHA-256 | `3f270c057a988a3bbe158c8b0bbc18bcb0e8399abe7c5f6492ec4872d51d9b0f` | Same | Match |
| ZIP integrity | `unzip -t` clean | Reported clean | Verified |
| Unsafe ZIP paths | No absolute or `..` traversal entries found | Not stated | Verified |
| Version | Root package `0.33.0` | `0.33.0` | Match |

The archive includes no Git metadata. The Agent Workflow manifest remains `0.16.1`; this is an independently versioned integration package. The Durable Object schema marker remains `0.32.0`; the audit patch does not change the persistent schema.

## 4. HIGH-severity release-blocking finding

### NEXUS-61-001 — Ordinary commit can promote an uncertain write

**Severity:** HIGH  
**Status:** Reproduced in original 0.33.0; fixed in the separate 0.33.1 audit candidate.  
**Affected source:** `integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js`, `commitTool(body, recovered = false)`; public route mapping in `integrations/agent-workflow-0.16.1/worker/index.js`.

The original implementation allowed both `RUNNING` and `RECOVERY_REQUIRED` states through the ordinary `commitTool` path. The authenticated public `/api/tools/commit` route maps to the ordinary `/v1/tools/commit` handler and calls this method with its default `recovered = false`. The explicit `/api/tools/reconcile` path has a `confirmed === true` gate but the ordinary commit path did not.

**Independent reproduction:** a local Worker and native SQLite Durable Object harness created a write proposal, issued and consumed a valid approval, started the operation, and moved it to `RECOVERY_REQUIRED` using unconfirmed reconciliation. A subsequent authenticated request to public `/api/tools/commit` with a schema-valid result whose path, size and content digest matched the proposed write returned HTTP 200 and changed the durable operation row to `SUCCEEDED` with `recovered: false`. This did not repeat the external write; it falsely advanced the journal and could suppress required readback/reconciliation.

**Correction in 0.33.1:** ordinary commits are now allowed only from `RUNNING`. `RECOVERY_REQUIRED` is accepted only when the internal reconciliation path calls `commitTool(..., true)` after its explicit confirmation gate. The same state rule is checked both before and inside the final atomic state update.

**Regression evidence:** the added Phase 6.1 test uses the real authenticated Agent API route. The ordinary commit returns HTTP 409 (`TOOL_OPERATION_NOT_COMMITTABLE`); the SQLite row remains `RECOVERY_REQUIRED` with `result_json` null. The confirmed reconciliation route then commits the matching result successfully. This is local Worker/SQLite evidence, not live Cloudflare evidence.

## 5. Additional request-stream hardening

The API and Durable Object parsers already read request streams incrementally, count actual bytes, cancel streams once the byte ceiling is crossed, and use fatal UTF-8 decoding. The audit found that early rejection based solely on a malformed or declared over-limit `Content-Length` returned before explicitly cancelling the request body. The 0.33.1 audit copy now attempts body cancellation in those early rejection branches in the root API Worker, integrated API Worker, and Durable Object parser.

The 14-test Phase 6.1 focused suite includes actual request streams for:

- 64 KiB exactly accepted by the Durable Object parser.
- 64 KiB plus one byte rejected with HTTP 413 and no additional stream pulls beyond the first over-limit byte in the controlled fixture.
- Declared over-limit `Content-Length` rejected before pulling the body and cancellation observed.
- Missing and spoofed low `Content-Length` do not bypass actual-byte counting.
- Malformed UTF-8 rejected with HTTP 400.
- An interrupted request stream rejected without creating task state.
- Repeated and four concurrent oversized streams are each cancelled.
- Agent task body is rejected at 12,000 bytes before Workflow creation.

These tests demonstrate behavior in a local Worker/SQLite harness. They do not establish Cloudflare edge buffering, colo scheduling, or production resource behavior.

## 6. CORS — VERIFIED LOCALLY

The integrated API checks an exact serialized origin allowlist, rejects `null` and untrusted origins without reflecting them, and returns `Vary: Origin` for accepted origins. The actual preflight route advertises `GET, POST, PUT, DELETE, OPTIONS` and the configured request headers (`Authorization`, `Content-Type`, `Accept`, `Idempotency-Key`). No credentialed wildcard origin is emitted. The Phase 6 tests inspect actual Worker response headers, including successful PUT/DELETE preflight and 403 responses for `Origin: null` and an attacker origin.

Evidence: actual local API Worker tests and source inspection. No real browser CORS test against a deployed Worker was performed.

## 7. Tool Gateway and approval invariants — PARTIALLY / LOCALLY VERIFIED

Source inspection found an explicit server-side registry of four Project Vault tools, strict argument/result validation, canonical argument binding, HMAC-signed approvals, expiry and task/tool/checkpoint/argument binding, and atomic one-use approval consumption. The start transition checks emergency-stop state, task cancellation/expiry/deadline, checkpoint state and tool-call ceiling in the same SQLite transaction that consumes approval and changes the operation to `RUNNING`.

An added concurrency test issues one valid approval for a state-changing `project-save-draft` proposal and sends two concurrent authenticated `/api/tools/start` calls. Exactly one request succeeds (HTTP 200) and one is rejected (HTTP 409); the durable approval row is `consumed`, the operation is `RUNNING`, and the task tool-call counter is exactly one. The test does not invoke a filesystem write.

The public app is single-principal (`primary`) with one bearer-token trust domain; it is not a multi-tenant user/role system. An authenticated client is trusted to perform the local Project Vault operation and report its result. The server validates result schema and expected path/size/digest but cannot independently inspect browser-local OPFS bytes. The UI performs the local readback and submits the result. This is a client/server trust boundary that must be understood before treating the server journal as independent proof of physical local file persistence.

## 8. Reliability, budgets, durable state and self-healing

Source and existing integration tests cover model routing, transient error classification, Retry-After processing, circuit-breaker state, retry limits, reservations, task/global token budgets, optional cost budgets, task deadlines, concurrency ceilings, cancellation, emergency stop, checkpoints, SQLite operation journals, recovery fencing, HMAC verification and bounded repair counters.

Phase 6.1 adds direct assertions for HTTP 500/502/503 and transport failures as transient and verifies malformed `Retry-After` falls back to bounded backoff. Existing tests exercise 429 `Retry-After`, non-transient 4xx classification, circuit behavior, token/cost reservation, cancellation, emergency stop, checkpoint tampering, HMAC result tampering, task state and self-healing repair ceilings. Existing tests also assert state-changing failures are not automatically repaired or retried.

Evidence is local unit/integration evidence, much of it using the native Node SQLite harness. Cloudflare Durable Object runtime persistence, actual multi-colo delivery, provider outage behavior and real platform concurrency were not independently demonstrated.

No child-task delegation API exists in this source baseline; inherited child-task budgets are therefore not an implemented feature in this release. The design remains single-principal. The HMAC key-version setting is an audit label, not a key-rotation mechanism.

**Cost-budget restriction:** `NEXUS_INPUT_COST_PER_TOKEN` and `NEXUS_OUTPUT_COST_PER_TOKEN` are optional. Task/global USD ceilings only provide effective enforcement when both rate inputs yield a calculable estimate and the respective budget ceiling is configured. Missing rates mean cost estimation/enforcement can be skipped for that call. Token budgets are independent. Operators must set actual account/model billing rates and ceilings where cost enforcement is a production requirement.

## 9. Artifact/HTML security — SOURCE AND TESTS VERIFIED; BROWSER NOT VERIFIED

The artifact sanitizer uses an allowlist and removes scripts, event handlers, unsafe URLs, iframe/frame/object/embed/SVG/Math/form content and external resource attributes. Markdown is rendered through escaped text rather than inserted as trusted HTML. Artifact HTML/Markdown documents use restrictive CSP directives including `default-src 'none'`, `script-src 'none'`, `connect-src 'none'`, `object-src 'none'`, `frame-src 'none'`, `form-action 'none'`, and `base-uri 'none'`; HTML preview permits only inline styling and data images, while Markdown disables images. The parent preview iframe uses `sandbox=""` and `referrerpolicy="no-referrer"`, with no script or same-origin permission.

The root suite includes sanitizer tests for script injection, event-handler injection, dangerous URL schemes, frames/external resources, malformed markup and artifact size; Phase 4 tests inspect the iframe configuration and generated CSP. These passed as part of the 359 root tests.

A headless Chromium DOM/sandbox execution attempt did not complete in the available environment (renderer/DBus startup errors and timeout). Consequently, actual browser-origin isolation, DOM execution behavior and cross-origin parent access are **NOT VERIFIED**. A supported browser automation environment is required before production acceptance.

## 10. Independent test reproduction

### Original 0.33.0 source

| Suite | Result | Evidence |
|---|---:|---|
| Root JavaScript | 359/359 | Independently run on extracted supplied archive |
| Native-model Python | 79/79 | Independently run with numerical-library thread caps |
| Native v0.19 Python | 46/46 | Independently run with numerical-library thread caps |
| Agent Workflow | 149/149 | Original Agent Workflow package `npm run check` |
| **Distinct total** | **633/633** | Phase 6's original 9 tests are included in Agent Workflow's 149 |

### Patched 0.33.1 audit copy

| Suite | Result | Command / working directory |
|---|---:|---|
| Root JavaScript/build | 359/359 | `npm run check` from repository root |
| Native-model Python | 79/79 | `OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 python -m unittest discover -s native_model/tests -v` |
| Native v0.19 Python | 46/46 | `OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 python -m unittest discover -s native_model/tests_v019 -v` |
| Agent Workflow/build/integration | 154/154 | `npm run check` from `integrations/agent-workflow-0.16.1` |
| Focused Phase 6.1 | 14/14 | `node --test integrations/agent-workflow-0.16.1/tests/phase6-production-acceptance.test.mjs` from repository root |
| JavaScript syntax | 78/78 files | `node --check` on every `.js`, `.mjs`, `.cjs` file, excluding dependencies |
| **Distinct total** | **638/638** | Phase 6.1's 14 tests are included in Agent Workflow's 154 |

The test command `npm run check:full` did not exit within the execution window despite the Node and Python suites printing successful summaries. It is recorded as **TIMED OUT / WRAPPER EXIT NOT VERIFIED**, not as a successful command. Its constituent test suites were run independently and completed successfully. Root `npm run check` and Agent Workflow `npm run check` both exited 0.

### Build reproducibility

Two root dashboard/index/PWA build cycles produced identical SHA-256 values for `worker/dashboard-worker.js`, `index.html`, `pwa-site/index.html`, `pwa-site/sw.js`, and `pwa-site/PWA_README.txt`. Two integrated dashboard build cycles produced identical SHA-256 for `integrations/agent-workflow-0.16.1/worker/dashboard-worker.js`. This proves deterministic local build outputs for those files under the same toolchain; it is not a byte-for-byte reproduction of a Cloudflare deployed bundle.

## 11. Dependency and supply-chain audit

Both package manifests declare zero `dependencies` and zero `devDependencies`. No npm, pnpm or Yarn lockfile exists. `npm audit --offline --json` exits 1 with `ENOLOCK` because npm audit requires a lockfile. There is no basis to claim a vulnerability database scan passed. Wrangler is not included or pinned, and `wrangler` is unavailable in this audit environment. Do not use an unpinned `npx wrangler` version for production deployment. Use an organization-approved pinned Wrangler version after a staging change review.

A filename scan found no `.env*`, PEM/private-key, `.key`, `id_rsa` or `credentials.json` files. A heuristic scan for common private-key/cloud/access-key token patterns produced no hits. This is not equivalent to a dedicated secret-scanning product or a Git history scan; Git history is unavailable in the archive.

## 12. Cloudflare configuration forensics and staging qualification

The three supplied Wrangler configs were read and compared:

| Worker | Config | Entrypoint | Role |
|---|---|---|---|
| `nexus-agent-workflows` | `integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc` | `worker/agent-workflow.js` relative to integration package | Workflow and Durable Object owner |
| `nexus-core-04-api` selected | `integrations/agent-workflow-0.16.1/wrangler.jsonc` | `worker/index.js` relative to integration package | Integrated authenticated Agent API |
| `nexus-core-04-api` alternative | root `wrangler.jsonc` | `worker/index.js` relative to repository root | Competing API config; do not deploy over selected API |

The owner config contains `NEXUS_CONTROL_PLANE` for `NexusControlPlane`, the self Workflow binding `NEXUS_AGENT_WORKFLOW_SELF`, and migration `nexus-control-plane-v1` with `new_sqlite_classes: ["NexusControlPlane"]`. The selected API refers to that owner by `script_name: "nexus-agent-workflows"`. No Phase 6.1 SQL schema change or new migration was made; the `0.32.0` Durable Object schema marker is retained intentionally.

The configs contain Workers AI, Workflow and Durable Object bindings only; no D1/KV/R2/Queue/service binding, route or custom domain is declared. The configs contain no `[env.staging]` / `env.staging` block, no separate staging Worker names, no isolated DO namespace or staging route. Therefore isolated staging qualification cannot be demonstrated from the archive and was not attempted. Account state such as actual namespace IDs, migration application status, deployed Worker version IDs, routes, secret names and health was unavailable. Wrangler CLI was not installed. **No deployment or `wrangler deploy --dry-run` was performed.**

The exact environment inventory and safe configuration example remain in `NEXUS_CORE_0.33.0_ENVIRONMENT_REFERENCE.md`. The source confirms `NEXUS_ACCESS_TOKEN` is the API bearer secret (minimum 24 characters) and `NEXUS_CHECKPOINT_HMAC_SECRET` is consumed by the owner/DO code with a minimum of 32 UTF-8 bytes. `NEXUS_CHECKPOINT_HMAC_KEY_VERSION` is metadata only. The configuration docs identify model routing, CORS allowlist, memory context budget, token/concurrency/deadline/retry/circuit limits and optional input/output cost rates and ceilings. Secret values were not inspected or requested.

## 13. Rollback and persistent-data constraints

The checked-in runbooks select owner-first deployment followed by the integrated API and warn against deploying the competing root API config. The actual deployed versions/routes/migration state were not available, so exact rollback IDs cannot be supplied. Worker-code rollback does not revert connected Durable Object storage or migration state; it can be unsafe if older code cannot interpret newer persisted state. Cloudflare's Worker rollback mechanism creates a new deployment pointing to a prior Worker version and does not revert external resources. SQLite Durable Object point-in-time recovery uses storage bookmarks and has platform-specific limits; it must be separately rehearsed against the real namespace. See Cloudflare's current rollback and SQLite storage documentation before an operator-authorized deployment:

- https://developers.cloudflare.com/workers/versions-and-deployments/rollbacks/
- https://developers.cloudflare.com/workers/wrangler/commands/workers/
- https://developers.cloudflare.com/durable-objects/api/sqlite-storage-api/

No rollback rehearsal was performed.

## 14. Changed files in the 0.33.1 audit candidate

The source-copy diff against the original archive contains one new audit-patch document and these substantive code/test/release files (generated build output is listed separately):

**Source and tests:**
- `integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js` — recovery commit state guard; early declared-size stream cancellation.
- `integrations/agent-workflow-0.16.1/worker/index.js` — early declared-size stream cancellation; release version metadata.
- `worker/index.js` — early declared-size stream cancellation.
- `integrations/agent-workflow-0.16.1/tests/phase6-production-acceptance.test.mjs` — expanded to 14 focused tests.
- `src/gateway/controlled-tool-gateway.mjs`, `src/runtime/self-healing-engine.mjs`, `src/storage/durable-workspace.mjs` — application version identifiers only (no policy or storage-schema change in these files).

**Version, packaging and release docs:**
- `package.json`, `release-metadata.json`, `README.md`, `CHANGELOG.md`, `index.template.html`, `sw.js`, `scripts/build-pwa-site.mjs`, `integrations/agent-workflow-0.16.1/README.md`.
- Test expectations updated in `tests/project-import-ui.test.mjs`, `tests/release-docs.test.mjs`, `tests/simulation-ui.test.mjs`, `tests/source-build-inputs.test.mjs`, `tests/task-ui-build.test.mjs`, `tests/ui-v020.test.mjs`.
- New `docs/NEXUS_CORE_0.33.1_PHASE6.1_AUDIT_PATCH.md` and this independent audit document.

**Generated build output:** `index.html`, `worker/dashboard-worker.js`, `integrations/agent-workflow-0.16.1/worker/dashboard-worker.js`, and `pwa-site/{index.html,sw.js,PWA_README.txt}` were rebuilt from the source inputs. No original archive files were deleted. No Durable Object migration file or Wrangler binding was added.

## 15. Final disposition and gates remaining

| Target | Decision | Reason |
|---|---|---|
| Supplied `0.33.0` archive | **REJECTED** | Reproduced HIGH-severity normal-commit bypass from `RECOVERY_REQUIRED` |
| Patched `0.33.1` candidate | **NOT VERIFIED** | Local tests pass, but staging, Cloudflare deployment, browser sandbox runtime, live smoke, dependency vulnerability database scan and rollback rehearsal remain incomplete |

Before production consideration, a human operator must provide a dedicated staging configuration with separate Worker names and isolated Durable Object namespace/storage, staging-only secrets and origins, account-visible migration/version evidence, a pinned Wrangler version, and an approved staging deployment window. Run the live smoke script only against that isolated staging Worker with a test-only token and origin. Exercise Workflow/DO persistence, cost ceilings with configured rates, real browser artifact sandbox behavior, operational logs/alerts and rollback/recovery. Do not deploy the patch candidate to production on the strength of this local audit alone.
