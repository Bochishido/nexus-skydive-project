# NEXUS Core 0.33.2 — Phase 6.2 qualification candidate

**Release decision: NOT VERIFIED for staging or production.** This separately versioned 0.33.2 candidate continues the 0.33.1 audit-patched source. Independent Phase 6.2 review found and corrected three HIGH-severity Tool Gateway and recovery-state defects, then added a forced SQLite-abort rollback regression. No Cloudflare staging or production deployment has been performed. Local tests do not establish production readiness.

Phase 6.2 freezes the Phase 1–5 architecture. Changes are limited to recovery-state gating, atomic Tool Gateway/durable-operation commit coordination, reserved `tool:` namespace protection, browser recovery sequencing, and regression coverage. No new Durable Object class, binding, namespace, or migration is introduced. The internal Durable Object schema marker intentionally remains `0.32.0`, because no persistent schema migration was made. The root package version is `0.33.2` (audit-corrected qualification candidate); the separately versioned Agent Workflow package remains `0.16.1`.

## Phase 6.2 independent audit

- [Phase 6.2 independent audit](docs/NEXUS_CORE_0.33.2_PHASE6.2_INDEPENDENT_AUDIT.md)
- [Phase 6.2 staging qualification plan](docs/NEXUS_CORE_0.33.2_STAGING_QUALIFICATION_PLAN.md)
- [0.33.1 Phase 6.1 patch record](docs/NEXUS_CORE_0.33.1_PHASE6.1_AUDIT_PATCH.md)
- [0.33.1 independent audit](docs/NEXUS_CORE_0.33.1_INDEPENDENT_AUDIT.md)

## Phase 6 operator documents (configuration baseline from 0.33.0)

- [Acceptance report](docs/NEXUS_CORE_0.33.0_PHASE6_ACCEPTANCE.md)
- [Environment and binding reference](docs/NEXUS_CORE_0.33.0_ENVIRONMENT_REFERENCE.md)
- [Cloudflare deployment runbook](docs/NEXUS_CORE_0.33.0_DEPLOYMENT_RUNBOOK.md)
- [Rollback and incident runbook](docs/NEXUS_CORE_0.33.0_ROLLBACK_INCIDENT_RUNBOOK.md)
- [Release notes](docs/NEXUS_CORE_0.33.0_RELEASE_NOTES.md)
- [Nonfunctional variable example](config/nexus-phase6-vars.example.jsonc)

## Phase 6 local verification commands

```bash
npm run check
OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 python -m unittest discover -s native_model/tests -v
OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 python -m unittest discover -s native_model/tests_v019 -v
npm --prefix integrations/agent-workflow-0.16.1 run check
npm run test:phase6
```

`npm run check:full` was executed successfully on the 0.33.2 qualification candidate. It exits 0 after the root JavaScript and both Python suites complete. The Agent Workflow integration is a separate package and is verified with `npm --prefix integrations/agent-workflow-0.16.1 run check`.

Run `scripts/verify-live-deployment.mjs` only after a separately approved deployment. It requires `NEXUS_ACCESS_TOKEN` in the environment and `--api-url`; `--origin` enables CORS checks. It does not trigger emergency stop, memory writes, or a valid model task. Live idempotency and isolated-memory tests remain skipped/not configured because no safe isolated production endpoint exists.

## Phase 6.2 local result (2026-12-15)

- Root `npm run check:full`: 359/359 JavaScript, 79/79 native-model, 46/46 v0.19 tests; exit 0.
- Agent Workflow `npm run check`: 158/158 tests; exit 0.
- Combined distinct local automated tests: 642. The 18 focused Phase 6 acceptance tests are included within the 158 Agent Workflow tests.
- `node --check` coverage and repeat-build hashes are recorded in the Phase 6.2 audit.
- Chromium browser qualification is blocked because installed Chromium 144 does not render even `about:blank` in this runtime.
- No Wrangler CLI is installed, no isolated staging environment is configured, and no staging or production deployment was performed.
- Release status: **NOT VERIFIED** for staging or production.

---

## Historical source documentation retained from the 0.32.0 baseline

# NEXUS Core 0.32.0 — Phase 5 continuation

Phase 5 adds a bounded, deterministic self-healing controller to the Agent Workflow plan-generation and research-synthesis stages. It classifies failures, proposes strict versioned repairs, enforces server-side repair/iteration/tool-call/workflow-step counters, independently validates structured results, and persists each important transition in the existing SQLite Durable Object with an HMAC-chained history and worker fencing. The model cannot change policy, budgets, state transitions, authorization or task success.

The Phase 1–4 safeguards remain the execution boundary: Phase 4's Controlled Tool Gateway, exact single-use HMAC approvals, durable operation journal, artifact integrity and transparency are retained. The Agent Workflow still **does not execute model-proposed Project Vault operations**: proposals remain for human review. The current automatic repair path corrects non-side-effecting plan/research model outputs; it is not yet a general-purpose automatic read-tool runner. State-changing operations are not automatically retried or repaired, and uncertain writes require explicit reconciliation.

The self-healing state, lease, counters and signed history are stored in the existing `NEXUS_CONTROL_PLANE` / `NexusControlPlane` SQLite Durable Object. No new Durable Object binding, D1 database or namespace is introduced. The configured HMAC key remains a single stable secret; `NEXUS_CHECKPOINT_HMAC_KEY_VERSION` labels the key version but does not implement key rotation.

Local Node/SQLite-harness tests do not prove Cloudflare production behavior, live inference, real multi-worker platform scheduling, browser OPFS/IndexedDB behavior or physical-device acceptance. This archive is a verified local release candidate; production deployment and acceptance remain separate. See `docs/NEXUS_CORE_0.32.0_PHASE5_ENGINEERING.md` and the Phase 4 deployment guide for the detailed boundaries.

---

# NEXUS Core 0.27.0

NEXUS is a mobile-first AI research workspace for Ask, source research, experiments, Task Lab, Simulation Lab, local Memory, project files and native-model research. Core 0.27 builds on the user-supplied, checksum-verified Core 0.23.0 application source and preserves the integrated 500 MB Project Vault.

This release adds a **local Agent Workspace**: four registered tools can list, search and read verified local project content, or create a new Markdown review draft after exact user approval. Execution checkpoints are kept in the browser's IndexedDB. Interrupted operations are shown for review and never automatically retried.

## One Pack setup

Download `NEXUS_Core_0.27.0_One_Pack.zip` and extract it once. For normal use, deploy `APP_UPLOAD.zip` from the same Cloudflare Pages project you already use, and read `START_HERE.md`. The `SERVER/` folder is optional for hosted AI. `DEVELOPMENT/` contains the source and full QA material.

## Project Vault and retrieval

- 500,000,000 bytes (500 MB decimal) per selected import and per expanded/stored payload, subject to the actual browser quota.
- Supports files, multiple files, browser-selected folders where supported, and ZIP archives. ZIP can be extracted or retained intact.
- Streams data to OPFS in bounded chunks; validates ZIP32 paths/sizes/CRC, verifies committed file bytes, and supports pause/resume and same-size corruption repair.
- The optional local text/code index is bounded to 2,000 files, 1 MiB per file and 32 MiB total indexed text.
- Search uses Unicode-aware tokenization, programming-identifier splitting and BM25-style lexical ranking with phrase/path boosts. It is not semantic/vector search.
- Chosen selected project excerpts carry source path, line range and digest. Before transfer to Ask or Task Lab, the source is revalidated against current OPFS bytes and treated as untrusted content. This is verified local project retrieval, not semantic search.

## Local Agent Workspace

Open Studio → Agent workspace from the deployed HTTPS app. It offers four registered tools:

1. List local projects.
2. Search a ready local project index.
3. Read a supported UTF-8 text/code file (maximum 12 KB) after SHA-256 verification.
4. Create a new Markdown draft inside `NEXUS_Artifacts/` after you review the exact path and content and approve it.

Agent actions remain disabled until browser IndexedDB checkpoint storage is ready. This is expected when opening an HTML file from a file manager or from an opaque preview origin; use the deployed HTTPS NEXUS address. Agent history is local to that browser origin, bounded to 30 runs and not encrypted or synced. The workspace cannot run shell commands, execute imported code, control the phone, delete or overwrite source files, use arbitrary external tools, or continue in the background.

## Hosted AI and native model

The Cloudflare Worker adapter is optional and configured for Gemma 4 26B A4B. It requires a separately deployed Worker, an AI binding and private server-side token. Actual deployment and live inference are not verified by this source release. The native NEXUS model is an experimental from-scratch research baseline, not yet a capable assistant and not integrated into Ask as a useful native conversational model.

## Honest status

Core 0.27.0 passes 331 JavaScript tests, 79 historical Python tests and 46 native v0.19 tests. Synthetic 480 MB storage tests are not a physical device write. Real HONOR HTTPS-origin OPFS/IndexedDB acceptance, live provider inference, production durable agent execution and frontier-level native-model capability remain unfinished. See `DEVELOPMENT/QA_REPORT.md` and `DEVELOPMENT/MILESTONE_STATUS.md`.
