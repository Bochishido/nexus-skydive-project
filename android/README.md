# NEXUS Skydive — Android application

**Current development version:** 0.1.0-alpha.28  
**Package:** com.bochishido.nexus.skydive  
**Minimum Android:** API 30  
**Compile / target SDK:** 36 / 35  
**Target device:** HONOR ALI-AN00, Android 15 / MagicOS 9  
**Architecture:** ARM64 only  
**Runtime policy:** Android-only, free-first, local inference where compatible, explicitly consented cloud paths, no paid fallback

For the authoritative live status, exact-head CI evidence, capability boundaries and milestone acceptance criteria, read [PROJECT STATUS AND MILESTONES](../docs/PROJECT_STATUS_AND_MILESTONES_2026-12-19.md). This document replaces the older Alpha.21/24 status summary below; historical QA records remain useful only for the checkpoints they name.

## Current source baseline

- Branch: feature/nocturne-observatory-ui
- Commit: ab948c736da18c45a0ab9b69ffd88e7f23701c46
- UI integration: [draft PR #15](https://github.com/Bochishido/nexus-skydive-project/pull/15), based on feature/m2-burmese-english-tts
- Android CI: [run 50250410990](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410990), SUCCESS
- Node CI: [run 50250410933](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410933), SUCCESS
- Android tests: 113/113 passed across 23 suites, no failures/errors/skips
- APK: version 0.1.0-alpha.28, versionCode 28, ARM64-only, debug-signed
- APK SHA-256: ca0cf9c979502997cd0adca8438a24d891f8a1f74fd2e9ceb3a16c4b4201ad96

This is a CI-verified debug APK, not a production release. Build success is not evidence of physical HONOR installation or successful real-model inference.

## Implemented source areas

- Kotlin / Jetpack Compose app shell and Nocturne Observatory UI.
- Chat transcript, bounded local history, streaming text output and cancellation.
- LiteRT-LM 0.20.1 native adapter, serialized runtime ownership and local model import/integrity checks.
- Local JPEG/PNG/WebP chat attachment path and CameraX one-shot still capture.
- Nara SAR ASR runtime/policies and bounded PCM/WAV chunking.
- Nara TTS runtime and voice store.
- Explicit Core HTTPS connection and bounded consent-gated cloud transcription source.
- Process-local execution gate and AccessibilityService lifecycle reporting.

## Explicitly unverified or unavailable

- No compatible LiteRT-LM model has been accepted after repeated real inference on HONOR ALI-AN00.
- Live full-duplex speech, partial streaming ASR, VAD, barge-in and interruption behavior are not yet accepted.
- Camera still capture is not continuous video understanding. Screen sharing and timestamped A/V fusion are not accepted.
- AccessibilityService currently reports lifecycle state only. It does not inspect screen nodes, capture screen content or dispatch gestures.
- The execution gate is not a complete exact-action approval policy or device-action executor.
- A durable task journal and crash-safe autonomous task recovery are not accepted.
- Native HONOR Magic Capsule integration is not implemented.
- Physical HONOR install, screenshots, memory, thermal, battery, frame-pacing and long-session measurements are outstanding.

Do not market this checkpoint as a completed live multimodal or autonomous assistant.

## Model admission and device limits

- Maximum imported model file: 3,000,000,000 bytes.
- Preflight available-RAM reserve: model file size plus 1 GiB.
- The file ceiling and reserve are conservative guards, not evidence of model compatibility or peak memory fit.
- Never increase the model ceiling or lower the RAM reserve merely to admit a larger model. First measure actual cold/warm load, peak PSS/native memory, first-token latency, throughput, thermal state and recovery on the target device.
- Model assets are separate official downloads governed by their own licenses. They are not bundled in the APK or stored in Git.

## Privacy and network policy

- Microphone and camera paths require explicit user action and Android runtime permission.
- Cloud transcription is a separate consent-gated path; repository CI does not prove a user-owned Worker deployment, account plan or live inference.
- No automatic paid provider fallback is permitted.
- Any network request must be explicit, bounded, documented and directed only to the configured endpoint.
- Local-only behavior must remain available where the selected compatible model supports it.

## Build

Pinned toolchain: JDK 17, AGP 9.4.1, Gradle 9.6.0, compile SDK 36, target SDK 35, minimum API 30, LiteRT-LM Android 0.20.1.

    gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon

The Android workflow runs JVM tests, lint, debug APK assembly, package/version/permission/ABI checks, signature verification and checksum generation. The artifact is debug-signed and test-only.

## Manual acceptance still required

1. Install the exact-head APK on Android 15 / HONOR ALI-AN00.
2. Exercise all routes, keyboard/insets, Burmese and English rendering, font scaling and permission-denial paths.
3. Import an officially sourced, license-accepted compatible model.
4. Complete repeated text turns and image turns; test cancellation and recovery.
5. Measure cold/warm model load, first-token latency, peak memory/PSS, thermal behavior, battery use and frame pacing.
6. Test Nara SAR and Nara TTS with Burmese, English and mixed utterances; measure partial transcript latency, recognition quality and interruption.
7. Capture sanitized screenshots/logs and record exact APK SHA-256, device/API level and test conditions.

## Historical QA

Older Alpha.16–Alpha.28 QA notes document the evolution of model import, Core, audio, camera, chat and UI. Their test counts and claims apply only to their named commits. Do not reuse an older passing APK or acceptance result as evidence for a newer source head.
