# NEXUS Skydive Project

**Primary product:** NEXUS Skydive for Android  
**Integrated legacy component:** NEXUS Core 0.33.2 and the existing Skydive Node/desktop history  
**Current Android development line:** 0.1.0-alpha.16  
**Canonical development branch:** `feature/android-live-alpha14`  
**Current scope:** Android-only, free-only inference path, local-first

NEXUS Skydive is being continued as a native Android application. A PC, desktop companion, ADB host, root, Shizuku, paid model API, subscription or mandatory cloud inference is not required. Existing Core/Node and desktop/X11 source is preserved as project history and integration material; it is not a required runtime dependency for the Android app.

## Android implementation status

Alpha.16 continues Alpha.15 by fixing Android document-provider imports that omit a declared size. Unknown-length model sources are copied with the existing 6 GiB hard limit, 256 MiB free-space reserve, SHA-256 calculation and atomic activation. Known-length imports still require an exact byte count. This does not prove model origin or runtime compatibility.

Alpha.15 established the following implementation: the existing Kotlin/Jetpack Compose application and LiteRT-LM Android 0.20.1 adapter:
- SAF model selection and bounded import to app-private storage.
- Byte-count and SHA-256 verification with atomic active-model metadata.
- Separate imported, integrity-verified and engine-ready state.
- CPU-first LiteRT-LM Engine/Conversation ownership on one dedicated thread.
- Bounded model-authored text extraction and streaming output display.
- Native `cancelProcess()` on stream cancellation, followed by disposal of the cancelled Conversation and creation of a fresh Conversation.
- ViewModel retention across Activity configuration changes and final native-resource cleanup.
- RAM and allocatable storage diagnostics, explicit out-of-memory reporting, no Internet permission.

**Real-model acceptance remains open.** No compatible model has yet been imported and run on the HONOR ALI-AN00. An APK build or Engine initialization is not evidence of a real inference response. The user must supply/download the compatible model asset separately and accept its model-specific terms.

## Current capability boundary

The text-only local inference smoke-test path is implemented, but a real model response still requires runtime/device validation. CameraX capture, microphone capture, offline speech recognition, video-file decoding, timestamped audio/video fusion and continuous live multimodal reasoning are not yet implemented or accepted. No paid/cloud fallback is allowed.

The Android-only acceptance score remains **0/100** until end-to-end Android runtime and device evidence is captured. See [the acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md).

## Repository structure

- `android/` — native Android Kotlin/Compose app and Gradle project.
- `core/` — preserved NEXUS Core source, Worker/control plane, simulation and task tooling.
- `skydive/` — preserved Skydive gateway, adapters and historical integration source.
- `docs/` — Android-only scope, local multimodal architecture, safety and acceptance decisions.
- `qa/android/` — Android CI/artifact evidence and runtime validation records.
- `qa/evidence/` — preserved historical Core/Skydive regression evidence.
- `provenance/` — upstream source registers and archive/checksum provenance.
- `release/` — historical alpha.12 material; it is not an Alpha.15 release.

## Android build

Pinned toolchain: JDK 17, AGP 9.4.1, Gradle 9.6.0, compile SDK 36, target SDK 35, minimum API 30.

```bash
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon
```

GitHub Actions performs Android unit tests, lint, APK build, package/version checks, INTERNET permission checks, APK signature verification and checksum generation. Download the debug APK from the matching successful workflow artifact. It is a test build, not production-signed.

## Free-only and privacy boundary

The application manifest has no `INTERNET` permission. Required inference is local. Model files remain in private app storage and are not committed to the repository. Gemma model assets are separate gated downloads subject to their own terms; the app does not bundle or silently redistribute them. No image, audio, video or prompt is uploaded as part of the local inference path.

## History and QA

The recovered NEXUS Core 0.33.2 / Skydive alpha.12 source and prior Node/Linux tests remain in the repository. Those historical tests do not substitute for Android app tests, real model inference, emulator installation or HONOR physical-device validation.

- [Android application instructions](android/README.md)
- [Free-first multimodal architecture](docs/ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Alpha.15 runtime hardening QA](qa/android/ALPHA15_LOCAL_INFERENCE_HARDENING_2026-12-16.md)
- [Open Alpha.15 Android continuation PR #3](https://github.com/Bochishido/nexus-skydive-project/pull/3) · [Alpha.16 unknown-size import fix PR #5](https://github.com/Bochishido/nexus-skydive-project/pull/5)
