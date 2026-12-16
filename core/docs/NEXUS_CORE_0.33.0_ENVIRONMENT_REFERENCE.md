# NEXUS Core 0.33.0 — environment, secrets and binding reference

This inventory is derived from the supplied source tree and the three Wrangler JSONC files. The configs do not declare a `vars` block or any `env.staging` / `env.production` overrides. Values are not guessed. Secret values must be configured in Cloudflare's secret manager or dashboard and must never be committed, pasted into chat, or included in release files.

## Worker topology

| Worker | Config file | Entrypoint | Purpose |
|---|---|---|---|
| `nexus-agent-workflows` | `integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc` | `integrations/agent-workflow-0.16.1/worker/agent-workflow.js` | Workflow entrypoint and SQLite DO class owner. |
| `nexus-core-04-api` (selected) | `integrations/agent-workflow-0.16.1/wrangler.jsonc` | `integrations/agent-workflow-0.16.1/worker/index.js` | Integrated authenticated Agent API. |
| `nexus-core-04-api` (alternative; do not deploy over selected API) | root `wrangler.jsonc` | `worker/index.js` | Root/legacy API entrypoint with the same Worker name. |

The owner config declares the sole migration `nexus-control-plane-v1` using `new_sqlite_classes: ["NexusControlPlane"]`. The API config refers to the owner by `script_name: "nexus-agent-workflows"`. Owner must be deployed before the API. Phase 6 makes no new migration. The DO SQL initializer uses the existing class, `CREATE TABLE IF NOT EXISTS`, additive columns and `durable_schema_version` metadata; the marker is intentionally still `0.32.0` because the storage schema did not change in this release.

## Bindings

| Binding | Worker(s) | Type / target | Required behavior |
|---|---|---|---|
| `AI` | owner and API | Workers AI binding | Used for server-side inference. Health script requires AI binding readiness. |
| `NEXUS_AGENT_WORKFLOW_SELF` | owner | Workflow binding for `NexusAgentWorkflow` in the same script | Owner's Workflow entrypoint. |
| `NEXUS_AGENT_WORKFLOW` | API | Workflow binding for `NexusAgentWorkflow` in `nexus-agent-workflows` | API creates/gets durable workflow instances. |
| `NEXUS_CONTROL_PLANE` | owner and API | Durable Object binding to `NexusControlPlane`; API uses remote `script_name` | Shared SQLite-backed task, budget, memory, circuit, approval and recovery state. |

No D1, KV, R2, Queue or service binding appears in these configs. No route/custom domain is configured in the source; actual dashboard routes and domains must be inspected in the account before deployment.

## Secret settings

| Name | Type | Consumer | Requirement / behavior |
|---|---|---|---|
| `NEXUS_ACCESS_TOKEN` | Secret text | Selected Agent API Worker (`nexus-core-04-api`) | Bearer authentication. Existing code rejects missing/invalid values; minimum 24 characters. Current product authorization is single-principal (`primary`). The token is not needed by the DO owner from the source-level usage inspected. |
| `NEXUS_CHECKPOINT_HMAC_SECRET` | Secret text | Owner Worker (`nexus-agent-workflows`) | HMAC-SHA-256 key for signed durable task/checkpoint/event/approval/artifact records. Minimum 32 UTF-8 bytes enforced by `src/crypto/integrity.mjs`. Keep stable across owner deployments and backups. Do not also set it on the API unless the code changes to consume it there. |

The existing Phase 4 deployment guide says the HMAC secret is set on both Workers. That instruction is broader than the code requires: current source access occurs in `NexusControlPlane`, which is exported by the owner Worker. The 0.33.0 deployment runbook narrows the secret to the owner.

Check secret *names* without exposing values:

```bash
npx wrangler secret list --name nexus-agent-workflows --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler secret list --name nexus-core-04-api --config integrations/agent-workflow-0.16.1/wrangler.jsonc
```

`wrangler secret put` prompts for the secret in the local terminal. It creates a new Worker version and deploys that version immediately. Treat secret changes as deployments and schedule them accordingly. Cloudflare Dashboard → Worker → Settings → Variables and Secrets is an alternative. Never pipe real secrets through shell history or a committed file.

## Ordinary variables

All Wrangler variables are strings at runtime. Numeric inputs are parsed by the code and either clamped/validated as shown or fall back to defaults. Where a variable controls both a front API execution path and a Workflow execution path, keep the configured values identical across the API and owner Worker to avoid divergent limits. Owner must receive the DO settings because `NexusControlPlane` reads its own Worker environment; the API may also pass explicit values through the control-plane client.

| Variable | Type | Consumers | Default / validation / effect |
|---|---|---|---|
| `NEXUS_ALLOWED_ORIGINS` | Variable | API only | Comma-separated exact serialized origins. HTTPS is required except HTTP loopback for local development. Wildcards, paths and `null` origins are rejected. Missing/invalid values do not allow browser origins; non-browser requests without an Origin header are not blocked by the CORS gate. |
| `NEXUS_PRIMARY_MODEL` | Variable | API and owner | Optional override. Fallback model is `@cf/google/gemma-4-26b-a4b-it`. Must be a Workers AI model ID available to the account. No billing/availability assertion is made here. |
| `NEXUS_FAST_MODEL` | Variable | API and owner | Optional fast-tier override; falls back to the primary model if unset. Configure the same intended model ID on both Workers. |
| `NEXUS_TASK_TOKEN_BUDGET` | Variable | API/owner request path; DO enforcement | Default 12,000 tokens per task. Accepted integer range 1–10,000,000; invalid values use default. |
| `NEXUS_GLOBAL_TOKEN_BUDGET` | Variable | API/owner request path; DO enforcement | Default 100,000 tokens per budget window. Accepted integer range 1–100,000,000; invalid values use default. |
| `NEXUS_BUDGET_WINDOW_MS` | Variable | DO owner | Default 86,400,000 ms (24 hours). Range 60,000 ms to 31 days; invalid values use default. |
| `NEXUS_MAX_CONCURRENCY` | Variable | DO owner | Default 2 global concurrent tasks. Range 1–100; invalid values use default. |
| `NEXUS_MAX_USER_CONCURRENCY` | Variable | DO owner | Default 2 concurrent tasks for the single configured principal. Range 1–100; invalid values use default. |
| `NEXUS_TASK_TIMEOUT_MS` | Variable | API and owner / DO | Default 600,000 ms (10 minutes). Range 1,000 ms to 86,400,000 ms (24 hours); invalid values use default. Keep API/owner identical. |
| `NEXUS_TASK_LEASE_MS` | Variable | DO owner | Default 1,800,000 ms (30 minutes). Range 30,000 ms to 86,400,000 ms; invalid values use default. |
| `NEXUS_STEP_TIMEOUT_MS` | Variable | Workflow owner | Positive numeric milliseconds; fallback 120,000 ms (2 minutes). No separate maximum clamp is applied at the read site; choose a conservative value below the overall task deadline. |
| `NEXUS_RESEARCH_TIMEOUT_MS` | Variable | API and owner Workflow | Positive numeric milliseconds; fallback 8,000 ms for each research source fetch. |
| `NEXUS_RETRY_LIMIT` | Variable | API and owner Workflow | Default 2 retry attempts for the existing read-only research fetch path (not two total attempts). Preserve the source retry classification; do not use as permission to retry writes. |
| `NEXUS_CIRCUIT_FAILURE_THRESHOLD` | Variable | DO owner | Default 3 consecutive qualifying failures. Range 1–20; invalid values use default. |
| `NEXUS_CIRCUIT_COOLDOWN_MS` | Variable | DO owner | Default 30,000 ms. Range 1,000–900,000 ms (15 minutes); invalid values use default. |
| `NEXUS_MEMORY_CONTEXT_TOKEN_BUDGET` | Variable | DO owner | Default 600 tokens; valid range 32–600. Invalid values use default. |
| `NEXUS_INPUT_COST_PER_TOKEN` | Variable | API and owner / DO | Optional finite non-negative USD/token value based on the actual account/model's billing unit. No source default. Invalid/empty => no cost estimate for that call. |
| `NEXUS_OUTPUT_COST_PER_TOKEN` | Variable | API and owner / DO | Optional finite non-negative USD/token value; used with input rate to estimate/record usage. |
| `NEXUS_TASK_COST_BUDGET` | Variable | API and owner / DO | Optional finite non-negative USD ceiling for a task. Enforcement requires a calculable cost estimate (both input and output rates). |
| `NEXUS_GLOBAL_COST_BUDGET` | Variable | API and owner / DO | Optional finite non-negative USD ceiling for the budget window. Enforcement requires a calculable cost estimate (both rates). |
| `NEXUS_CHECKPOINT_HMAC_KEY_VERSION` | Variable | DO owner | Optional audit label, default `v1`, truncated to 32 characters in stored metadata. **Not a key-rotation mechanism.** |

Cost-control caveat: an unset cost rate or missing cost budget does not imply a zero-dollar cap. If cost protection is a production requirement, configure accurate model rates and both task/global ceilings before use, then validate a deterministic budget fixture. Token budgets remain independent.

## Safe configuration example

`config/nexus-phase6-vars.example.jsonc` contains only placeholders. It is not merged into the live Wrangler configs automatically. Replace values through a reviewed account-specific configuration procedure. Do not put secrets in this file.

The root config, selected Agent API config and owner config have no staging/prod env blocks. Use distinct Worker names and a distinct DO namespace in staging; do not point staging at the production owner namespace. Those staging configs are not supplied by this release and must be separately reviewed.
