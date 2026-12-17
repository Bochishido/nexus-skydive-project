# NEXUS Skydive — Android-only acceptance register

**Register version:** 1.8  
**Date:** 2026-12-17  
**Target:** HONOR ALI-AN00 / Android 15  
**Scope:** Native phone-only app; no PC connectivity or desktop dependency  
**Earned score:** **0 / 100**

This register remains evidence-gated. A source implementation or CI build does not establish runtime behavior on Android. Emulator and physical HONOR results are separate acceptance requirements.

| ID | Weight | Acceptance area | Alpha.21 state | Earned |
|---|---:|---|---|---:|
| A1 | 10 | Native Android app shell, navigation, package identity and repeatable APK | PARTIAL / IMPLEMENTED-NOT-VERIFIED: Kotlin/Compose app; final-head Alpha.21 Android CI run `50014418116` passed on `f16c334`; version 21, INTERNET/RECORD_AUDIO/CAMERA permissions, APK signature and SHA-256 checks passed; final debug artifact ID `17097083919` uploaded. Android 15 cloud-device APK upload failed due temporary upload-host DNS resolution; no installation was completed. Physical HONOR validation remains pending. | 0 |
| A2 | 15 | Accessibility onboarding, actual enabled/connected state, lifecycle/process restart and fail-closed service | Gate and observer logic/tests exist; real Android AccessibilityService lifecycle, process restart and OEM behavior not accepted | 0 |
| A3 | 15 | Bounded UI-tree observation, screenshot capture, redaction, freshness and target binding | Not implemented/verified | 0 |
| A4 | 20 | Exact-action approvals, policy validation, cancellation, emergency stop and user takeover | Not implemented/verified | 0 |
| A5 | 15 | Native task journal, checkpoints, idempotency, crash recovery and Android Keystore | Not implemented/verified | 0 |
| A6 | 10 | Free local multimodal AI, actual model inference, speech/audio, video frames, timestamped A/V fusion, streaming output and model lifecycle | PARTIAL / IMPLEMENTED-NOT-VERIFIED: SAF model storage/integrity and LiteRT-LM adapter exist; actual local model response remains unproven. Alpha.18 adds foreground AudioRecord capture; Alpha.20 adds explicit-consent bounded cloud Whisper transcription. Alpha.21 adds explicit CAMERA permission, CameraX preview, one-shot still capture, EXIF-normalized/downsampled image preparation and local LiteRT-LM image input. Final-head Android/Node CI passes; physical camera and real image reasoning remain unverified. Continuous CameraX ImageAnalysis, VAD, on-device ASR, video-file decoding and timestamped A/V fusion remain unimplemented. | 0 |
| A7 | 5 | Battery, thermal, memory, foreground restrictions and long-run stability | RAM/storage diagnostics, low-memory guard, 3 GB model-file ceiling and 1 GiB preflight reserve are implemented; the reserve is a conservative heuristic and actual model memory/thermal/battery benchmarking is pending | 0 |
| A8 | 10 | Android unit/instrumentation, emulator, HONOR device, screenshots/logs and signed APK evidence | PARTIAL / VERIFIED CI ONLY: final-head Alpha.21 Android CI run `50014418116` passed on `f16c334`: 71/71 unit tests across 12 suites, zero failures/errors/skips; lint, APK assembly, identity, INTERNET/RECORD_AUDIO/CAMERA permissions, signature, SHA-256 and artifact upload passed. Node CI `50014418147` also passed. Android 15 cloud device started but APK upload failed before installation because the temporary host could not be resolved; no runtime result. Physical HONOR install, live Worker authentication, Whisper inference, camera and screenshots remain pending. | 0 |
|  | **100** | **Total** | **No runtime acceptance points awarded yet** | **0** |

## Additional multimodal acceptance gates

- Audio/video file analysis must run locally on supported formats.
- Live microphone sessions must be explicit, visibly indicated, stoppable and denied safely without runtime permission. Alpha.18 source implements a foreground-only PCM capture control path; Android runtime behavior remains unverified. Alpha.19 model admission checks are source-level only and require Android memory/engine qualification. Alpha.20 cloud transcription source and Worker tests do not yet prove a live account or HONOR-device round trip. Alpha.21 implements a still-image camera source path; HONOR preview/capture acceptance remains outstanding.
- Partial transcripts, sound events, sampled visual observations and assistant output must be timestamped with bounded queues.
- A/V fusion must preserve timestamp ordering; raw media must not persist unless explicitly saved by the user.
- Model license, access gate, exact download size, checksum, storage requirements and removal behavior must be documented.
- Local-only inference must function without network access after model assets are installed.
- Thermal, memory, battery, latency and stability must be measured on HONOR ALI-AN00.
- Unsupported model/device combinations must not silently fall back to paid providers.

## Release hard gates

- APK installs and starts on Android 15.
- Accessibility state is user-enabled and accurately reported.
- No device action occurs without a current approved session and exact-action approval.
- Emergency stop disarms the session.
- Sensitive UI values/media are not silently stored or transmitted.
- Local task state recovers without unauthorized replay after process death.
- Android Keystore use is verified.
- APK signature, package identity, version and SHA-256 are recorded.
- A real compatible model response is demonstrated locally.
- Physical HONOR ALI-AN00 validation is complete before claiming target-device compatibility.

## Excluded from the Android score

Linux/X11 desktop control, PC connectivity, desktop Playwright, host-side proxy/namespace acceptance and PC-based visual testing are optional historical components and receive no credit.

## Evidence updates

For every accepted area, record commit SHA, workflow run, device/API level, test counts, screenshots/log paths, signature/checksum, failure cases and remaining limitations.


## Alpha.17 additional cloud acceptance gates

- User-configured Worker URL is HTTPS-only; no credentials in URL; redirects are rejected.
- Core bearer token is encrypted with Android Keystore AES-GCM and can be forgotten from Settings.
- /api/connection is tested without an inference call.
- /api/plan request is transmitted only on explicit user submission; the response is a proposal and no execution occurs.
- Server admission reserves before the provider call, caps requests/concurrency, settles idempotently and consumes uncertain provider attempts.
- The Cloudflare account is confirmed as Workers Free, Workers AI model is Free-eligible, no paid fallback exists and actual Neuron usage is inspected. Source-code quotas alone cannot prove account billing status.


## Alpha.20 cloud audio qualification gates

- Cloud transcription is off by default and requires a user-configured/tested Core connection plus a Worker readiness flag set by its owner. This flag is not independent proof of the Cloudflare account plan.
- Chunks are canonical 16 kHz mono signed PCM16 WAV, bounded to 1–10 seconds / 320,044 bytes; JSON request and decoded audio bounds are enforced separately.
- Only one cloud transcription request is active; microphone chunks produced while busy are dropped, not queued.
- Withdrawing consent blocks further accumulation, clears the local chunk buffer and cancels pending client work; already transmitted payloads cannot be recalled.
- The Worker calls only `@cf/openai/whisper` and does not persist audio in the transcription handler.
- Current Cloudflare documentation lists Workers AI Free at 10,000 Neurons/day and Whisper at 41.14 Neurons/audio minute. The NEXUS attempt cap is not a Neuron meter; the account owner must verify the billing plan and usage dashboard.
- Live account transcription, actual model output, Android microphone behavior, battery/thermal measurements and HONOR qualification remain BLOCKED pending account/device evidence.


## Alpha.20 CI evidence and classification

- `A1` is PARTIAL / IMPLEMENTED-NOT-VERIFIED: source and exact-head CI pass; physical Android 15 / HONOR install and visual review have not been captured.
- `A6` is PARTIAL: bounded cloud audio source and mocked Worker contract tests pass; live microphone-to-Whisper output, local inference, camera/video and A/V fusion are not accepted.
- `A8` is PARTIAL: exact-head unit/build/lint/APK artifact gates pass; emulator and physical HONOR runtime evidence remain missing.
- Node CI: [run 50009248321](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50009248321), commit `bfe5d5f`.
- Android CI: [run 50009248563](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50009248563), commit `bfe5d5f`; 67/67 unit tests pass.
- APK artifact ID `17095595009`; SHA-256 `f7a65d9908cf2257c7d8922f8b40304f749e2dbd3a2ff9bf5804a5d34bfd17d1`.
- Android runtime score remains 0/100 until the device-level release gates are met. Source implementation and CI progress are tracked separately from physical runtime acceptance.


## Alpha.21 CameraX acceptance gates

- CAMERA is optional at install; runtime permission is requested only after the user presses Start camera.
- Preview is Activity-lifecycle-bound and stops when the app leaves foreground or the preview view is removed.
- Still capture requires an explicit Capture & analyze action and executes only through the local LiteRT-LM image path.
- Source JPEG cap: 24 MiB; model image cap: 6 MiB; maximum model input edge: 1,280 px; resize preserves aspect ratio, applies EXIF rotation/mirroring and does not upscale.
- Temporary source and model-input files are deleted after processing/error/cancellation; stale cache files are cleaned on app start.
- The Alpha.21 camera path does not invoke a network endpoint.
- Continuous frame streaming, video-file analysis, timestamped A/V fusion and physical HONOR camera behavior remain unaccepted.


## Alpha.21 exact-head qualification

- Android CI: [run 50012940675](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50012940675), commit `8871fdcc3a598e4c3654d86fe4998113ae84fa95`.
- JVM tests: **71 passed, 0 failed, 0 errors, 0 skipped**, across 12 XML test suites including four new CameraCapturePolicy tests.
- Node CI: [run 50012940917](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50012940917), same commit, success.
- APK artifact ID `17096517443`; SHA-256 `a82efc08dd4ab8e5ff77e4e7cb502f04cf7398f4b0e675dd7559f533035b2a2f`; signing certificate SHA-256 `ed47f07d70781b13890180b87c681bec45e6a31cc327c52b25a0161bf4d7fd03`.
- Android 15 cloud device started; APK upload was blocked by DNS resolution failure for the temporary upload host. No install or app-runtime pass is recorded.
- A1, A6 and A8 remain partial because physical Android/HONOR and real model inference are release hard gates. Earned Android runtime score remains 0/100.


## Alpha.21 final-head verification

- Android CI: [run 50014418116](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50014418116), commit `f16c3348132fcb75e413343015ac1f6508a6e58a`.
- JVM tests: **71 passed, 0 failed, 0 errors, 0 skipped**, across 12 XML test suites including the four CameraCapturePolicy tests.
- Node CI: [run 50014418147](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50014418147), same commit, success.
- APK artifact ID `17097083919`; SHA-256 `b3955698fd3db04241e3800d70a169e246b89297ca5dca6f4bf5d8797f95abe8`; signing certificate SHA-256 `97423d0fef9b1ae5519ab27180ac07f0b0ccce0d3508d69d5c5221057d98a2d7`.
- Android 15 cloud device startup succeeded; upload from the execution environment failed because the temporary host could not be resolved. No install or app-runtime pass is recorded.
- A1, A6 and A8 remain partial because device runtime and real model behavior are release hard gates. Earned Android runtime score remains 0/100.
