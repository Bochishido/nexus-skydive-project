# NEXUS Skydive Project

> **Repository status — 22 December 2026:** The default `main` branch is still the historical Project Singularity archive-migration baseline. It does **not** yet contain the active native Android implementation. The Android implementation is under review in the open draft stack: [M1.5 emulator pipeline #26](https://github.com/Bochishido/nexus-skydive-project/pull/26), [M1.5 device self-test #27](https://github.com/Bochishido/nexus-skydive-project/pull/27), and live-AV PRs [#36](https://github.com/Bochishido/nexus-skydive-project/pull/36), [#37](https://github.com/Bochishido/nexus-skydive-project/pull/37), [#38](https://github.com/Bochishido/nexus-skydive-project/pull/38) and [#39](https://github.com/Bochishido/nexus-skydive-project/pull/39). None of these PRs is merged. Do not interpret the historical baseline below as the current feature-branch implementation or as a release claim.

**Active Android continuation handoff:** [NEXUS_START_HERE.md on the M1.5 branch](https://github.com/Bochishido/nexus-skydive-project/blob/feature/m1-5-device-self-test/NEXUS_START_HERE.md)  
**Current Android acceptance register:** [Android-only acceptance register](https://github.com/Bochishido/nexus-skydive-project/blob/feature/m1-5-device-self-test/docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)  
**Required screen/screenshot QA workflow:** [Android visual QA workflow](docs/ANDROID_VISUAL_QA_WORKFLOW.md)  
**Pull-request evidence checklist:** [.github/PULL_REQUEST_TEMPLATE.md](.github/PULL_REQUEST_TEMPLATE.md)

**Primary product:** NEXUS Skydive for Android phones  
**Integrated component:** NEXUS Core  
**Default-main source checkpoint:** Core 0.33.2 + Skydive 0.1.0-alpha.12 (historical; active Android implementation is in draft PRs)  
**Current product scope:** Android-only, free-first, local-first

> **Product direction (16 December 2026):** The required runtime is the Android phone itself. The user does not need a PC, desktop agent, USB/ADB host, remote desktop, Linux/X11 machine, paid API, paid subscription, or TinyFish. PC/Desktop/X11 functionality in the alpha.12 history is retained as optional legacy work and is not part of the new product acceptance target.

## Current Android-first scope

The approved product is a native Android AI assistant with safe phone computer-use and built-in image, screenshot, audio, and video understanding. It must provide incremental, user-visible updates and use on-device/free inference by default. Paid endpoints must never be an automatic fallback.

The new scope and acceptance register are in [docs/ANDROID_FIRST_FREE_SCOPE.md](docs/ANDROID_FIRST_FREE_SCOPE.md). It defines the phone-local architecture decision, free-first model policy, Android permissions and safety invariants, multimodal requirements, and a new 100-point Android-only acceptance register.

**Android-only scope baseline: 5/100.** Only canonical source/provenance/history and the current Node CI baseline are credited. No native Android app, APK, AccessibilityService implementation, Android multimodal pipeline, or HONOR physical-device test is present yet.

The prior **68/100** score belongs to the earlier desktop-inclusive alpha.12 scope. It is retained as historical evidence and is not comparable to the new Android-only register.

## Repository composition

- **`skydive/` —** Existing computer-use gateway, browser/desktop drivers, durable Node RPC, Core bridge, tests, and Android reference audit. This is not yet the native Android application.
- **`core/` —** Recovered NEXUS Core 0.33.2 source, Core's controlled-tool gateway, Worker/control-plane integration, and Agent Workflow 0.16.1.
- **`docs/ANDROID_FIRST_FREE_SCOPE.md` —** Current product scope and acceptance register.
- **`docs/` —** Architecture, repository layout, recovery, and operator guidance.
- **`qa/evidence/` —** Raw baseline, regression, integration, desktop, and packaging logs.
- **`provenance/` —** Upstream source archives, checksums, migration record, and Project Singularity provenance.
- **`release/0.1.0-alpha.12/` —** Historical alpha.12 source archive, manifest, QA report, and canonical Git history snapshot.
- **`.github/workflows/` —** Source-import, Node CI, and history snapshot workflows.

The former [NEXUS Project Singularity archive repository](https://github.com/Bochishido/NEXUS-project-singularity-) remains a legacy provenance source. This repository—**NEXUS Skydive Project**—is the canonical development repository.

## Existing verified source baseline

- NEXUS Core 0.33.2 original archive: **3,493,622 bytes**.
- Original Core SHA-256: `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`.
- Pristine Core baseline: **642/642**.
- Post-integration Core suites: **645/645**.
- Skydive alpha.12 normal/strict: **118/118** each.
- Skydive durable: **32/32**.
- Linux/X11: **4/4**, durable X11: **1/1** (historical/optional; not Android acceptance).
- Core–Skydive integration: **5/5**.
- Linux namespace/proxy bridge: **2/2**.
- GitHub Actions Node CI run [#49725646211](https://github.com/Bochishido/nexus-skydive-project/actions/runs/49725646211) passed every substantive CI step.

These tests validate the existing Node/Core/Linux alpha scope only. They do not prove Android app behavior, Android permissions, on-device multimodal inference, APK installation, or HONOR device compatibility.

## Android implementation blockers

The repository currently has no Kotlin Android application module, Gradle project/wrapper, Android manifest for Skydive, APK artifact, Android emulator evidence, or physical HONOR test. The existing Core and Skydive source is primarily Node.js/Python. The accepted phone-local runtime direction is recorded in [ADR-0001](docs/ADR-0001-ANDROID-LOCAL-RUNTIME.md): a native Kotlin Mobile Core Runtime with parity tests against the current Core behavior. This is an architecture decision, not an implementation claim; Android integration remains blocked until the module and tests exist.

## Free-first policy

The product's default operation must not require payment. On-device inference is preferred. Any optional network provider must be user-selected, have its current free allowance and data handling documented, and be disabled unless explicitly enabled. A free tier is not unlimited and may change. No paid request may be triggered automatically.

## Historical Node verification commands

The following commands validate the current Node/Core alpha source, not the future Android app:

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

## Release boundary

The project is not production-ready and has no installable NEXUS Skydive APK. The next release must be an Android application with reproducible APK generation, emulator tests, screenshots/log evidence, and physical HONOR ALI-AN00 / Android 15 validation. See the Android-only register for the complete acceptance criteria.
