# NEXUS Core module instructions

- This directory contains the recovered NEXUS Core 0.33.2 source integrated into the Skydive monorepo. Preserve the archive SHA-256, provenance records, migration notes, and version identity.
- Inspect Core's package scripts, architecture, tests, Worker entrypoints, Durable Object/storage boundaries, and Agent Workflow integration before changing behavior.
- Keep cloud/control-plane behavior separate from Android local authority. Core plans or provider outputs must never become executable phone actions without Skydive's local allowlist and explicit approval.
- Never copy credentials, HMAC secrets, Worker secrets, API keys, private tokens, production data, or deployment configuration into source, tests, logs, APKs, artifacts, or public evidence.
- For Core changes, run `npm --prefix core run check`, `npm --prefix core/integrations/agent-workflow-0.16.1 run check`, and the relevant Skydive integration suite (`npm run check:integration:api` from the monorepo root). Run the full root CI before claiming qualification.
- Record the exact Core source SHA, test command, counts, and workflow run. Keep production/deployment status separate from local test status.
