# NEXUS Core 0.16.1 — Durable Agent Tasks

Core 0.16.1 contains the Core 0.16 durable workflow runtime and updates its hosted inference adapter to a currently listed Cloudflare Workers AI model. It uses Cloudflare Workflows for persisted multi-step execution and Gemma 4 26B A4B for planning and research synthesis.

## Current hosted model adapter

The adapter sends one schema-defined function called `nexus_emit_structured_result` and sets `tool_choice: required`. The model's returned arguments are treated only as structured data; NEXUS never executes that function. NEXUS rejects missing, multiple, unexpected or malformed tool calls, then applies its own plan/research validators. Phase 2 defaults `NEXUS_FAST_MODEL` and `NEXUS_PRIMARY_MODEL` to the known project model `@cf/google/gemma-4-26b-a4b-it`, while permitting account-verified overrides. Pricing is not hardcoded; optional per-token rates must be set from the account's applicable billing terms. This hosted model is a temporary external provider adapter, not the NEXUS native model, and it does not make the native model capable.

## What it can do

- Create a bounded plan, then wait for an explicit human decision for up to seven days.
- Research one to three user-supplied URLs on NEXUS's fixed HTTPS host allowlist, block redirects, retrieve supported text-based pages up to 80 KB each, and synthesize a source-linked brief.
- Persist workflow progress across browser closes and Worker requests through Cloudflare Workflows.
- Inspect status, pause, resume, cancel, and submit plan decisions through authenticated API routes.
- Show and manage saved task IDs from the Core PWA. The browser stores only task IDs, mode and timestamps. It does not store the access token.

## Important limits

This is not an unrestricted autonomous agent. It does not execute model-proposed plan steps, run arbitrary shell commands, edit files, send messages, publish content, make purchases, control a phone, or access a user's other accounts. Plan approval only records acceptance of a proposal. Research is read-only and limited to supplied URLs on the allowlist; every finding still needs human source review.

A single `NEXUS_ACCESS_TOKEN` protects this API. It is a private, single-owner deployment pattern, not a multi-user identity system. Treat the token like a password. Do not paste it into source files, screenshots, chats or the saved-task metadata. Task IDs are saved only in the current browser's local storage and are not synchronized between devices.

## Cloudflare deployment

The release uses two Worker configurations. Deploy the workflow Worker first, then the API Worker that binds to it.

From the project root, with a recent Wrangler 4.x installed and authenticated to the intended Cloudflare account:

```bash
npx wrangler deploy --config wrangler.agent-workflow.jsonc
npx wrangler secret put NEXUS_ACCESS_TOKEN --config wrangler.jsonc
npx wrangler deploy --config wrangler.jsonc
```

The workflow Worker requires the Workers AI binding named `AI`, Workflow binding `NEXUS_AGENT_WORKFLOW_SELF`, and SQLite Durable Object binding `NEXUS_CONTROL_PLANE`. The API Worker retains its `AI` binding, `NEXUS_ACCESS_TOKEN` secret and external binding to `NexusControlPlane` in script `nexus-agent-workflows`. Create a long random token (at least 24 characters; a password manager is recommended) and use the same secret value only in the API Worker and in the PWA connection form. Do not put the token in either Wrangler JSON file. Phase 2 deployment details and migration steps are in `NEXUS_CORE_0.29.0_PHASE2_DEPLOYMENT.md`.

The main Worker's `wrangler.jsonc` config binds to the workflow named `nexus-agent-tasks` in the separate script `nexus-agent-workflows`. `wrangler.agent-workflow.jsonc` declares the class `NexusAgentWorkflow`. Keep these names aligned if you rename either Worker.

Verify deployment by opening the PWA over HTTPS, entering the API Worker `workers.dev` address and private token under **Connect NEXUS AI**, then using **Check connection**. The health response must report `durableAgentTasksEnabled: true`. A successful health check proves configuration availability only; it does not prove that inference or a workflow run will succeed.

## PWA usage

1. Open **Home → Persistent Agent**.
2. Choose **Create a plan and wait for my approval** or **Research links I provide**.
3. Enter the objective. Research mode also requires one to three approved HTTPS source URLs, one per line.
4. Start the task. The page displays the Cloudflare task ID and current status.
5. Use **Refresh status** to retrieve the current state. No aggressive background polling is used.
6. For a plan, review the returned proposal and explicitly approve or reject it. Approval does not execute its steps.
7. For a research task, inspect the completed brief and open the source links to verify the claims before relying on or saving findings.

Closing the PWA does not cancel a workflow. Reopen it on the same device, select the saved task ID and refresh. If browser storage is cleared, the workflow still exists in Cloudflare until its retention period ends, but the app's local task list will no longer contain its ID.

## API routes

All routes except `GET /api/health` require `Authorization: Bearer <NEXUS_ACCESS_TOKEN>`.

- `POST /api/agent/tasks` — create a `plan` or `research` task.
- `GET /api/agent/tasks/{taskId}` — inspect status and completed output.
- `POST /api/agent/tasks/{planTaskId}/decision` — submit `approve` or `reject` and an optional reason.
- `POST /api/agent/tasks/{taskId}/pause` — pause a workflow instance.
- `POST /api/agent/tasks/{taskId}/resume` — resume a paused instance.
- `POST /api/agent/tasks/{taskId}/cancel` — terminate an instance; this is not reversible.

Task IDs have the form `p_<UUIDv4>` for plans and `r_<UUIDv4>` for research. API request bodies are size-limited and validated. Workflow output is withheld until the instance reaches the completed state. Internal platform errors are not returned to the browser.

## Retention, retries and cost controls

Each instance requests three days of retention after completion or error. Account-level retention limits still apply. Research source fetches are bounded read-only GET steps with one retry (at most two attempts). Model inference steps use zero retries (one attempt) to avoid automatically repeating a potentially chargeable call. Cloudflare Workflows interprets the retry `limit` as the number of retries after the initial attempt. The plan's human-review wait lasts seven days; if it times out, Cloudflare marks the workflow as errored. The workflow does not reinterpret every wait failure as a normal timeout.

Workers AI usage and Cloudflare Workflow usage depend on the account, model and current provider pricing/limits. This project does not assume free or unlimited execution. Start with short objectives and one source URL. Check account usage before sustained runs.

## Local verification

```bash
npm run check:full
```

This validates source syntax, regenerates the PWA/Worker bundles, runs the JavaScript regression suite and runs the Python model/data/evaluation suites. It does not deploy to Cloudflare. A live deployment test still requires the owner's Cloudflare account, a configured AI binding and a private access token.


## Phase 1 API origin allowlist

Set the non-secret Worker variable `NEXUS_ALLOWED_ORIGINS` on the API Worker to the exact deployed NEXUS Pages origin (for example `https://your-project.pages.dev`, without a path or trailing slash). Comma-separate any additional exact HTTPS origins. Do not use `*`. Requests from unlisted or `null` browser origins are rejected. Keep `NEXUS_ACCESS_TOKEN` in Secrets, separate from this variable.
