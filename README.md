# NEXUS Skydive Project

**NEXUS Skydive Project** is the private monorepo for NEXUS Core 0.33.2 and its integrated computer-use system, NEXUS Skydive 0.1.0-alpha.12.

> **Release status:** alpha prototype. Phase 10 weighted completion: **54/100**. This is not production-ready.

## Repository layout

- `core/` — recovered NEXUS Core 0.33.2 source, plus documented Phase 10 integration changes.
- `skydive/` — computer-use gateway, browser and desktop drivers, durable state/RPC, Core bridge, tests.
- `docs/` — project architecture, repository layout and operator guidance.
- `qa/evidence/` — raw logs for baseline, regression, integration, desktop and packaging runs.
- `provenance/upstream/` — original source archives and SHA-256 sidecars.
- `release/0.1.0-alpha.12/` — release manifest, QA report, completion register and npm package.
- `.github/workflows/` — source-import and CI workflows.

## Quick start

Requirements: Node.js 22.13 or later. Python and platform-specific dependencies are required for the native-model and Linux/X11 suites.

From the repository root:

```bash
npm run check:skydive
npm run check:strict
npm run check:durable
npm run check:desktop
npm run check:desktop:durable
npm run check:integration
npm run check:core
npm run check:agent-workflow
npm run check:native-model
npm run check:native-v019
```

The Core/Skydive integration tests instantiate the actual Core Worker/control-plane harness. X11 tests are local virtual-display tests. They are not Android physical-device or production-cloud acceptance.

## Phase 10 verified checkpoint

- Original Core 0.33.2 ZIP: **3,493,622 bytes**.
- Original Core SHA-256: `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`.
- Pristine Core baseline: **642/642**.
- Post-integration Core tests: **645/645** (root 360, Agent Workflow 160, native model 79, native v0.19 46).
- Skydive: normal 115/115; strict 115/115; durable 32/32; X11 4/4; durable X11 1/1; Core integration 5/5.
- OS network-isolation acceptance: 2/2.
- Weighted completion register: **54/100**.

Some fresh-extraction combined test invocations stalled because of runner/process lifecycle behavior without an assertion failure. Those are explicitly recorded as inconclusive in the QA evidence and must not be reported as passes.

## Security and release boundaries

Core remains the authoritative policy, approval, task, audit, idempotency and checkpoint system. Skydive must not create a parallel authorization authority. Uncertain computer-use actions must not be automatically replayed after recovery.

The project is not production-ready. Browser navigation E2E, Android APK/accessibility service, multimodal model-backed execution, independent production security review, production key custody and deployment/rollback acceptance remain open.

## Provenance and history

The Core ZIP's byte length and SHA-256 are checked by the source-import workflow before extraction. The local source history was reconstructed from pristine source snapshots and Phase 10 commits; it is not the original upstream Core commit graph. See `provenance/`, `docs/`, and the release QA records for details.
