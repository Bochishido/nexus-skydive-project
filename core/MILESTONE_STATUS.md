# NEXUS Core 0.27.0 — Major milestone acceptance

## Completed software milestones

- **Core application / PWA:** integrated mobile-first workspace, five primary destinations, Studio sections and HTTPS PWA packaging.
- **Memory and workspace recovery:** local reviewed memory, portable backup and recovery foundations integrated. Physical-origin persistence acceptance remains device-specific.
- **Task Lab:** fixed local preparation workflow with checkpoints, explicit step approval, verification and user-controlled Ask handoff.
- **Simulation Lab:** deterministic grid-world environment and scripted policy comparison. These are programmed baselines, not a learned agent.
- **Project Vault:** 500,000,000-byte software ceiling, files/folders/ZIP import, bounded OPFS streaming, ZIP safety checks, CRC/SHA verification, resume/repair, duplicate reuse, cross-tab locking where supported and a device diagnostic.
- **Project content retrieval:** optional local text/code index (2,000 files, 1 MiB/file, 32 MiB total indexed text), Unicode-aware tokenization, code-identifier splitting, BM25-style lexical ranking, phrase/path boosts and line-level source references. Search is not semantic/vector retrieval.
- **Verified Project → Task Lab → Ask:** up to five selected excerpt snapshots; source path/line/digest metadata; revalidation of index generation, canonical excerpt, indexed text and actual OPFS bytes; explicit user handoff and a 2,000-character Ask context budget.
- **Agent Runtime:** bounded plans, dependencies, permissions, budgets, exact-step approvals, pause/resume, cancellation, checkpoint validation and interruption handling.
- **Agent Workspace — Core 0.27:** real, browser-local execution of four registered Project Vault tools: `project-list`, `project-search`, `project-read`, and `project-save-draft`. Results and run transitions are checkpointed in local IndexedDB. Interrupted operations are marked for review and never auto-retried.
- **Safe local write:** the only write tool creates a new Markdown file beneath `NEXUS_Artifacts/`. It requires an exact user approval, never overwrites/deletes source files, verifies committed OPFS bytes by SHA-256 and records result evidence.
- **Cloudflare AI adapter:** source implementation and Worker tests exist. Actual deployment/inference against the user's account remains unverified.
- **Native model:** educational from-scratch model and training/evaluation pipeline exist. It remains experimental and is not a useful native conversational assistant.

## Core 0.27.0 automated acceptance

- `npm test`: **331/331 JavaScript tests passed** (includes the 75 Project Vault tests and all Agent Runtime/tool/store/UI integration tests; do not count focused suites again).
- `npm run test:native-model`: **79/79 Python tests passed**.
- `npm run test:native-v019`: **46/46 Python tests passed**.
- Distinct automated tests: **456 passed**.
- Python compileall, Worker syntax checks, application build, PWA generation and five-viewport Chromium smoke passed.
- Agent integration tests run a registered project search through the Agent Runtime, persist/reload the checkpoint, and run a separate create-only draft workflow that makes no Vault change before exact approval.
- Clean-source acceptance completed from the exact final `SOURCE_AND_TESTS.zip`: rebuilt app/Worker matched, all three suites passed, PWA tree and ZIP integrity verified; see `QA_REPORT.md`.

## Not complete / external acceptance still required

- HONOR Android HTTPS-origin OPFS test at 32/128/480 MB; persistence after Chrome restart; same-origin app update; device quota/thermal behavior.
- Live Cloudflare Worker deployment, real Gemma inference, real usage/latency/cost acceptance.
- Server-side durable agent queue and production background execution.
- Model-directed plans that dynamically select tools; current Agent Workspace runs a small, explicitly bounded local tool set.
- External service integrations and any external side effect beyond the local create-only draft.
- Useful, independently trained Burmese/English native assistant.
- Semantic/vector retrieval; PDF/DOCX/image/audio/video parsing and multimodal reasoning.
- Signed native Android APK and independent capability comparison with frontier assistants.

A milestone is complete only when its implementation, tests and acceptance evidence exist. UI labels, roadmaps and synthetic storage tests are not proof of real-world capability. Do not report the overall NEXUS project as 100% complete.


## Phase 10 — NEXUS Skydive integration (local working-tree extension)

The exact Core 0.33.2 Phase 6.2 qualification archive has been recovered and locally verified at 3,493,622 bytes with SHA-256 `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`. Its pristine baseline was reproduced at 642/642. The Phase 10 integration adds a strict computer-use tool registry, authenticated task bootstrap/cancel routes and Core control-plane binding for signed task scope, proposal, policy, HMAC approval, dispatch start, idempotency, audit and durable checkpoint commits. Post-integration suites pass 645/645 across the root Worker, Agent Workflow, native-model and native-v0.19 suites. See `PHASE10_CORE_SKYDIVE_INTEGRATION.md` and the companion `../skydive/QA_REPORT.md`.

This is a local working-tree extension, not a new Core release. The original archive did not contain the complete historical Core Git commit graph; the local engineering history is reconstructed from pristine source snapshots. A private canonical GitHub repository has not been created, and no source was published to the public archive-holder repository or the unrelated `karen-source` repository.