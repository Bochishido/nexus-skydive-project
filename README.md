# NEXUS Skydive Project

**Primary product:** NEXUS Skydive for Android  
**Integrated legacy component:** NEXUS Core 0.33.2 and the existing Skydive Node/desktop history  
**Current Android development line:** 0.1.0-alpha.28  
**Latest verified UI/source head:** `feature/nocturne-observatory-ui` · `ab948c736da18c45a0ab9b69ffd88e7f23701c46`  
**Qualification branch:** `feature/alpha29-qualification-hardening`  
**Current scope:** Android-only, local-first, explicitly user-consented free cloud, no paid fallback

NEXUS Skydive is a native Android application. A PC, desktop companion, ADB host, root or Shizuku is not required. Local LiteRT-LM chat and selected-image analysis run on the phone when a compatible model is installed; optional Core Worker requests are explicit and user-configured. Cloudflare account billing, free-tier eligibility and remaining quota must be verified by the account owner. Paid APIs, subscriptions, paid hosting and automatic paid fallbacks are excluded. Existing Core/Node and desktop/X11 source is preserved as historical/integration material, not as a required Android runtime dependency.

## Current qualification checkpoint — 2026-12-19

- The latest UI implementation is `feature/nocturne-observatory-ui` at `ab948c736da18c45a0ab9b69ffd88e7f23701c46`. Draft PR [#15](https://github.com/Bochishido/nexus-skydive-project/pull/15) remains open and targets `feature/m2-burmese-english-tts`; it is not merged into `main`.
- Exact-head Android CI [run 50250410990](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410990) passed: **113 JVM tests, zero failures/errors/skips**, lint, debug APK assembly, ARM64-only ABI, package/version/permission checks, APK signature and SHA-256 verification.
- Exact-head Node CI [run 50250419220](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250419220) passed its Skydive normal/strict, Durable, Core, Agent Workflow and Core–Skydive integration suites.
- The generated Alpha.28 APK is a debug/test artifact, not a production release. No GitHub Release or stable production-signing identity exists.
- **Physical-device acceptance remains outstanding.** No exact-head install/launch, actual local model response, model initialization benchmark, HONOR camera/microphone test, Burmese-English quality result, battery/thermal measurement or crash log is claimed.
- The 3,000,000,000-byte importer ceiling and model-size-plus-1-GiB memory preflight are guardrails, not proof of model compatibility or fit. The linked Gemma repository is a candidate source, not a HONOR-qualified model.
- Current implementation boundaries remain: chunked rather than genuinely live ASR, no continuous live A/V fusion, no MediaProjection screen sharing, and no general Android accessibility action executor.

The qualification branch is based directly on the green Nocturne source head. Do not merge unrelated draft PRs or promote this work to `main` until the source history, exact-head CI and device acceptance have been reconciled.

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

The Alpha.20 Android source includes the Alpha.17 authenticated Core Worker client, Alpha.18 foreground microphone capture, Alpha.19 model admission and Alpha.20 bounded cloud Whisper transcription. After explicit consent and a Worker readiness check, 16 kHz mono PCM16 frames are assembled into 1–10 second WAV chunks and submitted to `/api/audio/transcribe`; the UI displays transcript text. The client uses one in-flight request and no backlog queue; new chunks are dropped while a transcription is active. Revoking consent stops further chunk accumulation, clears the in-memory buffer and cancels pending client work; already transmitted audio cannot be recalled. The WAV chunker now preserves PCM samples when a partial AudioRecord read crosses a chunk boundary. The Worker validates canonical WAV headers and request bounds, requires an administrator-set Free-plan attestation flag, uses only `@cf/openai/whisper`, and does not persist audio in this endpoint. This is bounded cloud request/response transcription, not continuous streaming ASR or local speech understanding.

Cloudflare documents a separate 10,000 Workers AI Neurons/day Free allocation and 100,000 Worker requests/day. Whisper is listed at 41.14 Neurons/audio minute (about 6.86 per 10-second chunk). NEXUS's default eight-attempt daily cap and two-call concurrency ceiling are separate request controls, not a Neuron meter or a guarantee of zero charges on a Paid account. Actual billing plan and usage must be checked in Cloudflare's dashboard. No real local model inference or HONOR device operation is accepted yet. The model importer rejects files above 3,000,000,000 bytes, and initialization requires currently available RAM at least equal to the model file size plus 1 GiB; this is a conservative heuristic, not a model-fit guarantee. VAD, on-device ASR, sound-event classification, continuous CameraX ImageAnalysis, local video decoding, timestamped A/V fusion and continuous multimodal reasoning remain unimplemented or unaccepted. Alpha.21 implements only explicit single-image CameraX capture and local model image input; physical camera and actual local model response remain unverified.

The Android-only acceptance score remains **0/100** until end-to-end Android runtime and device evidence is captured. Alpha.21 final-head Android CI run `50014418116` passes 71/71 JVM tests across 12 suites and uploads APK artifact `17097083919` with verified SHA-256 and CAMERA permission checks. Node CI `50014418147` passes. The cloud-emulator upload failed at DNS resolution, so target-device installation, camera behavior, live account inference and real model response remain unverified. See [the acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md).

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

Pinned toolchain: JDK 17, AGP 9.4.1, Gradle 9.6.0, compile SDK 36, target SDK 35, minimum API 30. Alpha.21 uses package version `0.1.0-alpha.21` / versionCode 21.

```bash
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon
```

GitHub Actions performs Android unit tests, lint, APK build, package/version checks, INTERNET and RECORD_AUDIO permission checks, APK signature verification and checksum generation. Download the debug APK from the matching successful workflow artifact. It is a test build, not production-signed.

## Free-only and privacy boundary

Alpha.20 declares `INTERNET` for the user-configured Core HTTPS Worker. It does not permit cleartext traffic. The app does not automatically fall back to paid providers. Model files remain in private app storage and are not committed to the repository. Gemma model assets are separate gated downloads subject to their own terms; the app does not bundle or silently redistribute them. Microphone capture begins only after the user explicitly presses Start and grants Android RECORD_AUDIO permission. It stops when the Activity leaves the foreground. Without cloud consent, microphone PCM remains transient in memory and is not uploaded. When cloud consent is enabled, only bounded PCM16 WAV chunks are sent to the configured Worker after a readiness check; withdrawing consent stops further accumulation and cancels pending client work, but cannot recall bytes already transmitted. Model imports are capped at 3.0 GB; initialization is blocked unless Android reports the model file size plus a 1 GiB of currently available RAM. A task description is transmitted to `/api/plan` only after user submission; the Worker returns a proposal and `executed: false`.

## History and QA

The recovered NEXUS Core 0.33.2 / Skydive alpha.12 source and prior Node/Linux tests remain in the repository. Those historical tests do not substitute for Android app tests, real model inference, emulator installation or HONOR physical-device validation.

- [Android application instructions](android/README.md)
- [Free-first multimodal architecture](docs/ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Alpha.15 runtime hardening QA](qa/android/ALPHA15_LOCAL_INFERENCE_HARDENING_2026-12-16.md)
- [Alpha.18 foreground audio capture QA](android/ALPHA18_AUDIO_CAPTURE_QA.md)
- [Alpha.19 model memory admission QA](android/ALPHA19_MODEL_MEMORY_QA.md)
- [Alpha.20 bounded cloud audio transcription QA](android/ALPHA20_CLOUD_AUDIO_TRANSCRIPTION_QA.md)
- [Alpha.21 CameraX local image capture QA](android/ALPHA21_CAMERAX_LOCAL_IMAGE_CAPTURE_QA.md)
- [Alpha.15 Android foundation PR #3](https://github.com/Bochishido/nexus-skydive-project/pull/3) · [Alpha.16 model import PR #5](https://github.com/Bochishido/nexus-skydive-project/pull/5) · [Alpha.17 Core admission/client work](https://github.com/Bochishido/nexus-skydive-project/tree/feature/alpha17-free-ai-admission-gate)


## Alpha.17 integration boundary

- The Android app's Core settings and proposal-only plan path are implemented in source, but the final Alpha.17 Android and Node CI runs are still in progress.
- No Core Worker has been deployed to the user's Cloudflare account by this repository change. The account plan, Workers AI binding, access-token secret and actual Neuron usage must be verified by the account owner.
- Cloudflare documents 10,000 Workers AI Neurons/day on Workers Free; NEXUS does not convert token counts to Neurons. The server request cap is a separate conservative throttle, not a mathematical guarantee of staying under the provider's Neuron allocation for every model. See [the free-tier guard decision](docs/CLOUDFLARE_FREE_FIRST_LIMITS_2026-12-17.md).
- Physical HONOR ALI-AN00 installation, account-backed connection tests, real model inference, media capture and performance qualification remain unverified.


## Alpha.20 implementation boundary

Alpha.20 adds bounded cloud request/response transcription, not a complete live multimodal assistant. Android source contains foreground capture, explicit cloud consent, bounded WAV assembly, single-flight upload and transcript display; Worker validation and fixed-model dispatch are covered by Node tests. The PCM chunker retains partial frame tails across boundaries. Exact-head CI on `bfe5d5f` passed Node and Android; 67/67 Android unit tests passed and a debug APK was uploaded with a verified SHA-256. These tests do not prove a live user-account call, actual Whisper transcription or microphone behavior on HONOR ALI-AN00. The Android acceptance score remains 0/100 pending physical runtime evidence.


## Alpha.21 CameraX boundary

Alpha.21 adds a foreground, permission-gated CameraX preview and explicit still capture. Still-image processing normalizes JPEG EXIF orientation, then uses the local LiteRT-LM `streamMultimodal(imageFile=...)` path, downsamples to at most 1,280 px, caps model JPEG input at 6 MiB and deletes temporary files after analysis. No image upload is performed by this code. This is not continuous live vision/video or timestamped A/V fusion. CameraX reference: [Android CameraX release notes](https://developer.android.com/jetpack/androidx/releases/camera) and [CameraX PreviewView guide](https://developer.android.com/media/camera/camerax/preview).
