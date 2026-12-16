# NEXUS Core 0.29.0 — Phase 2 deployment and operations

Phase 2 adds a shared SQLite Durable Object control plane for both the direct API routes and durable Agent Workflows. The authenticated API remains single-principal: `NEXUS_ACCESS_TOKEN` represents the one owner account. This release does not implement multi-user JWT identity.

## Deployment topology

Deploy the Workflow Worker first. It owns the `NexusControlPlane` Durable Object class and creates the SQLite namespace through migration `nexus-control-plane-v1`. The API Worker binds to that same namespace through `script_name: "nexus-agent-workflows"`.

From the repository root:

```bash
# 1. Provision the owner Worker and apply its SQLite Durable Object migration.
npx wrangler deploy --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc

# 2. Store the private token on the API Worker (never put it in Wrangler JSON).
npx wrangler secret put NEXUS_ACCESS_TOKEN --config integrations/agent-workflow-0.16.1/wrangler.jsonc

# 3. Deploy the Agent Workflow API Worker, which binds to the owner Worker's DO namespace.
npx wrangler deploy --config integrations/agent-workflow-0.16.1/wrangler.jsonc
```

Before opening the API to clients, set these **non-secret variables** on both
`nexus-agent-workflows` and `nexus-core-04-api` in Cloudflare Dashboard → Workers & Pages →
Worker → Settings → Variables and Secrets (or add them under each Wrangler config's
`vars` object): `NEXUS_FAST_MODEL`, `NEXUS_PRIMARY_MODEL`, `NEXUS_TASK_TOKEN_BUDGET`,
`NEXUS_GLOBAL_TOKEN_BUDGET`, `NEXUS_BUDGET_WINDOW_MS`, `NEXUS_MAX_CONCURRENCY`,
`NEXUS_MAX_USER_CONCURRENCY`, `NEXUS_TASK_TIMEOUT_MS`, `NEXUS_TASK_LEASE_MS`,
`NEXUS_STEP_TIMEOUT_MS`, `NEXUS_RESEARCH_TIMEOUT_MS`, `NEXUS_RETRY_LIMIT`,
`NEXUS_CIRCUIT_FAILURE_THRESHOLD` and `NEXUS_CIRCUIT_COOLDOWN_MS`. Both model variables
may be left unset (they fall back to the same verified Gemma ID); only set a different
model after confirming it is available to the account. On the API Worker only, set
`NEXUS_ALLOWED_ORIGINS` to the exact HTTPS origin of the PWA. Cost settings are also
non-secret, optional variables and should only be set using the account's actual rates.

The repository-root `wrangler.jsonc` is an alternative configuration for the standalone root API Worker. Do not deploy both API configurations under the same Worker name `nexus-core-04-api`; choose one API entrypoint. The integration API config is the recommended one when Agent Workflow routes are required.

Do not deploy the API Worker before the owner Worker migration has completed. Cloudflare Durable Object migrations are applied by the owning Worker; the API-side `script_name` binding only references the already-created class namespace.

## Model routing

Both tiers default to the verified current project model ID `@cf/google/gemma-4-26b-a4b-it` when unset:

- `NEXUS_FAST_MODEL`: model ID for fast triage / inference diagnostics.
- `NEXUS_PRIMARY_MODEL`: model ID for planning and research synthesis.

The defaults intentionally point to the same known model. There is no assumed performance difference until the operator selects and verifies a separate model ID in their own Cloudflare account. Set the variables on the API Worker and the Workflow owner Worker so direct API requests and durable workflow steps use the same routing policy. Never set a model ID that has not been checked in the account's Workers AI model catalogue.

## Budgets, concurrency and deadlines

All values below are optional Worker variables. The listed values are runtime defaults, not promises about Cloudflare account quotas.

| Variable | Default | Meaning |
|---|---:|---|
| `NEXUS_TASK_TOKEN_BUDGET` | `12000` | Maximum accounted tokens per task |
| `NEXUS_GLOBAL_TOKEN_BUDGET` | `100000` | Aggregate tokens in the budget window |
| `NEXUS_BUDGET_WINDOW_MS` | `86400000` | Global token/cost window (24 hours) |
| `NEXUS_MAX_CONCURRENCY` | `2` | Global active-task limit |
| `NEXUS_MAX_USER_CONCURRENCY` | `2` | Single-principal active-task limit |
| `NEXUS_TASK_TIMEOUT_MS` | `600000` | Task deadline (10 minutes) |
| `NEXUS_TASK_LEASE_MS` | `1800000` | Running-task lease (30 minutes) |
| `NEXUS_STEP_TIMEOUT_MS` | `120000` | Model step timeout (2 minutes) |
| `NEXUS_RESEARCH_TIMEOUT_MS` | `8000` | Per-source fetch timeout |
| `NEXUS_RETRY_LIMIT` | `2` | Research fetch retries after the first attempt; maximum five |
| `NEXUS_CIRCUIT_FAILURE_THRESHOLD` | `3` | Consecutive transient failures before opening a circuit |
| `NEXUS_CIRCUIT_COOLDOWN_MS` | `30000` | Circuit open cooldown (30 seconds) |

Optional cost enforcement is disabled unless both the relevant input and output rates and a budget limit are configured:

- `NEXUS_INPUT_COST_PER_TOKEN`: USD per input token.
- `NEXUS_OUTPUT_COST_PER_TOKEN`: USD per output token.
- `NEXUS_TASK_COST_BUDGET`: maximum estimated/recorded USD cost per task.
- `NEXUS_GLOBAL_COST_BUDGET`: maximum estimated/recorded USD cost in the budget window.

Do not copy public price examples into these settings. Set rates from the actual billing terms applicable to the account and model. The control plane records provider-reported token usage where available and uses the preflight reservation estimate when usage is absent. If actual usage exceeds a reservation, it is still recorded and subsequent model reservations are blocked when the applicable budget has been exceeded.

Set the same budget, concurrency, deadline and breaker values on both the Workflow owner Worker and API Worker. The API supplies per-call rate/budget values to the control plane; the owner Worker also retains default settings for control-plane enforcement and operation.

## Required existing settings

On the API Worker:

- Secret `NEXUS_ACCESS_TOKEN`, at least 24 characters.
- Variable `NEXUS_ALLOWED_ORIGINS`, the exact HTTPS origin(s) of the deployed PWA, comma-separated; no wildcard.
- Workers AI binding `AI`.
- Durable Object binding `NEXUS_CONTROL_PLANE` pointing to class `NexusControlPlane` in script `nexus-agent-workflows`.

On the Workflow owner Worker:

- Workers AI binding `AI`.
- Workflow binding `NEXUS_AGENT_WORKFLOW_SELF` for class `NexusAgentWorkflow`.
- SQLite Durable Object binding `NEXUS_CONTROL_PLANE` for class `NexusControlPlane`.
- Migration `nexus-control-plane-v1` with `new_sqlite_classes: ["NexusControlPlane"]`.

`NEXUS_ACCESS_TOKEN` remains a secret on the API Worker. The control plane uses one fixed internal principal for this release; it does not accept a user ID supplied by the caller.

## Operations

The authenticated `POST /api/control/emergency-stop` route accepts `{ "enabled": true }` to reject new task registrations and broadcast cancellation to active task executions. Send `{ "enabled": false }` to resume registrations. This is an operational kill switch, not an authentication bypass. On the integration API Worker, `GET /api/control/status` reports the current emergency-stop and budget state.

Agent task creation accepts an optional `Idempotency-Key` header containing 8–128 letters, digits, periods, underscores, colons or hyphens. Reusing the same key with the same normalized payload recovers the original task within the three-day retention window. Reusing the key with a different payload returns HTTP 409. Without the header, the existing deterministic Phase 1 HMAC task-ID behavior remains in place.

Transient research fetch failures (network errors, HTTP 429 and HTTP 5xx) are retried with exponential backoff and jitter; HTTP `Retry-After` takes precedence. Authentication and other validation/client errors are not retried. Model calls are not automatically retried to avoid duplicating billable inference. Both model and fetch paths use circuit breakers. Cancellation signals are passed to research fetches, which abort the underlying HTTP request. For Workers AI, NEXUS stops awaiting the inference and prevents later steps after cancellation; the native `env.AI.run()` binding currently documents `rejectIfBusy` and gateway options, but does not document `AbortSignal`. Therefore an already-submitted provider inference may continue and may still be billed after NEXUS cancels the task. Do not treat the local adapter cancellation test as proof of upstream provider cancellation.

## Verification limits

Local Node tests verify the class against SQLite and simulate Workflow/Workers AI bindings. They do not apply a Cloudflare account migration or prove live provider cancellation in production. The Cloudflare Workers AI binding documentation does not list an AbortSignal option for `env.AI.run()`; task cancellation can therefore terminate NEXUS orchestration but may not cancel an inference already submitted to Cloudflare. After deployment, confirm the `nexus-control-plane-v1` migration completed, verify both Workers bind to the same namespace, then perform controlled plan/research and cancellation tests. Workers AI usage and account costs are billed according to the configured account and selected models.
