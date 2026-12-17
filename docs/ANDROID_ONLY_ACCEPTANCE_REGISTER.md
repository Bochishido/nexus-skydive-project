# NEXUS Skydive — Android-only acceptance register

**Register version:** 1.6  
**Date:** 2026-12-17  
**Target:** HONOR ALI-AN00 / Android 15  
**Scope:** Native phone-only app; no PC connectivity or desktop dependency  
**Earned score:** **0 / 100**

This register remains evidence-gated. A source implementation or CI build does not establish runtime behavior on Android. Emulator and physical HONOR results are separate acceptance requirements.

| ID | Weight | Acceptance area | Alpha.20 state | Earned |
|---|---:|---|---|---:|
| A1 | 10 | Native Android app shell, navigation, package identity and repeatable APK | PARTIAL / IMPLEMENTED-NOT-VERIFIED: Kotlin/Compose app; Alpha.20 exact-head Android CI passed. Alpha.21 adds CameraX 1.7.0 dependencies, optional camera feature declaration, runtime CAMERA permission, lifecycle-bound preview and bounded local still-image path. Alpha.21 CI and APK qualification pending; Android 15 install/launch/visual review and physical HONOR validation remain pending. | 0 |
| A2 | 15 | Accessibility onboarding, actual enabled/connected state, lifecycle/process restart and fail-closed service | Gate and observer logic/tests exist; real Android AccessibilityService lifecycle, process restart and OEM behavior not accepted | 0 |
| A3 | 15 | Bounded UI-tree observation, screenshot capture, redaction, freshness and target binding | Not implemented/verified | 0 |
| A4 | 20 | Exact-action approvals, policy validation, cancellation, emergency stop and user takeover | Not implemented/verified | 0 |
| A5 | 15 | Native task journal, checkpoints, idempotency, crash recovery and Android Keystore | Not implemented/verified | 0 |
| A6 | 10 | Free local multimodal AI, actual model inference, speech/audio, video frames, timestamped A/V fusion, streaming output and model lifecycle | PARTIAL / IMPLEMENTED-NOT-VERIFIED: SAF model storage/integrity and LiteRT-LM adapter exist; actual model response remains unproven on-device. Alpha.18 adds permission-gated foreground AudioRecord capture. Alpha.19 enforces a 3 GB model file ceiling and a 1 GiB available-RAM preflight reserve. Alpha.20 adds explicit-consent, bounded cloud Whisper request/response transcription, single-flight upload, transcript UI, opt-out cleanup, canonical WAV validation and partial-frame sample preservation. Exact-head Node/Android CI passed; actual HONOR microphone input and live account inference are unverified. Local/continuous streaming ASR, VAD, sound events, CameraX/image/video understanding and A/V fusion remain unimplemented | 0 |
| A7 | 5 | Battery, thermal, memory, foreground restrictions and long-run stability | RAM/storage diagnostics, low-memory guard, 3 GB model-file ceiling and 1 GiB preflight reserve are implemented; the reserve is a conservative heuristic and actual model memory/thermal/battery benchmarking is pending | 0 |
| A8 | 10 | Android unit/instrumentation, emulator, HONOR device, screenshots/logs and signed APK evidence | PARTIAL / VERIFIED CI ONLY: Alpha.20 Android CI run `50009248563` passed on `bfe5d5f`: 67/67 unit tests, lint, APK assembly, identity, INTERNET/RECORD_AUDIO permissions, signature, SHA-256 and artifact upload. Node CI run `50009248321` passed: Agent Workflow sequential 171/171; strict 116/118 with two skipped and zero failures; Durable 32/32. Physical install, live Worker authentication, Whisper inference, screenshots and HONOR device testing are pending | 0 |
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
