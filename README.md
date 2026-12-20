# NEXUS Skydive

**Product:** Android-first personal AI companion  
**Current development checkpoint:** 0.1.0-alpha.33 (integration / CI qualification)  
**Current working branch:** `feature/gotcha-observation-adoption`  
**Source base:** Nocturne Observatory UI at `ab948c736da18c45a0ab9b69ffd88e7f23701c46`  
**Latest implementation commit:** `fe2e693483a83ba3689d7938962890333ef55987`  
**Package:** `com.bochishido.nexus.skydive`  
**Target:** HONOR ALI-AN00 · Android 15 · ARM64  
**Policy:** Free-first, Android-only, no paid inference fallback

NEXUS Skydive is a native Kotlin/Jetpack Compose Android application. NEXUS Core and the legacy Node/desktop source remain in the repository as supporting control-plane and historical components; the Android app does not require a PC, ADB host, root or Shizuku for normal operation.

## Current implementation

The current Android branch contains:

- **Nocturne Observatory UI:** six destinations (Chat, Overview, Tasks, Approvals, Activity and Settings), five labelled primary navigation items, one-tap Safety access, a Compose-drawn in-app portal companion, responsive chat composer and progressive-disclosure settings.
- **Local chat:** LiteRT-LM Android 0.20.1 text streaming, stop/cancel handling, bounded bilingual transcript history and process-restart context restoration.
- **Local photo input:** explicit photo selection, JPEG/PNG/WebP checks, 24 MiB source limit, orientation normalization, 1,280 px / 6 MiB model-input bounds, temporary-file cleanup and local LiteRT-LM image analysis.
- **Local speech recognition:** user-started 16 kHz mono microphone capture and Nara SAR offline ASR. It processes completed 1–10 second chunks; Alpha.29 introduces a one-item FIFO backlog behind the active decode. This is bounded chunked recognition, **not streaming ASR**.
- **Optional cloud transcription:** explicitly consented bounded Whisper requests through a configured NEXUS Core Worker. This is request/response, not live streaming. Cloudflare account billing and free-tier eligibility must be verified by the account owner; an application-side attestation is not billing proof.
- **Offline speech output:** downloadable, checksum-pinned Nara TTS voice packs, manual Speak/Stop and optional automatic reading of completed local replies. This is not low-latency token-streaming TTS.
- **Camera:** user-started CameraX preview and one-shot still capture into the local model path. No continuous video or audio/video fusion.
- **Local model management:** bounded SAF import, SHA-256 verification, content-addressed storage, atomic activation, RAM admission guard and serialized CPU-first LiteRT-LM lifecycle.
- **Safety and local agent tools:** explicit one-shot screen observation, bounded and redacted accessibility extraction, LiteRT-LM tool proposals with automatic execution disabled, per-request approvals, a separately armed app-launch gate, and a bounded private action journal with restart reconciliation.

## Alpha.29 change

Alpha.29 adds a bounded FIFO queue for completed **offline Nara SAR** chunks:

- At most one chunk is actively decoded and one completed chunk waits in memory.
- Accepted chunks are processed in order.
- A newer chunk is rejected and counted when the pending slot is occupied; audio is never allowed to accumulate without bound.
- PCM bytes are zeroed after processing, rejection, cancellation, disabling offline recognition or cleanup.
- Cloud transcription remains single-flight with no queue, to prevent unbounded network work or quota consumption.

This is a backpressure improvement, not a claim of continuous speech recognition. See [Alpha.29 QA](docs/ALPHA29_BOUNDED_OFFLINE_ASR_QA.md).

## Explicitly unfinished

Do not describe the application as a completed live multimodal assistant or universal Android operator. The following still need engineering and evidence:

1. True streaming ASR, partial hypotheses, voice activity detection, turn detection, barge-in, echo handling and natural live voice turn-taking.
2. Continuous camera/video analysis, local video-file decoding, timestamped audio/video fusion and Android MediaProjection screen sharing.
3. Real model compatibility/inference and cold-start/first-token/RAM/thermal/battery measurements on HONOR ALI-AN00.
4. General taps, swipes, text entry, screenshot/MediaProjection sharing, post-action target verification and multi-step task recovery. Alpha.33 journals approval and app-launch outcomes, but is not yet a full task orchestrator.
5. Physical HONOR acceptance, visual review, font scaling, keyboard/insets, frame pacing, memory and long-run stability.
6. Stable production signing, upgrade preservation and a production release.

The AccessibilityService supports one user-requested, one-shot external-app text observation; it does not capture screenshots or dispatch generic gestures. The only device action currently allowlisted is an individually approved app launch. Core planning remains proposal-only.

## Model and device constraints

The importer currently rejects model files larger than 3,000,000,000 bytes. LiteRT-LM initialization requires a current Android available-memory snapshot of at least the model file size plus a 1 GiB reserve. That is a conservative preflight guard, not a measured fit guarantee. Do not raise these limits or switch to GPU/NPU without validating an exact model on the target handset.

Model weights are separate from the APK, and model-specific license/access terms must be reviewed. Model size on disk does not predict peak runtime RAM.

## Build and verification

Pinned CI toolchain: JDK 17, AGP 9.4.1, Gradle 9.6.0, compile SDK 36, target SDK 35, minimum API 30, ARM64 only.

```bash
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon
```

GitHub Actions runs JVM tests, lint, debug APK assembly, package/version and permission checks, ARM64 verification, APK signature verification, SHA-256 generation and artifact upload. CI success is **not** emulator or physical-device acceptance.

The Alpha.29 Android workflow for the current development head is being qualified. Use only the APK artifact attached to the successful workflow for the exact source SHA. Debug artifacts are test builds, not production releases.

## Canonical project handoff

Start with [NEXUS_START_HERE.md](NEXUS_START_HERE.md). It records the working branch, verified capabilities, current evidence boundaries and next milestones.

Key records:
- [Android app engineering guide](android/README.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Alpha.29 bounded offline ASR QA](docs/ALPHA29_BOUNDED_OFFLINE_ASR_QA.md)
- [Nocturne Observatory design research](docs/NOCTURNE_OBSERVATORY_DESIGN_RESEARCH.md)
- [Android-only product scope](docs/ANDROID_ONLY_SCOPE.md)

**Release status:** development only. No production release or physical HONOR device acceptance is claimed.
