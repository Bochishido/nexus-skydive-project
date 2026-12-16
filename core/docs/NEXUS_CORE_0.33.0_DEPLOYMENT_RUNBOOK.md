# NEXUS Core 0.33.0 — Cloudflare deployment runbook

**No deployment is performed by this release workflow.** The commands below are operator commands derived from the supplied source configs. Run them only after explicit authorization, a change window, account identity verification, and a staging rehearsal.

## 1. Configurations and topology

Selected deployment order:

1. Worker `nexus-agent-workflows`, config `integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc`, entrypoint `integrations/agent-workflow-0.16.1/worker/agent-workflow.js`.
2. Worker `nexus-core-04-api`, config `integrations/agent-workflow-0.16.1/wrangler.jsonc`, entrypoint `integrations/agent-workflow-0.16.1/worker/index.js`.

The root `wrangler.jsonc` also declares Worker `nexus-core-04-api` but selects a different entrypoint (`worker/index.js`). Do **not** deploy that root config over the selected integrated Agent API. There must be only one active API Worker with that name/configuration.

The owner has `AI`, `NEXUS_AGENT_WORKFLOW_SELF`, and local `NEXUS_CONTROL_PLANE` bindings; it exports both `NexusAgentWorkflow` and `NexusControlPlane`. Its migration is `nexus-control-plane-v1` with `new_sqlite_classes: ["NexusControlPlane"]`. The selected API has `AI`, external Workflow binding `NEXUS_AGENT_WORKFLOW` to script `nexus-agent-workflows`, and external DO binding `NEXUS_CONTROL_PLANE` to `NexusControlPlane` in the owner script.

Compatibility dates: owner `2026-12-11`; selected API `2026-12-11`. No compatibility flags are specified. The root alternative API config has date `2026-12-12` and is not the selected API. No routes or custom domains are declared; inspect the live account for attachments before changing traffic.

## 2. Before any deployment

1. Confirm source archive hash and release metadata. Confirm the working tree being deployed contains the exact 0.33.0 archive contents. This release archive has no Git metadata; do not invent a commit SHA or tag.
2. Confirm separate staging and production accounts/namespaces. This source does not define Wrangler staging or production environments. Do not use `--env staging` because no such environment is configured. A staging config must use distinct Worker names and an isolated DO namespace; no staging config is included here.
3. Check toolchain versions. `package.json` declares Node `>=20`; use Node 22+ to run the SQLite DO acceptance suite. Wrangler is not included or pinned and no package lock records its version. Before deployment, choose and pin an organization-approved Wrangler version, record `npx wrangler --version`, and use that exact version for all commands below (substitute it for `wrangler` in `npx wrangler`).
4. Install no speculative dependencies. Run the exact local checks in the Phase 6 acceptance report. No `npm ci` is possible because no `package-lock.json` exists.
5. Run the release bundle twice and compare SHA-256. Ensure the working tree is not being concurrently modified.
6. Parse the selected Wrangler JSONC configs and compare bindings. The static parse passed locally; still run Wrangler's validation/dry-run with the pinned version and target account before an actual deployment.
7. Inspect actual account state: current Worker deployments/version IDs, routes/domains, DO namespace ID/backend, last successful migration, Workflow binding resolution, AI binding entitlement, secret names, variable values and current health. Never print secret values.
8. Record the last-known-good version IDs for both Workers and a timestamped account/config snapshot before moving traffic.

## 3. Local and Wrangler validation commands

From the repository root:

```bash
OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 npm run check:full
npm --prefix integrations/agent-workflow-0.16.1 run check
npm run test:phase6
node --check scripts/verify-live-deployment.mjs
```

With the already selected/pinned Wrangler CLI, validate the two chosen configurations without deploying:

```bash
npx wrangler deploy --dry-run --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler deploy --dry-run --config integrations/agent-workflow-0.16.1/wrangler.jsonc
```

Do not add `--env` or a guessed environment. The actual configs have no named environment blocks. Review the dry-run output, especially class bindings and migration tag, before proceeding.

## 4. Environment values and secrets

See [the exact environment reference](NEXUS_CORE_0.33.0_ENVIRONMENT_REFERENCE.md). Configure API secrets on `nexus-core-04-api`: `NEXUS_ACCESS_TOKEN`. Configure the HMAC secret only on owner `nexus-agent-workflows`: `NEXUS_CHECKPOINT_HMAC_SECRET` (at least 32 UTF-8 bytes). Do not copy the HMAC secret onto the API Worker merely because the historical Phase 4 guide says so; the inspected source consumes it inside the Durable Object on the owner Worker.

Examples (these commands prompt in the local terminal; supply values only in the operator's trusted terminal or Cloudflare Dashboard, never in this document/chat):

```bash
npx wrangler secret put NEXUS_CHECKPOINT_HMAC_SECRET --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler secret put NEXUS_ACCESS_TOKEN --config integrations/agent-workflow-0.16.1/wrangler.jsonc
```

`wrangler secret put` creates a new Worker version and immediately deploys it. Treat each secret upload as a deployment event and record the resulting version ID. On existing Workers, configure secrets in the pre-deployment change window; on a first deployment, deploy the owner class first, configure its secret, then deploy/configure the API and set its token. Confirm *names only*:

```bash
npx wrangler secret list --name nexus-agent-workflows --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler secret list --name nexus-core-04-api --config integrations/agent-workflow-0.16.1/wrangler.jsonc
```

Set non-secret variables via Worker Settings → Variables and Secrets in the Dashboard or a reviewed `vars` block in an environment-specific config. The three supplied configs have no `vars` block. At minimum configure `NEXUS_ALLOWED_ORIGINS` on the API as exact comma-separated serialized origins; do not use `*`. Configure budget, model routing, retry, timeout and memory values consistently across API and owner where applicable. Model/cost values must match the target account's supported model and billing unit; never copy placeholder strings from the example.

## 5. Migration safety and deployment order

The owner config contains exactly one migration tag: `nexus-control-plane-v1`, creating SQLite class `NexusControlPlane`. The API config has no migration. The Phase 5 schema initialization in the class creates tables/indexes/triggers and adds missing columns idempotently, and writes custom `durable_schema_version` value `0.32.0`. Phase 6 did not change SQL schema and did not add a migration tag.

Before deploying the owner, verify whether the existing namespace already applied `nexus-control-plane-v1` and whether it is the SQLite-backed namespace expected by the config. The archive cannot reveal that account-level state. If new, the first owner deployment creates the class migration. If already provisioned, redeploy the owner with the same migration lineage and do not delete/recreate the namespace. Preserve all existing DO data. If actual deployed migration history differs, stop and resolve it with the Cloudflare operator before deployment.

After all gates are green and the maintenance window is approved:

```bash
# 1. Deploy the Durable Object / Workflow owner first.
npx wrangler deploy --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc

# 2. Inspect owner deployment and version; verify the migration and class bindings.
npx wrangler deployments status --name nexus-agent-workflows --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler deployments list --name nexus-agent-workflows --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler versions list --name nexus-agent-workflows --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc

# 3. Deploy the selected integrated Agent API only.
npx wrangler deploy --config integrations/agent-workflow-0.16.1/wrangler.jsonc

# 4. Inspect selected API deployment and version.
npx wrangler deployments status --name nexus-core-04-api --config integrations/agent-workflow-0.16.1/wrangler.jsonc
npx wrangler deployments list --name nexus-core-04-api --config integrations/agent-workflow-0.16.1/wrangler.jsonc
npx wrangler versions list --name nexus-core-04-api --config integrations/agent-workflow-0.16.1/wrangler.jsonc
```

For a first-time account, the initial deployment may be needed before `secret put` is available. Because `secret put` deploys immediately, place it in the same controlled change window and re-run status/version checks after configuring the secret. Do not use the API deploy command with the root `wrangler.jsonc` after deploying the selected API config.

## 6. Post-deployment health and logs

1. Confirm `GET https://<actual-api-host>/api/health` returns HTTP 200, `ok: true`, `status: "AI_BINDING_READY"`, and `durableAgentTasksEnabled: true`.
2. Use the `verify-live-deployment.mjs` script, with the actual base URL, the exact allowlisted origin, and token read from `NEXUS_ACCESS_TOKEN`. Do not pass token as a CLI argument.
3. Confirm the authenticated `GET /api/control/status` is available and the emergency-stop value is expected. The script never changes it.
4. Run the safe streamed 12,001-byte invalid request check. Expect HTTP 413 before workflow/task creation. This is a non-billable malformed request by design, but only run after the isolated staging proof.
5. Inspect Worker logs/tail for startup failures, DO binding errors, HMAC failures, unexpected 5xx, retry storms and budget denials. Do not paste raw logs containing tokens, customer content or sensitive data.
6. Inspect deployment status and version IDs again after the smoke test. Store evidence in the change ticket.
7. Do not call the service production-accepted until staging and the explicitly authorized production verification are complete, including real durable task behavior, controlled approval/recovery, billing/cost controls and rollback rehearsal.

## 7. Current verification boundary

This document contains exact config paths and commands for the source-defined Workers. It does not supply actual production domains, account IDs, token values, custom routes, deployment IDs, deployed version IDs, Wrangler version, or live migration state because none were available in the archive. The deployment commands are therefore a verified **source configuration plan**, not evidence that a deployment has occurred.
