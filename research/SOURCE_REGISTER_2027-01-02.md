# NEXUS Skydive — source and evidence register

**Access date:** 2027-01-02  
**Timezone used for the project record:** Asia/Yangon  
**Purpose:** keep the evidence behind the comparative audit and restart plan traceable.

This register is a compact source index. The companion [comparative audit](REPOSITORY_COMPARATIVE_AUDIT_2027-01-02.md) and [implementation plan](NEXUS_50X_ARCHITECTURE_AND_IMPLEMENTATION_PLAN_2027-01-02.md) summarize the relevant portions. Check the exact source revision again before adopting any code or dependency.

## 1. External repositories

| Project | Canonical repository | Revision observed | Release observed | License metadata | Main evidence |
|---|---|---|---|---|---|
| Mika | https://github.com/wangzan101/Mika | `efaf2f3cc944bf406870cd2686ace69bc1cb7ab0` | v0.1.75 | Apache-2.0 | README, docs/features.en.md, docs/modes.en.md, docs/setup-guide.en.md, docs/computer.en.md, docs/mcp.en.md, docs/backup-export-import.en.md, docs/disclaimer.en.md, docs/dev/architecture.md, docs/dev/roadmap.md; AndroidScreen, ScreenActions, ScreenCapture, MainScreenCapture, ModelRouter, OutcomeJudge, ConfirmationGate, MemoryRuntime, EncryptedMemoryFile, RunRecordStore, voice module tree |
| DeftHand | https://github.com/Joker-x-dev/DeftHand | `5bbae921d80abd18920daee07737449fdeb84004` | v1.0.0-beta.4 | GPL-3.0 (README: GPL-3.0-only) | README, Accessibility modules, A11yRuntime, A11ySnapshotSource, NodeTreeSerializer, WindowContentGenerations, ScreenshotWindowPolicy, A11yGesturePerformer, RuleBootstrapper, AndroidManifest, app/build.gradle.kts |
| OpenUltron | https://github.com/codeWithNitish01/OpenUltron | `fd61f014b1da1b4125da498b3340102993c490bc` | Android v1.0.12 test | Apache-2.0 | README, docs/architecture overview/engine/agents/intelligence/memory/security/query-flow/learning, docs/getting-started/android.md, android/README.md, Tauri Android tree, Kotlin Pilot/Voice/Notice/Lessons plugins |
| nanoMuse | https://github.com/nano-muse/nanoMuse | `28787491e9da5ddce6c679c7afbbfee63ae620d9` | v1.0.12 | GPL-3.0 | README, docs/android.md, docs/gui.md, docs/sentinel.md, docs/privacy.md, docs/local-runtime.md, docs/goal-eval.md, Android hands source tree, nanomuse/agent, goals, memory, phone and sentinel modules |
| Mobilerun | https://github.com/droidrun/mobilerun | `5d1f1973ae8b6d9cabfcce27c255db1b1329858f` | v2.0.1 | MIT | README, CHANGELOG, SECURITY, pyproject.toml, screen/provider.py, snapshot.py, filters.py, operator/task.py, recording.py, runs/evidence.py, runs/outcome.py, credentials/store.py, macro/player.py, models/screen |
| Freefall | https://github.com/walidboulanouar/freefall | `fa158a33c32015ba89e0bc81e23e38678ca09824` | v0.6.0 | MIT | README, BENCHMARKS.md, SECURITY.md, v0.6.0 release notes, Capture.swift, LiveSupport.swift, AXWatcher.swift, VisionOCR.swift, Safety.swift, Memory.swift, OnDeviceSpeech.swift, BrainConnection.swift |

### Important revision caveats

- Branch heads and releases can move independently. The listed revision is the head or release commit observed during this review; it is not a permanent version guarantee.
- OpenUltron’s Android APK is explicitly marked a test version in its own README.
- nanoMuse’s PRoot/Alpine Android runtime docs describe a historical Python line. The current Android implementation uses Kotlin “hands” and an OpenMinis-based runtime.
- Freefall’s capture/accessibility implementation is macOS-specific. The concepts may transfer; its Swift/Apple APIs do not become Android-compatible by analogy.
- Mobilerun is a framework, not a single native Android companion product.
- Source inspection covered key files and docs; it was not a complete line-by-line code audit of every repository path.

## 2. External issues and release evidence

### Mika

- Latest observed release: https://github.com/wangzan101/Mika/releases/tag/v0.1.75
- Issue #1760, OAuth state truncated at 1,024 characters: https://github.com/wangzan101/Mika/issues/1760
- Issue #1574, AICore/Gemini Nano provider request: https://github.com/wangzan101/Mika/issues/1574

### DeftHand

- Latest observed release: https://github.com/Joker-x-dev/DeftHand/releases/tag/v1.0.0-beta.4
- README and app build configuration were reviewed. The signing configuration contains hard-coded credential literals; this is a source-level concern, not a claim that a production key was compromised.

### OpenUltron

- Android v1.0.12 test release: https://github.com/codeWithNitish01/OpenUltron/releases/tag/android-v1.0.12-test
- Android architecture and setup: https://github.com/codeWithNitish01/OpenUltron/blob/main/android/README.md

### nanoMuse

- Latest observed release: https://github.com/nano-muse/nanoMuse/releases/tag/v1.0.12
- GUI operating ladder: https://github.com/nano-muse/nanoMuse/blob/main/docs/gui.md
- Sentinel: https://github.com/nano-muse/nanoMuse/blob/main/docs/sentinel.md
- Privacy: https://github.com/nano-muse/nanoMuse/blob/main/docs/privacy.md

### Mobilerun

- Latest observed release: https://github.com/droidrun/mobilerun/releases/tag/v2.0.1
- Issue #605, telemetry default enabled; requests opt-in: https://github.com/droidrun/mobilerun/issues/605
- Issue #598, process-kill/run-resume recovery question: https://github.com/droidrun/mobilerun/issues/598

### Freefall

- Latest observed release: https://github.com/walidboulanouar/freefall/releases/tag/v0.6.0
- Benchmarks: https://github.com/walidboulanouar/freefall/blob/main/BENCHMARKS.md
- Security: https://github.com/walidboulanouar/freefall/blob/main/SECURITY.md
- Issue #3727, stale/evicted frame reaction can produce a second 1.5 s wait: https://github.com/walidboulanouar/freefall/issues/3727
- Issue #3734, Windows input arbitration issue: https://github.com/walidboulanouar/freefall/issues/3734

## 3. NEXUS source-of-truth record

### Repository and PR #57

- Repository: https://github.com/Bochishido/nexus-skydive-project
- PR #57: https://github.com/Bochishido/nexus-skydive-project/pull/57
- PR title: “Stabilize Android screen-share, approval checks and dark UI”.
- State: OPEN, DRAFT, UNMERGED; mergeable at the time of lookup.
- Head branch: `audit/engineering-companion-2026-12-28`
- Head SHA: `fa68b780d4b36e40d55b1b483fcdae4e54974baf`
- Base branch: `feature/live-camera-local-model-inspection`
- Base SHA: `854590a78b82b22641bf12e4f73a1b0b1c85e4d9`
- PR totals at lookup: 56 commits, 24 changed files, 2,754 additions, 262 deletions.
- Code lineage: `e88625ce90e084f503a84ac31855a47e2cfccbf1` is the last production Android source baseline referenced in the PR body; `d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e` is the fully verified code/test checkpoint; `fa68...` is the later documentation head.
- Keep the PR draft. No merge or retarget is included in this research task.

### Exact-head workflow runs

All four queried runs were completed with conclusion SUCCESS and the same PR head SHA `fa68b780d4b36e40d55b1b483fcdae4e54974baf`:

| Workflow | Run ID | URL | Conclusion |
|---|---:|---|---|
| Android build and verification | 53176866417 | https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866417 | SUCCESS |
| Node/Core CI | 53176866440 | https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866440 | SUCCESS |
| Security Analysis | 53176866477 | https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866477 | SUCCESS |
| Repository guardrails | 53176866422 | https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866422 | SUCCESS |

The Android run contained two successful jobs: Android unit tests/lint/ARM64 debug APK and Android 15 emulator UI/instrumentation. The most recent verified test-count record reports **331 JVM tests + 12 Android instrumentation tests = 343**. The Android run exposed artifacts:

- Emulator evidence: https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866417/artifacts/18417760546
- ARM64 debug APK candidate: https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866417/artifacts/18417231177
- Emulator install bundle: https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866417/artifacts/18416708307
- JVM/lint report: https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866417/artifacts/18416668356

Lint remains at 25 warnings and 2 hints. A successful lint task is not a zero-warning claim. The current evidence does not demonstrate physical HONOR behavior, actual local-model inference, live provider round trip or a real GitHub diagnostic upload.

### NEXUS core architecture and acceptance documents

All paths are in the repository at PR #57 head unless otherwise noted:

- `NEXUS_START_HERE.md`
- `AGENTS.md`
- `android/README.md`
- `docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md`
- `docs/ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md`
- `docs/ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md`
- `docs/REALTIME_MULTIMODAL_ARCHITECTURE.md`
- `docs/ANDROID_ONLY_SCOPE.md`
- `docs/M1_2_NATIVE_TASK_GRAPH.md`
- `docs/M1_3_DURABLE_TASK_STORE.md`
- `docs/M1_4_SAFE_EXECUTION.md`
- `docs/M1_5_ANDROID_SELF_TEST_BRIDGE.md`
- `docs/M1_ACTION_OUTCOME_VERIFICATION.md`
- `docs/voice-access-intelligence/ARCHITECTURE_SPEC.md`
- `core/LICENSE_AND_REUSE_POLICY.md`

Key current acceptance truths:
- M1.5 exact-head CI and Android 15 emulator checks passed; M1.5 overall is still NOT COMPLETE.
- Physical HONOR qualification is NOT RUN.
- Live streaming ASR/VAD/barge-in/background voice continuity is NOT IMPLEMENTED on the verified PR #57 source head.
- MediaProjection consent/revoke/repeat-session plus simultaneous microphone lifecycle qualification is NOT RUN on the physical handset.
- Live CameraX capture and bounded multimodal byte APIs exist as foundations, but issue #51 documents that no current UI/model owner connects the live CameraX frame buffer to a model turn.
- The current local task snapshot is a bounded app-private JSON file, not the intended Room/SQLite + Keystore design.
- No generic arbitrary tap/type/swipe executor is currently accepted in the M1.4 boundary.
- Current source does not demonstrate that a real local model or remote provider round trip succeeds on the physical handset.

### NEXUS open issues that affect this plan

- #28 live interruptible voice session and durable task continuation: https://github.com/Bochishido/nexus-skydive-project/issues/28
- #29 physical HONOR ALI-AN00 qualification: https://github.com/Bochishido/nexus-skydive-project/issues/29
- #40 full visual audit and fix/retest loop: https://github.com/Bochishido/nexus-skydive-project/issues/40
- #46 lint debt: https://github.com/Bochishido/nexus-skydive-project/issues/46
- #51 CameraX-to-local-model integration: https://github.com/Bochishido/nexus-skydive-project/issues/51
- #32 optional Gemini API provider: https://github.com/Bochishido/nexus-skydive-project/issues/32

## 4. NEXUS branch divergence warning — live voice/VAD branch

- Branch: `android/live-voice-vad-foundation-2027-01-01`
- Head SHA: `7f802e047db04920e29f02fc8f6a87761e192cb0`
- Head commit date: 2026-12-31 23:20:23Z
- Head commit message: “fix(android): preserve short speech tails and recover from TTS memory pressure”
- Parent SHA: `6b975edbbef92abdb5861f98f06845cb3aa80246`
- The head tree contained only four paths: `MainActivity.kt`, `AndroidMicrophoneCapture.kt`, `VoiceActivitySegmenter.kt`, `VoiceActivitySegmenterTest.kt`.
- Its parent tree contained 577 files.
- GitHub compare against PR #57 head `fa68...` returned status DIVERGED, 34 commits ahead, 12 behind, 300 file changes: 296 removed, 2 added, 2 modified.

**Decision:** never merge or use this as a new full product baseline. Inspect and selectively port validated small changes onto a clean branch based on PR #57 if they are still needed. The current branch may be useful as historical feature work, but its current tree is not a safe continuation.

## 5. NEXUS code-review findings provided by the January 2 audit and verified against source

### Finding A — microphone capture may continue after notification Stop

Current files:
- `android/app/src/main/java/com/bochishido/nexus/skydive/screen/ScreenCaptureService.kt`
- `android/app/src/main/java/com/bochishido/nexus/skydive/MainActivity.kt`

The service notification’s Stop action invokes `ACTION_STOP`, which tears down the MediaProjection service and broadcasts inactive status. Microphone recording is separately owned by an Activity-scope coroutine (`audioCaptureJob`). The status receiver only calls `stopMicrophoneCapture(...)` for the inactive event when the Activity is not STARTED. Consequently, while the Activity remains visible/STARTED, the notification can remove the capture service while its separate AudioRecord collector remains active. This is a code-level path, not a physical reproduction.

**Required correction:** make the “Stop” action a full session stop; explicitly cancel the Activity-owned microphone job and dependent transcription/TTS/inference as appropriate, and verify all underlying capture resources are released. If a screen-only stop exists, give it a distinct label and semantics.

### Finding B — screen callback may publish a stale frame after stop

Current files:
- `android/app/src/main/java/com/bochishido/nexus/skydive/screen/ScreenCaptureService.kt`
- `android/app/src/main/java/com/bochishido/nexus/skydive/screen/ScreenFrameDelivery.kt`
- `android/app/src/main/java/com/bochishido/nexus/skydive/screen/ScreenFrame.kt`

The ImageReader callback obtains/encodes a frame and offers it to the capacity-one channel. Stop disables the listener, clears the pending channel and closes resources, but a callback already in progress may complete after the clear and publish a late frame. The callback lacks a final session-generation check at the publish boundary. This is source-inferred, not a physical reproduction.

**Required correction:** assign a unique session generation to every capture instance, invalidate it synchronously at stop, attach it to each frame and serialize/check it immediately before publish. A stale generation must be rejected and its bytes wiped.

### Finding C — MainActivity is over-centralized

`MainActivity.kt` is approximately 3,595 lines and coordinates screen share, microphone, model calls, camera, task flows, approvals, UI state and lifecycle. This is a maintainability and regression risk. Split controllers behind clear ports; do not simply move the same coupling into other oversized classes.

## 6. Official Android / Google policy references

These pages were consulted on 2027-01-02. Platform and service policies can change; refresh before release.

- Google Play AccessibilityService policy: https://support.google.com/googleplay/android-developer/answer/10964491  
  General-purpose apps must not use Accessibility API to autonomously initiate, plan and execute actions or decisions unless the actual policy conditions are met. Do not claim the disability-assistance exception without the required product qualification.
- Android foreground service types: https://developer.android.com/develop/background-work/services/fgs/service-types  
  MediaProjection and microphone are distinct foreground-service types with their own permissions and user consent/lifecycle conditions. Target Android 15 restricts starting mediaProjection FGS from BOOT_COMPLETED.
- Android MediaProjection: https://developer.android.com/media/grow/media-projection  
  User consent and one-use/active projection handling must remain tied to each session; follow the current API lifecycle requirements.
- Android AccessibilityService: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService  
  Prefer narrow platform APIs where possible; any accessibility-based observation/control must comply with platform and Play policies.
- ML Kit GenAI / AICore: https://developers.google.com/ml-kit/genai  
  On-device GenAI availability depends on supported devices and runtime. Probe HONOR X50; do not assume support.
- Gemini API available regions: https://aistudio.google.com/docs/available-regions  
  Myanmar was not listed in the current supported-region list at lookup.
- Gemini API Additional Terms: https://ai.google.dev/gemini-api/terms  
  Current terms effective 2026-03-23 include professional/business-purpose restrictions and conditions on users/data handling. This is a poor default fit for a consumer personal assistant in Myanmar.

## 7. Reuse and dependency decisions

No third-party code or model was added by this research branch.

Before any new code, package, model, dataset or API dependency is introduced, update the NEXUS reuse record with:
- exact version/commit/checkpoint;
- canonical source and date checked;
- license/terms, redistribution/commercial-use restrictions and required notices;
- Android API/ABI/device compatibility;
- data retention/egress/privacy behavior;
- open security advisories and dependency transitive footprint;
- why it is necessary and why the in-tree option is insufficient;
- tests and X50 measurements;
- decision: APPROVED / REJECTED / REVIEW_REQUIRED.

The existing NEXUS policy says uncertain items are REVIEW_REQUIRED and must not be a production dependency. The project’s own outbound/source license status was not confirmed at the inspected root path; resolve that before promising source distribution or importing reusable code.

## 8. Research branch provenance

The research branch was created from PR #57 head `fa68b780d4b36e40d55b1b483fcdae4e54974baf`, not from `main`, the VAD branch or an unverified feature branch. The four documents in this directory are research artifacts only. The branch does not change the existing PR or the shipped Android package.


## 9. 2027-01-02 implementation specification cross-check

See [IMPLEMENTATION_SPEC_M1_6_TO_M2_2027-01-02.md](IMPLEMENTATION_SPEC_M1_6_TO_M2_2027-01-02.md) for the source-backed implementation contract.

Additional finding from the exact PR #57 source checkpoint:
- The microphone-only notification uses the same `ACTION_STOP` as the screen-share notification. Its text says “Tap Stop to end it”, but `MainActivity` stops its Activity-owned microphone job on the inactive broadcast only while the Activity is below STARTED. A Stop tap while the Activity remains STARTED can therefore leave the microphone collector running. This is a confirmed source-level mismatch; physical reproduction remains NOT RUN.
- The observation model freshness predicate (5 seconds) is weaker enforced than intended: the current screen-context read paths use the store's 120-second display-retention read. The accessibility event subscription also omits content/scroll/text change events. The spec separates display history from current model context and requires content revisions. This is source-confirmed; runtime impact remains to be qualified.

Current official policy references were refreshed on 2027-01-02:
- Google Play AccessibilityService restriction and disability-tool scope: https://support.google.com/googleplay/android-developer/answer/10964491
- Google Play sensitive API summary: https://support.google.com/googleplay/android-developer/answer/16558241
- Android MediaProjection consent/session rules: https://developer.android.com/media/grow/media-projection
- Android foreground-service types and background-start restrictions: https://developer.android.com/develop/background-work/services/fgs/service-types and https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- Android content/window event semantics and notification coalescing: https://developer.android.com/reference/android/view/accessibility/AccessibilityEvent and https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo
