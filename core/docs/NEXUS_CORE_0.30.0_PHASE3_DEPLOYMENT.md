# NEXUS Core 0.30.0 — Phase 3 deployment and operations

Phase 3 adds durable task/checkpoint storage, cryptographic integrity, server-side memory and source-grounded citations. It preserves Phase 1 security and Phase 2 circuit breakers, execution budgets, retries, cancellation coordination, model routing and emergency stop.

## Baseline and topology

This patch is built on the supplied Phase 2 consolidated source archive. That archive identified its source as Core 0.27.0; the Phase 2 patch notes targeted 0.27.1, but an independently verifiable upstream 0.29.0 Git tag was not available in the supplied source. The package and app are versioned 0.30.0. Do not represent this as a verified Git ancestry from a 0.29.0 tag.

**Storage decision: keep durable task/checkpoint and memory records in the existing `NexusControlPlane` SQLite Durable Object. Do not add D1.** The same single SQLite-backed Durable Object is already the atomic owner for Phase 2 budgets, circuit breakers, concurrency leases and emergency stop. Moving task records into D1 would create a second consistency boundary and complicate atomic task/operation state transitions. The Phase 3 task tables and memory source column are additive tables/columns initialized by the existing class; they do not require a second namespace or a new migration tag.

The Durable Object has bounded cardinality and payloads: up to 100 retained task records, 16 KiB per initial payload, 48 checkpoints per task with 32 KiB per checkpoint, 24 operations per task, and 500 history events per task. At those upper bounds, checkpoint payloads alone are at most approximately 150 MiB across the 100-task cap, before SQLite indexes and other records. Memory is capped at 80 entries, 2 KiB per entry and 12 KiB total. Task data expires after 30 days; cleanup runs on the Durable Object alarm. Memory mutation audit events are capped at 5,000 and expire after 365 days. These are application caps, not claims that Cloudflare's physical storage limit is 150 MiB.

Cloudflare documents SQLite-backed Durable Object storage limits separately by plan: current docs specify 10 GB per object on Workers Paid and 1 GB per object on Workers Free, with an 8 MB maximum SQL row/string/BLOB size. The current application caps are well below those physical per-object limits. See [Cloudflare Durable Object limits](https://developers.cloudflare.com/durable-objects/platform/limits/).

## Wrangler bindings and migrations

No new Wrangler binding, D1 database, or migration is required for Phase 3. Retain the existing topology:

- Owner Worker: `nexus-agent-workflows`, class `NexusControlPlane`, local binding `NEXUS_CONTROL_PLANE`, existing SQLite migration `nexus-control-plane-v1`.
- API Worker: `nexus-core-04-api`, external `NEXUS_CONTROL_PLANE` binding to `NexusControlPlane` in script `nexus-agent-workflows`.
- API Worker: existing Workers AI `AI` binding and Phase 2 Workflow binding.

Phase 3 creates `nexus_durable_tasks`, `nexus_task_checkpoints`, `nexus_task_operations`, `nexus_task_history`, `nexus_memories`, and `nexus_memory_events` with `CREATE TABLE IF NOT EXISTS`. Existing `nexus_memories` databases are upgraded additively with `sources_json`; the Durable Object tolerates the duplicate-column case on subsequent starts. There is no new D1 database to configure.

Deploy the owner Worker first, then the API Worker:

```bash
npx wrangler deploy --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler deploy --config integrations/agent-workflow-0.16.1/wrangler.jsonc
```

The root `wrangler.jsonc` is an alternate API entrypoint. Do not deploy both API configurations under the same Worker name `nexus-core-04-api`; choose one API entrypoint. Use the integration API config when durable Agent Workflow routes are required.

## Required secret and variables

**New required secret on the owner Worker `nexus-agent-workflows`:**

- `NEXUS_CHECKPOINT_HMAC_SECRET`: at least 32 UTF-8 bytes, used to HMAC-SHA-256 sign task payloads, checkpoints, execution history and memory mutation audit events. Generate a random value locally and store it with `wrangler secret put`; never commit or paste it into source/configuration. Keep it stable across deploys and backups. Rotating it without an explicit key-version/rotation migration makes old signatures unverifiable.

Example:

```bash
openssl rand -hex 32
npx wrangler secret put NEXUS_CHECKPOINT_HMAC_SECRET --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
```

Keep the existing Phase 1 `NEXUS_ACCESS_TOKEN` secret on the API Worker and existing `NEXUS_ALLOWED_ORIGINS` exact-origin allowlist. Keep Phase 2 model, budget, breaker, retry, timeout and concurrency settings aligned between the API and owner Worker as described in `NEXUS_CORE_0.29.0_PHASE2_DEPLOYMENT.md`.

Optional new memory variable on the owner Worker:

- `NEXUS_MEMORY_CONTEXT_TOKEN_BUDGET`: default 600, configurable from 32 through 600. The actual injected context is additionally capped by UTF-8 byte count as a conservative upper bound; context is labelled untrusted before it reaches the model.

## Task persistence and resumption semantics

Each task has a unique ID and fixed current-release principal `primary`; the schema contains a nullable `user_id` column ready for a later verified identity integration. No caller-supplied user ID is trusted as an authentication identity in this single-principal release.

Task create writes the signed initial payload, version-1 initial checkpoint and first history event. Each wrapped operation writes a signed before checkpoint and prepared operation record before executing; successful operations write the result digest, after checkpoint, committed status and chained signed history event. History rows are append-only at the database level. Checkpoint recovery verifies HMAC signatures and hash-chain linkage and returns the latest verified checkpoint plus committed/pending operation records.

Committed operations are reused and their executor is not called again. Read-only fetch operations marked replayable may be resumed after a prepared-only interruption. An interrupted model call that was prepared but not committed is **not blindly repeated** because the provider may have completed and billed it before the Worker stopped; that operation is surfaced as pending for reconciliation. This deliberately chooses at-most-once behavior over a potentially duplicate paid inference.

The durable task database has a 30-day retention window. Expired tasks and their checkpoints, operation records and history are deleted by the daily Durable Object alarm. The shorter Phase 2 Workflow instance/idempotency retention remains separate and unchanged.

## Server-side memory API

All memory routes remain behind the existing authenticated API Worker and use the single `primary` principal:

- `GET /api/memories` — list entries and enforced limits.
- `POST /api/memories` — create a preference, enduring context item or memory.
- `PUT /api/memories/:id` — update an entry; omitted source metadata is preserved.
- `DELETE /api/memories/:id` — permanently forget an entry.
- `GET /api/memories/context` — get only opted-in entries within the configured injection budget.

The Memory UI lets the user manually manage server preferences/context and explicitly sync selected **user-reviewed** local notes. It does not upload unreviewed imported memories, automatically synchronize private browser storage, or silently truncate content. The sync uses a deterministic tag derived from the local memory ID so a retried sync does not create duplicates. Source URL and SHA-256 retrieval metadata are retained; the server rejects unapproved source hosts or malformed provenance.

The memory list supports explicit deletion/forget. Memory injection is marked as untrusted data and capped. Never store access tokens, passwords, or other secrets as memory.

## Integrity and citations

Browser-local run/checkpoint records use canonical JSON plus Web Crypto SHA-256 integrity envelopes. The legacy FNV-1a verification exists only for one-time migration/validation of old local records; new records are saved with SHA-256. SHA-256 on browser-local data detects accidental/tampered content but is not an authenticity guarantee against an attacker who can rewrite both payload and digest. Server-backed task/checkpoint/history/memory audit data is HMAC-SHA-256 signed using `NEXUS_CHECKPOINT_HMAC_SECRET`.

Research and Project Vault synthesis require each fact to contain `source_ids` and a one-to-one set of `citations`; citation objects have exactly `source_id`, `reference` and `quote`. For web research, `reference` must equal the URL of that source record. For Project Vault evidence, it must equal the validated `chunkId` derived from project ID, file path and index generation. The normalized quote must occur in the exact retrieved model text or validated Project Vault chunk snippet. Unknown source IDs, fabricated references, unlinked source IDs, quote mismatches and extra fields are rejected. JSON Schemas retain `additionalProperties: false` recursively.

## Shutdown-hang diagnosis

The combined `npm run check:full` hang reproduced in the native v0.19 Python test suite at `test_resume_rejects_changed_optimizer_batch_configuration`. The test passed standalone. The constrained CI/runtime was oversubscribing the host's machine-wide PyTorch CPU thread pool during small CPU-only fixtures. `native_model/tests_v019/test_v019.py` now sets PyTorch test threads to one; no test was skipped, loosened or timed out. The full chained check completed successfully after this test-runner change.

## Verification limits

Local tests use Node's SQLite test harness and mocked Cloudflare Workflow/Workers AI bindings. They validate SQL/state transitions, signing, recovery, memory APIs and schemas but do not apply a live Cloudflare migration or prove deployed Worker behavior. Deploy owner first; set the HMAC secret; verify API-to-owner namespace binding; then run controlled authenticated task creation/resume, memory CRUD/sync, citation rejection and emergency-stop tests in the account.
