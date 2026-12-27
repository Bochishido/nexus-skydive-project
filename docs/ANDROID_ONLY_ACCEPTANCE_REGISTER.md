# NEXUS Skydive — Android-only acceptance register

**Register version:** 3.0 (current M1.5 + live-AV review overlay; historical Alpha/M1.3 records retained)  
**Snapshot:** 28 December 2026  
**Target:** HONOR ALI-AN00 / Android 15 / MagicOS 9 / ARM64  
**Current source branch:** `feature/m1-5-device-self-test`  
**Current M1.5 draft:** [PR #27](https://github.com/Bochishido/nexus-skydive-project/pull/27), stacked on [PR #26](https://github.com/Bochishido/nexus-skydive-project/pull/26)  
**Current M1.5 code-bearing SHA:** ee5ac7637005d634299100b7834a88e88bde1532 (test-harness-only changes; exact-head CI NOT RUN)  
**Live-AV review chain:** [PR #36](https://github.com/Bochishido/nexus-skydive-project/pull/36) capture foundation → [PR #37](https://github.com/Bochishido/nexus-skydive-project/pull/37) camera instrumentation; [PR #38](https://github.com/Bochishido/nexus-skydive-project/pull/38) bounded model media input → [PR #39](https://github.com/Bochishido/nexus-skydive-project/pull/39) YUV/JPEG bridge  
**Android-only product runtime score:** **0 / 100**

This register is evidence-gated. Implementation presence, a successful build, or a hosted emulator result does not establish physical HONOR behavior. The default `main` branch remains the archive-migration checkpoint; these Android PRs are open drafts and have not been merged. No production release is claimed.

## Current checkpoint summary — 22 December 2026

| Area | Current state | Evidence / boundary |
|---|---|---|
| M1.5 self-test/report source | IMPLEMENTED | In-app safe device self-test, versioned `nexus-device-self-test/v1` report, semantic validation, SHA-256 digest, app-private atomic persistence, preview/export and optional explicit GitHub upload. |
| M1.5 exact Android 15 verification | HISTORICAL BASELINE PASS; CURRENT HEAD REQUALIFICATION PENDING | Prior source 92699d224a13f87a3dd0d02db2ecc9ade133ead2, run [51017368593](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51017368593): Android build/lint/ARM64 and emulator 10/10 passed. Current head 5831f39469b7ad13556116a13a3878d4f0f59c0e includes structured report preview, fixed page viewport, scroll-boundary screenshots, and UI geometry assertions. Exact-head Android [51129194754](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129194754), Node [51129188790](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129188790), Security [51129189024](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129189024) were active at last refresh. |
| Mandatory visual QA | DOCUMENTED; COVERAGE ROLLOUT IN PROGRESS | Workflow docs/ANDROID_VISUAL_QA_WORKFLOW.md; issue [#40](https://github.com/Bochishido/nexus-skydive-project/issues/40). Main destinations now have geometry assertions; Tasks has separate top/header and bottom/navigation boundary assertions with screenshots. Full safe-control matrix remains outstanding. |
| Diagnostic report preview | FIX COMMITTED; EXACT-HEAD SCREENSHOT RECHECK PENDING | Validated structured app/build, device, capability, check and limitation sections; original serialized bytes remain export/upload source. Regression test rejects raw JSON preview. Issue [#41](https://github.com/Bochishido/nexus-skydive-project/issues/41). |
| Live camera capture | SOURCE IMPLEMENTED; EMULATOR RECHECK IN PROGRESS | PR #37 current head eb761911ca4c7f4ecf54f3b2fcdcbf3c8d8d6b12: Node PASS, Android build/JVM/lint/ARM64 PASS; emulator still running [51127857177](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857177). All three CodeQL analyzers and Gitleaks PASS; Dependency Review blocked by issue #31. |
| In-memory multimodal model input | SOURCE IMPLEMENTED; INTEGRATION INCOMPLETE | PR #38 adds bounded image/audio byte input. It is a request interface, not a continuous sensor scheduler. |
| YUV-to-JPEG model image bridge | SOURCE IMPLEMENTED; EMULATOR RECHECK IN PROGRESS | PR #39 current head 74aeb94ece285a588ce405f8bbd7ccbdfd91dbc7: Node PASS, Android build/JVM/lint/ARM64 PASS; emulator still running [51127854972](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127854972). All three CodeQL analyzers and Gitleaks PASS; Dependency Review blocked by issue #31. |
| Security / dependency audit | PARTIAL; DEPENDENCY REVIEW BLOCKED | Gitleaks and CodeQL analyzers have passed on earlier live-AV heads. Dependency Review cannot run while repository Dependency Graph is disabled; issue [#31](https://github.com/Bochishido/nexus-skydive-project/issues/31). Do not call the dependency audit clean. |
| Live interruptible voice + background task continuity | NOT IMPLEMENTED | Issue [#28](https://github.com/Bochishido/nexus-skydive-project/issues/28). Current mic/ASR is foreground/chunk based; no fully qualified persistent live session service. |
| Physical HONOR qualification | NOT RUN | Issue [#29](https://github.com/Bochishido/nexus-skydive-project/issues/29). No hosted emulator result is physical ALI-AN00/MagicOS 9 evidence. |
| Optional Gemini provider | BLOCKED / NOT SHIPPABLE | Issue [#45](https://github.com/Bochishido/nexus-skydive-project/issues/45): Myanmar is absent from the official Gemini API region list; professional/business-use terms do not clear consumer personal-assistant use; unpaid-tier data use is incompatible with personal content. Keep PR #33/#34 unmerged and LiteRT-LM as only user-facing provider. |

**Acceptance rule:** the current M1.5 head and live-AV child heads must pass their own exact-head build, JVM, lint, emulator, artifact-integrity and applicable security checks. Physical HONOR, real model, live GitHub report upload and live background voice gates remain separate. Do not award runtime points until the corresponding on-device acceptance requirements are demonstrated.

---

## Historical M1.3 milestone overlay — 20 December 2026

| Gate | Current state | Evidence / boundary |
|---|---|---|
| Repository and PR lineage | VERIFIED | PRs #18–#22 remain open drafts in a stacked chain. PR #22 targets the M1.2 branch. No merge or force-push performed. |
| M1.3 store implementation | SOURCE IMPLEMENTED; CI PENDING | Bounded JSON snapshots (20 tasks; 1 MiB payload; 1.5 MiB envelope), strict schema/version validation, compare-and-set revisions, pristine admission, same-process path locking, session-aware reads/writes, atomic replace with fail-closed unsupported-filesystem behavior, corruption preservation and no-replay restart reconciliation. |
| Regression coverage | SOURCE UPDATED; CI PENDING | Store test class contains 21 tests. Covers isolated admission failures, process-session reads/writes, same-process Activity recreation, approval invalidation, uncertain dispatch recovery, corruption preservation and concurrent store instances. Overall suite totals must be read from the exact-head XML report. |
| Node CI | PASSED on code SHA | Push run [50586705953](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50586705953) and PR run [50586709433](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50586709433) succeeded on `b3a22ba6042efd0c293d7abb6ad45d25cfa00cbc`. |
| Android CI | PENDING at this snapshot | Push run [50586705952](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50586705952) and PR run [50586709434](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50586709434) were in `testDebugUnitTest lintDebug assembleDebug`. APK identity, manifest, ABI, signature, checksum and artifacts were not yet inspected. |
| M1.4 execution | NOT STARTED | M1.3 qualification is a hard prerequisite. The native task graph UI remains read-only; no task graph executor or one-shot approval capability is implemented here. |
| Emulator | NOT TESTED | No emulator installation/runtime evidence recorded for this milestone. |
| Physical HONOR | NOT TESTED | No physical HONOR ALI-AN00 / Android 15 test evidence recorded. |
| Performance / thermal / battery | NOT TESTED | No real-model latency, RAM, thermal, battery or long-run measurement recorded. |
| GitHub Release / production signing | NOT AVAILABLE | No published release found. Debug APKs are test artifacts, not production releases. |

M1.3 persistence uses an app-private JSON snapshot, not SQLite/Room and not Android Keystore encryption. SHA-256 is a corruption checksum only; it is not encryption or keyed authenticity. The store assumes one Android process and does not claim parent-directory fsync or cross-process locking. This milestone does not earn Android-only runtime points; the product runtime score remains **0/100** until device-level requirements pass.

---


**Register version:** 2.0  
**Date:** 2026-12-20  
**Target:** HONOR ALI-AN00 / Android 15  
**Scope:** Native phone-only app; no PC connectivity or desktop dependency  
**Earned score:** **0 / 100**

This register remains evidence-gated. A source implementation or CI build does not establish runtime behavior on Android. Emulator and physical HONOR results are separate acceptance requirements.

## Current source checkpoint — Alpha.33

- Working source branch: `feature/gotcha-observation-adoption`.
- Latest implementation commit: `fe2e693483a83ba3689d7938962890333ef55987`.
- Alpha.33 is a development/debug build on a draft PR. It has not been merged into `main` and is not a production release.
- Android-only runtime score remains **0/100**. CI qualifies source, unit behavior and packaging only; no physical HONOR or emulator runtime evidence is implied.

| ID | Weight | Acceptance area | Alpha.33 state | Earned |
|---|---:|---|---|---:|
| A1 | 10 | Native Android app shell, navigation, package identity and repeatable APK | PARTIAL / CI-VERIFIED: Kotlin/Compose app; Alpha.29 exact-head Android CI run `50484531785` passed on `d5b4c4136a21488ac0ca6fb8c5fd9d701431b494`; version 29, package/permission checks, ARM64-only libraries, v2 APK signature, SHA-256 and artifact upload passed. Artifact ID `17308322321`. Emulator installation and physical HONOR validation remain unverified. | 0 |
| A2 | 15 | Accessibility onboarding, actual enabled/connected state, lifecycle/process restart and fail-closed service | PARTIAL / SOURCE: user-enabled service state, one-shot external-window observation, fail-closed gate and approved app-launch path exist. HONOR lifecycle/OEM behavior is not accepted | 0 |
| A3 | 15 | Bounded UI-tree observation, screenshot capture, redaction, freshness and target binding | PARTIAL / SOURCE + JVM TESTS: Alpha.31 adds explicit one-shot external-window text observation, bounded tree extraction, password/editable-value omission, in-memory TTL, and a user-reviewed local-chat draft. Screenshot capture, target rebinding/action freshness and HONOR runtime acceptance are not complete. | 0 |
| A4 | 20 | Exact-action approvals, policy validation, cancellation, emergency stop and user takeover | PARTIAL / SOURCE + JVM TESTS: Alpha.32 adds local LiteRT-LM tool proposals with automatic execution disabled, individual approval cards, per-turn limits and a separately armed app-launch gate. Alpha.33 adds a bounded atomic local action journal and process-restart reconciliation. Only app launching is dispatched. Generic app actions and physical verification remain unaccepted. | 0 |
| A5 | 15 | Native task journal, checkpoints, idempotency, crash recovery and Android Keystore | PARTIAL / SOURCE + JVM TESTS: Alpha.33 persists up to 100 approval/action events atomically in app-private storage. Interrupted pre-dispatch approvals are cancelled; dispatch-started actions become outcome-unknown and are never replayed. No multi-step task checkpoints, full idempotency engine or Keystore-bound journal encryption is included. | 0 |
| A6 | 10 | Free local multimodal AI, actual model inference, speech/audio, video frames, timestamped A/V fusion, streaming output and model lifecycle | PARTIAL / SOURCE + CI VERIFIED, DEVICE NOT ACCEPTED: LiteRT-LM import/runtime, local streaming text chat, local one-shot image input, Nara SAR offline 1–10 second chunked ASR and Nara TTS offline voice packs exist in source. Alpha.29 adds a one-item bounded FIFO behind active Nara SAR decode. Explicit-consent Core Whisper remains request/response. Real compatible model output and bilingual ASR/TTS quality remain unverified on HONOR. True streaming ASR, VAD, turn detection, barge-in, continuous video, local video-file decoding, timestamped A/V fusion and MediaProjection remain incomplete. | 0 |
| A7 | 5 | Battery, thermal, memory, foreground restrictions and long-run stability | RAM/storage diagnostics, low-memory guard, 3 GB model-file ceiling and 1 GiB preflight reserve are implemented; the reserve is a conservative heuristic and actual model memory/thermal/battery benchmarking is pending | 0 |
| A8 | 10 | Android unit/instrumentation, emulator, HONOR device, screenshots/logs and signed APK evidence | PARTIAL / VERIFIED CI ONLY: Alpha.29 Android CI run `50484531785` passed on `d5b4c4136a21488ac0ca6fb8c5fd9d701431b494`: 116/116 JVM tests across 24 suites, zero failures/errors/skips; lint, APK assembly, package/version, ABI, permissions, v2 signature, SHA-256 and artifact upload passed. Node CI `50484531776` also passed on the same SHA. No emulator or physical HONOR runtime pass is recorded; actual model response, live speech, camera behavior, screenshots and performance remain pending. | 0 |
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

## Alpha.29 bounded offline ASR — exact-head qualification

- Source branch: `feature/alpha29-bounded-offline-asr`; exact CI source SHA: `d5b4c4136a21488ac0ca6fb8c5fd9d701431b494`.
- Android CI: [run 50484531785](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50484531785) — SUCCESS. Node CI: [run 50484531776](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50484531776) — SUCCESS on the same SHA.
- JVM results: **116 passed, 0 failures, 0 errors, 0 skipped**, across 24 test suites. The three new `BoundedAudioChunkQueueTest` cases cover fixed capacity/FIFO order, draining and invalid capacity.
- Android lint completed successfully. SARIF contains 19 informational findings (including target/dependency update notices and non-blocking suggestions); no lint failure blocked the build.
- Gradle `testDebugUnitTest lintDebug assembleDebug` completed successfully. APK identity is `com.bochishido.nexus.skydive`, version `0.1.0-alpha.29`, versionCode 29; min SDK 30, target SDK 35, compile SDK 36; only `arm64-v8a` native libraries are packaged.
- APK v2 signature verification passed. Signing identity is the CI-generated Android debug certificate; certificate SHA-256: `7ff37f50faea23e1e1cfb76eb47033b894a91919e0da16b9610bb4526743553b`. This key is ephemeral and not a production signing identity.
- APK artifact [nexus-skydive-android-alpha-29-debug](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50484531785/artifacts/17308322321), artifact ID `17308322321`; APK size **103,068,649 bytes**; APK SHA-256 `470f6d9774f4c7f84a6febda7640b15d3982d1ffa8aed3eb3501be681169d66a`.
- Test/lint reports artifact ID `17308257456`.
- Alpha.29 queue behavior is deliberately bounded: one active local decode plus one pending completed chunk; newer chunks are dropped and counted at capacity; pending and completed PCM buffers are cleared/zeroed on cleanup. It remains chunked ASR, not streaming ASR or a live voice session.
- No emulator installation, physical HONOR ALI-AN00 installation, real compatible local model response, Burmese-English WER/CER benchmark, TTS quality test, camera run or device performance measurement was captured. The earned Android runtime score remains **0/100**.
- Detailed slice report: [Alpha.29 bounded offline ASR QA](ALPHA29_BOUNDED_OFFLINE_ASR_QA.md).


## Alpha.32/33 source and CI evidence

- Alpha.32 exact-head commit: `c86b4ca031b57f9da2aba4ad6895b62e7aba9935`.
- Android CI passed: [run 50571391588](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50571391588). The inspected XML reports contain 136 tests across 28 suites, zero failures/errors/skips. Debug APK artifact ID `17343697851`; checksum `49f9edd0fcf6c8d8db4ff4225a3bc20a58572f709543419b552907d1ae30c4fa`.
- Node CI passed: [run 50571391609](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50571391609).
- Alpha.33 introduces six additional journal tests. Exact-head Android/Node CI for the current Alpha.33 head must pass before marking it CI-qualified.
- Alpha.33 app version is `0.1.0-alpha.33`, package `com.bochishido.nexus.skydive`, ARM64-only. The workflow Build Info version string is synchronized to the Gradle version.
- Android runtime acceptance remains **0/100** pending emulator and physical HONOR evidence.


---

## M1.5 overlay — Android self-test and emulator evidence bridge

**Observation date:** 2026-12-21  
**Canonical PRs:** [#26 Android 15 emulator pipeline](https://github.com/Bochishido/nexus-skydive-project/pull/26) and [#27 Device Self-Test/report export](https://github.com/Bochishido/nexus-skydive-project/pull/27). Both remain open/draft. This overlay supersedes the older M1.3/M1.4 snapshot above for M1.5 status only; historical records remain intact.

| M1.5 gate | Required evidence | Status at this record |
|---|---|---|
| M15-01 Branch ancestry | PR #27 head descends from PR #26 head without force-push | PASS: merge commit `777572a720fb37168c6ce00058dcfa63e4912d7b`, parents `d17c7a5f0abf828e450a1195efc80945ff8f095c` and `d31a96e16f561af69b246dc66c7d82d7d02059d2`; PR #27 is 29 ahead / 0 behind |
| M15-02 Android build/unit/lint | Exact final SHA Android build, JVM XML, lint and ARM64 APK checks | PENDING exact final-head CI |
| M15-03 Emulator installation | App and instrumentation APK checksum, install and package identity | PENDING exact final-head CI |
| M15-04 Android 15 instrumentation | Navigation, self-test, report persistence/preview, task denial, emergency stop, process recreation and failure propagation | PENDING exact final-head CI; prior failure happened before install/instrumentation |
| M15-05 Diagnostic report integrity | Schema, field bounds, 32 KiB limit, payload SHA-256 and app-private persistence | IMPLEMENTED; exact-head tests pending |
| M15-06 Privacy | No credentials, chat/prompt, raw media, clipboard, contacts, notifications, location or unique device IDs in report | Source allowlist and CI report-field validation implemented; exact-head execution pending |
| M15-07 Report sharing | Full report preview before explicit Android Sharesheet destination selection | IMPLEMENTED; exact-head instrumentation pending |
| M15-08 Secure GitHub relay | Authenticated server-side relay with repository-scoped GitHub App credential | BLOCKED / NOT CONFIGURED; do not claim automatic upload. Sharesheet fallback remains available |
| M15-09 Expanded safety/recovery qualification | Approval/denial/expiry, emergency stop, duplicate prevention, interrupted action recovery, permission denial and process recreation | PARTIAL: Android instrumentation now covers local task denial, emergency stop and force-stop/relaunch disarm; JVM policy/journal/recovery suites cover expiry, one-shot/duplicate consumption and interrupted-action no-replay. Approval-grant dispatch remains intentionally untested with a live external action. |
| M15-10 Final ARM64 candidate | Package/version/ABI/signature/checksum/provenance and successful final artifact upload | NOT RUN |
| M15-11 Physical HONOR | Real report and observed behavior on HONOR ALI-AN00 / Android 15 | NOT VERIFIED ON DEVICE |

### M1.5 failure record and repair

Android run [50776409960](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50776409960) on SHA `3603a86107aaa72781c66239ea3dc226704d2ccb` passed Android build, unit tests, lint and ARM64 APK verification. The Android 15 emulator booted, but the runner script received an empty `GITHUB_WORKSPACE` and failed creating its evidence directory before installing APKs or starting instrumentation. This is classified as a workflow environment failure, not an app failure.

The workflow now derives its workspace from the action's actual current directory, validates the downloaded APK checksums, installs both APKs, captures instrumentation output, correctly distinguishes normal instrumentation completion from test failure, and retains screenshots/logs through an EXIT trap. The Device Self-Test UI now provides a scrollable full-report preview before opening the Sharesheet. Instrumentation validates report persistence, schema, digest and share-handler availability.

### Exact-head CI state at the time of this record

- Reconciled source head before documentation follow-up: `777572a720fb37168c6ce00058dcfa63e4912d7b`.
- Node CI run [50825601676](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50825601676): queued.
- Android CI run [50825601916](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50825601916): pending.
- The above runs do not qualify later documentation commits. Final M1.5 software acceptance requires complete green results against the exact final candidate SHA.
- No M1.5 completion percentage is awarded yet. A numerical score will be calculated only from verified final-head acceptance evidence, not from source presence or pending CI.
- The overall Android product runtime score remains 0/100 until the physical-device and remaining product runtime hard gates are independently accepted.


**Latest instrumentation source checkpoint:** `95760cd4c17a1c190d73ef6a6cc35ae11a42d95d`. It adds a second Android instrumentation scenario for deterministic local task creation/acceptance, approval denial, emergency stop and process recreation. Camera/microphone remain denied in the emulator and the report records that state without requesting permissions. This source is not accepted until its exact-head Android 15 workflow passes.

The report serializer regression suite now also covers malformed source SHA, duplicate diagnostic IDs, excess limitations, inconsistent model readiness and invalid thermal state. The final workflow candidate artifact is named `nexus-skydive-m1-5-arm64-debug-candidate` and contains `NEXUS_Skydive_M1_5_Alpha33_ARM64_debug.apk`; it remains a CI debug candidate until exact-head build/signature/checksum and upload evidence pass.

### Stacked PR repair follow-up

PR #26's own Android run `50776399465` showed the same empty `GITHUB_WORKSPACE` failure after the Android build/unit/lint/ARM64 job passed. PR #26 now has the same workspace-resolution and failure-evidence repair at `3a32d466dbd141dd407b5168e35686e7fd8c547f`. PR #27's latest stack reconciliation is merge commit `a19cf4db581bdb9dfcfed6351dfa075e3d6a9ee0`, whose parents are the prior PR #27 head `61e7f2a37714b79ea09d9cf10788ddb19125ae1f` and PR #26 head `3a32d466dbd141dd407b5168e35686e7fd8c547f`. PR #27 is 42 ahead / 0 behind its PR #26 base. PR #26 remains open/draft and PR #27 remains open/draft. Exact-head requalification for this updated stack is pending; no new emulator PASS is recorded.

### CI event isolation follow-up

The Android workflow concurrency group now includes the event type (`push` versus `pull_request`) to prevent one event from cancelling the other for the same branch. This is committed to PR #26 at `d8f962541c82243d9f37188f67f007fb3b86bb53` and included in PR #27 head `b8e84bd92c827dc867a3e97f664cdcafb53b310d`. PR #27 is 47 commits ahead and 0 behind its PR #26 base. The exact-head PR #27 Android and Node runs `50826884958` and `50826885011` were queued at record time; PR #26 Android run `50826848661` was in progress. Final acceptance remains pending exact-head results.

### Exact-head Node CI evidence trigger

The Node workflow now runs on documentation-only M1.5 changes as well as source changes. This removes the previous `paths-ignore` exclusion for docs so the final acceptance/evidence SHA can receive a real Node regression run. The workflow change is in PR #27 commit `9fb9482b24c390046db5e3c3bf5d1a28069b6d4c`; the following documentation commit triggers both Node and Android CI for the final branch head.

### Final emulator runner execution-model correction

The failed reruns revealed that the emulator action invokes each `script` line in a separate `/usr/bin/sh -c` process. A multi-line shell block therefore loses variables and cannot contain a multi-line `if`; the observed error was `Syntax error: end of file unexpected (expecting "fi")`. The final fix extracts the stateful logic to `scripts/ci/run-android-emulator-tests.sh` and invokes it as a single command with the GitHub workspace passed explicitly. PR #26 head is `c8ac5cb307d88d4323e541750782de064649eaf9`; PR #27 head is `a312bae23304193e9c32554079f9955ea336bb7a` (57 ahead / 0 behind, mergeable). Exact-head requalification for this runner is pending.

The M1.5 debug app launcher/accessibility labels now read `NEXUS Skydive M1.5 Test`. The package remains `com.bochishido.nexus.skydive.m14test`, version `0.1.0-alpha.33` (versionCode 33), and debug-signed. This identity must be verified again in the final candidate APK; it is not a production-signed release.

### Android Compose navigation locator correction

The single-process emulator runner passed workspace resolution, APK checksum verification, app/test APK installation and instrumentation startup. The first UI test then failed because its locator required the Compose text node to report `isClickable`; the clickable action belongs to its parent. The visible navigation labels were present in screenshot `00-home.png` (artifact `17449368781`). Fix commit `8fa37155e4552746dd16828bb03ed6103f56a139` removes the text-node clickability requirement. The test must be rerun on the latest head before this gate can pass.

### Latest M1.5 exact-head evidence update (2026-12-21)

| Gate | Evidence | Status |
|---|---|---|
| Android JVM/unit suite | Run 50829000112, commit `7b335cc0920373927d4b306fd9c43a8c92747063`; 37 XML suites / 278 tests / 278 pass / 0 fail / 0 skipped | PASS on that SHA |
| Android lint | Same run; lint task and SARIF/HTML reports produced | PASS on that SHA |
| ARM64 debug APK build/identity/signature | Artifact 17449747208; package `com.bochishido.nexus.skydive.m14test`, 0.1.0-alpha.33 / 33, arm64-v8a only, APK SHA-256 `3616990a55949db95b67fae790c14d41873edef310a348032dcdef1d97e6eea6`, debug v2 signature verified | PASS on that SHA; not final |
| Node CI | Run 50829000247 on same SHA | PASS |
| Android 15 instrumentation | Run 50829000112; 2 tests / 2 failures caused by UiAutomator text lookup failure at test lines 58 and 166 | FAIL |
| Self-test report on emulator | Not generated because navigation test stopped before Settings/self-test | NOT VERIFIED |
| Exact-head runner repair | Commit `04a5af179e0c46b6525574799038d9e7663f10f4`; UiAutomator selector correction, JUnit XML output and digest recomputation | IMPLEMENTED; exact-head CI pending |
| Physical HONOR ALI-AN00 | No device run | NOT VERIFIED ON DEVICE |

The prior emulator evidence is retained at artifact 17449692725. Do not treat its initial screenshot as proof of navigation or self-test. Unit tests cover approval expiry, duplicate consumption, emergency stop, process-death recovery and privacy serializer rules; those are JVM-level deterministic tests, not Android runtime interaction evidence.


## M1.5 overlay continuation — self-test GitHub reporting source (2026-12-22)

This entry supersedes the M15-08 source status in the 2026-12-21 snapshot; it does not supersede the exact-head CI/device gates.

| M1.5 gate | Required evidence | Status at this record |
|---|---|---|
| M15-01 Branch ancestry | PR #27 descends from PR #26 without force-push | Existing ancestry retained; current PR heads to be refreshed after relay commit |
| M15-02 Android build/unit/lint | Exact-head Android build, JVM XML and lint | BLOCKED on prior head by Gradle Compose plugin version propagation; fallback pinned to Kotlin 2.4.21 in source, exact-head rerun pending |
| M15-03 Emulator installation | Install both checksum-verified APKs | NOT RUN for relay source head |
| M15-04 Android 15 instrumentation | Existing nine M1.5 scenarios plus GitHub Keystore credential lifecycle | Ten instrumentation tests are configured in source; exact-head emulator run pending |
| M15-05 Diagnostic report integrity | Bounded schema, payload digest, persistence and preview | Existing implementation plus CI validation; exact-head verification pending |
| M15-06 Privacy | Allowlisted report excludes chat, prompt, media, location, credential and unique identifiers | Source design and public-repository disclosure in UI/docs; exact-head tests pending |
| M15-07 Report export | Android Sharesheet remains an explicit local export option | Implemented in source; exact-head emulator test pending |
| M15-08 Direct GitHub report relay | Keystore token store, exact repository check, fixed HTTPS client, dedicated branch and explicit per-report upload | IMPLEMENTED IN SOURCE; mocked tests and emulator credential test added, exact-head CI pending; no live token/upload |
| M15-09 Safety/recovery | Approval, denial, emergency stop, duplicate protection and process recovery | Existing JVM and emulator source; exact-head requalification pending |
| M15-10 ARM64 candidate | Exact-head package/version/ABI/signature/checksum/artifact | NOT RUN for relay source head |
| M15-11 Physical HONOR | Real handset install and report | NOT RUN |

**Public-repository disclosure:** GitHub API reports this repository as public. Any report successfully uploaded to its report branch is publicly readable. The in-app UI warns about this and requires both a configured fine-grained token and an explicit upload tap after preview. The report includes app/source identity, device model/manufacturer, Android API, bounded memory/storage/thermal information, capabilities and diagnostic status only. No actual physical report has been uploaded.

No M1.5 completion percentage is awarded from source presence. The relay's source implementation is not a PASS until exact-head CI, emulator, APK integrity and a configured, user-approved live upload have independently completed. Physical HONOR acceptance remains separate.


### 2026-12-22 M1.5 self-test report integrity follow-up

The report now emits stable diagnostic failure codes for selected failed local checks, and the persisted/exported report validator re-applies the complete typed semantic constraints, not only shape/digest checks. Tampered failure codes and app metadata with recomputed digests are now explicitly rejected in JVM tests. Exact-head CI/emulator qualification is pending.


M1.5 follow-up: diagnostic outcome mapping now explicitly distinguishes a user-cancelled smoke test from a failed inference. Raw exception text is not included in report JSON; stable failure codes are. The mapping has unit tests, pending exact-head CI.


## 2026-12-22 — Current M1.5 branch and qualification reconciliation

**Active source:** `341d0a07761c7ed18597556ea0e6a4cd6bee4daf` on `feature/m1-5-device-self-test`. **PR chain:** #27 (draft) → #26 (draft) → #23 (draft) → #22 (draft) → #21 (draft) → #20 (draft). PR #27 compares 136 commits ahead / 0 behind PR #26. None of these implementation PRs is merged. The default `main` branch remains at archive-migration commit `cb2129b51e9f6caab85eb1863753ce156f3e01c4`; the active Android implementation is not on `main`.

### Latest exact-head runs

| Check | Run / SHA | Status at this snapshot |
|---|---|---|
| Node CI | [51005447499](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51005447499), `341d0a07761c7ed18597556ea0e6a4cd6bee4daf` | PASS |
| Android push | [51005442129](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51005442129), `341d0a07761c7ed18597556ea0e6a4cd6bee4daf` | IN PROGRESS |
| Android PR | [51005447471](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51005447471), `341d0a07761c7ed18597556ea0e6a4cd6bee4daf` | IN PROGRESS |
| Security Analysis | [51005447444](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51005447444), `341d0a07761c7ed18597556ea0e6a4cd6bee4daf` | IN PROGRESS; Dependency Review already FAILED before analysis because Dependency Graph is disabled |

The same source SHA currently has duplicate push and pull-request Android workflows. This is still tracked by issue #30.

### Exact previous emulator failure and current repair

Run [51003524276](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51003524276) on `5771b77556990e7fe517de2c245958f17f996ee0`:
- Android JVM/unit tests, lint and ARM64 debug APK build/identity/signature/checksum: PASS.
- Emulator bundle checksum verification and installation of app/test APKs: PASS.
- Emulator instrumentation: 10 tests total, 6 passed / 4 failed / 0 errors / 0 skipped.
- Failures were test execution issues, not the report serializer: navigation report preview did not scroll into view; Emergency Stop and process-recovery preparation reached the safety screen after the one-shot approval expired; process-recovery verification also did not scroll to the report preview.
- Report verification still passed: schema `nexus-device-self-test/v1`, 4,219 bytes, payload digest verification PASS, field allowlist PASS and privacy-field validation PASS.
- The Android Keystore credential instrumentation test passed.

Source repairs are committed on this current head:
- `SkydiveNavigationInstrumentedTest` and `ProcessRecoveryVerifyInstrumentedTest` scroll the report review control into view before tapping.
- `EmergencyStopInstrumentedTest` and `ProcessRecoveryInstrumentedTest` use the persistent bottom navigation to reach Safety/Approvals instead of repeated full-screen swipes that consumed the short approval TTL.
- No production logic, 30-second approval expiry, emergency-stop behavior or authorization policy was relaxed. The exact-head rerun above is still in progress and must decide whether these repairs are sufficient.

### M1.5 gate register

| Gate | Current classification | Evidence boundary |
|---|---|---|
| M15-01 PR ancestry | PASS | #27 is 136 ahead / 0 behind #26; no force-push |
| M15-02 JVM/unit, lint, ARM64 build | PASS on prior SHA; PENDING on current SHA | Prior run 51003524276; current runs 51005442129 / 51005447471 pending |
| M15-03 emulator install and APK bundle | PASS on prior SHA; PENDING on current SHA | Prior emulator checksums/install passed; latest run pending |
| M15-04 Android 15 instrumentation | FAIL on prior SHA; FIX COMMITTED, PENDING RERUN | 4/10 failed on 5771b775; current test changes are in 341d0a |
| M15-05 report schema, digest and app-private persistence | PASS on prior emulator run; PENDING current SHA | Report 4,219 bytes; digest/allowlist/privacy validation PASS |
| M15-06 diagnostic privacy | PASS on prior emulator run; PENDING current SHA | Allowlisted fields exclude chat, prompt, media, location, credentials and unique identifiers |
| M15-07 preview and Android Sharesheet | PARTIAL | Source implemented; button scroll locator fixed; current instrumentation pending |
| M15-08 direct GitHub report upload | SOURCE IMPLEMENTED; LIVE UPLOAD NOT RUN | Mocked HTTP tests and Keystore credential lifecycle; no real token/upload |
| M15-09 safety/recovery | PARTIAL; FIX COMMITTED, PENDING RERUN | Prior emulator approval/recovery screens failed after approval TTL; JVM policy/journal suites cover expiry, one-shot use and no-replay |
| M15-10 final ARM64 candidate | PASS on prior SHA; PENDING current SHA | Prior artifact was debug-signed, side-by-side test package, not a production release |
| M15-11 physical HONOR ALI-AN00 | NOT RUN | No handset evidence; emulator is not physical qualification |

No M1.5 completion percentage is awarded from implementation presence or a prior-SHA run. Recalculate only from complete current exact-head evidence.

### Security and repository blockers

- Gitleaks passed on the current source SHA; CodeQL completion is tracked by run 51005447444.
- Dependency Review cannot execute because GitHub reports `GITHUB_DEPENDENCY_GRAPH_ENABLED=false`. Issue #31 tracks the required repository setting. This is BLOCKED, not a vulnerability finding and not evidence that dependencies are clean.
- Repository is public. Any uploaded device report is publicly readable. The app warns about this and requires explicit upload after report preview.
- Main branch protection is disabled. Active PRs remain open/draft and no merge/release action is authorized.
- Physical HONOR qualification remains NOT RUN (issue #29). Live background voice/task runtime remains unfinished (issue #28). Duplicate push/PR runs remain open (issue #30). Gemini provider work is separate and not included in M1.5 (issue #32; PR #34 is non-mergeable against an older M1.5 base).


## 2026-12-22 mandatory Android visual QA overlay

| Gate | Current classification | Evidence / boundary |
|---|---|---|
| VQA-01 Visual QA workflow definition | DOCUMENTED; rollout incomplete | [docs/ANDROID_VISUAL_QA_WORKFLOW.md](ANDROID_VISUAL_QA_WORKFLOW.md); tracking issue [#40](https://github.com/Bochishido/nexus-skydive-project/issues/40). |
| VQA-02 M1.5 Android 15 deterministic instrumentation | PASS on source SHA `92699d224a13f87a3dd0d02db2ecc9ade133ead2` | [Run 51017368593](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51017368593): 10/10 tests, 0 failures/errors/skips; report digest/schema/privacy validation PASS. |
| VQA-03 Screenshot artifact visual inspection | PARTIAL; defect found | Artifact `17530691665` inspected. The report preview is a dense raw JSON block; [issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41) tracks the fix. Do not claim all routes/controls have a completed visual review. |
| VQA-04 Full route/control screenshot coverage | IN PROGRESS | Existing M1.5 tests cover navigation, safety, task proposal/approval and report flows; issue #40 tracks full screen, interaction, scroll, keyboard and failure-state coverage. |
| VQA-05 Physical HONOR visual/runtime review | NOT RUN | Issue #29; emulator evidence does not qualify HONOR ALI-AN00 / MagicOS 9. |

No additional Android runtime acceptance points are awarded by writing the workflow or passing the emulator suite. Update this overlay only with exact-head artifacts and actual screenshot review evidence.


## 2026-12-22 — visual QA / post-screenshot repair overlay

| Gate | Current classification | Evidence / boundary |
|---|---|---|
| VQA-01 Mandatory workflow | DOCUMENTED; rollout in progress | [Workflow](ANDROID_VISUAL_QA_WORKFLOW.md), [issue #40](https://github.com/Bochishido/nexus-skydive-project/issues/40). |
| VQA-02 Report preview rendering | IMPLEMENTED; exact-head UI verification PENDING | Structured validated report renderer commit `5326d216`; regression assertion on M1.5 head `d4b3ccc8`; [issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41). |
| VQA-03 Fixed-header/page viewport | IMPLEMENTED; exact-head UI verification PENDING | Weighted destination viewport committed to M1.5 and live AV branches; Tasks title/header geometry assertion added; [issue #43](https://github.com/Bochishido/nexus-skydive-project/issues/43). |
| VQA-04 Exact-head build/emulator | PENDING | M1.5 run [51126018642](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018642); PR #37 run [51126032340](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032340); PR #39 run [51126025816](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025816). |
| VQA-05 Complete screen/control coverage | IN PROGRESS | Issue #40; current screenshots cover only part of the safe flow matrix. |
| VQA-06 Physical HONOR | NOT RUN | [Issue #29](https://github.com/Bochishido/nexus-skydive-project/issues/29); no hosted result is a physical device pass. |

Historical baseline M1.5 source `92699d224a13f87a3dd0d02db2ecc9ade133ead2` passed 10/10 Android 15 instrumentation tests. This does not qualify the newer UI fixes. Latest exact-head Android jobs remain pending and no current M1.5/live-AV PR is UI-qualified until before/after screenshots are reviewed.


## 2026-12-23 provider compliance overlay

| Gate | Status | Evidence |
|---|---|---|
| GEM-01 Direct Gemini API build | PENDING exact-head CI | PR #34 head `8c57be549d13686501bc373da7e1cd746e36e554`; [Android run 51128236419](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51128236419), [Node run 51128236385](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51128236385). |
| GEM-02 Supported region | BLOCKED for Myanmar | Official [Available Regions](https://ai.google.dev/gemini-api/docs/available-regions) checked 23 Dec 2026; Myanmar absent. |
| GEM-03 Permitted intended use | NOT CLEARED | [Additional Terms](https://ai.google.dev/gemini-api/terms) state professional/business developer use, not consumer use. Issue [#45](https://github.com/Bochishido/nexus-skydive-project/issues/45). |
| GEM-04 Unpaid-tier privacy | INCOMPATIBLE with personal content | Unpaid terms allow product improvement and human review; do not submit sensitive, confidential or personal information. `store=false` does not override this. |
| GEM-05 User-facing integration | BLOCKED / DO NOT MERGE | Keep LiteRT-LM only. Gemini branch is offline/mock-only until compliance cleared. |

A successful compile or emulator test does not clear these policy gates. No network request or real key has been used.
## 2026-12-23 exact-head checkpoint

| PR / branch | Exact head | Node | Android build | Android 15 emulator | Security |
|---|---|---|---|---|---|
| #27 M1.5 | 5831f39469b7ad13556116a13a3878d4f0f59c0e | Previous Node run [51127844944](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127844944) PASS; newer docs head now triggers [51129188790](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129188790) | [51129194754](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129194754) in build/JVM/lint stage | Pending after build | Gitleaks PASS; CodeQL in progress; Dependency Review blocked [51129189024](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129189024) |
| #37 CameraX test | eb761911ca4c7f4ecf54f3b2fcdcbf3c8d8d6b12 | PASS [51127857236](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857236) | PASS [51127857177](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857177) | IN PROGRESS [51127857177](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857177) | Gitleaks + all 3 CodeQL PASS; Dependency Review blocked [51127857227](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857227) |
| #39 YUV/JPEG bridge | 74aeb94ece285a588ce405f8bbd7ccbdfd91dbc7 | PASS [51127854963](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127854963) | PASS [51127854972](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127854972) | IN PROGRESS [51127854972](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127854972) | Gitleaks + all 3 CodeQL PASS; Dependency Review blocked [51127855125](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127855125) |
| #34 Gemini provider | a9277096a75ebde47eee26ddfb68635a163462d1 | PASS [51129007757](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129007757) | Android run [51128236419](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51128236419) covers the code-identical implementation commit before a docs-only PR update; still in progress at latest observation | Pending after build | Compliance issue [#45](https://github.com/Bochishido/nexus-skydive-project/issues/45) blocks integration regardless of test result |

The older cancelled workflow runs were superseded by newer commits and are neither pass nor fail. The prior 10/10 M1.5 emulator result is a historical baseline, not evidence for the new preview/viewport changes.

GitHub milestone objects were not changed because the connected repository action set does not expose milestone listing/editing. This acceptance register, the canonical handoff and the evidence ledger carry the current evidence. No milestone completion or release is claimed.


### 2026-12-23 exact-head QA checkpoint — current review branches

This is the active status snapshot for the latest branch heads. Earlier green runs on older commits remain historical evidence and are not reused as proof of the current UI changes.

| PR | Current source head | Node CI | Android build / emulator | Security |
|---|---|---|---|---|
| #27 M1.5 | `5e628ff4a8606d35dc809cfc642eb8fac368297b` | PASS [51131226350](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131226350) | IN PROGRESS [51131226335](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131226335), still in Gradle unit tests/lint/ARM64 package stage | Gitleaks PASS; CodeQL Actions + JS/TS PASS; Java/Kotlin in progress; Dependency Review blocked [51131226457](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131226457) |
| #37 CameraX Android 15 test | `3b8ce840c969a416916136292fb2285abd129926` | PASS [51131241341](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131241341) | IN PROGRESS [51131241347](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131241347), still in Gradle unit tests/lint/ARM64 package stage | Gitleaks PASS; CodeQL Actions + JS/TS PASS; Java/Kotlin in progress; Dependency Review blocked [51131241309](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131241309) |
| #39 YUV/JPEG media bridge | `d492f94f7986cba33d8b07a5bfef02b75c508933` | IN PROGRESS [51131522414](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131522414) | IN PROGRESS [51131522425](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131522425), in Android build/JVM/lint/ARM64 stage | Gitleaks PASS; CodeQL running; Dependency Review blocked [51131522441](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131522441) |

Current guardrails are PASS on #37 [51131241418](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131241418) and #39 [51131522702](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131522702). The #39 run on older head `5f05c1bd` was cancelled by the newer push and is not counted.

**Source fixes now present, but not yet exact-head verified:**
- Diagnostic preview: structured App & Build, Device, Capabilities, Check Results and Limitations sections. The parser first validates the original report; Share and upload continue to send the exact saved serialized report. [Issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41).
- Fixed chrome: each selected destination is placed in a weighted remaining-height Box between AppHeader and NavigationBar; initial/scrolled geometry assertions and screenshots exist. [Issue #43](https://github.com/Bochishido/nexus-skydive-project/issues/43).
- Task workflow tests no longer scroll past the visible creation status before asserting; they return to the summary panel before looking for approval status. The earlier failed-run screenshot showed the app had created the task correctly, so this was an automation false negative, not a production task-engine defect.
- Mandatory screen-by-screen interaction/screenshot/log inspection loop is documented in [ANDROID_VISUAL_QA_WORKFLOW.md](ANDROID_VISUAL_QA_WORKFLOW.md); rollout tracked by [issue #40](https://github.com/Bochishido/nexus-skydive-project/issues/40).

**Still blocked / not run:**
- Dependency Review cannot run until the repository Dependency Graph is enabled (issue #31). This is not a vulnerability finding.
- Exact-head Android 15 emulator runs and screenshots for the current fixes are pending.
- Interactive cloud-device install remains uncompleted; the device runner returned a local upload handoff and the isolated runner upload host was not resolvable from this execution environment. The CI emulator is the current app-execution evidence source.
- Physical HONOR ALI-AN00 / MagicOS 9 qualification remains NOT RUN. No emulator result is represented as HONOR performance, audio, camera or background-service acceptance.
- Gemini direct API remains separately blocked by region/terms suitability (issue #45). No request, key or paid fallback is used.
- M1.5 and all live-AV PRs remain drafts. No merge, release or milestone completion is claimed on these in-progress results.


## 2026-12-23 exact-head status snapshot

This status snapshot supersedes earlier run references where a newer commit cancelled the older job. All current PRs remain **DRAFT / OPEN**. No merge, release or physical-device qualification was performed.

| Workstream | Exact source head | Node CI | Android build / emulator | Guardrails | Security |
|---|---|---|---|---|---|
| M1.5 / PR #27 | `d2c72a8c2d2cf47347b546f37c68d8f8682f722d` | PASS [51132013463](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132013463) | IN PROGRESS [51132013451](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132013451) | Pending | QUEUED [51132013448](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132013448) |
| CameraX foundation / PR #36 | `662f9b0a93675a0aa7a3c40aa0958b64845fea50` | PASS [51131969142](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131969142) | IN PROGRESS [51131969280](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131969280) | PASS [51131969163](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131969163) | QUEUED [51131969279](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131969279) |
| CameraX emulator test / PR #37 | `e049163b9c69549b3b0535d2deac9e7ee5256a40` | PASS [51131985536](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131985536) | IN PROGRESS [51131985507](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131985507) | PASS [51131985498](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131985498) | IN PROGRESS [51131985495](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131985495) |
| Bounded multimodal input / PR #38 | `f3162aa26107e21e3a23d8a35467136bb934b842` | PASS [51131994720](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131994720) | IN PROGRESS [51131994887](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131994887) | PASS [51131994508](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131994508) | IN PROGRESS [51131994753](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131994753) |
| YUV/JPEG bridge / PR #39 | `3420f09f0163ef6deeb786a583e0d7e9e99df1f2` | IN PROGRESS [51132004797](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132004797) | IN PROGRESS [51132004658](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132004658) | PASS [51132004596](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132004596) | IN PROGRESS [51132004578](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132004578) |

Older runs on heads `5e628ff`, `5f05c1b`, `d492f94`, `3b8ce84`, and `8cb5757` were superseded/cancelled. Cancellation is not a pass or failure. Exact-head Android emulator proof for the diagnostic preview and fixed-header layout remains pending.

### Current blocker register

- [#40 visual QA gate](https://github.com/Bochishido/nexus-skydive-project/issues/40): workflow is on default `main` and the M1.5 feature line; full screen/control coverage and exact-head screenshot review remain in progress.
- [#41 diagnostic preview](https://github.com/Bochishido/nexus-skydive-project/issues/41): structured validated preview and assertions are present on active branches; final screenshots and Android results pending.
- [#42 instrumentation reliability](https://github.com/Bochishido/nexus-skydive-project/issues/42): viewport normalization, semantic taps and async status waits are committed; exact-head emulator retests pending.
- [#43 fixed-chrome viewport](https://github.com/Bochishido/nexus-skydive-project/issues/43): weighted page viewport plus initial/scrolled bounds assertions are present on active UI-validation branches; screenshots pending. Duplicate [#44](https://github.com/Bochishido/nexus-skydive-project/issues/44) was closed as a duplicate of #43.
- [#31 Dependency Review](https://github.com/Bochishido/nexus-skydive-project/issues/31): repository Dependency Graph remains disabled. CodeQL/Gitleaks do not replace Dependency Review.
- [#45 Gemini compliance](https://github.com/Bochishido/nexus-skydive-project/issues/45): direct Gemini API remains blocked for the intended personal NEXUS use in Myanmar; no live request, user key or paid fallback is used.
- [#46 lint triage](https://github.com/Bochishido/nexus-skydive-project/issues/46): 19 warnings / 2 hints need deliberate triage; none is suppressed or declared fixed here.
- [#28 live interruptible background voice/task session](https://github.com/Bochishido/nexus-skydive-project/issues/28): incomplete.
- [#29 physical HONOR ALI-AN00 / MagicOS 9 qualification](https://github.com/Bochishido/nexus-skydive-project/issues/29): NOT RUN. Emulator success is not HONOR qualification.

### GitHub milestone-object boundary

The connected GitHub action set does not expose GitHub milestone-object create/update operations. The acceptance register, evidence ledger and this handoff are the canonical milestone-status record for this session. No GitHub milestone object is claimed updated. M1.5 remains draft/pending exact-head Android evidence; no milestone completion or release is claimed.


## 2026-12-23 late exact-head verification checkpoint

This checkpoint supersedes the older `51132...` run table above. Every status below is tied to the exact current PR head; older cancelled or failed merge-preview runs are not reused as proof.

| Workstream | Exact current head | Node CI | Android build / emulator | Security / guardrails |
|---|---|---|---|---|
| M1.5 self-test / PR #27 | `3531359330d32eecda73286095b08fc22c5e0348` | PASS [51138611033](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138611033) | Android build/JVM/lint/ARM64 PASS; Android 15 emulator IN PROGRESS [51138610928](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138610928) | Gitleaks PASS; CodeQL Actions + JS/TS PASS; Java/Kotlin CodeQL IN PROGRESS; Dependency Review BLOCKED by repository Dependency Graph setting [51138610836](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138610836) |
| CameraX foundation / PR #36 | `70621f00a0ab6553db5938ac102256b171ed6787` | PASS [51138618805](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138618805) | Android build/JVM/lint/ARM64 PASS; Android 15 emulator IN PROGRESS [51138618579](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138618579) | Guardrails PASS [51138618751](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138618751); Gitleaks PASS; CodeQL Actions + JS/TS PASS; Java/Kotlin CodeQL IN PROGRESS; Dependency Review BLOCKED [51138618601](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138618601) |
| CameraX emulator qualification / PR #37 | `871adfafe975af712455f00f55b440eaf412a614` | PASS [51138629115](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138629115) | Android build/JVM/lint/ARM64 PASS; Android 15 emulator IN PROGRESS [51138629188](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138629188) | Guardrails PASS [51138629237](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138629237); Gitleaks PASS; CodeQL Actions + JS/TS + Java/Kotlin PASS; Dependency Review BLOCKED [51138629072](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51138629072) |
| Bounded in-memory multimodal input / PR #38 | `8a2e8375c2f62a3e86b7f09528343f27d0604aca` | PASS [51139053265](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139053265) | Android build/JVM/lint/ARM64 IN PROGRESS [51139053434](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139053434) | Guardrails PASS [51139053303](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139053303); Gitleaks PASS; CodeQL Actions + JS/TS PASS; Java/Kotlin IN PROGRESS; Dependency Review BLOCKED [51139053298](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139053298) |
| Stride-safe YUV/JPEG bridge / PR #39 | `76c2e14ad4f11763ecd2b39a836d166db61c9860` | PASS [51139359958](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139359958) | Android build/JVM/lint/ARM64 IN PROGRESS [51139359779](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139359779) | Guardrails PASS [51139359882](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139359882); Gitleaks PASS; CodeQL Actions + JS/TS PASS; Java/Kotlin IN PROGRESS; Dependency Review BLOCKED [51139359800](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139359800) |

### Stack and source-integrity reconciliation

- PR #37 is based on the current PR #36 CameraX head and is mergeable. Its history-preserving merge commit is [e1b6724a67375a3d1c3c044daa898adccc3c4150](https://github.com/Bochishido/nexus-skydive-project/commit/e1b6724a67375a3d1c3c044daa898adccc3c4150).
- PR #38 incorporates the current camera foundation plus the bounded in-memory `streamMultimodalBytes` path, payload policy and tests. Its history-preserving merge commit is [8a2e8375c2f62a3e86b7f09528343f27d0604aca](https://github.com/Bochishido/nexus-skydive-project/commit/8a2e8375c2f62a3e86b7f09528343f27d0604aca).
- PR #39 incorporates the current multimodal parent plus the original-buffer-offset-aware YUV packing, bounded JPEG conversion, source-buffer cleanup and instrumentation tests. Its history-preserving merge commit is [76c2e14ad4f11763ecd2b39a836d166db61c9860](https://github.com/Bochishido/nexus-skydive-project/commit/76c2e14ad4f11763ecd2b39a836d166db61c9860).
- PR #36/#37/#38/#39 merge previews each contain one copy of the navigation geometry helpers. All five PRs remain OPEN and DRAFT; no PR merge, release or milestone completion is claimed.
- The security workflow now scans the full PR ancestry from merge-base to head using pinned Gitleaks CLI `v8.24.3`, rather than using the action's first-parent-only revision range. Exact current Gitleaks results pass for all five PR heads.

### Current acceptance and blocker state

- Screenshot collection is performed immediately after each instrumentation suite, in isolated artifact directories, with required filenames verified before the next app-data reset. The collector is source-implemented; the new exact-head emulator runs have not yet completed, so the complete screenshot set is NOT YET ACCEPTED.
- The M1.5 Android build stage is PASS, and its Android 15 emulator stage is still in progress. PR #36/#37 build stages are also PASS; their emulator stages are still in progress. PR #38/#39 Android build stages are still in progress.
- PR #37 full CodeQL Java/Kotlin analysis is PASS. Java/Kotlin CodeQL remains in progress on #27, #36, #38 and #39. CodeQL Actions and JavaScript/TypeScript checks pass on all five current heads. Gitleaks passes on all five current heads.
- Dependency Review is still blocked because repository Dependency Graph is disabled (issue #31). This is a repository configuration blocker, not a dependency vulnerability finding and not a clean dependency audit.
- Issues #40–#48 remain open where their exact screenshot/retest acceptance criteria are not yet satisfied. In particular #40 full visual QA, #41 readable report preview, #42 instrumentation reliability, #43 fixed chrome, #47 microphone label and #48 screenshot retention still require completed emulator artifacts and inspection.
- Direct Gemini API use remains blocked pending the region/terms review in issue #45. No test request, personal API key use or paid fallback is claimed.
- Live interruptible voice + durable background task execution remains incomplete (issue #28). Physical HONOR ALI-AN00 / MagicOS 9 qualification is NOT RUN (issue #29); emulator results are not device qualification.
- Lint findings remain triaged but not blanket-suppressed. Target SDK 35 is intentionally retained for Android 15 validation; runtime/dependency upgrades still require separate compatibility qualification (issue #46).

### Milestone status

M1.5 remains OPEN / DRAFT pending completed Android 15 emulator tests, complete screenshot artifacts, security completion including Dependency Review, and physical HONOR qualification. Live AV camera foundation, bounded byte-input runtime and YUV/JPEG bridge are implemented on stacked draft branches but are not yet integrated into `main` or product-accepted. No milestone is reported complete.


---

## 2026-12-28 exact-head continuation update

**M1.5 branch:** `feature/m1-5-device-self-test`  
**Latest source head:** `ee5ac7637005d634299100b7834a88e88bde1532`  
**PR:** [#27](https://github.com/Bochishido/nexus-skydive-project/pull/27)

The latest source changes are Android instrumentation-test corrections only. They do not modify production app behavior. Commits:
- `9696270a0f6b310d1e09ebc9d3b91338dfaf91c2` — scroll to the structured report DEVICE card.
- `143d8743b514e6b1173d94baa486bf401902d3f7` — scroll the expanded self-test card to its action.
- `6a78bc6a9194804ebcb27f3dc0e8dab9fe19a273` — remove brittle narrow-band task-heading alignment.
- `90751246bad5b3190deac9b93947683798fec287` — assert the actual task form title.
- `4d06235f0c2b1ec679d3c40d14a295969dedb3b0` and `ee5ac7637005d634299100b7834a88e88bde1532` — use enabled-state checks and semantic clicks for task proposal creation.

### Evidence and exact limitations

- M1.5 run [51139980775](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139980775): Android unit/lint/ARM64 build PASS; Android 15 instrumentation FAIL. The process-recovery report preview test could not find `DEVICE` because it had not scrolled the dialog. Report digest, field allowlist and privacy validation PASS.
- Camera emulator run [51127857177](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857177): CameraX live-frame instrumentation PASS; shared UI tests FAIL.
- Image bridge run [51127854972](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127854972): Android build stage PASS; shared UI tests FAIL. Latest bridge run [51139359779](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139359779) also failed in emergency-stop/process-recovery UI paths.
- Security run [51139980742](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139980742): CodeQL Actions/Java-Kotlin/JavaScript-TypeScript and Gitleaks PASS; Dependency Review BLOCKED because repository Dependency Graph is disabled (issue #31).
- The new head `ee5ac7637005d634299100b7834a88e88bde1532` had no visible GitHub Actions run or commit status at the time of this update. Its fixes are therefore NOT VERIFIED.

### Three major upgrade gates

1. **M1.5/M1.4 reliability:** exact-head emulator, report preview/integrity/privacy, task approval/revocation/restart recovery, visual screenshot review and APK integrity.
2. **Live camera-to-local-model:** foreground CameraX capture → bounded frame queue → stride/crop/rotation-safe JPEG → LiteRT-LM byte input → bounded cancellable inference; real model output and buffer cleanup required.
3. **Interruptible bilingual live A/V:** partial/streaming ASR, VAD/turn detection, barge-in, timestamped audio/video fusion, TTS, and durable background-task continuity with explicit consent and Stop/takeover.

The runtime acceptance score remains **0/100**. Source implementation and hosted test evidence do not award physical-device acceptance points. HONOR qualification is NOT RUN; real local multimodal inference is NOT demonstrated; live duplex voice/background continuity is NOT implemented. No merge or release is claimed.
