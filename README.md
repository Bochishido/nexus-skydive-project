# NEXUS Skydive Project

**NEXUS Skydive Project** is the primary NEXUS project and canonical public monorepo. Skydive is the primary product and top-level project identity; NEXUS Core is its execution, policy, approval, audit and persistence foundation.

**Current integration target:** NEXUS Core 0.33.2 + NEXUS Skydive 0.1.0-alpha.12.

> **Release status:** alpha prototype. Phase 10 weighted completion: **68/100**. This is not production-ready.

## Project composition

- **`skydive/` — Primary project.** Computer-use gateway, browser and desktop drivers, durable execution/RPC, authenticated device transport, Core bridge, tests and package manifests.
- **`core/` — NEXUS Core.** Recovered Core 0.33.2 source, Core's controlled-tool gateway, Worker/control-plane integration and Agent Workflow 0.16.1.
- **`docs/` —** Architecture, repository layout and operator guidance.
- **`qa/evidence/` —** Raw baseline, regression, integration, desktop and packaging logs.
- **`provenance/upstream/` —** Original Core/Skydive source archives and checksum sidecars.
- **`provenance/project-singularity/` —** Migration record and preserved design material from the legacy NEXUS Project Singularity archive repository.
- **`release/0.1.0-alpha.12/` —** Release manifest, QA report, completion register and npm package.
- **`.github/workflows/` —** Source-import and CI workflows.

The former [NEXUS Project Singularity archive repository](https://github.com/Bochishido/NEXUS-project-singularity-) is retained as a legacy source archive and provenance location. Its Core 0.33.2 source has been integrated under `core/` here. Its history and remaining upstream archive references are recorded in `provenance/project-singularity/`. This repository—**NEXUS Skydive Project**—is the primary repository going forward.

## Quick start

Requirements: Node.js 22.13 or later. Python and platform-specific dependencies are required for native-model and Linux/X11 suites.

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
- Weighted completion register: **68/100**.

Some fresh-extraction combined test invocations stalled because of runner/process lifecycle behavior without assertion failures. Those are explicitly recorded as inconclusive in QA evidence and must not be reported as passes.

## Repository verification

The complete Core and Skydive source trees, tests, documentation, QA evidence and alpha.12 Skydive source archive are committed to the public `main` branch. GitHub Actions Node CI run [#49724903931](https://github.com/Bochishido/nexus-skydive-project/actions/runs/49724903931) passed all Skydive normal/strict, durable, Core root, Agent Workflow and Core–Skydive API integration steps., including normal and strict Skydive suites, durable tests, Core root tests, Agent Workflow tests and Core–Skydive API integration. A further project-layout regression test verifies the alpha.12 manifest, critical source paths and release ZIP checksum. The complete canonical GitHub history is archived at `release/0.1.0-alpha.12/history/`; its `SHA256SUMS.txt` records the current bundle checksum. The manual `Snapshot canonical NEXUS Skydive GitHub history` workflow can refresh it. The `Snapshot canonical NEXUS Skydive GitHub history` workflow can be run manually from GitHub Actions to refresh this archive.

## Security and release boundaries

Core remains the authoritative policy, approval, task, audit, idempotency and checkpoint system. Skydive must not create a parallel authorization authority. Uncertain computer-use actions must not be automatically replayed after recovery.

The project is not production-ready. Browser navigation E2E, Android APK/accessibility service, multimodal model-backed execution, independent production security review, production key custody and deployment/rollback acceptance remain open.

## Provenance and history

The Core ZIP's byte length and SHA-256 are checked by the source-import workflow before extraction. The local source history was reconstructed from pristine source snapshots and Phase 10 commits; it is not the original upstream Core commit graph. See `provenance/`, `docs/` and the release QA records for details.
