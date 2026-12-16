# NEXUS Core 0.33.0 — Phase 6 production acceptance report

**Report status:** `NOT VERIFIED` for production.  
**Artifact type:** locally validated release candidate; not a production acceptance certificate.  
**Baseline:** `NEXUS_Core_0.32.0_Phase5_Consolidated.zip`.  
**Release version:** `0.33.0`.  
**Agent Workflow integration version:** `0.16.1` (independent package version; intentionally unchanged).  
**Cloudflare deployment:** not performed.  
**Live smoke test:** not run against staging or production.

## A. Executive decision

### Decision: NOT VERIFIED

The supplied Phase 5 archive was inspected and tested locally. Targeted Phase 6 corrections were made, the new Phase 6 tests passed, the existing root and Agent Workflow suites passed, both Python suites passed, and local bundle/configuration checks were run. This supports a **local release candidate**, not production readiness.

The release cannot be marked `ACCEPTED` because no Cloudflare account credentials, live staging deployment, production endpoint, deployed Worker version IDs, real Durable Object namespace state, or real production secrets were available. The archive contains no Git metadata, and the connected GitHub account did not expose a NEXUS repository. Wrangler is not pinned in package manifests or a lockfile. The existing configs do not define a separate staging environment. A live deploy, production smoke test, actual migration-state inspection, operational log review, and account-specific rollback rehearsal were not performed.

No staging or production mutation was performed. The smoke script was exercised only against a local HTTP fixture. Do not interpret this report as an assertion that NEXUS is deployed or safe for general public production traffic.

## B. Baseline verification

### Input artifact

- Supplied archive: `NEXUS_Core_0.32.0_Phase5_Consolidated.zip`.
- ZIP integrity: passed before extraction.
- ZIP entries: 213.
- Expanded content: approximately 6.16 MB.
- Root `package.json`: `0.32.0`.
- Nested `integrations/agent-workflow-0.16.1/package.json`: `0.16.1`.
- `.git` directory: absent; no branch, commit, tag, or local modification history can be derived from the archive.
- Remote repository history: not verified. The connected GitHub account's accessible repositories did not include a NEXUS repository, so no remote refs, releases, issues, PRs, or Actions history are attributed to this source snapshot.

The separate integration version `0.16.1` is preserved. It is not the top-level NEXUS Core release version. The Durable Object's `durable_schema_version` marker and Phase 5 state/event schema identifiers remain `0.32.0` by design: no Phase 6 database schema change or new Durable Object migration was made.

### Baseline test evidence before Phase 6 edits

| Scope | Exact command | Result |
|---|---|---:|
| Root JavaScript | `npm test` (executed through root check chain) | 359 passed |
| Native model | `OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 npm run test:native-model` | 79 passed |
| Native v0.19 | `OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 npm run test:native-v019` | 46 passed |
| Agent Workflow | `npm --prefix integrations/agent-workflow-0.16.1 run check` | 140 passed |
| **Baseline total** | separate suites, same source archive | **624 passed** |

An initial aggregate root run without thread limits stalled in the native-model portion; it produced no complete Python summary and is not counted as a pass or failure. The constrained-thread rerun completed successfully. The Phase 5 report describes a previous test-runner oversubscription issue; the Phase 6 acceptance command retains the explicit thread limits rather than relying on machine defaults.

## C. Changes in 0.33.0

### Modified

1. `package.json` — root release version set to `0.33.0`; description updated; `test:phase6` script added.
2. `README.md` — Phase 6 status, verification commands, smoke-test use and operator-document links added while preserving earlier project documentation.
3. `index.template.html` — visible application version and workspace export metadata updated to `0.33.0`; generated PWA output rebuilt from this source template.
4. `index.html`, `pwa-site/index.html`, `pwa-site/PWA_README.txt`, `worker/dashboard-worker.js`, `integrations/agent-workflow-0.16.1/worker/dashboard-worker.js` — regenerated, version-aligned output artifacts from the source build scripts.
5. `src/storage/durable-workspace.mjs` — default exported backup `appVersion` updated to `0.33.0`.
6. `sw.js`, `pwa-site/sw.js` — PWA shell cache key and version comment updated to `0.33.0` to invalidate stale cached application assets.
7. `scripts/build-pwa-site.mjs` — generated PWA documentation/version label updated to `0.33.0`.
8. `src/gateway/controlled-tool-gateway.mjs` and `src/runtime/self-healing-engine.mjs` — source version banners updated; execution/approval behavior unchanged.
9. `worker/index.js` and `integrations/agent-workflow-0.16.1/worker/index.js` — CORS method allowlist now includes the implemented `PUT` and `DELETE` memory routes. The integrated API also reports Core `0.33.0` health metadata and has plan/research 413 messages corrected to their actual limits.
10. `integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js` — added bounded streamed request-body consumption with early cancellation, strict UTF-8 decoding and per-route limits; existing limits are retained and the artifact-version route is aligned to 132 KiB.
11. `CHANGELOG.md` — Phase 6 release entry appended without removing earlier history.
12. Tests updated for the current `0.33.0` PWA cache and release badge, plus the Worker CORS regression: `tests/worker.test.mjs`, `tests/source-build-inputs.test.mjs`, `tests/project-import-ui.test.mjs`, `tests/task-ui-build.test.mjs`, `tests/release-docs.test.mjs`, `tests/simulation-ui.test.mjs`, and `tests/ui-v020.test.mjs`.
13. `integrations/agent-workflow-0.16.1/README.md` — Phase 6 integration note added; the separate package version remains `0.16.1`.

### Added

- `scripts/verify-live-deployment.mjs` — standalone, safe-by-default live smoke script.
- `integrations/agent-workflow-0.16.1/tests/phase6-production-acceptance.test.mjs` — nine Phase 6 regression tests.
- `docs/NEXUS_CORE_0.33.0_PHASE6_ACCEPTANCE.md` — this report.
- `docs/NEXUS_CORE_0.33.0_ENVIRONMENT_REFERENCE.md` — variables/secrets/bindings inventory.
- `docs/NEXUS_CORE_0.33.0_DEPLOYMENT_RUNBOOK.md` — verified config-specific deployment sequence.
- `docs/NEXUS_CORE_0.33.0_ROLLBACK_INCIDENT_RUNBOOK.md` — release and incident response guide.
- `docs/NEXUS_CORE_0.33.0_RELEASE_NOTES.md` — change summary and status.
- `config/nexus-phase6-vars.example.jsonc` — nonfunctional variable-name example; contains no secrets.
- `release-metadata.json` — machine-readable release candidate metadata.

### Removed

None. No existing project files were deleted.

## D. Production-acceptance results

| Acceptance area | Result | Evidence / boundary |
|---|---|---|
| Root build and integration | PASS locally | Root `check:full` and nested `check` passed after modifications. |
| Concurrency and idempotency | PASS in isolated tests; live NOT RUN | Existing tests cover concurrent duplicate convergence, same-key payload mismatch (409 path), duplicate delivery and journal replay. No safe production idempotency endpoint exists. |
| Provider failures | PASS for tested classification/retry paths; PARTIAL for full live-provider matrix | Tests cover 429/valid Retry-After, malformed Retry-After fallback, 500/502/503 classification, timeout and connection-error classification, and 503 circuit recovery. No live provider outage was induced; provider-specific behavior remains staging-only. |
| Circuit breakers | PASS in isolated tests | Existing control-plane test covers threshold, OPEN and one HALF_OPEN recovery probe; cancellation reopens the probe. |
| Token and cost budgets | PASS in isolated tests | Existing tests cover atomic reservations, token caps and optional cost metering. Cost limits are inactive unless valid rate and budget values are configured. |
| Deadline and concurrency limits | PASS in isolated tests | Existing Durable Object and self-healing tests exercise task ceilings, global/principal concurrency and durable counters. |
| Cancellation | PASS in isolated tests | Workflow cancellation aborts cooperative model calls; cancellation watcher and cancellation during self-healing are covered. |
| Emergency stop | PASS in isolated tests | Existing tests cover active signal abort, rejection of subsequent work and gateway boundary rechecks. No live stop toggled. |
| Authentication and CORS | PASS locally | Authentication rejection tests exist; Phase 6 tests verify null/untrusted origin rejection and exact-origin preflight; root CORS `PUT`/`DELETE` regression added. |
| Streaming request limits | PASS locally | Agent API and Durable Object tests send real streams without `Content-Length`; the API also rejects a spoofed low header, and the Durable Object now has both no-header and spoofed-low-header tests. Oversized streams are rejected/cancelled. No live production request sent. |
| Tool Gateway security | PASS in isolated tests | Existing tests cover unknown/altered proposals, single-use HMAC approval, expiry/replay/cross-task reuse, checkpoint drift and uncertain writes. |
| HMAC integrity | PASS in isolated tests | Existing suites verify signed checkpoints/events and fail closed on tampering/reordering; no production key inspected or rotated. |
| Artifact security | PARTIAL local evidence | Existing tests cover artifact provenance, integrity and tampered event-chain rejection; this Phase 6 run did not execute a browser sandbox penetration suite or a deployed CSP test. |
| Durable recovery | PASS in isolated tests | Existing tests cover interrupted task resumes, committed-operation replay without re-execution, HMAC checkpoints and uncertain-write recovery. Cloudflare restart/storage behavior not live-tested. |
| Self-healing safety | PASS in isolated tests | Existing tests cover bounded repairs, independent verification, cancellation, emergency stop, durable ceilings, stale fencing and no automatic state-changing repair. |
| Release reproducibility | PASS for tested local bundles | Deterministic local bundle hashes compared across repeated builds; details recorded in the command log below. This is not bit-for-bit proof for all external toolchains. |
| Cloudflare configuration | PARTIAL static check | Three JSON-compatible Wrangler configs parsed and cross-checked. No installed/pinned Wrangler CLI or account validation was available. |
| Live smoke script | PASS against local fixture only | Script syntax/help and local HTTP fixture tests passed; no Cloudflare endpoint was supplied or contacted. |
| Production deployment | NOT VERIFIED | No deployment performed. |

## E. Exact final test execution

The final report is based on the post-edit test run. All commands below were run in the extracted source tree; the native-model tests ran with thread caps to avoid host oversubscription.

| Command | Exit code | Result | Environment |
|---|---:|---:|---|
| `OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 npm run check:full` | 0 | 359 Node + 79 native-model + 46 v0.19 tests passed | Local Node/Python; root build and tests |
| `npm --prefix integrations/agent-workflow-0.16.1 run check` | 0 | 149 Node tests passed, including 9 Phase 6 acceptance cases | Local Node 22 with native SQLite harness |
| `npm run test:phase6` | 0 | 9 passed, 0 failed, 0 skipped | Local; actual Worker handler and SQLite test harness plus local HTTP fixture |
| `for f in <the 19 changed/new JS paths>; do node --check "$f" || exit; done` | 0 | all syntax checks passed | Local Node 22 |
| `node scripts/verify-live-deployment.mjs --help` | 0 | help path passed without requiring a token | Local Node 22 |
| Invalid smoke timeout (`--timeout-ms 1`) | 2 | rejected safely; emitted configuration error only | Local CLI validation |
| Wrangler config parse/cross-check | 0 | all three JSON-compatible config files parsed; owner class/migration and API remote binding matched | Local static inspection, not Wrangler CLI |
| Repeat root/Agent bundle builds and compare SHA-256 | 0 | root dashboard, built UI and integrated dashboard outputs were byte-identical across repeated builds | Local build reproducibility |

Syntax-check command (executed from the project root):

```bash
for f in \
  worker/index.js worker/dashboard-worker.js \
  src/storage/durable-workspace.mjs src/gateway/controlled-tool-gateway.mjs src/runtime/self-healing-engine.mjs \
  scripts/build-pwa-site.mjs scripts/verify-live-deployment.mjs pwa-site/sw.js \
  integrations/agent-workflow-0.16.1/worker/index.js \
  integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js \
  integrations/agent-workflow-0.16.1/worker/dashboard-worker.js \
  integrations/agent-workflow-0.16.1/tests/phase6-production-acceptance.test.mjs \
  tests/worker.test.mjs tests/source-build-inputs.test.mjs tests/project-import-ui.test.mjs \
  tests/task-ui-build.test.mjs tests/release-docs.test.mjs tests/simulation-ui.test.mjs tests/ui-v020.test.mjs; do
  node --check "$f" || exit 1
done
```

Combined post-edit local regression count: **633 passed** (359 root JS + 79 native-model + 46 native v0.19 + 149 Agent Workflow integration). The separate `npm run test:phase6` command runs the same nine Phase 6 tests already included in the 149 integration total; do not add it a second time to the total.

Repeated build SHA-256 observations (same bytes before and after a second build): root dashboard `3e62c2dd5785a6d12a79f12eb5f3d3bb2d3a17761fa519869b67cd5a9565ded7`; root app/PWA HTML `44b816d0eece9f7c47c5ac75309570191e044083b00925e4f74eaa1618f30ba7`; integrated dashboard `bc39d9746842bf81f92e8e2abc35cbdc8f64ffd7ab6fb6dd74a3fc20dd377dc0`. These compare repeat local builder runs in this environment, not cross-platform builds.

The local test suites include focused scenarios for duplicate idempotency claims and concurrency, retry and Retry-After policy, 5xx/transport failure classification, circuit transitions, budget reservations, cancellation, emergency stop, approvals, HMAC tampering, artifact provenance/signatures, durable checkpoints, self-healing bounds, and uncertain writes. These are deterministic local tests, not distributed chaos tests against multiple live Cloudflare colo instances or real provider endpoints.

No `npm audit` result is claimed: there is no root `package-lock.json`, no `node_modules` install tree, and no dependency-audit script in this archive. Python dependency vulnerability scanning was not executed.

## F. Live smoke-test script

Path: `scripts/verify-live-deployment.mjs`. Runtime: Node.js 20+ with built-in `fetch`, `ReadableStream`, and `AbortController`; recommend Node 22 LTS for parity with the tested local environment. It requires `NEXUS_ACCESS_TOKEN` in the process environment and `--api-url`. `--origin` enables CORS probes; request timeout defaults to 8 seconds and is configurable from 500–60,000 ms.

Read-only checks include public health/binding readiness, missing and invalid auth rejection, authenticated `GET /api/control/status`, emergency-stop state observation, optional configured/untrusted/null CORS probes and a 12,001-byte streamed invalid task request without a manually supplied `Content-Length`. The oversized request is expected to receive 413 before workflow creation. It never calls the emergency-stop POST endpoint, submits a valid model task, retries a mutation, or prints tokens/response bodies.

Live idempotency is marked `SKIPPED`: the existing create-task endpoint schedules a durable Workflow, so duplicate attempts are not safe as a production probe. Memory round-trip is `SKIPPED` by default. When explicit mutation flags are supplied, the script validates namespace and smoke ID but still reports `NOT CONFIGURED` and issues no write because the API does not enforce a separate test namespace. `NOT CONFIGURED` is an unsuccessful run (exit 1), not a pass.

Exit codes: `0` all required checks passed (skipped optional probes do not fail); `1` failed or unavailable required checks; `2` invalid arguments/configuration; `130` interrupted by SIGINT. The script was functionally tested against a local HTTP fixture with a fake token, not a deployed Worker. Operator invocation after deployment (with the token already present in the shell environment):

```bash
node scripts/verify-live-deployment.mjs --api-url "https://<actual-api-host>" --origin "https://<exact-allowlisted-origin>"
```

Do not put a token on the command line. For only the opt-in fail-closed test mode, additionally provide `--enable-test-mutations --test-namespace <dedicated-test-namespace> --smoke-id <unique-id>`; with this release that mode returns `NOT CONFIGURED` and does not issue a write.

## G. Cloudflare configuration findings

Selected deployment topology is:

1. DO/Workflow owner Worker `nexus-agent-workflows`, config `integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc`, entrypoint `integrations/agent-workflow-0.16.1/worker/agent-workflow.js`.
2. Agent API Worker `nexus-core-04-api`, config `integrations/agent-workflow-0.16.1/wrangler.jsonc`, entrypoint `integrations/agent-workflow-0.16.1/worker/index.js`.

The root `wrangler.jsonc` also declares Worker name `nexus-core-04-api` but points to `worker/index.js`. Do not deploy both API configs over the same Worker name. This report selects the nested Agent Workflow API config because it points to the integrated Agent Workflow implementation and binds to the owner script by name.

The owner config alone declares migration `nexus-control-plane-v1` with `new_sqlite_classes: ["NexusControlPlane"]`. The API config binds externally to `NexusControlPlane` in `nexus-agent-workflows`. The source has SQL initialization and additive compatibility `ALTER TABLE` statements; Phase 6 added no storage schema or migration. Current compatibility dates are owner `2026-12-11`, selected Agent API `2026-12-11`, root alternative API `2026-12-12`; no compatibility flags are declared. No route, custom domain, Queue, R2, KV, D1, or service binding is specified by these three configs. Worker `AI`, Agent Workflow and Durable Object bindings are listed in the environment reference.

The existing `docs/NEXUS_CORE_0.31.0_PHASE4_DEPLOYMENT.md` incorrectly says to place `NEXUS_CHECKPOINT_HMAC_SECRET` on both owner and API Worker. Actual source accesses it in `NexusControlPlane` only, so this 0.33.0 runbook corrects that: HMAC secret belongs on the owner Worker; API access token and origin allowlist belong on the API Worker.

No staging environment blocks are present, and the Worker names are fixed in the selected configs. Do not use `--env staging` without creating and reviewing dedicated staging configs with separate Worker names and isolated namespaces. This archive does not create those configs. Wrangler itself is not a dependency, exact CLI version is not pinned, and no `wrangler --version` result is available. Pin and record an organization-approved Wrangler version before the first operator deployment.

## H. Rollback summary

Capture `wrangler versions list`, `wrangler deployments list`, and `wrangler deployments status` output separately for both Workers before release. Record the known-good Worker version IDs, not merely deployment names. If only Worker code regressed and the old version remains compatible with the current DO class lifecycle and data, roll the owner and API back using the exact previous version IDs and corresponding config files. If the Durable Object's class lifecycle changed or data schema has become incompatible, an older Worker rollback may be blocked or may fail at runtime. Rollback does not restore connected SQLite data, secret values, bindings, or external service configuration.

This release adds no DO migration. The existing SQLite class is defined by a `new_sqlite_classes` migration, and the 0.33.0 code does not change its SQL schema. If data corruption occurs, suspend writes/traffic and use a rehearsed forward repair or an account-authorized SQLite Durable Object PITR process. Cloudflare's SQLite DO storage API documents bookmarks and restoration to a point within the prior 30 days; this capability is not wrapped by an application endpoint in this project and its availability for the actual account/namespace was not verified. Do not delete or recreate the namespace as rollback.

See the full [rollback and incident runbook](NEXUS_CORE_0.33.0_ROLLBACK_INCIDENT_RUNBOOK.md).

## I. Security findings and remaining risk

No new critical/high vulnerability was demonstrated by the Phase 6 tests in the files changed. That statement is scoped to tested paths; it is not a comprehensive independent penetration-test attestation.

| Severity | Finding | Effect / response |
|---|---|---|
| HIGH — release blocker until verified | No live deployment, production identity, deployed binding state, or staging isolation evidence | Hold production acceptance. Verify staging and production account state before enabling public traffic. |
| MEDIUM — operational | No dedicated isolated memory namespace and no safe live idempotency endpoint | Live script deliberately skips/fails closed for these probes; implement a server-enforced isolated namespace/dry-run before claiming full live acceptance. |
| MEDIUM — operational | Wrangler version is not pinned; no npm lockfile | Select/pin Wrangler and record dependency/toolchain provenance before release promotion. |
| MEDIUM — operational | Optional cost controls are not active unless both token-rate values and a cost ceiling are configured | Supply validated provider/account rates and per-task/global budget limits, or document that only token budgets are enforced. |
| INFORMATIONAL | HMAC key-version field labels records but does not implement key rotation | Keep `NEXUS_CHECKPOINT_HMAC_SECRET` stable. Rotate only with a separate migration/key-ring design and backup. |
| INFORMATIONAL | Single-principal `primary` authorization model | No multi-user tenant isolation is claimed by this version. |
| INFORMATIONAL | No project-level database export/backup command is present | Rehearse Cloudflare SQLite PITR and an independent application-level backup/restore process before production. |

The following were not independently tested against real infrastructure: browser CSP/iframe sandbox escape resistance, live Cloudflare origin policy, account-level binding permission, real Workers AI rate-limit behavior, multi-colo races, deployed Workflow interruption, live Durable Object recovery, secret rotation, or provider billing. Full independent security review and dependency audit remain outstanding.

## J. Release archive and integrity

The final archive is a complete source project plus Phase 6 acceptance tests, operational documents and safe examples. Archive size and SHA-256 are recorded in the completion message and a companion `.sha256` sidecar. The archive does not contain its own archive hash because embedding a ZIP's own checksum would be self-referential; `release-metadata.json` records version and verification state, while the external sidecar records the final archive digest.

## K. Outstanding actions

1. Create or identify a dedicated staging deployment with separate Worker names and a separate Durable Object namespace; the supplied configs do not define one.
2. Pin a Wrangler version and validate both configs with that version, including account bindings and the existing DO migration state.
3. Capture the existing live Worker deployment/version IDs, route/domain attachments, DO namespace ID, active migration lineage and storage backend.
4. Configure API and owner secrets/variables from the environment reference without exposing values; keep the HMAC key stable.
5. Deploy owner first and API second in a controlled maintenance window; inspect version status and logs.
6. Execute the live smoke script against staging, then obtain separate authorization before production.
7. Add isolated live idempotency and memory round-trip endpoints or accept those checks as explicitly unimplemented limitations.
8. Rehearse the rollback and storage restore/forward-fix process against staging before production acceptance.

Until these actions are completed and evidenced, the correct production status remains **NOT VERIFIED**.
