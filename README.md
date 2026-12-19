# NEXUS Skydive

**Product:** native NEXUS Skydive for Android  
**Current development checkpoint:** 0.1.0-alpha.28  
**Current UI line:** Nocturne Observatory  
**Active implementation PR:** [#15](https://github.com/Bochishido/nexus-skydive-project/pull/15)  
**Target:** HONOR ALI-AN00 · Android 15 / MagicOS 9 · ARM64

NEXUS Skydive is an Android-first, phone-only assistant project. A PC, desktop companion, ADB host, root or Shizuku is not a product requirement. Earlier NEXUS Core and Skydive Node work is preserved as integration/history material; the Android app is the primary product.

> **Current truth:** Alpha.28 is a substantial Android foundation with a redesigned Compose UI and successful automated CI. It is not yet an accepted live multimodal assistant. Real compatible-model inference and physical HONOR validation remain outstanding. AccessibilityService is currently a lifecycle bootstrap, not a screen reader or action executor. See the authoritative [status and milestone register](docs/PROJECT_STATUS_AND_MILESTONES_2026-12-19.md).

## Current verified checkpoint

Source commit: ab948c736da18c45a0ab9b69ffd88e7f23701c46 on feature/nocturne-observatory-ui.

- [Android CI run 50250410990](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410990): SUCCESS.
- [Node CI run 50250410933](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410933): SUCCESS.
- [Node PR CI run 50250419220](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250419220): SUCCESS.
- Android JVM tests: 113 passed across 23 suites; zero failures, errors or skips.
- Android lint, debug APK assembly, package/version/permission/ARM64/signature/checksum checks: completed successfully.
- APK: com.bochishido.nexus.skydive, version 0.1.0-alpha.28, versionCode 28, ARM64 only, debug-signed.
- APK SHA-256: ca0cf9c979502997cd0adca8438a24d891f8a1f74fd2e9ceb3a16c4b4201ad96.
- [PR #15 — Nocturne Observatory UI](https://github.com/Bochishido/nexus-skydive-project/pull/15) remains open, draft and unmerged. It targets feature/m2-burmese-english-tts, not main.

CI success does not establish HONOR installation, real model output, audio quality, camera operation, sustained memory behavior or visual acceptance.

## Current source capabilities

- Native Kotlin / Jetpack Compose Android app with Chat, Overview, Tasks, Approvals, Activity and Settings destinations.
- Nocturne Observatory visual system and in-app vector companion.
- LiteRT-LM 0.20.1 adapter, bounded model import, SHA-256 integrity check, app-private storage, serialized native runtime ownership, text streaming and cancellation.
- Bounded chat history and local JPEG/PNG/WebP attachment path for local multimodal inference.
- Nara SAR ASR runtime/policies and bounded PCM/WAV processing.
- Nara TTS runtime and voice-store implementation.
- CameraX preview and explicit still capture; local image-input path.
- Explicitly configured Core HTTPS client and consent-gated bounded cloud transcription source.
- Process-local fail-closed execution gate and AccessibilityService lifecycle connection reporting.

## Not yet accepted or implemented

- A real compatible LiteRT-LM model completing text and image inference on HONOR ALI-AN00.
- Full-duplex live voice with partial streaming ASR, VAD, reliable end-of-turn, TTS interruption and barge-in.
- Continuous camera/video understanding, screen sharing and timestamped audio/video fusion.
- General Android screen observation or device-action execution.
- Exact-action approval policy enforced at a real dispatcher boundary.
- Durable task journal, checkpointed execution and crash-safe recovery.
- Native HONOR Magic Capsule integration.
- Physical HONOR installation, performance/thermal/battery benchmarks and end-to-end device acceptance.

## Model and cost constraints

The importer currently rejects model files above 3,000,000,000 bytes. The preflight requires available RAM at least equal to model file size plus 1 GiB. These are conservative admission checks, not proof of model compatibility or peak memory fit. Do not increase the limit or reduce the reserve without measured evidence on the target handset.

The product is free-first: no paid API, subscription, paid hosting or automatic paid fallback. Cloud paths must be explicitly configured, consent-gated, bounded and clearly labelled. Model assets are separate user downloads subject to their own licenses; they are not bundled in the APK or committed to this repository.

## Build

Pinned Android toolchain: JDK 17, AGP 9.4.1, Gradle 9.6.0, compile SDK 36, target SDK 35, minimum API 30.

    gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon

GitHub Actions runs JVM tests, lint, APK assembly and artifact identity checks. The current workflow artifact is a debug test build, not a production-signed release.

## Project structure

- android/ — native Android Kotlin/Compose app, runtime adapters, tests and Android QA notes.
- core/ — preserved NEXUS Core Worker/control-plane source.
- skydive/ — preserved Node gateway and historical integration source.
- docs/ — product scope, architecture, safety and acceptance decisions.
- qa/ — automated and historical QA evidence.
- provenance/ — upstream source and license provenance.

## Development policy

Work from the current Nocturne/M2 line, not from the stale default-branch snapshot. Reconcile older M1 changes deliberately; do not batch-merge draft PRs. Every milestone requires exact-head CI, test-report inspection and its relevant runtime evidence. Keep the app truthful about unavailable capabilities.

**Start here:** [Authoritative status, 30× quality definition and milestone plan](docs/PROJECT_STATUS_AND_MILESTONES_2026-12-19.md).
