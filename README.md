# NEXUS Skydive Project

**Primary product:** NEXUS Skydive for Android  
**Integrated legacy component:** NEXUS Core 0.33.2 and the existing Skydive Node/desktop history  
**Current Android development line:** 0.1.0-alpha.19  
**Current continuation branch:** `feature/alpha19-memory-aware-model-admission`  
**Current scope:** Android-first, cloud-first, free-first, optional local inference

NEXUS Skydive is being continued as a native Android application. A PC, desktop companion, ADB host, root or Shizuku is not required. NEXUS Core on a user-deployed Cloudflare Workers Free account is the primary inference path; LiteRT-LM is the optional on-device path. Paid model APIs, subscriptions, paid hosting and automatic paid fallbacks are excluded. Existing Core/Node and desktop/X11 source is preserved as project history and integration material; it is not a required runtime dependency for the Android app.

## Android implementation status

Alpha.16 fixed Android document-provider imports that omit a declared size. Alpha.17 adds the first native NEXUS Core client: Unknown-length model sources are streamed with a 3.0 GB hard file ceiling, 256 MiB free-space reserve, SHA-256 calculation and atomic activation. The native engine now re-reads Android's current available RAM immediately before initialization and requires the model file size plus a 1 GiB reserve; this is a conservative preflight heuristic, not a fit guarantee. Known-length imports still require an exact byte count. The client validates HTTPS-only Worker origins, blocks redirects, sends the bearer token only to the configured host, stores credentials using Android Keystore AES-GCM, calls `/api/connection` without inference, and submits `/api/plan` as a proposal-only request. The plan is not executed by Android. This does not prove model origin or runtime compatibility.

Alpha.15 established the following implementation: the existing Kotlin/Jetpack Compose application and LiteRT-LM Android 0.20.1 adapter:
- SAF model selection and bounded import to app-private storage.
- Byte-count and SHA-256 verification with atomic active-model metadata.
- Separate imported, integrity-verified and engine-ready state.
- CPU-first LiteRT-LM Engine/Conversation ownership on one dedicated thread.
- Bounded model-authored text extraction and streaming output display.
- Native `cancelProcess()` on stream cancellation, followed by disposal of the cancelled Conversation and creation of a fresh Conversation.
- ViewModel retention across Activity configuration changes and final native-resource cleanup.
- RAM and allocatable storage diagnostics, explicit out-of-memory reporting, no Internet permission in Alpha.15; Alpha.17 declares INTERNET only for the explicit Core HTTPS connection.

**Real-model acceptance remains open.** No compatible model has yet been imported and run on the HONOR ALI-AN00. An APK build or Engine initialization is not evidence of a real inference response. The user must supply/download the compatible model asset separately and accept its model-specific terms.

## Current capability boundary

The Alpha.19 Android source includes the Alpha.17 configurable, authenticated Core Worker proposal client, Alpha.18 foreground-only microphone PCM capture, and a new target-device model admission gate. AudioRecord produces transient 16 kHz mono PCM16 frames with a visible status, frame count, signal level and Stop control. This is capture infrastructure only: it does not transcribe, classify, interpret, save or upload audio. This code requires a user-deployed Worker, a user-supplied access token and a live internet connection; none are bundled or deployed on the user's behalf. The Core endpoint must be deployed under Cloudflare Workers Free and configured without paid inference fallbacks. NEXUS's server-side admission gate defaults to eight provider attempts per UTC day and at most two concurrent attempts; this is a request cap, not a Neuron meter. The provider's own Free allocation is still authoritative and its actual reset timing must be checked in the account dashboard. The local text inference path remains an optional offline mode, but real model inference and on-device performance still require validation. The model importer rejects files above 3,000,000,000 bytes, and initialization requires current available RAM at least equal to the model file size plus 1 GiB; this conservative estimate can reject some otherwise viable models and does not guarantee a load will succeed. Streaming ASR/VAD, transcription and sound-event classification, CameraX capture, local video decoding, timestamped A/V fusion and continuous multimodal reasoning remain unimplemented or unaccepted.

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

Pinned toolchain: JDK 17, AGP 9.4.1, Gradle 9.6.0, compile SDK 36, target SDK 35, minimum API 30. Alpha.19 uses package version `0.1.0-alpha.19` / versionCode 19.

```bash
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon
```

GitHub Actions performs Android unit tests, lint, APK build, package/version checks, INTERNET and RECORD_AUDIO permission checks, APK signature verification and checksum generation. Download the debug APK from the matching successful workflow artifact. It is a test build, not production-signed.

## Free-only and privacy boundary

Alpha.19 declares `INTERNET` for the user-configured Core HTTPS Worker. It does not permit cleartext traffic. The app does not automatically fall back to paid providers. Model files remain in private app storage and are not committed to the repository. Gemma model assets are separate gated downloads subject to their own terms; the app does not bundle or silently redistribute them. Microphone capture begins only after the user explicitly presses Start and grants Android RECORD_AUDIO permission. It stops when the Activity leaves the foreground. Alpha.18 audio frames remain transient in memory and are not saved or uploaded. Model imports are capped at 3.0 GB; initialization is blocked unless Android reports the model file size plus a 1 GiB of currently available RAM. A task description is transmitted to `/api/plan` only after user submission; the Worker returns a proposal and `executed: false`.

## History and QA

The recovered NEXUS Core 0.33.2 / Skydive alpha.12 source and prior Node/Linux tests remain in the repository. Those historical tests do not substitute for Android app tests, real model inference, emulator installation or HONOR physical-device validation.

- [Android application instructions](android/README.md)
- [Free-first multimodal architecture](docs/ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Alpha.15 runtime hardening QA](qa/android/ALPHA15_LOCAL_INFERENCE_HARDENING_2026-12-16.md)
- [Alpha.18 foreground audio capture QA](android/ALPHA18_AUDIO_CAPTURE_QA.md)
- [Alpha.19 model memory admission QA](android/ALPHA19_MODEL_MEMORY_QA.md)
- [Alpha.15 Android foundation PR #3](https://github.com/Bochishido/nexus-skydive-project/pull/3) · [Alpha.16 model import PR #5](https://github.com/Bochishido/nexus-skydive-project/pull/5) · [Alpha.17 Core admission/client work](https://github.com/Bochishido/nexus-skydive-project/tree/feature/alpha17-free-ai-admission-gate)


## Alpha.17 integration boundary

- The Android app's Core settings and proposal-only plan path are implemented in source, but the final Alpha.17 Android and Node CI runs are still in progress.
- No Core Worker has been deployed to the user's Cloudflare account by this repository change. The account plan, Workers AI binding, access-token secret and actual Neuron usage must be verified by the account owner.
- Cloudflare documents 10,000 Workers AI Neurons/day on Workers Free; NEXUS does not convert token counts to Neurons. The server request cap is a separate conservative throttle, not a mathematical guarantee of staying under the provider's Neuron allocation for every model. See [the free-tier guard decision](docs/CLOUDFLARE_FREE_FIRST_LIMITS_2026-12-17.md).
- Physical HONOR ALI-AN00 installation, account-backed connection tests, real model inference, media capture and performance qualification remain unverified.
