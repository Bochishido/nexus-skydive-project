# NEXUS Core 0.33.2 — Phase 6.2 independent engineering audit

**Audit date:** 2026-12-15  
**Source baseline:** `NEXUS_Core_0.33.1_Audit_Patched_Candidate.zip`  
**Product version:** `0.33.2` (separate audit-corrected qualification candidate)  
**Agent Workflow package:** `0.16.1` (unchanged)  
**Durable Object schema marker:** `0.32.0` (unchanged; no migration added)  
**Disposition:** **NOT VERIFIED** for Cloudflare staging or production.

## Executive result

The 0.33.1 archive identity was independently reproduced and its extracted source was audited. Three additional HIGH-severity correctness/security defects were reproduced against the real Agent API routes and the local SQLite Durable Object harness:

1. Confirmed reconciliation could be accepted while the Tool Gateway operation was still `RUNNING`.
2. A recovery transition could race an awaited durable-operation commit and leave the checkpoint/operation journal committed while the Tool Gateway journal remained `RECOVERY_REQUIRED`.
3. The authenticated generic durable-operation API routes could reserve or commit a `tool:` operation key outside the Controlled Tool Gateway.

The Phase 6.2 source applies narrow fixes and adds four focused tests, including an injected SQLite abort that proves the cross-table transaction rolls back as a unit. The candidate passes 642 distinct local tests. This is local evidence only. Browser execution is blocked because Chromium cannot render even `about:blank` in the current runtime; Wrangler is not installed or pinned; the checked-in configs do not provide an isolated staging environment; no Cloudflare deployment, live smoke test, browser penetration test, or staging rollback rehearsal was performed.

**Do not deploy 0.33.1 or the new 0.33.2 candidate to production based on this report.** 0.33.2 is a locally corrected qualification candidate, not a production-approved release.

## Artifact identity and preservation

| Artifact | Bytes | ZIP entries | SHA-256 | Result |
|---|---:|---:|---|---|
| Supplied 0.33.0 Phase 6 archive | 3,457,278 | 222 | `3f270c057a988a3bbe158c8b0bbc18bcb0e8399abe7c5f6492ec4872d51d9b0f` | VERIFIED; ZIP integrity clean |
| Supplied 0.33.1 audit-patched candidate | 3,471,533 | 224 | `5ca4479e70d1f8294fbb29c345a6514e54baf948bacbef244847894c506d51da` | VERIFIED; ZIP integrity clean |
| 0.33.2 qualification candidate | See sidecar | See sidecar | See sidecar | Recalculated after packaging |

The supplied 0.33.0 and 0.33.1 ZIPs were retained unchanged. The 0.33.2 candidate is a separate archive. The ZIPs contain source snapshots, not Git metadata; `.git`, commit history and remote release tags could not be independently inspected from those archives. No accessible NEXUS repository was available through the connected GitHub account during this audit.

## HIGH findings reproduced in 0.33.1

### NEXUS-62-001 — Premature confirmed reconciliation

**Affected implementation:** `integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js`, `reconcileTool()` and `commitTool()`.

The 0.33.1 control plane accepted `confirmed: true` when the operation was still `RUNNING`. An authenticated caller could submit a schema-valid result before a durable `RECOVERY_REQUIRED` transition and cause the Tool Gateway operation to be marked successful. This could falsely report a local Project Vault operation as complete without the required recovery/readback state transition.

**0.33.2 correction:** `reconcileTool()` now accepts confirmed reconciliation only when the stored Tool Gateway row is already `RECOVERY_REQUIRED`. The first request must transition a recoverable `RUNNING` row to `RECOVERY_REQUIRED`; a subsequent confirmed request can then proceed. The condition is enforced server-side, not by UI state alone.

**Current locations:** `reconcileTool()` around lines 1618–1641; `commitTool()` state gate around lines 1547–1561.

**Regression evidence:** the authenticated `/api/tools/reconcile` test attempts `confirmed: true` while the operation is `RUNNING`; the route returns HTTP 409 and both tool and durable operation rows remain uncommitted. Test begins around line 281 of `integrations/agent-workflow-0.16.1/tests/phase6-production-acceptance.test.mjs`.

### NEXUS-62-002 — Tool journal and durable checkpoint were not committed atomically

**Affected implementation:** `commitTool()` and `commitDurableOperation()` in `integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js`.

In 0.33.1, checkpoint/durable operation persistence and the Tool Gateway journal update were separated by an `await`. A concurrent recovery transition could change the tool row to `RECOVERY_REQUIRED` during that window. The Durable Object could then commit the checkpoint/result and fail the later Tool Gateway update, producing inconsistent records.

**0.33.2 correction:** the internal Tool Gateway commit capability is passed only by `commitTool()`. `commitDurableOperation()` checks the current Tool Gateway row inside the `transactionSync` callback and writes the after-checkpoint, durable operation result/status, task checkpoint pointer, HMAC history row, and Tool Gateway `SUCCEEDED` result/status in the same synchronous SQLite transaction. If the expected Tool Gateway state has changed, the transaction returns a conflict before writes. If a later SQL operation aborts, the full transaction is rolled back.

**Current locations:** `atomic()` around lines 400–407; `commitDurableOperation()` around lines 849–941; `commitTool()` around lines 1547–1594.

**Regression evidence:** the deterministic interleaving test moves the row to `RECOVERY_REQUIRED` immediately before the commit transaction begins. The commit returns 409 and the tool journal, durable operation, checkpoint version and after-result remain unchanged. A subsequent explicit confirmed reconciliation commits both rows together. Test begins around line 331.

A second test creates a SQLite trigger that aborts the Tool Gateway success update after the checkpoint and durable-operation statements have executed within the transaction. The API safely returns 503; the test verifies that the tool row remains `RUNNING`, the durable operation remains `prepared`, the result/digest/after-version remain null, the task checkpoint version does not advance, and no `OPERATION_COMMITTED` history row is appended. Test begins around line 705.

### NEXUS-62-003 — Generic durable-operation routes could bypass the Tool Gateway namespace

**Affected implementation:** authenticated API mappings in `integrations/agent-workflow-0.16.1/worker/index.js` and the generic begin/commit methods in `nexus-control-plane.js`.

The public authenticated API mapped `/api/durable/tasks/operation/begin` and `/api/durable/tasks/operation/commit` directly to generic Durable Object operations. In 0.33.1, those routes did not reserve the Tool Gateway `tool:` operation-key namespace. A caller could therefore interfere with a tool operation's durable checkpoint independently of its Tool Gateway journal and approval state.

**0.33.2 correction:** generic `beginDurableOperation()` rejects a `tool:` key unless the method receives an in-process capability from `proposeTool()`. Generic `commitDurableOperation()` rejects `tool:` keys unless called with a validated internal tool-commit capability from `commitTool()`. The capability is a method argument and is not read from HTTP request data. Attempts to use generic keys outside the reserved namespace continue through the existing generic path.

**Current locations:** `beginDurableOperation()` lines 782–787; `commitDurableOperation()` lines 849–868; route dispatch lines 1932–1933; public API mappings in `worker/index.js` lines 727–728.

**Regression evidence:** the authenticated public API test attempts both generic begin and generic commit using reserved keys. Both return HTTP 403; the Tool Gateway row remains `PENDING`, the durable operation stays `prepared`, and the task checkpoint version is unchanged. Test begins around line 409.

## Other security and trust-boundary observations

### Local Project Vault reconciliation is client-observed

The browser's `agentVerifyDraft()` reads the actual OPFS file, verifies size and SHA-256 against the persisted draft intent or file record, and repairs metadata when appropriate (`src/storage/project-vault.js`, around lines 1816–1868). The browser then submits that readback result to the Worker API (`index.template.html`, recovery flow around lines 1589–1600). The Durable Object validates the returned path, byte count and digest against the approved proposal, but it cannot independently inspect browser OPFS.

Therefore, the service's recovery result is still based on an authenticated client assertion. This is consistent with the current browser-local executor/single-principal architecture, but it is not server-side proof of OPFS persistence against a malicious authenticated client. The UI readback path is source-verified; browser runtime verification remains blocked. Do not describe this as server-side independent attestation.

### Single-principal limitation

The control plane uses a single `primary` principal. Approval records bind the operation, arguments hash, task and checkpoint, but this release does not implement multi-tenant identity isolation. The current bearer token must be treated as a single-principal administrative credential.

### Artifact/browser isolation

Source review found a restrictive HTML tokenizer allowlist and content-removal policy in `src/gateway/controlled-tool-gateway.mjs` around lines 145–277. Script, style, iframe, object, embed, SVG, MathML, form and active-media content is dropped; event attributes and external URLs are not emitted. Artifact documents include a restrictive CSP (`default-src 'none'`, `script-src 'none'`, `connect-src 'none'`, `object-src 'none'`, `frame-src 'none'`, etc.). The UI creates an iframe with `sandbox=""` and `referrerpolicy="no-referrer"` in `index.template.html` around line 592.

**Evidence status:** source inspection and Node unit/integration tests only. Chromium 144.0.7559.96 was installed, but repeated headless invocations timed out with exit 124 and empty DOM output, even for `about:blank`; the runtime logs show unavailable DBus services. Browser sandbox, CSP enforcement, network egress, navigation, DOM clobbering and isolation between artifacts are therefore **BLOCKED / NOT VERIFIED**. Do not claim browser isolation has passed.

## Reproduced local test results

All commands below were run from the extracted 0.33.2 working source, not inferred from prior reports.

| Command | Working directory | Exit | Actual result |
|---|---|---:|---|
| `npm run check:full` | project root | 0 | 359 JavaScript, 79 native-model Python, 46 v0.19 Python passed |
| `npm run check` | `integrations/agent-workflow-0.16.1` | 0 | 158/158 passed |
| `node --test integrations/agent-workflow-0.16.1/tests/phase6-production-acceptance.test.mjs` | project root | 0 | 18/18 passed; included in 158 |
| `node --check` (all `.js`, `.mjs`, `.cjs`) | project root | 0 | 78/78 modules passed; no syntax errors |

Distinct test count: **359 + 79 + 46 + 158 = 642**. The 18 focused Phase 6 tests are part of the 158 Agent Workflow tests and must not be counted again.

The 0.33.1 baseline was separately reproduced before patching: 359 root JavaScript, 79 native-model Python, 46 v0.19 Python and 154 Agent Workflow tests. The 0.33.1 aggregate check wrapper timed out in one invocation, but the component suites were run separately. The 0.33.2 final root aggregate check and integrated check each exited 0.

## Builds and dependencies

The root and integrated build scripts regenerated the PWA and dashboard bundle twice. Both runs produced byte-identical artifacts: `index.html` and `pwa-site/index.html` SHA-256 `c40b53c6ce7c47ed82e67573f07036a6d9f581ca525f1578f5bb4ef3d6cea41b`; `pwa-site/sw.js` SHA-256 `7998ed2175526c6128205620dc004439739874e42901986b4401fd170739ef00`; integrated `worker/dashboard-worker.js` SHA-256 `19bd8fe0c40670bc4b1c50ed7b252b55cc414269f125f315d237044f0479ebb4`. All comparisons matched exactly. Package manifests declare Node `>=20`; the runtime used here was Node `v22.16.0` and npm `10.9.2`.

There is no `package-lock.json`, `pnpm-lock.yaml` or `yarn.lock` in the source, and the root and integration package manifests have no declared npm runtime dependencies. `npm audit --offline` was attempted and exited 1 with `ENOLOCK` because no lockfile exists. Python requirements list broad ranges (`torch>=2.2,<3.0` and `torch>=2.1`) and are not locked. `pip-audit` was not installed and package index access did not complete in this environment. A complete dependency vulnerability scan is **NOT VERIFIED**; this is not evidence that the dependencies are vulnerability-free.

Wrangler is absent from the installed toolchain and is not pinned in either package. npm registry access timed out when queried from this environment. Current [Cloudflare Wrangler v4 migration guidance](https://developers.cloudflare.com/workers/wrangler/migration/update-v3-to-v4/) recommends adding Wrangler as a project-local development dependency; the [npm Wrangler package page](https://www.npmjs.com/package/wrangler) identified `wrangler` 4.173.1 as the current `latest` tag on 2026-12-15. A pinned CLI and lockfile were not added because the package could not be fetched/installed and validated here. No Wrangler config validation, `--dry-run`, local `workerd` test or Cloudflare API operation was executed.


## Phase 6.2 source delta and final execution evidence

The working copy was compared file-by-file against a fresh extraction of the verified 0.33.1 archive. The Phase 6.2 source delta is **25 modified files, 2 added files, 0 removed files**. The two added files are this independent audit and the staging qualification plan. No original 0.33.1 archive member was deleted.

Modified files:

- `integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js` — reconciliation precondition, atomic tool/durable commit, internal capability checks, and reserved operation-key namespace.
- `integrations/agent-workflow-0.16.1/worker/index.js` — integrated API dispatch remains on the controlled tool routes; source-version update.
- `integrations/agent-workflow-0.16.1/tests/phase6-production-acceptance.test.mjs` — four new Phase 6.2 adversarial tests.
- `index.template.html` — recovery UI performs the explicit transition into `RECOVERY_REQUIRED` before confirmed readback.
- `src/runtime/self-healing-engine.mjs`, `src/gateway/controlled-tool-gateway.mjs`, `src/storage/durable-workspace.mjs` — release version and backup metadata alignment only.
- `package.json`, `release-metadata.json`, `README.md`, `CHANGELOG.md`, `integrations/agent-workflow-0.16.1/README.md` — version, evidence and release boundary metadata.
- `scripts/build-pwa-site.mjs`, `index.html`, `sw.js`, `pwa-site/index.html`, `pwa-site/PWA_README.txt`, `pwa-site/sw.js`, `integrations/agent-workflow-0.16.1/worker/dashboard-worker.js` — reproducibly generated 0.33.2 outputs.
- Root tests updated for the 0.33.2 release identity: `tests/simulation-ui.test.mjs`, `tests/ui-v020.test.mjs`, `tests/source-build-inputs.test.mjs`, `tests/release-docs.test.mjs`, `tests/project-import-ui.test.mjs`, and `tests/task-ui-build.test.mjs`.

Final commands and results from the extracted 0.33.2 candidate:

| Exact command | Working directory | Exit | Evidence |
|---|---|---:|---|
| `OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 NUMEXPR_NUM_THREADS=1 npm run check:full` | project root | 0 | 359 JS / 359 pass; 79 Python / 79 pass; 46 Python / 46 pass. JS runner: 21.443 s; Python suites: 2.800 s and 2.586 s. |
| `npm run check` | `integrations/agent-workflow-0.16.1` | 0 | 158 / 158 pass, 0 failed, 0 skipped; Node runner 19.508 s. |
| `npm run test:phase6` | project root | 0 | 18 / 18 pass, 0 failed, 0 skipped; 0.681 s. This is a subset of the 158 integrated tests. |
| `node --check <file>` for each first-party `.js`, `.mjs`, `.cjs` file | project root | 0 | 78 / 78 pass. |
| `npm run build:index` + `npm run build:pwa`, twice | project root | 0 | Output SHA-256 values identical on repeat. |
| `npm run build:dashboard`, twice | Agent Workflow package | 0 | `worker/dashboard-worker.js` SHA-256 identical on repeat. |

A final combined verification chain had an intermittent stall in the integrated suite after test 71 and emitted no summary; the package check was then re-run by itself and completed with 158/158 passing (exit 0). The focused `npm run test:phase6` command was also re-run separately and completed 18/18 passing (exit 0). The successful root aggregate run completed before the combined chain reached the integrated leg. A separate `npm audit --offline` attempt exited 1 with `ENOLOCK`; `pip-audit` is not installed. The project contains no npm dependencies in either package manifest and no npm lockfile. Python requirements are unpinned version ranges. Thus the dependency vulnerability scan is NOT VERIFIED. The secret filename scan found no `.env`, PEM/private-key, P12/PFX or keystore files; secret-pattern matches were limited to clearly named test-only bearer/HMAC fixtures. These test sentinels are not production credentials.

## Cloudflare topology and staging readiness

The actual configurations show:

- `integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc`: Worker `nexus-agent-workflows`, entrypoint `worker/agent-workflow.js`, Durable Object class `NexusControlPlane`, SQLite migration tag `nexus-control-plane-v1`.
- `integrations/agent-workflow-0.16.1/wrangler.jsonc`: selected integrated API Worker `nexus-core-04-api`, entrypoint `worker/index.js`, Workflow and Durable Object bindings targeting `nexus-agent-workflows`.
- Root `wrangler.jsonc`: competing `nexus-core-04-api` Worker name and its own root `worker/index.js` entrypoint. It must not be deployed over the integrated API configuration.

The owner Worker must be deployed before the selected API so the declared Durable Object class and Workflow binding are available. This is a source-derived dependency order, not a deployment that was performed.

The configs are syntactically JSON-compatible and static binding paths were checked. None has a distinct `staging` environment, separate staging Worker names, a separately owned Durable Object namespace, staging-only routes or separately identified storage resources. The current API binding points to the owner Worker name `nexus-agent-workflows`. No Cloudflare account/resource identity or deployed version IDs were available. A genuinely isolated staging environment is therefore **NOT PRESENT / NOT VERIFIED** in the supplied source. Do not deploy these production-named configs as a staging substitute.

The unchanged DO schema marker `0.32.0` and existing `nexus-control-plane-v1` migration were confirmed in source. Phase 6.2 adds no schema columns/tables/migrations. Actual deployed migration state cannot be read without Cloudflare account access.

## Operational and release limitations

- No Cloudflare staging or production deployment was performed.
- No live deployment smoke script was run; only the pre-existing local HTTP fixture test was run.
- No durable-object production restart, multi-colo scheduling, or Cloudflare platform transaction test was run.
- No production deployment IDs, version IDs, account IDs, routes, secret state or migration state were available.
- No staging rollback rehearsal or real SQLite PITR recovery was performed.
- Real Chromium/browser testing is blocked as described above.
- Python dependency vulnerability scanning and dependency lockfile reproducibility remain outstanding.
- The user's supplied Phase 6.2 prompt is truncated during Phase F (`Assess the system under represen...`). Requirements after that truncation were not available for assessment and are not inferred here.

## Final disposition

**NEXUS Core 0.33.2: NOT VERIFIED for staging or production.** The three reproduced 0.33.1 HIGH findings have targeted corrections and four focused regression tests. Local automated suites pass 642 distinct tests. Browser security, Cloudflare runtime semantics, staging isolation, live smoke, deployment rollback and production behavior have not been demonstrated. Human approval is still required before any Cloudflare staging or production operation.
