# NEXUS Core 0.33.2 — Cloudflare staging qualification plan

**Status:** Staging deployment is **BLOCKED / NOT VERIFIED**. This document is a safe pre-deployment plan, not evidence of an existing staging environment.

## Why staging is blocked

The supplied source contains only production-named configurations:

- `integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc` deploys `nexus-agent-workflows` and owns the `NexusControlPlane` SQLite Durable Object migration.
- `integrations/agent-workflow-0.16.1/wrangler.jsonc` deploys `nexus-core-04-api` and binds to the owner Worker.
- Root `wrangler.jsonc` declares another `nexus-core-04-api` with a different entrypoint. It is a competing configuration and is not the selected integrated API.

No config declares an `env.staging` environment, unique staging Worker names, a separate Durable Object class/namespace, staging-only routes, or separate provider credentials. No Cloudflare account IDs, namespace IDs, routes, zone names, staging hostnames or deployment version IDs are present. Wrangler is not installed or pinned. Do not use these production-named configurations as an improvised staging deployment.

Cloudflare's current [Durable Objects environment documentation](https://developers.cloudflare.com/durable-objects/reference/environments/) states that Durable Object bindings are not inherited by Wrangler environments and must be defined for each environment. A future staging config must explicitly bind the staging API to the staging owner Worker and staging Durable Object class/namespace; copying an environment block without reviewing every binding is not sufficient.

## Preconditions before configuration or deployment

A human Cloudflare administrator must first provision or explicitly authorize:

1. A dedicated staging account or an explicitly isolated set of resources in the approved account.
2. A staging owner Worker distinct from `nexus-agent-workflows`.
3. A staging API Worker distinct from `nexus-core-04-api`.
4. A staging Durable Object class/namespace with its own SQLite state; no binding may point to the production owner Worker.
5. A staging Workflow binding and any required AI/provider bindings.
6. Dedicated staging routes/hostname and a CORS allowlist containing only that origin.
7. Staging-only `NEXUS_ACCESS_TOKEN`, `NEXUS_CHECKPOINT_HMAC_SECRET` (minimum 32 UTF-8 bytes as enforced by source), model/provider credentials and cost-rate configuration.
8. Staging-only observability and access policy.
9. A documented rollback owner and explicit approval for the staging deployment.

Do not copy production secret values into staging. Do not share a write-capable production service binding, Durable Object namespace, memory store or external integration credential with staging.

## Toolchain gate

The supplied packages require Node `>=20`. This audit runtime used Node `v22.16.0` and npm `10.9.2`. The project currently has no lockfile and no pinned Wrangler dependency. Before deployment, choose a Wrangler 4 release supported by the actual Node runtime, add the exact version as a development dependency in the Agent Workflow package, generate and review its lockfile in a network-enabled environment, and record `wrangler --version`. Cloudflare currently documents project-local Wrangler v4 installation in its [v3-to-v4 migration guide](https://developers.cloudflare.com/workers/wrangler/migration/update-v3-to-v4/). The registry showed [Wrangler 4.173.1](https://www.npmjs.com/package/wrangler) as `latest` on 2026-12-15. Do not use `npx wrangler@latest` in a reproducible deployment procedure. The npm registry could not be queried or downloaded from the current runtime, so no version is pinned in this candidate.

## Configuration review gate

Before running any deployment command, inspect the final staging config and positively verify:

- The owner staging Worker `name` and entrypoint.
- The staging SQLite Durable Object `new_sqlite_classes` migration and exact class export.
- The API staging Worker `name` and entrypoint.
- The API's Workflow `script_name` points only to the staging owner Worker.
- The API's Durable Object `script_name` points only to the staging owner Worker.
- Staging bindings are explicitly present in the environment block; do not rely on inheritance.
- Staging routes/hostname, CORS origin and service bindings are separate.
- All secrets/vars are staging-only.
- No production namespace, route, database, model key or service binding is referenced.

The source currently has migration tag `nexus-control-plane-v1` for the owner Worker's initial SQLite class. Phase 6.2 adds no new schema migration. Do not create a duplicate `new_sqlite_classes` migration or edit the production migration history to force version alignment. Determine the staging namespace's true migration state before first deployment.

## Suggested qualification sequence (not executed)

1. Preserve the current 0.33.2 archive and checksum as the candidate under test.
2. Validate the selected staging Wrangler JSONC files with the pinned Wrangler CLI and inspect its generated dry-run bundle.
3. Review the bundle, bindings, routes and exact target Worker names. Stop on any production reference.
4. Deploy the staging owner Worker first, only after staging resource isolation is proven.
5. Inspect deployed owner Worker version and Durable Object binding/migration state.
6. Deploy the staging API Worker second using its staging-only config.
7. Inspect both deployed Worker version IDs, bindings, routes and errors.
8. Set staging-only secrets/vars without printing secret values.
9. Run `/api/health`, authorized read-only status checks, CORS allowed/untrusted/null-origin checks, missing/invalid-token checks and the streamed 413 test through the staging URL.
10. Run the live smoke script using staging-only token/origin. Do not enable memory mutation until an API-level isolated namespace exists and cleanup is confirmed.
11. Run controlled staging-only approval, duplicate, cancellation, stop, recovery and Workflow restart scenarios against isolated staging records.
12. Test a Worker code rollback using recorded staging Worker version IDs. Separately verify the data/storage recovery procedure; a Worker rollback does not revert persistent resource state.
13. Record all commands, exit codes, request IDs, Worker version IDs, migration state, cleanup results and logs. Independent reviewer approves or rejects each gate.

## Durable Object recovery and rollback caveats

Cloudflare's [SQLite-backed Durable Object storage documentation](https://developers.cloudflare.com/durable-objects/api/sqlite-storage-api/) describes `transactionSync()` as the synchronous SQLite transaction mechanism and specifies that a thrown callback error rolls the transaction back. The local tests exercise the application's transaction wrapper using a local SQLite harness; only a deployed staging test can validate Cloudflare's actual runtime scheduling and transaction behavior.

Cloudflare's current [SQLite-backed Durable Object documentation](https://developers.cloudflare.com/durable-objects/api/sqlite-storage-api/) states that point-in-time recovery (PITR) can restore the embedded SQLite database to a bookmark within the prior 30 days; the PITR API is not supported in local development because local dev does not retain the durable change log. Before any staging migration or test that mutates persistent state, capture the current bookmark and confirm the operator's restoration procedure. Restore is an explicit storage recovery operation and must not be confused with Worker version rollback.

Cloudflare's [Worker rollback documentation](https://developers.cloudflare.com/workers/versions-and-deployments/rollbacks/) states that rollback creates a new deployment from a selected Worker version, does not change connected resources, and can be blocked by Durable Object class lifecycle changes. Before rollback, verify whether the previous Worker can read the current storage schema and whether any external binding/route/resource was changed.

## Stop conditions

Do not deploy if any of the following remains true:

- Wrangler is not pinned and the config is not validated by that exact version.
- Staging and production resource isolation cannot be demonstrated.
- The API references the production owner Worker or DO namespace.
- Secret values or CORS origins are shared with production.
- Migration state is unknown.
- The selected API config is ambiguous.
- There is no named operator authorized to perform and reverse the staging changes.

**Current conclusion:** all those deployment gates remain unverified in the supplied archive/runtime. No staging or production deployment has been attempted. The documentation above was rechecked on 2026-12-15.
