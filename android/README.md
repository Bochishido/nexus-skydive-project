
# NEXUS Skydive — Android application

This folder contains the native Android application track and is the primary user-facing product target.

## Product constraints

- Target device: HONOR ALI-AN00, Android 15.
- Minimum Android API: 30.
- No PC connection, desktop agent, ADB, root, or Shizuku is required for normal phone use.
- Free-first: no paid AI service or cloud endpoint is required for app startup or the initial local control shell.
- AccessibilityService is explicitly user-enabled. It does not silently enable itself.
- The current vertical slice reports accessibility permission and service lifecycle state and provides a process-local fail-closed session gate.
- The current service does not inspect on-screen text, collect screenshots, dispatch gestures, tap, type, or launch other apps.
- The session gate is not a complete authorization policy; no action dispatcher is exposed in this build.

## Build

The CI toolchain uses Android Gradle Plugin 9.4.1, Gradle 9.6.0, JDK 17, compile SDK 36 and target SDK 35. Compose dependencies are pinned to BOM 2026.06.01 (Compose 1.11.4) to remain below the Compose 1.12 API-37 compile-SDK transition.

From an environment with Android SDK 36 and Gradle 9.6.0 installed, run:

    gradle -p android testDebugUnitTest lintDebug assembleDebug

The debug APK is produced at:

    android/app/build/outputs/apk/debug/app-debug.apk

The workflow checks unit tests and lint, builds the APK, verifies package identity and APK signature, checks the manifest permission boundary, computes SHA-256, and uploads the installable debug APK plus test/lint reports as GitHub Actions artifacts (30-day retention). There is no public raw-APK branch or unauthenticated APK mirror. Download the artifact from the successful workflow run. This is a debug build, not a Play Store release.

## Acceptance status

See the Android-only acceptance register and the workflow evidence. A successful build does not establish emulator installation, physical HONOR compatibility, working screenshot capture, task execution, Core pairing, AI inference, or production security.

The next Android milestone is bounded, explicitly requested screen observation. It must be implemented only after the current build gate passes and must retain fail-closed execution behavior.


## Required multimodal direction — free-only

NEXUS Skydive is intended to become a native multimodal AI assistant, not a remote-control shell. The planned Android runtime combines a local multimodal reasoning model, an offline streaming audio path, and local video decoding/frame sampling. Live updates include partial transcripts, sound events, timestamped visual observations, and streamed assistant responses.

The candidate model stack and constraints are documented in [ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md](../docs/ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md). No audio/video model inference is implemented in alpha.14. The selected model has not been benchmarked on the HONOR ALI-AN00. No paid service or remote inference endpoint is allowed in the required product path.


## Multimodal AI requirement

The intended product includes local audio/video file analysis, explicit live microphone and camera sessions, timestamp-aligned A/V understanding, incremental perception events and streamed assistant replies. Required inference is free-only and local; no paid endpoint or mandatory cloud is allowed. The candidate architecture, model terms, storage requirements, Android permission model and runtime acceptance tests are documented in \`docs/ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md\`.

This is not implemented in alpha.14. Do not describe the current APK as multimodal, live-A/V capable or an autonomous AI agent. The proposed Gemma 3n weights are gated and use Google's Gemma terms; they must be downloaded separately after the user reviews and accepts those terms. The model has not been benchmarked on the physical HONOR ALI-AN00.


## Alpha.14 local multimodal runtime adapter

Alpha.14 adds the LiteRT-LM Android dependency and a single-engine/single-conversation adapter for local text + image + audio-file input. It uses CPU as the conservative default and streams response messages through Kotlin Flow. A serialized request mutex prevents concurrent model requests. No network inference client or paid provider is included.

The local model import/storage layer is separate from runtime initialization. A valid extension and checksum do not prove that a model is compatible; LiteRT-LM engine initialization is the compatibility check. The Gemma 3n model remains a separately imported, user-consented, multi-gigabyte asset. The app does not bundle it into the APK.

**Not yet implemented:** camera/microphone capture, video-file demux/frame sampling, live audio chunking, speech recognition/VAD, model import UI, runtime lifecycle wiring in the dashboard, emulator install/visual inspection, and physical HONOR ALI-AN00 testing. The multimodal acceptance score remains zero until these are proven.
