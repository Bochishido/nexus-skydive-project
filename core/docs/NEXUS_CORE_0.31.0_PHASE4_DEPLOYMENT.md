# NEXUS Core 0.31.0 — Phase 4 deployment guide

## Deployment scope

Phase 4 adds controlled-tool, artifact, event and recovery endpoints to the existing Agent Workflow API Worker and extends the existing `NexusControlPlane` Durable Object class. It does not add a D1 database, a new Durable Object namespace, a new binding, or a new migration.

Existing topology is retained:

- Durable Object owner Worker: `nexus-agent-workflows`
- Durable Object class: `NexusControlPlane`
- Shared binding: `NEXUS_CONTROL_PLANE`
- Existing migration: `nexus-control-plane-v1`
- Agent API Worker: deploy using `integrations/agent-workflow-0.16.1/wrangler.jsonc`, with the external `script_name: "nexus-agent-workflows"` binding.

The repository's root `wrangler.jsonc` and Agent API config use the same Worker name (`nexus-core-04-api`). Choose the configured integration API entrypoint for this release; do not deploy both configs over one another.

## Secrets and configuration

Retain the existing secrets on the Worker(s) that need them:

- `NEXUS_ACCESS_TOKEN`: bearer authentication, single principal only.
- `NEXUS_CHECKPOINT_HMAC_SECRET`: stable HMAC key of at least 32 UTF-8 bytes, used for approvals, events and artifact integrity.
- `NEXUS_ALLOWED_ORIGINS`: exact allowed browser origins on the Agent API Worker.

No Phase 4 secret is added. Do not expose any of these values to the browser bundle.

## Deployment order

1. Apply the consolidated Phase 4 patch to the verified 0.30.0 Phase 3 checkout.
2. Run `npm run check:full` from the root and `npm run check` from `integrations/agent-workflow-0.16.1`.
3. Configure the existing `NEXUS_CONTROL_PLANE` owner binding and migration from the Phase 3 config if this environment has not deployed them yet.
4. Deploy the Durable Object owner Worker using `integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc` first.
5. Configure the secrets and exact origin allowlist.
6. Deploy the Agent API Worker using `integrations/agent-workflow-0.16.1/wrangler.jsonc`.
7. Use an authenticated browser session to verify: create/list an artifact; create and version it; create a task; propose a read-only tool; approve a draft write explicitly; inspect the HMAC event trace; then test expired-lease recovery using a disposable test task/project.

Example commands (from the repository root):

```bash
npx wrangler deploy --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler secret put NEXUS_ACCESS_TOKEN --config integrations/agent-workflow-0.16.1/wrangler.jsonc
npx wrangler secret put NEXUS_CHECKPOINT_HMAC_SECRET --config integrations/agent-workflow-0.16.1/wrangler.agent-workflow.jsonc
npx wrangler secret put NEXUS_CHECKPOINT_HMAC_SECRET --config integrations/agent-workflow-0.16.1/wrangler.jsonc
npx wrangler deploy --config integrations/agent-workflow-0.16.1/wrangler.jsonc
```

Set `NEXUS_ALLOWED_ORIGINS` using the existing environment configuration mechanism for the Agent API Worker; it is an exact-origin allowlist, not a wildcard. Set `NEXUS_ACCESS_TOKEN` on the API Worker as required by the existing Phase 3 authentication layer.

## Tool execution and recovery model

The model can only propose registered tools. The Worker validates proposals and persists them; no model response invokes an executor. Browser Project Vault tools continue to execute in the browser that owns the user's OPFS/IndexedDB data. The Project Vault IndexedDB schema upgrades from version 2 to version 3 by adding the `agentDraftIntents` store; existing project/file/search-doc stores are retained. Each create-only draft records its operation ID, path, expected size, SHA-256 digest and creation time before the OPFS write begins. The user must explicitly approve `project-save-draft` from the UI; the server creates a short-lived single-use HMAC approval before execution.

If the browser disappears during an operation, the server exposes expired/uncertain leases through `GET /api/tools/recoverable`. A read-only operation may be repeated and independently validated. A draft write is never repeated automatically: the browser checks the expected path and SHA-256 digest against both any indexed file metadata and the pre-write `agentDraftIntents` record. If a browser crash occurred after the OPFS file closed but before its IndexedDB file manifest was saved, recovery reconstructs the manifest and project counters from the verified intent and bytes, then reconciles the existing operation. If readback cannot confirm the result, the operation remains `RECOVERY_REQUIRED` for manual resolution.

## Security and compatibility notes

- Single-principal authentication (`primary`) remains in effect; no multi-user authorization is provided.
- The HMAC key must remain stable. Rotating it invalidates verification of previously signed records unless an explicit key-version/rotation procedure is introduced.
- Artifacts are stored in the existing SQLite Durable Object and versioned append-only. No new external storage service is used.
- HTML previews are static, sanitized, deny-by-default CSP documents in an iframe with an empty sandbox attribute. Interactive HTML is not supported.
- Project Vault file bytes remain browser-local. Bounded tool arguments/results and audit metadata cross the authenticated API.
- Local automated tests use the repository's SQLite harness. They do not constitute a production Cloudflare deployment test or a physical Android/browser OPFS acceptance test.
