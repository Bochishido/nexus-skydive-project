# VAI-M0 — NEXUS Skydive repository and architecture audit

> **2027-01-02 owner-decision update:** The distribution question below has since been resolved. The owner confirmed **private personal use by sideloading to the owner's own Android phone**, not Google Play or public distribution. See [ADR-0002 — Private personal-use sideload distribution](ADR-0002-PRIVATE-SIDELOAD-DISTRIBUTION.md). The old distribution-policy discussion is retained as a historical analysis of the Play Store route; it is not the current product route. Android platform permissions, explicit Accessibility enablement, foreground-service/MediaProjection rules, secure-surface handling and privacy safeguards remain mandatory.  
>  
> The first bounded VAI-M1 semantic-click implementation is now on branch `android/personal-sideload-action-foundation-2027-01-02`, tracked by [Issue #63](https://github.com/Bochishido/nexus-skydive-project/issues/63). It is awaiting exact-head CI and physical HONOR qualification. Do not treat it as accepted until those gates pass.
 
**Audit date:** 2027-01-01 (Asia/Yangon)  
**Repository:** `Bochishido/nexus-skydive-project`  
**Current PR:** [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft  
**Branch:** `audit/engineering-companion-2026-12-28`  
**Current documentation head at audit:** `73c5c08fbcf41e0413e763d2695cf1f37517695f`  
**Last tested code source:** `e88625ce90e084f503a84ac31855a47e2cfccbf1`  
**Base:** `feature/live-camera-local-model-inspection` at `854590a78b82b22641bf12e4f73a1b0b1c85e4d9`

## 1. Executive result

The repository and architecture audit is substantially complete. The actual Android source is a native Kotlin/Compose app with a real, user-enabled, **read-only one-shot AccessibilityService observation path**, a separate user-consented MediaProjection screen-capture service, foreground microphone capture, completed-chunk Burmese ASR, English-capable local TTS, optional LiteRT-LM inference, an explicitly configured NEXUS Core client, and a small, approval-gated local task executor.

The source does **not** yet provide the product originally described as a general autonomous Android operator. There is no general tap/type/swipe executor, no continuous synchronized screen-and-voice reasoning loop, no partial English streaming ASR, no VAD/end-of-turn detection, no barge-in/echo handling, no durable background live-session controller, and no independent verification for arbitrary application actions.

A distribution-policy issue must be resolved before building general AccessibilityService-based cross-app action execution. Google Play's current Accessibility API policy says that an app which autonomously initiates, plans, and executes actions or decisions may not use AccessibilityService for that purpose unless it is a verified accessibility tool whose **primary purpose** is helping people with disabilities. Google's policy specifically says that a general-purpose voice assistant does not qualify merely because some users with disabilities may benefit. NEXUS is currently described as a general-purpose assistant, not a disability-assistance product. It must not claim `isAccessibilityTool=true` or design an LLM-driven AccessibilityService action executor on the assumption that it will be accepted by Google Play. The existing read-only, one-shot observer is materially narrower, but Play declaration, disclosure and consent requirements still need explicit product review. See the official [AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en) and the [Developer Program Policy effective 9 December 2026](https://support.google.com/googleplay/android-developer/answer/18977446?rd=1).

**VAI-M0 disposition: PARTIAL / OWNER DECISION REQUIRED.** The source map, current implementation, dependencies, tests, provider state, platform constraints and initial model candidates have been audited. The intended distribution route and permitted scope of cross-app control remain unresolved. VAI-M1+ implementation has not started and is not authorized by this audit.

## 2. Repository and PR lineage

The active Android app is not on `main`. The default branch is a historical archive-migration baseline. Current work is carried in stacked draft PRs.

| Work | PR / branch | Current meaning |
|---|---|---|
| Screen-sharing foundation | [PR #52](https://github.com/Bochishido/nexus-skydive-project/pull/52), `feature/live-camera-local-model-inspection`, `854590a` | Current MediaProjection and bounded screen-frame foundation |
| Image encoding bridge | [PR #39](https://github.com/Bochishido/nexus-skydive-project/pull/39), `feature/live-av-media-encoding`, `76c2e14` | Stride-aware CameraX YUV to bounded JPEG |
| Bounded multimodal byte input | [PR #38](https://github.com/Bochishido/nexus-skydive-project/pull/38), `feature/live-multimodal-byte-input`, `8a2e837` | In-memory image/audio message boundary for LiteRT-LM |
| CameraX analysis foundation | [PR #36](https://github.com/Bochishido/nexus-skydive-project/pull/36) and [PR #37](https://github.com/Bochishido/nexus-skydive-project/pull/37) | CameraX live frame source and emulator bridge test |
| M1.5 stabilization/docs | [PR #57](https://github.com/Bochishido/nexus-skydive-project/pull/57), `audit/engineering-companion-2026-12-28` | Current working branch; based on PR #52 chain; open/draft, not merged |
| Optional Gemini provider | [PR #33](https://github.com/Bochishido/nexus-skydive-project/pull/33), [PR #34](https://github.com/Bochishido/nexus-skydive-project/pull/34) | Separate older draft branches; not integrated into PR #57 and currently non-mergeable against their old base |

At the time of the audit, PR #57's last code-bearing commit `e88625c` was 47 commits ahead / 0 behind its base. A documentation-only commit `73c5c08` follows it (1 ahead / 0 behind `e88625c`) and changes seven documentation files only. It does not alter Android source, tests or build scripts. The exact code-source CI result and the separate documentation-head workflow are recorded in the acceptance register and evidence ledger. Keep historical failures in the ledger; do not rewrite them as if they never happened.

**Write boundary:** preserve the PR stack, branch head and app data. Do not use `main` as a new implementation base without a separate repository decision. No merge, release, force-push or production signing is authorized.

## 3. Current Android source map

### 3.1 Application and build

| Item | Current source value |
|---|---|
| Application | Native Kotlin / Jetpack Compose |
| Package | `com.bochishido.nexus.skydive`; CI debug uses `.m14test` suffix |
| Version | `0.1.0-alpha.33`, versionCode 33 |
| Minimum / target / compile SDK | 30 / 35 / 36 |
| ABI | ARM64 distribution; x86_64 enabled only for emulator test builds |
| Toolchain | JDK 17, AGP 9.3.2, Kotlin/Compose compiler 2.4.21, Gradle 9.6.0 |
| Local model runtime | LiteRT-LM Android 0.20.1 |
| ONNX runtime | ONNX Runtime Android 1.31.1 |
| CameraX | 1.7.0 |
| Coroutines | kotlinx-coroutines-android 1.10.2 |

Relevant source: `android/app/build.gradle.kts`, `android/app/src/main/AndroidManifest.xml`, `android/README.md`.

### 3.2 Accessibility observation

Current components:
- `SkydiveAccessibilityService` is declared with `BIND_ACCESSIBILITY_SERVICE`.
- `skydive_accessibility_service.xml` requests `typeWindowStateChanged`, generic feedback, `canRetrieveWindowContent=true`, and a 100 ms notification timeout.
- It does **not** declare `canPerformGestures=true` and does **not** declare `isAccessibilityTool=true`.
- The service reads a bounded active-window node tree after a one-shot request. It is read-only: no gesture dispatch, tap, text entry, scroll or global action.
- Password and editable-field values are omitted. The observation is bounded, in-memory only, expires, and the user must separately review and send any prepared chat context.
- The UI states that the service is enabled/connected separately and states that no device actions are available through this observation path.

Current limits:
- Event subscription is limited to window-state changes; this is not a general continuous content-change observer.
- No semantic action targeting, general action envelope, app capability registry or accessibility action adapter exists.
- No representative cross-app compatibility corpus exists. Custom-rendered surfaces, protected windows and apps with sparse accessibility trees will have limited support.
- The current in-app copy exists on the Approvals/Safety route; this audit does not prove that it satisfies Google Play's prominent disclosure in normal app usage. A dedicated normal-use disclosure/consent flow and the Play Console declaration need review if the app is distributed through Google Play.

### 3.3 Local action and task authority

The current local allowlist contains only:
1. `get_skydive_status` — read-only local status.
2. `open_installed_app` — launches one exact installed package after a one-time task/step approval and gate validation.

The task coordinator binds approvals to a task, step, argument digest, process session and dispatch epoch; approval is single-use and expires. The ExecutionGate and emergency stop invalidate pending authorization. Uncertain dispatch outcomes are marked unknown and are not automatically retried. A model/provider tool call is an untrusted proposal; it is not permission to act.

This is not a generic phone-control executor. The app does not support arbitrary tap, swipe, typing or open-ended model-driven UI navigation. An accepted Android launch request is not independent proof that the requested app state was achieved.

### 3.4 Persistence

The actual M1.3 task store is a bounded, app-private JSON snapshot at `filesDir/agent/tasks.v1.json`. It validates schema/key sets and an SHA-256 corruption checksum, uses revision-controlled state transitions and a temporary file plus atomic replacement, and marks interrupted/uncertain work as unknown after process death.

This is **not** the intended Room/SQLite transaction store with Android Keystore-backed integrity from ADR-0001. SHA-256 here is not encryption or keyed authenticity. The store assumes one app process and is not multi-process coordinated. Keep this as a documented gap; do not call M1.3 fully complete or production-secure.

### 3.5 Screen capture and camera

**MediaProjection screen path**
- `ScreenCaptureService` owns the one-use MediaProjection token, virtual display, ImageReader, capture thread and lifecycle cleanup.
- Android system consent is requested for each new screen-share session. A foreground notification exposes Stop. Projection revocation calls cleanup.
- Frames are downscaled/bounded (max dimension 1,600 px, JPEG payload max 2 MiB), sampled no faster than once per 500 ms (2 FPS), limited to one pending latest frame, and wiped when dropped/closed.
- The current UI analyzes the latest shared frame only after the user explicitly presses Analyze. This is one-frame-at-a-time analysis, not continuous model reasoning.

**CameraX path**
- CameraX preview and one-shot still capture are separate from screen sharing.
- There is a bounded CameraX ImageAnalysis/YUV frame bridge in the live-AV source stack and a passing emulator bridge test. This does not prove continuous CameraX model inference is integrated into the primary UI/session scheduler.

**Timestamp note**
- The screen frame stores `SystemClock.elapsedRealtimeNanos()`; microphone audio frames also derive timestamps from `SystemClock.elapsedRealtimeNanos()`. The source therefore uses a potentially comparable monotonic clock domain. However, there is no unified rolling AV context, session coordinator, timestamp-correspondence acceptance test or fused audio/video model request. Do not claim synchronized temporal reasoning until these are implemented and tested.

### 3.6 Microphone, ASR and TTS

**Microphone**
- User-started 16 kHz, mono, PCM16 capture through Android `AudioRecord`.
- The current capture flow is Activity/foreground-owned; it stops when the Activity leaves the foreground.
- Concurrent screen + microphone background-capable operation currently requires the user to start Listen before Share screen, so the microphone foreground-service type is included at service start. A late microphone start is rejected rather than silently promoted.
- The capture source holds ephemeral frames in memory. It does not provide an ASR partial transcript by itself.

**ASR**
- Nara SAR is a pinned, Apache-2.0 offline ASR implementation with optional user-downloaded assets (about 450 MB).
- Nara SAR uses Burmese-specific structural syllable constraints. It is useful for optional Burmese recognition tests, not the English launch recognizer.
- Current Nara SAR inference receives completed 1–10 second WAV chunks. It does not expose streaming partial recognition, VAD, end-of-turn detection or interruption/barge-in.
- An explicit opt-in Core/Whisper transcription route exists for bounded completed chunks. It is not continuous streaming and no live round-trip was proved by the current CI run.

**TTS**
- Nara Mini v1 is integrated with an English grapheme-to-phoneme path (CMUdict plus fallback) and an ONNX voice runtime; it also supports Burmese phonemization.
- User-selected voice packs are downloaded separately, pinned by revision and SHA-256 verified. The catalog estimates about 181 MiB per pack.
- The runtime produces bounded audio pieces and streams completed pieces into Android AudioTrack. This is chunked synthesis, not token-level incremental generation.
- Code/runtime licensing is documented as Apache-2.0; each downloadable voice's model/voice-material licensing and redistribution terms must be confirmed at the exact pinned revision before distributing that voice. The source catalog's SHA checks do not establish a voice licence.
- No HONOR voice-quality, pronunciation, latency, echo or barge-in acceptance is available.

### 3.7 Local and connected model path

**Local**
- LiteRT-LM 0.20.1 imports a user-selected `.litertlm` file via Android's Storage Access Framework, stores verified assets privately, uses a RAM preflight and serializes native Conversation operations on a dedicated thread.
- The runtime supports selected image and completed audio-segment byte inputs when the chosen model supports those modalities. This is not an open-ended live PCM stream.
- There is no real model response or on-device inference performance evidence on the current Android 15 CI emulator or physical HONOR in this milestone.

**Connected**
- A user-configured HTTPS NEXUS Core client and encrypted token store exist. Core planning returns a proposal; Android remains the local authority.
- The bounded Core audio transcription route is opt-in.
- No current exact-head run proves a real provider response, configured Worker operation, quota/billing state, or a live local/Core hybrid route. A Workers Free-plan label is not an independent billing entitlement guarantee.
- Gemini PRs #33/#34 are disconnected older draft branches, not an integrated provider on PR #57. Do not claim Gemini support is merged or working.

## 4. VAI-M0 unresolved questions — answers and limits

| # | Audit question | Current answer | M0 result |
|---:|---|---|---|
| 1 | Which branch/PR contains the active integrated Android app? | PR #57 is the active stabilization/documentation branch stacked on PR #52's MediaProjection source; see lineage above. Main is historical. | RESOLVED |
| 2 | Which AccessibilityService classes, permissions and actions exist? | One user-enabled read-only node observer, one event type, bounded one-shot observation; no gesture capability or general action executor. | RESOLVED |
| 3 | Which native tools are registered? | Only `get_skydive_status` and `open_installed_app`. | RESOLVED |
| 4 | What is the persistence design vs implementation? | ADR target is SQLite/Room and Keystore-backed integrity; actual M1.3 is bounded JSON snapshots with an unkeyed checksum. | RESOLVED; GAP REMAINS |
| 5 | What versions are pinned? | See build table above. LiteRT-LM 0.20.1; ORT 1.31.1; CameraX 1.7.0. | RESOLVED |
| 6 | What media FGS and lifecycle declarations/tests exist? | Manifest declares mediaProjection and microphone types/permissions; screen share and mic ordering handled in source. The 12-test Android suite does not include dedicated MediaProjection consent/revoke or concurrent screen+mic FGS lifecycle tests. | SOURCE RESOLVED; TEST GAP |
| 7 | What can MediaProjection/CameraX actually deliver? | MediaProjection delivers bounded latest frames for explicit one-shot analysis; CameraX bridge is bounded and tested, but no integrated continuous temporal model loop. | RESOLVED |
| 8 | Which English ASR/TTS candidates fit legally and technically? | sherpa-onnx + its Apache-2.0 English streaming Zipformer 20M is the first small benchmark candidate; 68M streaming Zipformer is the next resource/quality comparison. Current Nara TTS is an existing candidate, but exact voice-asset terms and HONOR performance still need review. | PARTIAL; BENCHMARK/LICENCE CHECK REMAINS |
| 9 | Which Gemini/Core integrations are live? | Core HTTPS client and proposals exist; no live request is proven. Gemini PR #33/#34 are disconnected, non-mergeable drafts. | RESOLVED; LIVE TEST REMAINS |
| 10 | Which Google Play / Android distribution policies apply? | Play permits an AccessibilityService as an accessibility tool only when disability assistance is the app's primary purpose. For a general-purpose assistant, autonomous AccessibilityService initiation/planning/execution is prohibited; non-accessibility tools must not set the flag and must meet disclosure/declaration requirements. | CRITICAL OWNER DECISION REQUIRED |
| 11 | What visual/action/task test corpus exists? | Existing unit and UI smoke tests cover bounded task policy, approvals, recovery and selected UI flows. No privacy-safe labelled cross-app UI/action corpus with the proposed 200 routine and 100 multi-step runs is established. | PARTIAL; CORPUS NOT BUILT |
| 12 | Which proposed acceptance targets are calibrated? | The 2.5 GB memory, accuracy, action success, latency, battery and thermal targets are proposals only. No physical HONOR baselines exist. | NOT CALIBRATED |

## 5. Distribution and control boundary — blocking architecture decision

### Google Play route for a general-purpose assistant

The current general-purpose Karen/NEXUS product purpose does not satisfy the primary-purpose test for `isAccessibilityTool=true`. Google Play states that a general assistant that may help users with motor impairments in some situations is not an accessibility tool unless disability support is the app's primary purpose. The current product must not claim an accessibility exemption.

For a Google Play-compatible general assistant:
- Keep AccessibilityService read-only/observation-only unless a narrower, policy-accepted use is established.
- Provide prominent disclosure within normal app usage that explains the exact accessibility data accessed and how it is used/shared, with affirmative consent. A settings screen or privacy-policy paragraph alone is insufficient.
- Complete the Play Console Accessibility declaration and listing documentation.
- Prefer narrower Android APIs, app intents, deep links, documented app APIs, user-directed handoff and deterministic user-defined scripts.
- Do not build an LLM-directed AccessibilityService action planner/executor as part of the Play-distributed product.

### Disability-assistance product route

The `isAccessibilityTool` path is available only if the app's actual primary purpose is directly to assist people with disabilities, with product research, features, user research and a Play listing that make that purpose clear. Do not relabel a general-purpose assistant or add a superficial accessibility mode to claim the exemption.

### Other distribution route

A separate direct/sideload distribution strategy may be evaluated, but it does not remove Android platform permission, foreground-service, user-consent, secure-surface or privacy obligations. Do not assume that a different store automatically permits unrestricted or safe accessibility automation. This is a distribution choice, not an engineering loophole.

**Owner decision still required:** choose the intended distribution and product purpose before authorizing VAI-M1 cross-app actions. Until then, the existing read-only Accessibility observer may be maintained and tested, but no general AI-driven Accessibility action executor should be added.

Official sources (reviewed 2027-01-01):
- [Google Play — Use of the AccessibilityService API](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en)
- [Google Play Developer Program Policy](https://support.google.com/googleplay/android-developer/answer/18977446?rd=1), effective 9 December 2026
- [Android — Create an accessibility service](https://developer.android.com/guide/topics/ui/accessibility/service)
- [Android — AccessibilityService API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)

## 6. Android lifecycle and test requirements

Android 14+ requires each foreground service to declare the correct manifest type and foreground-service permission. Microphone and camera have while-in-use runtime prerequisites; MediaProjection requires explicit system consent and the mediaProjection service type. Android 15 prohibits starting a mediaProjection foreground service from BOOT_COMPLETED. The current source starts capture from a visible user-driven flow and exposes an ongoing notification/Stop; it must not silently resume capture after process death or reboot.

Before a live session milestone:
1. Add explicit lifecycle state and notification tests for start, pause, stop, permission revocation, MediaProjection revocation, repeated consent, rotation, Activity recreation and process death.
2. Verify Listen-before-Share and independent Stop paths on API 35 emulator and physical HONOR.
3. Keep durable task work independent of media capture. A background task may checkpoint/resume only where Android permits; mic/camera/screen capture must require a fresh visible user session.
4. Measure AudioRecord loss/drop counts, frame sample/drop counts, latency, cancellation and stop response time.
5. Keep raw media ephemeral by default; no media or transcripts in diagnostics.
6. Test on the exact physical HONOR with MagicOS battery/background settings documented.

Official sources:
- [Android foreground-service types](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Android restrictions on starting foreground services from the background](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- [Android MediaProjection](https://developer.android.com/media/grow/media-projection)

## 7. English speech model shortlist — candidates, not selected dependencies

### Streaming ASR

Use sherpa-onnx as the first runtime candidate because its Android API exposes streaming audio input, partial results and endpoint detection. The official project is Apache-2.0 and has Android samples and a JitPack release (v2.0.4). Do not add it to NEXUS until an AAR/native-library compatibility check proves that its ARM64 libraries can coexist with the existing ONNX Runtime Android 1.31.1 dependency without duplicate/conflicting native runtime libraries.

| Candidate | Selected INT8 files (approx.) | Licence shown by model card | Use |
|---|---:|---|---|
| `csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17` | 42.8 MB encoder + 0.539 MB decoder + 0.260 MB joiner + tokens; about 43.6 MB | Apache-2.0 | Smallest first phone benchmark; read-English/LibriSpeech source, so conversational/accent performance cannot be assumed |
| `csukuangfj/sherpa-onnx-streaming-zipformer-en-2023-06-26` | 71.1 MB INT8 encoder + 1.31 MB decoder + 0.259 MB joiner + tokens and BPE; about 72.9 MB | Apache-2.0 | Larger streaming comparison if the 20M candidate misses the accuracy target |

The sizes above describe the selected INT8 model files, not the runtime's total resident memory or download repository footprint. Pin the exact Hugging Face revision and verify every downloaded file's SHA-256 and licence metadata. Do not include model weights in the APK. Include ordinary conversational English, different speeds, noisy environments, code-switching and the owner's accent in the test corpus. Measure word-error rate, first-partial latency, endpoint delay, RAM, CPU, heat and battery.

Runtime references:
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)
- [Official Android Kotlin/Java examples](https://github.com/k2-fsa/sherpa-onnx/tree/master/android)
- [20M model card](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17)
- [68M streaming model card](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-2023-06-26)
- [Gradle/JitPack integration example](https://github.com/k2-fsa/sherpa-onnx/tree/master/java-api-examples/gradle-examples)

### TTS

Retain existing Nara Mini English TTS as the first benchmark candidate rather than adding another TTS runtime immediately. Validate exact voice-pack licence/terms, English naturalness/pronunciation, real-time factor, first-audio latency, interruption and audio focus on HONOR. The existing chunked TTS runtime is not token-level streaming. A second candidate should be added only if measurements show Nara cannot meet the quality/latency target.

## 8. Privacy-safe test corpus plan

The required corpus does not yet exist. Create it from synthetic/sample Android test apps and deterministic UI fixtures, not screenshots or transcripts from the owner's private apps.

Minimum structure:
- 200 routine eligible action cases (when the chosen distribution route legally permits each action type).
- 100 multi-step task cases with known preconditions and postconditions.
- Negative/safety suite for permissions denied, protected windows, stale nodes, app crash, network loss, ambiguous targets, low memory, process death, user takeover and repeated/duplicate dispatch.
- Record app package/version, synthetic layout fixture, intended result, allowed action envelope, expected outcome and test SHA.
- Do not store real messages, contacts, account identifiers, passwords, OTPs, personal screenshots, voice recordings or private transcripts in the repository.

The current 12 emulator tests and 331 JVM tests are useful foundations but do not satisfy the proposed corpus size or all-app compatibility target.

## 9. Resource targets and acceptance measurement

The current project targets below 2.5 GB RAM for defined workloads; model import has a 3 GB file ceiling and runtime preflight asks for model-size plus 1 GB available RAM. These are admission heuristics, not proof of peak runtime requirements. No physical HONOR measurements exist.

Before selecting any model or claiming real-time behavior, record:
- Cold/warm model initialization and time to first partial transcript.
- WER for English voice corpus, endpoint delay and interruption latency.
- First useful screen observation and visual update latency.
- Peak RSS/PSS, CPU load, memory pressure and OOM/crash rate.
- Thermal state, battery drain per 15/30/60-minute session and screen-on background behavior.
- Frame/audio drop counts, queue depth, cancellation and stop latency.
- Offline behavior with network disabled and cloud behavior with explicit provider configuration.
- Exact APK SHA, source SHA, device model/build, Android version and MagicOS settings.

Do not claim the proposed 95% UI/action accuracy, 90% multi-step completion, <1.5-second voice latency or <2.5 GB peak-memory targets are achieved until the test corpus and measurement protocol exist.

## 10. M0 decisions and handoff

**Completed by this audit**
- Active branch/PR lineage and exact source map.
- Accessibility metadata and current no-action boundary.
- Local tool allowlist and approval flow.
- JSON snapshot vs SQLite/Keystore design gap.
- Pinned Android/AI/runtime dependencies.
- MediaProjection, CameraX, microphone, ASR/TTS and local/Core provider source boundaries.
- English streaming ASR shortlist and dependency integration risks.
- Current Android 15 foreground-service constraints.
- Google Play Accessibility distribution conflict.
- Test corpus and physical-device evidence gaps.

**Still open before VAI-M0 can be closed**
1. Owner choice of intended distribution and whether this remains a general-purpose assistant. This determines the permitted scope of AccessibilityService action control.
2. If Play distribution is intended, a compliance design for the current read-only observer (declaration, prominent disclosure/consent and listing text).
3. Full exact-revision voice asset/model licence review before shipping any model/voice pack.
4. Physical HONOR measurement plan and baseline.
5. Completion of the synthetic, privacy-safe UI/action test corpus and a versioned app compatibility matrix.

**Milestone state**
- P0 M1.5 CI/emulator stabilization: PASS (the exact code-source CI result is recorded separately).
- Existing M1.5 overall: NOT COMPLETE; physical HONOR and real report upload remain not run.
- VAI-M0 technical source audit: COMPLETE.
- VAI-M0 overall architecture closure: PARTIAL / OWNER DECISION REQUIRED.
- VAI-M1+ implementation: NOT STARTED.
- Physical HONOR qualification: NOT RUN.
- No new sherpa-onnx dependency or English ASR model has been added.
- No merge, release, production signing, live public diagnostic upload or accessibility-policy exception is claimed.

This audit is evidence and a decision aid, not approval to begin VAI-M1. Preserve this status until the owner selects the distribution route and the resulting implementation boundaries are reviewed.
