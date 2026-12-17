# NEXUS Skydive — Android-only acceptance register

**Register version:** 1.3  
**Date:** 2026-12-17  
**Target:** HONOR ALI-AN00 / Android 15  
**Scope:** Native phone-only app; no PC connectivity or desktop dependency  
**Earned score:** **0 / 100**

This register remains evidence-gated. A source implementation or CI build does not establish runtime behavior on Android. Emulator and physical HONOR results are separate acceptance requirements.

| ID | Weight | Acceptance area | Alpha.19 state | Earned |
|---|---:|---|---|---:|
| A1 | 10 | Native Android app shell, navigation, package identity and repeatable APK | Kotlin/Compose app; Alpha.17 Android CI and APK identity/signature/checksum passed on `75ebd3a`; Alpha.19 package/version 19 requires its own CI; Alpha.18 Android CI is also tracked on its exact head. Android 15 install/launch/visual review and physical HONOR validation remain pending. Android 15 install/launch/visual review and physical HONOR validation remain pending | 0 |
| A2 | 15 | Accessibility onboarding, actual enabled/connected state, lifecycle/process restart and fail-closed service | Gate and observer logic/tests exist; real Android AccessibilityService lifecycle, process restart and OEM behavior not accepted | 0 |
| A3 | 15 | Bounded UI-tree observation, screenshot capture, redaction, freshness and target binding | Not implemented/verified | 0 |
| A4 | 20 | Exact-action approvals, policy validation, cancellation, emergency stop and user takeover | Not implemented/verified | 0 |
| A5 | 15 | Native task journal, checkpoints, idempotency, crash recovery and Android Keystore | Not implemented/verified | 0 |
| A6 | 10 | Free local multimodal AI, actual model inference, speech/audio, video frames, timestamped A/V fusion, streaming output and model lifecycle | SAF model storage/integrity and LiteRT-LM adapter exist; actual model response remains unproven on-device. Alpha.18 adds permission-gated foreground AudioRecord capture at 16 kHz mono PCM16 with explicit Start/Stop and transient frames. Alpha.19 rejects model files above 3 GB and adds a current-RAM preflight requiring file size + 1 GiB before native engine initialization; runtime behavior and actual model fit remain unverified. ASR/VAD, transcription, sound events, camera/video and A/V fusion remain unimplemented; no microphone hardware test is accepted | 0 |
| A7 | 5 | Battery, thermal, memory, foreground restrictions and long-run stability | RAM/storage diagnostics, low-memory guard, 3 GB model-file ceiling and 1 GiB preflight reserve are implemented; the reserve is a conservative heuristic and actual model memory/thermal/battery benchmarking is pending | 0 |
| A8 | 10 | Android unit/instrumentation, emulator, HONOR device, screenshots/logs and signed APK evidence | Alpha.17 Android CI passed on `75ebd3a` (unit tests, lint, APK identity/permission/signature/checksum and artifact upload); Alpha.18 Android CI and Alpha.19 CI must pass on their exact source heads. Device installation, Worker authentication, screenshots and physical HONOR testing are pending | 0 |
|  | **100** | **Total** | **No runtime acceptance points awarded yet** | **0** |

## Additional multimodal acceptance gates

- Audio/video file analysis must run locally on supported formats.
- Live microphone sessions must be explicit, visibly indicated, stoppable and denied safely without runtime permission. Alpha.18 source implements a foreground-only PCM capture control path; Android runtime behavior remains unverified. Alpha.19 model admission checks are source-level only and require Android memory/engine qualification. Camera acceptance remains outstanding.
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
