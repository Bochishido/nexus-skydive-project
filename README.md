# NEXUS Skydive

**Product:** Android-first personal AI companion  
**Current development checkpoint:** 0.1.0-alpha.33 · M1.3 durable-store qualification  
**Current working branch:** `feature/m1-3-durable-task-store`  
**Current draft PR:** [#22 — M1.3 durable Android task snapshots](https://github.com/Bochishido/nexus-skydive-project/pull/22), stacked on PR #21  
**Latest code-bearing commit:** `b3a22ba6042efd0c293d7abb6ad45d25cfa00cbc`  
**Package:** `com.bochishido.nexus.skydive`  
**Target:** HONOR ALI-AN00 · Android 15 · ARM64  
**Policy:** Android-only, free-first; NEXUS Core Workers Free is the default connected intelligence route when user-configured, while LiteRT-LM is the optional on-device/offline route; no paid fallback

NEXUS Skydive is a native Kotlin/Jetpack Compose Android application. NEXUS Core remains authoritative for cloud Agent Runs and connected intelligence; Android owns local permissions, local task snapshots, process lifecycle, the device-action gate and any local device execution. A Core plan is only a proposal and never becomes an executable Android task automatically. The app does not require a PC, ADB host, root or Shizuku for normal operation. The app remains launchable without Core configuration; connected cloud use requires the user-configured Core Worker, and local LiteRT-LM use remains available offline when a compatible model is installed.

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
- **M1.3 durable task store (source implementation):** up to 20 app-private task graphs, strict versioned JSON envelope, SHA-256 corruption detection, compare-and-set checkpoint revisions, policy-derived transitions, pristine-proposal admission, process-session reconciliation, and no approval/action replay. The M1.3 Tasks view remains read-only; a task-graph executor is not yet enabled.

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
4. **M1.4 is not yet qualified or enabled:** one-shot task-step approval capabilities and task-graph dispatch through the existing ExecutionGate are still pending. The existing alpha-era app-launch approval/journal path is not a substitute for M1.4 graph execution. General taps, swipes, text entry, screenshot/MediaProjection sharing and independently verified post-action results remain out of scope until separate milestones.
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

M1.3 source checkpoint `b3a22ba6042efd0c293d7abb6ad45d25cfa00cbc` has passing Node push/PR CI (runs `50586705953` / `50586709433`). Android push/PR runs `50586705952` / `50586709434` were still in the Gradle test/lint/build step at the time of this update; no M1.3 APK is considered qualified until the exact final head passes the remaining APK identity/signature/checksum and report-inspection steps. Debug artifacts are test builds, not production releases.

## Canonical project handoff

Start with [NEXUS_START_HERE.md](NEXUS_START_HERE.md). It records the working branch, verified capabilities, current evidence boundaries and next milestones.

Key records:
- [Android app engineering guide](android/README.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Alpha.29 bounded offline ASR QA](docs/ALPHA29_BOUNDED_OFFLINE_ASR_QA.md)
- [Nocturne Observatory design research](docs/NOCTURNE_OBSERVATORY_DESIGN_RESEARCH.md)
- [Android-only product scope](docs/ANDROID_ONLY_SCOPE.md)

**Release status:** development only. No production release or physical HONOR device acceptance is claimed.
