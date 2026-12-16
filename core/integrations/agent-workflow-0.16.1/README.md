# NEXUS Core 0.16.1 Agent Workflow + Provider Adapter Kit

This integration package is preserved at its own version `0.16.1` and is used by NEXUS Core `0.33.2`. For the consolidated Phase 6 release status, deployment order, environment assignments and rollback procedures, see the repository-root `docs/NEXUS_CORE_0.33.2_*` runbooks.

This kit contains the current Cloudflare Workers AI adapter, durable Workflow runtime, API Worker integration, workflow Worker entrypoint, Wrangler configs, current deployment guide and focused regression tests.

## Requirements

- Node.js 20+ for local tests and build.
- A Cloudflare account with Workers, Workers AI and Workflows enabled for deployment.
- A private `NEXUS_ACCESS_TOKEN` secret (at least 24 characters).
- The default model ID `@cf/google/gemma-4-26b-a4b-it` must be available to the account and within its usage/billing limits. Optional `NEXUS_FAST_MODEL` and `NEXUS_PRIMARY_MODEL` variables can override the two routing tiers.

## Integration warning

The `worker/index.js` in this kit is the complete API Worker source for this release, not a small snippet. Back up the existing Worker before replacing it. Keep `src/adapters/cloudflare-workers-ai.mjs`, `src/research/engine.mjs`, and `src/runtime/agent-task-workflow.mjs` at their respective source paths. The dashboard bundle is generated; prefer building it from source with `npm run build:dashboard` rather than editing it manually.

## Required browser-origin allowlist for the API Worker

The Agent Workflow API now fails closed for requests carrying an unlisted browser `Origin`. Configure the non-secret Worker variable `NEXUS_ALLOWED_ORIGINS` on the **API Worker** (the `nexus-core-04-api` deployment) before using it from the NEXUS web app.

- Value: the exact HTTPS origin of the deployed NEXUS Pages site, e.g. `https://your-project.pages.dev` or your exact custom domain origin.
- Do not include a path or trailing slash.
- Multiple exact origins may be comma-separated.
- `http://localhost` and `http://127.0.0.1` are accepted for local development only.
- Do not use `*`; unconfigured or `null` browser origins are rejected with `ORIGIN_NOT_ALLOWED`.

This is a Worker variable, not a secret and not a new Cloudflare binding. Keep `NEXUS_ACCESS_TOKEN` as a separate Worker secret.

## Idempotency behaviour

Task creation derives a deterministic HMAC-SHA-256 workflow ID from the validated, normalized task payload, scoped by the API access token. Cloudflare Workflow instance-ID uniqueness provides the atomic duplicate guard; duplicate requests recover the existing instance instead of spawning a second Workflow. The ID is retained for the configured **three-day** success/error retention window. Identical normalized requests from the same token are therefore treated as one task during that window. Token rotation changes the idempotency namespace; avoid rotating the access token during an in-flight task retry window.

No KV, D1 or Durable Object binding is required for this bounded three-day design. If longer retention, independent user identities or intentional duplicate runs with exactly identical payloads are required, add a dedicated durable idempotency store as a separately reviewed phase.

## Deployment order

Phase 2 adds the shared SQLite-backed `NexusControlPlane` Durable Object, fault-tolerance controls, usage budgets, configurable model routing and emergency stop. Phase 3 extends that same SQLite namespace with signed task checkpoints, resumable operation records, persistent server memory and grounded citations; no D1 binding is added. Deploy the Workflow owner Worker first, then the API Worker that references its namespace. Follow `docs/NEXUS_CORE_0.30.0_PHASE3_DEPLOYMENT.md` for Phase 3 secrets, storage policy, memory API, citation rules and deploy steps, and retain `docs/NEXUS_CORE_0.29.0_PHASE2_DEPLOYMENT.md` for Phase 2 settings. The older Phase 1 overview remains in `docs/NEXUS_CORE_0.16_DURABLE_AGENT_GUIDE.md`. A configured health endpoint does not prove live inference.

## NEXUS Core 0.32.0 — bounded self-healing

The Phase 5 controller is integrated into the plan-generation and research-synthesis stages. The Durable Object owns the state machine, repair/iteration/tool/workflow counters, lease fencing, cancellation/emergency-stop checks, durable checkpoints and HMAC-chained history. Model calls remain routed through the Phase 2 budget/circuit-breaker path. Structured outputs are checked again by an independent deterministic validator before task success is recorded.

Automatic correction is limited to non-side-effecting structured model outputs. Tool proposals continue to be persisted for human review; this Agent Workflow does not automatically execute Project Vault reads or writes. Every state-changing operation remains subject to the Phase 4 Gateway and a fresh exact single-use approval. Uncertain writes are never retried automatically. There is no child-task delegation implementation in this baseline.

The Phase 5 Durable Object extension uses the existing `NEXUS_CONTROL_PLANE` binding and migration lineage. Keep `NEXUS_CHECKPOINT_HMAC_SECRET` stable. The `NEXUS_CHECKPOINT_HMAC_KEY_VERSION` variable labels records only; multi-key rotation is not implemented. Run the full root and integration checks before deployment. Local SQLite tests do not prove Cloudflare production behavior.

## Validation

```bash
npm run check:full
```

The tests use deterministic mocked Workers AI and Workflow responses. They do not replace a live deployment and inference check.
