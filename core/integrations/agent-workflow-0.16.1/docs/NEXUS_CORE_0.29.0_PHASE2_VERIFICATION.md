# NEXUS Core 0.29.0 — Phase 2 verification record

## Source provenance and scope

The source archive provided for this work identifies itself as NEXUS Core 0.27.0. The companion Phase 1 security patch documentation refers to 0.27.1, but its supplied diff applies cleanly to the provided 0.27.0 tree. The actual 0.27.1 base could not be independently verified. This consolidated patch therefore applies to the supplied 0.27.0 source and includes the Phase 1 security changes plus Phase 2. It must not be described as an incremental patch against an independently verified 0.28.0 checkout.

The browser/PWA bundle remains at its existing 0.27.0 identity: this phase changes the Worker/runtime coordination and integration package, not the visual PWA release. Root package metadata and PWA branding were not artificially relabelled.

## Automated validation

All commands below completed separately with exit code 0:

- Root project `npm run check`: 334 tests passed, 0 failed, 0 skipped.
- `integrations/agent-workflow-0.16.1` `npm run check`: 88 tests passed, 0 failed, 0 skipped.
- Root `npm run test:native-model`: 79 tests passed.
- Root `npm run test:native-v019`: 46 tests passed.
- `node --check` over all 28 changed/generated `.js` and `.mjs` files: passed.
- JSON parsing of all three modified Wrangler JSONC files: passed.
- Phase 2 SQLite Durable Object fault suite: 10/10 passed, included within the 88 integration tests.
- Project Vault cancellation-preservation regression: passed as part of the 334 root tests.

The `npm run check:full` aggregate command was invoked once but the execution wrapper timed out during the command's final shutdown even though its log showed all JavaScript and both Python test groups reporting success. To avoid claiming an unverified aggregate exit status, its constituent commands were rerun independently as recorded above; each returned exit code 0.

## Project Vault timeout investigation

The failing test waited for a transient UI progress/cancel-button state while a 24-file index rebuild could complete between polling turns. That is a test synchronization race, not evidence of a lost or partially committed index generation. The test now pauses the fake OPFS readback deterministically, waits until that operation actually starts, cancels the rebuild, asserts `AbortError`, and retains the assertions that the previous complete generation remains available. The test is not skipped and production index implementation was not altered for this issue.

## Cloudflare deployment verification limits

The three Wrangler JSONC files parse successfully, but Wrangler is not installed in the supplied environment. No `wrangler deploy --dry-run`, account migration, remote binding verification, live model inference, or live provider cancellation test was possible. Deployment instructions are in `NEXUS_CORE_0.29.0_PHASE2_DEPLOYMENT.md`. Apply the owner Worker migration before deploying the API Worker.

The Cloudflare SQLite implementation uses `ctx.storage.transactionSync()` for atomic read/modify/write operations; the test harness deliberately rejects SQL `BEGIN`, `COMMIT`, `ROLLBACK`, and `SAVEPOINT` calls. Cloudflare documents `transactionSync` as the supported synchronous transaction API for SQLite-backed Durable Objects.

## Not included

No GitHub commit, push, Cloudflare deployment, secret creation, or account configuration was performed. No unverified fast-tier model ID or token price was invented. The Fast and Primary model variables both fall back to the existing known project model until the operator configures and verifies a second model.
