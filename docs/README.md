# Documentation Guide

Use this page to find the authoritative project material without reading the chronological handoff from top to bottom.

## Start and continue

- [Project overview](../README.md) — what NEXUS is, current product boundaries and active workstreams.
- [Project command center and milestone gates](PROJECT_COMMAND_CENTER_2027-01-02.md) — open-PR map, dependency order, risks and acceptance gates.
- [Canonical continuation handoff](../NEXUS_START_HERE.md) — detailed project history, current milestone evidence and handoff context.
- [Repository-wide agent rules](../AGENTS.md) — source-of-truth, branch, safety, verification and evidence requirements.
- [Contribution and GitHub workflow](../CONTRIBUTING.md) — issue forms, branch/base selection, CI routing and PR expectations.
- [Repository layout and maintenance](REPOSITORY_LAYOUT.md) — what each top-level directory contains and which generated/archive files must be preserved.

## Product, architecture and decisions

- [Android-only product scope](ANDROID_ONLY_SCOPE.md) — current product direction and acceptance boundaries.
- [Android-only free-first scope record](ANDROID_FIRST_FREE_SCOPE.md) — earlier product decision and historical context.
- [Screen sharing and live voice requirements](ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md) — capture/session behavior and remaining live interaction requirements.
- [Android multimodal free-first architecture](ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md) — modality, provider and privacy architecture.
- [Android local-runtime ADR](ADR-0001-ANDROID-LOCAL-RUNTIME.md) — historical architecture decision; read alongside newer hybrid-direction documents.
- [Private sideload distribution decision](voice-access-intelligence/DISTRIBUTION_DECISION_2027-01-02.md) — current single-owner distribution scope and implications.

## Current Karen / VAI work

Start with the [Voice Access-inspired Android Intelligence guide](voice-access-intelligence/README.md). It links to the current architecture, hybrid implementation plan, repository audit and distribution decision.

## Acceptance, status and engineering evidence

- [Android-only acceptance register](ANDROID_ONLY_ACCEPTANCE_REGISTER.md) — evidence-backed gate status; distinguishes PASS, FAIL, BLOCKED and NOT RUN.
- [Engineering evidence ledger](ENGINEERING_EVIDENCE_LEDGER.md) — source SHA, CI runs, artifacts and verification history.
- [Engineering Companion audit](ENGINEERING_COMPANION_AUDIT_2026-12-28.md) — engineering workflow and repository quality review.
- [M1.5 Android self-test bridge](M1_5_ANDROID_SELF_TEST_BRIDGE.md) — device diagnostic report schema and privacy boundaries.
- [QA and test evidence](../qa/REORGANIZATION_VALIDATION.md) — QA folder entry point; individual run logs and evidence are retained under `qa/evidence/`.

## Module-specific guides

- [Android application](../android/README.md) — native app, build, test and device qualification.
- [Core component](../core/README.md) — NEXUS Core candidate, local checks and deployment boundaries.
- [Legacy Skydive Node package](../skydive/README.md) — Alpha.12 computer-use gateway and its regression coverage.

## Provenance and release history

- [Upstream source register](../provenance/project-singularity/UPSTREAM_SOURCE_REGISTER.md) — origin and migration boundary for the historical Project Singularity source.
- [Alpha.12 release manifest](../release/0.1.0-alpha.12/RELEASE_MANIFEST.md) — retained release package and checksums.
- [Git history bundle notes](../release/0.1.0-alpha.12/history/README.md) — how to verify the repository history backup.

## Common verification commands

Run from the repository root:

```bash
# Android JVM tests, lint and debug APK build
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon

# Node and Core umbrella suites
npm run check:all-node

# Core full checks, including native-model Python suites
npm --prefix core run check:full
```

The Android emulator workflow performs the ARM64/manifest/signature checks and Android 15 instrumentation. Emulator evidence is not physical HONOR evidence. Always verify the branch head and exact source SHA before relying on an old test result.
