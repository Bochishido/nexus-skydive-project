# NEXUS Core 0.33.0 — rollback and incident runbook

This procedure distinguishes Worker-version rollback from configuration, secret, Durable Object migration, and persistent-data recovery. A rollback of Worker code does **not** roll back a connected Durable Object database or restore old secret values.

## 1. Required release records

Before deploying either Worker, capture the exact account and environment identity, timestamp, selected Wrangler version, routes/domains and bindings, DO namespace ID and storage backend, migration tag history, variable names/config hashes, secret names (never values), current health and logs, and previous known-good Worker version IDs.

Commands to capture version/deployment state:

```bash
npx wrangler versions list --name nexus-agent-workflows --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler deployments list --name nexus-agent-workflows --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler deployments status --name nexus-agent-workflows --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc

npx wrangler versions list --name nexus-core-04-api --config integrations/agent-workflow-0.16.1/wrangler.jsonc
npx wrangler deployments list --name nexus-core-04-api --config integrations/agent-workflow-0.16.1/wrangler.jsonc
npx wrangler deployments status --name nexus-core-04-api --config integrations/agent-workflow-0.16.1/wrangler.jsonc
```

The CLI shows only a limited recent history (10 in the current command documentation); Cloudflare retains at most 100 recent versions and versions older than 30 days may be deleted. Capture the chosen IDs in the incident record. No actual known-good ID is present in this archive; it must be captured from the target account.

## 2. Severity and immediate response

| Failure | Immediate action | Recovery strategy | Data risk |
|---|---|---|---|
| Worker code regression | Stop further rollout; route/traffic rollback to captured known-good version if compatible. | Roll back API and/or owner to the exact prior version ID; validate bindings/health. | Low for code-only issue, but active requests may fail; data written by new code remains. |
| Invalid environment variable | Stop rollout; restore known-good non-secret value/config. | Correct the variable in the Dashboard/config and deploy a new version; re-run smoke tests. | Medium if wrong budgets or model selection already permitted costly tasks. |
| Authentication failure | Suspend public traffic or protect the route; do not disable auth. | Restore correct API token secret, verify only secret names and retest authenticated/unauthenticated paths. | Medium; avoid leaking/resetting token values. |
| CORS regression | Roll back API version or restore exact-origin allowlist/method policy. | Validate allowed, untrusted and `null` origins including exact headers and `Vary: Origin`. | Low for data integrity; may cause browser access outage or unintended cross-origin exposure. |
| Durable Object migration issue | Halt owner/API rollout and suspend state-changing requests if integrity is uncertain. | Forward-fix the migration or restore a supported SQLite point-in-time snapshot after account-specific review. | High; data loss or incompatibility possible. Worker rollback may be unavailable after class lifecycle changes. |
| Storage compatibility issue | Stop writes and do not deploy older code blindly. | Add a backward-compatible forward migration or a verified data restore/transform. | High; previous code may not parse newer records. |
| Checkpoint integrity failure | Fail closed; halt task resumption and all state-changing tool operations. Preserve logs/metadata and stable HMAC secret. | Identify bad key/config/history, restore a verified SQLite point-in-time state or repair forward using audited data. Never switch to accepting unverified rows. | High; false success or unsafe replay if integrity checks are bypassed. |
| Persistent write corruption | Suspend writes; preserve object/namespace identity, bookmarks and audit evidence. | Restore the SQLite DO to a reviewed bookmark if available, then replay audited, approved operations only; otherwise perform a forward repair from trusted backup/export. | Critical data-integrity risk. This project has no standalone export/restore utility. |
| Elevated 5xx / Workflow binding errors | Halt rollout; inspect owner before API and binding references. | Restore configuration/code in deployment order and verify Workflow + DO bindings. | Medium; pending Workflow runs may need inspection. |
| Budget/cost enforcement bypass | Stop new task creation; preserve task/account usage logs. | Correct variables/code and test token reservations, cost estimates and concurrency again. | High financial exposure until verified. |
| Emergency-stop malfunction | Use Cloudflare traffic controls/disable route under operator authorization; do not rely on broken API stop. | Restore trusted owner version/config; verify a dedicated staging stop test before reopening. | High safety/control exposure. |
| Unexpected duplicate task/write | Suspend task writes immediately; preserve idempotency/journal rows and request IDs. | Reconcile each operation from committed result or readback; uncertain writes remain `RECOVERY_REQUIRED`; never replay automatically. | High duplicate side-effect/data integrity risk. |

## 3. Worker code rollback

Perform only after confirming the old version is compatible with the current DO schema and class lifecycle. Use the actual version ID captured before deployment; do not assume “previous” means the last-known-good release.

```bash
# Roll back the owner Worker to the recorded known-good version:
npx wrangler rollback <OWNER_KNOWN_GOOD_VERSION_ID> --name nexus-agent-workflows --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc --message "NEXUS incident rollback owner"

# Roll back selected Agent API Worker to its recorded known-good version:
npx wrangler rollback <API_KNOWN_GOOD_VERSION_ID> --name nexus-core-04-api --config integrations/agent-workflow-0.16.1/wrangler.jsonc --message "NEXUS incident rollback API"
```

Use the organization's pinned Wrangler version in place of unpinned `npx wrangler`. Cloudflare's `wrangler rollback` creates a new deployment at 100% traffic for the selected Worker version. It propagates across the network rather than instantaneously; already loaded clients may still fetch assets from the newer deployment. Cloudflare retains up to 100 recent versions, and versions older than 30 days can be deleted. Verify with `deployments status`, `deployments list`, `GET /api/health`, authenticated status and the live smoke script.

Rollback can be blocked if the Worker class lifecycle changed between target and active versions (including Durable Object `migrations`/`exports` lifecycle changes) or if a bound platform resource was removed. It can also deploy older code that is incompatible with newer persistent data. A rollback does not restore `NexusControlPlane` SQLite contents, routes/config variables, API tokens, HMAC values or third-party service state. Cloudflare docs explicitly caution that connected resources are not changed by Worker rollback.

The 0.33.0 source makes no new class lifecycle or SQL schema migration. That reduces the migration risk for this release but does not prove the target account's current migration state or data compatibility. Inspect account migration/deployment history before executing rollback.

## 4. Configuration rollback

- Restore the last-known-good non-secret variables from the change record, then deploy a new version and run acceptance checks.
- Restore exact routes/domains/bindings through the Cloudflare Dashboard or approved Wrangler config. The supplied configs declare no routes/domains; do not invent their prior values.
- If a binding's owner script name changed or disappeared, restore the `nexus-agent-workflows` owner and API references before re-opening traffic.
- Recheck Worker name, compatibility date, AI binding, Workflow binding and Durable Object `script_name` after any configuration correction.

## 5. Durable Object migration and persistent data recovery

The owner config's only migration in this source snapshot is `nexus-control-plane-v1`, creating SQLite class `NexusControlPlane`. Phase 6 adds no migration. The actual deployed namespace ID, live migration status, deployed class lifecycle and backup readiness are not in the archive and must be verified in Cloudflare before any migration/restore work.

Never delete or recreate the DO namespace as a routine rollback. Do not assume older Worker code can safely read new columns/records. Prefer a forward-compatible code fix when the database has already been advanced.

Cloudflare documents SQLite Durable Object point-in-time recovery (PITR) using bookmarks for up to the prior 30 days. Relevant storage API operations include `getCurrentBookmark()`, `getBookmarkForTime(timestamp)` and `onNextSessionRestoreBookmark(bookmark)` on the DO storage interface. Recovery is object-database-wide, affects SQL and DO KV storage together, and is not available in local development. It is not exposed by a NEXUS admin endpoint; the project includes no PITR operator utility. Use an account-approved recovery procedure and a separately reviewed, authenticated admin-only mechanism. Confirm namespace backend and account feature availability before relying on PITR. Record a pre-restore bookmark and a post-restore decision; if the restore itself is wrong, a later bookmark can be used to undo only within the documented retention window.

Forward recovery when PITR is unavailable or inappropriate:

1. Suspend writes/task creation and preserve all available logs/version IDs/request IDs.
2. Keep the same DO namespace and HMAC key; do not rotate secrets or bypass integrity checks.
3. Compare affected task, checkpoint, operations, event and artifact records to the last independently verified history.
4. Construct a reviewed forward repair/transform that is idempotent and preserves append-only audit records.
5. Re-run checkpoint/HMAC, idempotency, budget, cancellation, approval and recovery tests in an isolated clone before applying it.
6. Re-open writes only after independent verification and explicit human approval.

## 6. Secret rotation

`NEXUS_CHECKPOINT_HMAC_KEY_VERSION` is a label only. The implementation uses one `NEXUS_CHECKPOINT_HMAC_SECRET` and does not provide a multi-key verification ring. Changing the HMAC secret without a planned migration causes old signatures to fail verification. Do not rotate it during an incident unless a separate approved key-transition/rehash migration and backup is ready. `NEXUS_ACCESS_TOKEN` can be rotated independently on the API Worker, but coordinate clients and re-run auth checks; `wrangler secret put` deploys immediately.

## 7. Service binding and route recovery

The API's external bindings target `nexus-agent-workflows`. Restore/deploy the owner Worker first; then deploy the selected API config. If a route or custom domain disappears, restore only the exact values captured from the account before release. Since no route/domain appears in the source config, this source cannot provide a truthful route command. Confirm no second `nexus-core-04-api` config is deployed over the selected integrated API.

## 8. Incident close-out

Record event time, severity, affected Worker version IDs, DO namespace, migration state, impacted task IDs (redacted/hashed where appropriate), request IDs, error rates, stop/rollback decision, exact commands/exit codes, recovery evidence, any data loss and approval. Keep secrets out of tickets and logs. Re-run the local root and integration tests plus staging live smoke checks before declaring the incident resolved. Production status remains `NOT VERIFIED` until the designated human approver reviews the evidence.
