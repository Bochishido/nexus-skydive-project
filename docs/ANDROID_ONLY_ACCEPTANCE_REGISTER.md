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

## Alpha.23 chat and companion portal — exact-head CI evidence

**Source:** `feature/m1-chat-portal-foundation`  
**Commit:** `6482ab6b79a5f9c163ed9e6e1c68a826e3166037`  
**Draft PR:** [#14 — Alpha.23: local chat foundation and companion portal](https://github.com/Bochishido/nexus-skydive-project/pull/14)

- Android CI: [run 50043914366](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50043914366) — SUCCESS on the exact commit.
- JVM results: **78 passed, 0 failures, 0 errors, 0 skipped**, across 13 test suites. The seven new `ChatHistoryPolicyTest` cases cover Burmese-English/newline round-trip, bounded history, safe Unicode truncation/tail selection, app-private store read/write and invalid-header rejection.
- Lint: completed successfully; 8 non-blocking SARIF findings (3 target/dependency-version notices and 5 KTX usage suggestions); 0 lint errors.
- Debug APK assembly, identity, required permission, v2 signature, SHA-256 verification and artifact upload all passed.
- APK artifact: `nexus-skydive-android-alpha-23-debug`, ID `17111076010`; APK size **98,370,075 bytes**.
- APK SHA-256: `2d67a8529027dd38a5a33032468de27d0c8d0e436049b942cc893a129c7e8da8`.
- Signing: workflow-generated Android debug certificate, certificate SHA-256 `4e18736395f384af6cd506ebdcde03359b62842c5878e46c11021e4471a2146e`; v2 APK signature verified. This is not a production signing identity.
- Test/lint report artifact: `nexus-skydive-android-alpha-23-test-reports`, ID `17110352342`.
- Node CI: [run 50043914451](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50043914451) and PR-level [run 50043920993](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50043920993) — SUCCESS on the exact commit.

### Alpha.23 acceptance classification

- **A1 — PARTIAL / CI-VERIFIED:** Chat route, Compose screen, package identity and debug APK built and cryptographically checked. No Android emulator installation or physical HONOR installation evidence exists.
- **A6 — PARTIAL / SOURCE + UNIT-TEST VERIFIED:** A local text-chat path now calls the existing LiteRT-LM streaming runtime, updates partial response text, supports cancellation and persists bounded bilingual transcript/context. No real `.litertlm` model response, Burmese/English quality benchmark, TTS, streaming ASR, VAD or live voice acceptance is claimed.
- **A8 — PARTIAL / CI-VERIFIED:** 78/78 unit tests, lint, APK, identity, permissions, signature and checksum passed. Emulator and HONOR runtime gates remain outstanding.
- The companion portal, selectable name and compact character mode are source/build verified only; visual fidelity, accessibility, interaction and performance are not device-accepted.
- The app still has no working universal Android action executor; AccessibilityService remains a lifecycle bootstrap, not general app control.
- **Earned Android runtime score remains 0/100.** Source implementation and CI evidence do not satisfy physical-device runtime acceptance.

## Alpha.24 M1 companion and camera refinement — exact-head qualification pending

**Branch:** `feature/m1-chat-portal-foundation`  
**Development version:** `0.1.0-alpha.24`  
**Source checkpoint at record creation:** `74f37d339b634dd652398cc6ad256bccca663ec4`  
**Draft PR:** [#14 — local chat foundation and companion portal](https://github.com/Bochishido/nexus-skydive-project/pull/14)

- Adds lightweight Compose breathing/blink animation and upper-body arm/hand silhouettes to the persistent companion drawing.
- Adds explicit front/back CameraX selection and safe in-session switching; the switch is blocked during still capture/image analysis.
- Adds the missing BOM-managed Compose Animation dependency after the Alpha.24 first build exposed an unresolved `rememberInfiniteTransition` symbol. The failed run is [50045498543](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50045498543) on predecessor head `4e7378191a64794e72bcdfdcba64bbe116341e57`; it is a confirmed compile failure, not a green build.
- Requalification after the dependency correction is running on exact commit `74f37d339b634dd652398cc6ad256bccca663ec4`. Do not mark Alpha.24 APK or lint as passed until the latest head's Android job completes.
- Physical camera switching, drawing performance, visual fit, and HONOR camera compatibility remain unverified.

A1/A8 remain CI-only/partial until the Android APK is installed and exercised. A6 remains source/test-only for local text-chat plumbing; no model response, bilingual speech, ASR, TTS or live A/V result has been accepted. The Android runtime score remains **0/100**.

## Alpha.24 chat-stream follow checkpoint

**Source branch:** `feature/m1-chat-portal-foundation`  
**Source commit:** `5f1bf4b0ec91af235430ec9d295da1189e01298c`  
**Draft PR:** [#14 — Alpha.24: chat portal foundation and streaming transcript UX](https://github.com/Bochishido/nexus-skydive-project/pull/14)

- The existing Alpha.23 local chat and companion portal are continued on the Alpha.24 app version (`0.1.0-alpha.24`, versionCode 24).
- Chat transcript scrolling now follows text appended to the active assistant message while the newest message remains visible; it does not force-follow when the user has scrolled back into older messages.
- The follow decision is isolated in `ChatHistoryPolicy.shouldAutoFollowStreamingMessage` and has a JVM test covering latest-visible, not-visible, empty-list and invalid-index cases.
- CameraX front/back lens switching is present in the same M1 branch; capture and analysis must be idle before switching.
- Exact-head Node CI passed: push run [50046255413](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50046255413) and PR run [50046265746](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50046265746). Both completed Skydive normal/strict, Durable, Core root, Core Agent Workflow and Core–Skydive integration suites successfully.
- Android CI run [50046255349](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50046255349) was cancelled twice: first during Android SDK setup, then after Gradle started. The Gradle test/lint/APK task did not finish. **No Alpha.24 APK or final-head Android test result is claimed.**
- The earlier Alpha.23 artifact (ID `17111076010`, SHA-256 `2d67a8529027dd38a5a33032468de27d0c8d0e436049b942cc893a129c7e8da8`) is not an artifact of this Alpha.24 head and must not be substituted as the latest build.
- No emulator installation, physical HONOR installation, real model response, streaming ASR, VAD, Burmese/English TTS, screen sharing or universal app actions are accepted by this checkpoint.
- Earned Android runtime score remains **0/100**. Source implementation, Node CI, Android CI and physical-device acceptance remain separate evidence categories.

## Alpha.25 M0 model-import optimization — CI qualified

**Source branch:** `feature/m1-chat-portal-foundation`  
**Android source commit:** `a223bf941a5a7a6476b2e09e223eb1b5b81dc655`  
**Draft PR:** [#14 — Alpha.25: chat stream UX and faster local model import](https://github.com/Bochishido/nexus-skydive-project/pull/14)  
**App version:** `0.1.0-alpha.25` / versionCode 25  
**Android CI:** [run 50049439878](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50049439878)

### Verified implementation

- `LocalModelStore` now copies with a 512 KiB buffer rather than 128 KiB.
- The complete initial free-space/declared-size preflight remains mandatory.
- Known-length imports recheck storage every 16 MiB; unknown-length streams recheck every 8 MiB. Each periodic check still reserves the remaining declared bytes (when known) plus the configured 256 MiB headroom.
- Streamed SHA-256, size caps, cancellation checks, temporary-file cleanup, existing-model preservation and atomic activation remain in place.
- The policy is isolated in `ModelImportStoragePolicy`; policy boundaries and failure cases are unit-tested. `LocalModelStoreTest` also verifies a multi-chunk known-size import does not query storage once per copy buffer.
- This changes the query cadence, not the storage safety reserve. No real-device throughput or inference-startup improvement is claimed without an HONOR benchmark.

### Exact-head CI results

- Android workflow passed unit tests, lint, debug APK assembly, package/version/permission/signature/checksum validation and artifact upload.
- JUnit report: **85 tests across 15 classes; 0 failures, 0 errors, 0 skipped**.
- Lint: 9 warnings, 0 errors. Remaining findings are target-SDK/dependency-age and KTX/style recommendations.
- Node push CI [50049439889](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50049439889) and PR CI [50049443623](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50049443623) passed Skydive normal/strict, Durable, Core root, Agent Workflow and Core–Skydive integration suites.
- APK SHA-256: `ee65d29e4c97cca2a8476883f004ed1c8c666d380c60e1b76f555d2761e7493d`.
- APK signer certificate SHA-256: `8915dfec229ba8049b31a1afbbe6af3e91f65b4b2ac813fb6e7a5f3705531dc6`.

### Completion register

| Milestone | Current state | Evidence boundary |
| --- | --- | --- |
| M0 — Repository/APK audit | **PARTIAL / VERIFIED SOURCE + CI** | Live repository, current PR/branches, docs, Android workflow, APK and reports inspected. No physical-device audit. |
| M1 — Chat and portal UX | **PARTIAL / BUILD + UNIT TEST** | Local chat, bounded transcript, stream follow, persistent in-app portal and camera lens switch exist. No HONOR visual/interaction acceptance. |
| M2 — Burmese-English live voice | **NOT ACCEPTED** | AudioRecord/PCM and optional bounded Core chunk transcription exist. No streaming ASR, VAD, TTS, barge-in or bilingual speech benchmarks. |
| M3 — Live vision/screen | **PARTIAL** | User-started CameraX preview and one-shot local image analysis exist. No continuous A/V or MediaProjection screen sharing. |
| M4 — AI/Core orchestration | **PARTIAL** | Local LiteRT-LM runtime and optional Core connection exist; task endpoint is proposal-only. No autonomous provider fallback. |
| M5 — Universal Android operator | **NOT ACCEPTED** | Accessibility service bootstrap only; no general UI tree observation, action executor or verified cross-app workflow. |
| M6 — Optimization/reliability | **PARTIAL / UNIT TESTED** | Import storage-query cadence optimized and regression-tested. Model initialization timings, RSS, battery and thermal performance still need HONOR measurements. |
| M7 — Final qualification/APK | **PARTIAL / CI QUALIFIED** | Alpha.25 debug APK built and cryptographically checked by CI. No emulator installation or physical HONOR installation/acceptance. |

**Earned Android runtime score remains 0/100.** Source, JVM tests and CI packaging do not satisfy runtime/device acceptance.

### Debug-signing continuity warning

The debug APK uses a runner-generated certificate. Alpha.25's signer differs from Alpha.24's, so in-place upgrades between these CI builds can be rejected by Android. Do not uninstall a previously installed build without exporting the app-private model and chat data. A stable user-owned signing key has not been configured.

## Alpha.26 M1 local chat photo attachments — CI qualified

**App source commit:** `3630b879618145600bb461b506c20751b3196bf8`  
**Branch:** `feature/m1-chat-portal-foundation`  
**Draft PR:** [#14 — Alpha.26: local photo chat attachments and model-import optimization](https://github.com/Bochishido/nexus-skydive-project/pull/14)  
**App identity:** `com.bochishido.nexus.skydive`, `0.1.0-alpha.26`, versionCode 26  
**Android CI:** [run 50051958268](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50051958268)

### Verified source changes

- Chat composer now opens Android's system content picker for JPEG, JPG, PNG and WebP photos.
- Source images are limited to 24 MiB. The existing EXIF normalization/resize path produces a maximum 1,280-pixel image and the existing 6 MiB local model-input cap.
- Photo analysis uses the existing LiteRT-LM `streamMultimodal` path; no photo upload, network transport or persistent original photo is added.
- The selected image is copied to app-private cache only for the inference request. Copy observes coroutine cancellation, enforces the cap while streaming, deletes the source on every exit path, deletes the normalized image after the request, and cleans stale chat image cache files on next app startup.
- Only a bounded display filename is shown in the composer; the saved transcript receives the generic `[Photo attached]` marker, not the URI, path or image bytes.
- Added three JVM policy tests for supported MIME types, 24 MiB size bounds and safe display names.
- Alpha.25's model import copy-buffer/storage-recheck optimization remains included.

### Exact-source CI and artifact verification

- Android run [50051958268](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50051958268) completed successfully: unit tests, lint, debug APK assembly, identity/permission/signature/checksum validation and artifact uploads.
- JUnit: **88 tests across 16 classes; 0 failures, 0 errors, 0 skipped**. `ChatImageAttachmentPolicyTest` passed all 3 tests.
- Lint: **8 warnings and 1 hint; no lint errors**. Findings concern target SDK, dependency update suggestions, state autoboxing and KTX recommendations.
- Node push CI [50051958435](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50051958435) and PR CI [50051964581](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50051964581) both passed Skydive normal/strict, Durable, Core root, Agent Workflow and Core–Skydive integration suites.
- APK SHA-256: `aa7c4107b61618e43a15dcae4e72c384e4f1ab7dce7621263a118c7443a53502`.
- APK size: 98,402,847 bytes.
- APK v2 signature verified; debug signer certificate SHA-256: `0bc4e13087aa35ab9f84dd9ba15f308c2efc797deac552f7c42c1f9beb3d0d80`.
- APK artifact ID `17116677317`; test/lint report artifact ID `17114099281`.

### Updated completion register

| Milestone | Current state | Evidence boundary |
| --- | --- | --- |
| M0 — Repository/APK audit | **PARTIAL / VERIFIED SOURCE + CI** | Live repository, charter, PRs, source, CI, APK and reports inspected. No physical-device audit. |
| M1 — Chat and portal UX | **PARTIAL / BUILD + UNIT TEST** | Local streaming text chat, transcript auto-follow, bounded history, persistent in-app portal, camera lens switch and local chat photo attachment implemented. No HONOR visual/interaction acceptance. |
| M2 — Burmese-English live voice | **NOT ACCEPTED** | AudioRecord/PCM and optional bounded Core chunk transcription exist. No streaming ASR, VAD, TTS, barge-in or bilingual speech benchmarks. |
| M3 — Live vision/screen | **PARTIAL** | User-started CameraX one-shot analysis and chat photo analysis exist. No continuous A/V or MediaProjection screen sharing. |
| M4 — AI/Core orchestration | **PARTIAL** | Local LiteRT-LM runtime and optional Core connection exist; task endpoint remains proposal-only. No autonomous provider fallback. |
| M5 — Universal Android operator | **NOT ACCEPTED** | Accessibility service bootstrap only; no general UI tree observation, action executor or verified cross-app workflow. |
| M6 — Optimization/reliability | **PARTIAL / UNIT TESTED** | Model import query cadence and buffered copy improved, regression-tested; no HONOR throughput, model-init, RSS, battery or thermal benchmarks. |
| M7 — Final qualification/APK | **PARTIAL / CI QUALIFIED** | Alpha.26 debug APK built, tested and cryptographically checked. No emulator installation, physical HONOR installation or runtime acceptance. |

**Earned Android runtime/device score remains 0/100.** A successful CI build and JVM tests do not prove the local model actually produces text or image responses on the target HONOR phone.

### Debug-signing continuity warning

Alpha.26's runner-generated debug signing certificate differs from Alpha.25's and earlier CI builds. Android may reject an in-place update. Do not uninstall a previously installed app without exporting the local model and chat data. A stable user-owned signing key is not configured.
