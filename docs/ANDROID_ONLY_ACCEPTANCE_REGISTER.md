## VAI-M1 semantic-click implementation overlay — 2027-01-02

**Implementation PR:** [#64](https://github.com/Bochishido/nexus-skydive-project/pull/64), OPEN / DRAFT.  
**Branch:** `android/personal-sideload-action-foundation-2027-01-02`.  
**Base:** PR #57 head `e0a18f5487dd8744628c0642a4b126b29850aa7b`.  
**Tracking:** [Issue #63](https://github.com/Bochishido/nexus-skydive-project/issues/63).  
**Current status:** IMPLEMENTED IN SOURCE; exact-head verification pending. NOT DEVICE-QUALIFIED.

The first bounded action slice introduces a single `click_accessible_element` local-model proposal:
- The model receives a user-requested, in-memory screen snapshot including exact non-sensitive target path and accessibility class identifiers; editable/password values remain withheld.
- The proposal is bound to observation ID, package, exact tree path, label and class.
- The existing armed ExecutionGate and a separate one-shot approval are required. Approval has a 30-second monotonic deadline and is invalidated by dispatch-epoch changes.
- The AccessibilityService queues one approved click until the exact named app becomes foreground, then re-resolves that exact node and checks its current label, class, bounds, visibility, enabled/clickable state and non-sensitive status before one `ACTION_CLICK`.
- The queued action is durably journaled before the service is allowed to dispatch. Process restart, service disconnect, emergency stop or deadline expiry never replays it.
- There is no coordinate fallback, ancestor fallback, arbitrary swipe/type, credential entry, messaging, publishing, purchase, transfer, deletion or system-permission bypass.
- Android acceptance is `ACCEPTED_UNVERIFIED`, never task completion. A fresh observation/postcondition check is required before claiming success.

**Verification boundary:** exact-head Android JVM/lint/ARM64 build, Android 15 emulator service tests, Node CI, security analysis, guardrails and screenshot review are pending. Physical HONOR ALI-AN00/MagicOS 9, real cross-app action behavior and local-model inference remain NOT RUN. No phone installation, merge, production signing or release occurred.

---

## Owner distribution decision overlay — 2027-01-02

The owner has selected **private, personal-use APK sideloading** as the current product distribution scope. Google Play submission is not planned for this build. This resolves the earlier owner question about choosing Play versus private distribution; historical entries below that say "distribution route owner decision required" are superseded for the current scope.

- Canonical decision: [DISTRIBUTION_DECISION_2027-01-02.md](voice-access-intelligence/DISTRIBUTION_DECISION_2027-01-02.md).
- Play-only AccessibilityService declaration and Play DEX-optimization thresholds are not current release gates. R8/DEX optimization remains an optional performance/package-size improvement, not a Play compliance blocker for this private build.
- Android platform requirements and API intent still apply. AccessibilityService is currently read-only; do not assume sideloading makes it an unrestricted general automation API. Evaluate a bounded private control bridge before enabling gestures or generic cross-app actions.
- Shizuku is an optional candidate for evaluation, not an integrated dependency or permission bypass. Its ADB-backed process runs as shell UID 2000, with version-dependent permissions; user startup and explicit per-app grant are required.
- Existing one-shot task/step/argument/target approvals, expiry, emergency-stop revocation, fail-closed targeting, independent outcome verification and no-replay behavior remain mandatory.
- MediaProjection consent, microphone permission, foreground-service types, visible status/stop controls and no silent capture restart remain mandatory.
- **Current action-executor state:** NOT IMPLEMENTED. The existing Accessibility observer remains read-only; the distribution decision does not itself implement or qualify actions.

This overlay supersedes only the distribution decision. It does not change M1.5 acceptance results, physical-device status, or authorize merge, signing, release or phone installation.

---

## Latest verified milestone checkpoint — 2027-01-01 (Android 15 emulator PASS)

This checkpoint supersedes earlier acceptance snapshots below. Previous document content and history are preserved.

- **Repository / PR:** [Bochishido/nexus-skydive-project PR #57](https://github.com/Bochishido/nexus-skydive-project/pull/57), OPEN / DRAFT / UNMERGED.
- **Branch:** `audit/engineering-companion-2026-12-28`.
- **Fully verified code-and-test checkpoint:** [`d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e`](https://github.com/Bochishido/nexus-skydive-project/commit/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e).
- **Prior product-source baseline:** `e88625ce90e084f503a84ac31855a47e2cfccbf1`. Compare e88625c...d5b46c2 is 7 ahead / 0 behind. The changes after that baseline are documentation and one three-line instrumentation-test scroll reset; no production Android source or build scripts changed.
- **PR base:** `feature/live-camera-local-model-inspection` at `854590a78b82b22641bf12e4f73a1b0b1c85e4d9`.

### Exact-head CI — d5b46c2 — ALL FOUR WORKFLOWS PASS

| Gate | Run | Result |
|---|---|---|
| Android build, JVM tests, lint, ARM64 debug candidate and Android 15 emulator | [53174301552](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53174301552) | **PASS — both Android jobs successful** |
| Node/Core | [53174301524](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53174301524) | PASS |
| Security Analysis | [53174301545](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53174301545) | PASS — Gitleaks, Dependency Review, CodeQL Actions, Java/Kotlin and JavaScript/TypeScript |
| Repository guardrails | [53174301550](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53174301550) | PASS |

**JVM / lint:** 331 tests across 46 suites; 331 passed, 0 failures, 0 errors and 0 skipped. Gradle `testDebugUnitTest lintDebug assembleDebug` completed successfully. Lint remains at **25 warnings and 2 hints** (27 SARIF findings): UseKtx 9, ObsoleteSdkInt 5, UsableSpace 4, GradleDependency 3, NewerVersionAvailable 3, AutoboxingStateCreation 2 and OldTargetApi 1. No blanket suppressions or dependency/SDK upgrades were made. [Issue #46](https://github.com/Bochishido/nexus-skydive-project/issues/46) remains open.

**Android 15 emulator:** 12 instrumentation tests passed; 0 failures, 0 errors, 0 skipped. An intermediate head failed because the permission-denial test returned to Settings at a retained scroll offset and only scrolled down while searching for the first Settings group. The test-only fix in `d5b46c2` resets the view to the top before finding `DEVICE SELF-TEST`. The permission-denial test then passed with all three expected screenshots. No production permission or safety logic changed.

**Device self-test report:** schema `nexus-device-self-test/v1`; 4,228 bytes; payload SHA-256 `f1445d193faba1e4d954818053d9100148f87625a2a013f26dfe14eb56fc989a`. Digest verification, field allowlist validation and privacy-field validation all PASS.

**ARM64 debug candidate:** APK SHA-256 `3c8abb2fb6a9133b1258b3de2c7dc6b9b644a386503c8bcbe2b1002dd747bc04`; APK v2 signature verification PASS. Signer certificate SHA-256 `d18c6e7099353ed93b4fb7f219f533749d607144521b82f82476030422f0603b`. This is an ephemeral CI debug-signed candidate, not a production-signed release APK.

Evidence artifacts:
- [ARM64 debug candidate — 18416001206](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53174301552/artifacts/18416001206)
- [JVM and lint reports — 18416555097](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53174301552/artifacts/18416555097)
- [Android 15 emulator evidence — 18415189687](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53174301552/artifacts/18415189687)
- [Emulator install bundle — 18416565098](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53174301552/artifacts/18416565098)

The emulator was a Google Android API 35 x86_64 image, **not** the target HONOR X50. CI evidence does not establish physical-device behavior, real local-model inference or a provider round trip.

### Milestone disposition

| Milestone | Evidence-backed status |
|---|---|
| M1 — action outcome distinction | Implementation/JVM policy tests PASS; overall product qualification PARTIAL pending physical and broader real-action outcome checks |
| M1.2 — bounded task graph policy | Implementation/JVM and selected UI checks PASS; overall qualification PARTIAL |
| M1.3 — durable snapshots/restart | Emulator recovery/revocation tests PASS; implementation remains bounded app-private JSON + checksum, not the planned Room/SQLite + Keystore design; physical durability open |
| M1.4 — one-shot approval / ExecutionGate / emergency stop | Expiry, duplicate-consumption, emergency-stop revocation and no-replay recovery tests PASS; no generic tap/type/swipe executor |
| M1.5 — self-test/report bridge | Exact-head CI and Android 15 emulator gates PASS; **milestone overall NOT COMPLETE** |
| VAI-M0 — repository/architecture audit | Technical source audit COMPLETE; architecture closure **PARTIAL / OWNER DECISION REQUIRED** |
| VAI-M1+ — streaming voice intelligence | NOT STARTED; shortlist only, no sherpa-onnx dependency or English streaming model/VAD/session implementation |

### Remaining acceptance gates — NOT CLOSED

1. Physical HONOR ALI-AN00 / Android 15 / MagicOS 9 qualification and target-device latency/RAM/thermal/battery measurements: **NOT RUN**.
2. Real local-model inference and a live configured provider/Core round trip: **NOT RUN**.
3. Real GitHub diagnostic upload: **NOT RUN**. The repository is public; preview and explicit owner authorization are required before uploading.
4. Full visual QA across landscape, small screens, display/font scaling, keyboard/IME and every interactive control: **PARTIAL**.
5. Dedicated MediaProjection consent/grant/deny/revoke/repeat-session qualification and simultaneous screen-share + microphone foreground-service lifecycle tests: **NOT RUN**.
6. English streaming ASR, VAD, endpointing/barge-in, timestamp-aligned A/V reasoning and durable background voice continuity: **NOT IMPLEMENTED**.
7. Google Play AccessibilityService distribution route: **OWNER DECISION REQUIRED**. Keep the observer read-only; do not claim the disability-assistance exemption or add a general LLM-driven AccessibilityService action executor.
8. Four redundant-`toString()` CodeQL review annotations remain non-blocking comments; lint debt remains tracked in Issue #46.

No overall physical-device or end-to-end AI capability score is inferred from CI. Keep PR #57 draft. No merge, production signing, release, target-phone installation, public diagnostic upload or unrestricted Accessibility action executor was performed or authorized.

---

## Latest verified Android acceptance checkpoint — 2027-01-01 (PR #57 head a4f51d4)

This overlay supersedes the older current M1.5 snapshots below. Those snapshots are retained as history.

**Repository:** Bochishido/nexus-skydive-project  
**PR:** [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft, not merged  
**Branch:** `audit/engineering-companion-2026-12-28`  
**Exact PR documentation head tested:** `a4f51d4edd678a254855b2596cb18123402c7701`  
**Last code-bearing Android source:** `e88625ce90e084f503a84ac31855a47e2cfccbf1`. Compare e88625c...a4f51d4 is 3 ahead / 0 behind and contains documentation-only changes; Android source, tests and build scripts did not change.

### Milestone disposition

| Milestone | Source state | Latest qualification |
|---|---|---|
| M1 — action outcome distinction | Implemented; JVM policy coverage passes | PARTIAL overall; physical-device behavior and broader outcome verification remain unqualified |
| M1.2 — bounded task graph policy | Implemented; JVM coverage passes | PARTIAL overall; broad product and physical-device qualification remain open |
| M1.3 — durable snapshots/restart | Implemented using bounded app-private JSON snapshot | Android 15 emulator restore/revocation gate PASS; physical durability and ADR target-store gap remain open |
| M1.4 — one-shot approval/ExecutionGate/emergency stop | Implemented; policy coverage passes | Current emulator gates PASS for expiry, duplicate consumption, single-use approval, emergency stop and no-replay; no general tap/type/swipe executor |
| M1.5 — self-test/report bridge | Implemented; report validation coverage passes | Exact-head CI + Android 15 emulator gates PASS; milestone overall NOT COMPLETE |
| VAI-M0 — repository/architecture audit | Source inventory and policy audit completed | Technical source audit COMPLETE; architecture closure PARTIAL / OWNER DECISION REQUIRED |
| VAI-M1+ — streaming voice intelligence | Not implemented | NOT STARTED; model/runtime shortlist only |

### Exact-head CI and Android evidence

| Gate | Evidence | Result |
|---|---|---|
| Android build/JVM/lint/ARM64 + emulator | [Run 53169604327](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327) | **SUCCESS; both Android jobs passed** |
| JVM/unit | [Report artifact 18413477391](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18413477391) | 331 tests / 46 suites on unchanged code source; 0 failures/errors/skips |
| Lint | Same report | PASS; 25 warnings and 2 hints remain; no suppressions |
| ARM64 debug candidate | [Artifact 18412719191](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18412719191) | Package/permissions/signature/checksum verification PASS |
| Emulator install bundle | [Artifact 18413948482](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18413948482) | Uploaded |
| Android 15 emulator | [Evidence artifact 18413897617](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18413897617) | **12 tests; 0 failures, 0 errors, 0 skipped** |
| Node/Core | [Run 53169604337](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604337) | PASS |
| Security Analysis | [Run 53169604466](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604466) | PASS — Gitleaks, Dependency Review and CodeQL |
| Repository guardrails | [Run 53169604447](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604447) | PASS |

Emulator report: schema `nexus-device-self-test/v1`; 4,227 bytes; SHA-256 `39ee4441cf28e15ee09501b6898388e6223a737cd51e69aeee819f114fcce4f3`. Digest, field allowlist and privacy validation PASS. The test device was a Google API 35 x86_64 emulator, not the target HONOR handset.

### Remaining acceptance gates

- Full physical HONOR ALI-AN00 / Android 15 / MagicOS 9 qualification: NOT RUN.
- MediaProjection consent/grant/deny/revoke/repeat-session behavior: NOT RUN in the current suite.
- Concurrent screen-share + microphone foreground-service lifecycle: NOT RUN.
- Real GitHub diagnostic upload: NOT RUN; public repository means the report would be publicly readable, so preview and explicit approval are required.
- Real local-model inference, provider round trip, and target-device latency/RAM/thermal/battery: NOT RUN.
- Landscape/small-screen/font scaling/keyboard/IME/exhaustive control QA: PARTIAL.
- English partial streaming ASR, VAD, endpointing/barge-in, timestamp-aligned A/V and durable background voice continuity: NOT IMPLEMENTED / separate work.
- Google Play AccessibilityService distribution path: OWNER DECISION REQUIRED. Current observer remains read-only; no disability-assistance exemption is assumed.
- Issue [#46](https://github.com/Bochishido/nexus-skydive-project/issues/46) remains open for 25 lint warnings and 2 hints. Four redundant-`toString()` CodeQL review annotations remain non-blocking.

No overall Android runtime score is awarded from CI/emulator alone. Keep PR #57 draft; merge, production signing and release remain unauthorized.

---

# NEXUS Skydive — Android-only acceptance register

## Current M1.5 qualification overlay — 2026-12-31

Active evidence snapshot for PR #57. Older entries below are historical records.

**Repository:** Bochishido/nexus-skydive-project  
**Branch:** audit/engineering-companion-2026-12-28  
**Accepted code-bearing source SHA:** fda898befa6e0857bf266a11f6b206dfbf7fbc19  
**Prior documentation snapshot:** d447e4443c1acd7f58aa7b77ecbf26276d4c56b4  
**PR:** [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft.

### Milestone disposition

| Milestone | Source state | Qualification |
|---|---|---|
| M1 — action outcome distinction | Implemented; JVM policy coverage passes | PARTIAL overall; physical-device behavior remains unqualified |
| M1.2 — bounded task graph policy | Implemented; JVM coverage passes | PARTIAL overall; broad product/physical-device qualification remains open |
| M1.3 — durable snapshots/restart | Implemented; store tests pass | EMULATOR GATE PASS: report restored after process restart and prior approval revoked; physical durability remains open |
| M1.4 — one-shot approval/ExecutionGate/emergency stop | Implemented; policy tests pass | EMULATOR GATE PASS: expiry, duplicate consumption, one-time approval, no-replay and emergency-stop revocation passed |
| M1.5 — self-test/report bridge | Implemented; report validation coverage passes | CI + ANDROID 15 EMULATOR GATES PASS for source fda898befa6e0857bf266a11f6b206dfbf7fbc19; physical/live integration remains open |

### Accepted code-source evidence

| Gate | Evidence | Result |
|---|---|---|
| Android JVM/unit tests | [52946630342](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342), report [18322576261](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18322576261) | 331 tests / 46 suites; 0 failures/errors/skips |
| Android lint | Same report | PASS; 25 warnings and 2 hints remain; no suppressions |
| ARM64 debug APK | [18321718047](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18321718047) | Identity, permissions, signature and checksum PASS |
| Emulator app/test bundle | [18321209522](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18321209522) | PASS |
| Android 15 emulator, attempt 2 | [Run 52946630342](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342), evidence [18323322552](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18323322552) | **12 tests; 0 failures, 0 errors, 0 skipped; PASS** |
| Node/Core | [52946630351](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630351) | PASS |
| Security: Gitleaks, Dependency Review and CodeQL | [52946630303](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630303) | PASS |
| Repository guardrails | [52946630273](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630273) | PASS |

### Android 15 emulator suite

Combined JUnit: **12 tests, 0 failures, 0 errors, 0 skipped**. Eight suite groups passed: navigation/task/approval policy (5 tests), permission denial, YUV/JPEG cleanup, bounded live-video bridge, emergency stop, process-recovery preparation, post-restart verification and GitHub credential Keystore storage/forget.

The post-restart verifier restored the structured report and confirmed the old approval was revoked. Report schema nexus-device-self-test/v1, payload digest, field allowlist and privacy checks passed. It contained 17 checks (7 PASS, 7 BLOCKED, 3 NOT_RUN) and five limitations. The diagnostic did not request permissions, start inference or make a network request. Credential-store testing validates local Keystore storage/forget only, not a live upload. Emulator was Google API 35 x86_64, not HONOR.

### APK identity

- Package com.bochishido.nexus.skydive.m14test; version 0.1.0-alpha.33; ABI arm64-v8a only.
- Min SDK 30; target SDK 35; compile SDK 36.
- APK SHA-256: e32ab44c1da536254088f471542fa9392025458f6e8544ef1cb3d06bee21dc69.
- Ephemeral CI debug certificate; not production signing.

### Preserved attempt history

Attempt 1 on run 52946630342 was cancelled during recovery verification after 10 tests and remains incomplete; artifact [18323056307](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18323056307) is retained. Attempt 2 completed all 12 tests and is the accepted result.

### Remaining gates

- Landscape, small-screen, increased font/display scale, keyboard/IME and full control audit: PARTIAL / NOT RUN.
- Physical HONOR ALI-AN00 / Android 15 / MagicOS 9: NOT RUN.
- Real GitHub diagnostic upload and model/provider round trip: NOT RUN.
- Long-duration voice, continuous timestamp-aligned A/V, VAD/barge-in and background continuity: NOT IMPLEMENTED / separate work.
- Production signing, merge and release: NOT AUTHORIZED.

No overall Android runtime score is awarded from CI/emulator alone. Emulator and physical HONOR qualification remain separate. Keep PR #57 draft; no merge or release without explicit approval.

---

**Register version:** 2.1 (current M1.3 overlay; historical Alpha records retained)  
**Snapshot:** 20 December 2026  
**Target:** HONOR ALI-AN00 / Android 15  
**Current source branch:** `feature/m1-3-durable-task-store`  
**Current draft:** [PR #22](https://github.com/Bochishido/nexus-skydive-project/pull/22), based on `feature/m1-2-native-task-graph`  
**Current code-bearing SHA:** `b3a22ba6042efd0c293d7abb6ad45d25cfa00cbc`  
**Android-only product runtime score:** **0 / 100**

This register is evidence-gated. Source implementation and JVM/CI results do not establish emulator or physical-device behavior. Historical Alpha records below are preserved as records of their original checkpoints; they are not claims about the current branch head.

## Current M1.3 milestone overlay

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


## 2026-12-28 — Primary screen sharing and concurrent live voice requirement

The product owner clarified that Skydive's primary visual input is sharing the Android phone screen so NEXUS can understand the app and activity currently on the device. Live microphone voice must operate concurrently with screen capture so the user can speak naturally while Skydive observes the screen. CameraX front/back capture is secondary, not the primary screen-sharing implementation.

The detailed requirements and acceptance gates are recorded in `docs/ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md`.

Current source audit: the active PR #52 branch contains CameraX live analysis and bounded microphone chunk/ASR paths, but `MainActivity.kt` and `AndroidManifest.xml` contain no MediaProjection implementation, no mediaProjection foreground service, and no screen-frame capture pipeline. The existing camera image analysis is a one-shot local model request, not continuous native video understanding. Existing microphone capture is bounded chunked transcription, not yet a unified timestamped audiovisual model session.

Implementation status for this requirement: **NOT IMPLEMENTED**. Android platform constraints, permission flow, service lifecycle, bounded AV synchronization, and physical HONOR qualification remain mandatory gates. No native continuous AV understanding claim is accepted until the local model/runtime actually supports it and the device demonstrates it.

## 2026-12-31 — PR #57 exact-head M1.5 qualification update

**Current code head:** `44edd2c3d97d0b38132e26357dc163ed4f475873` on `audit/engineering-companion-2026-12-28`. PR #57 remains open/draft and is not merged.

### Previous exact-head evidence

Source `85082f3d47e50a89d952f56dbdca662c2a495ced`, Android run [52896037669](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669):
- Android JVM/unit tests, lint, ARM64 debug APK build and APK integrity checks: PASS.
- Android 15 emulator: 7/10 instrumentation tests passed; 3 UI tests failed.
- Passed suites: navigation (5 tests), permission denial (1), YUV/JPEG encoding (1), live-video frame bridge (1), GitHub report credential store (1).
- Failed suites: emergency-stop (transient `accepted locally` assertion despite task state being PLANNED), process-recovery preparation (transient approval status assertion), and process-recovery verification (report preview DEVICE section not scrolled into view).
- Evidence artifact: [18302596152](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669/artifacts/18302596152).
- ARM64 debug candidate: [18301152500](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669/artifacts/18301152500).
- Emulator install bundle: [18302010800](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669/artifacts/18302010800).
- Unit/lint report artifact: [18300289604](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669/artifacts/18300289604).
- Node CI [52896037694](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037694), Security Analysis [52896037682](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037682), and repository guardrails [52896037727](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037727): PASS.

### Follow-up corrections and current runs

Commit [44edd2c3d97d0b38132e26357dc163ed4f475873](https://github.com/Bochishido/nexus-skydive-project/commit/44edd2c3d97d0b38132e26357dc163ed4f475873) changes only Android instrumentation:
- After local task acceptance, assert the next actionable `Request approval for:` control instead of relying on transient status copy.
- Use the pending-approval card to open the canonical Approvals screen.
- Scroll the diagnostic report preview to the DEVICE section before asserting it.

Exact-head checks for this source SHA:
- Android [52898090038](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898090038): IN PROGRESS at the time of this record.
- Node [52898090193](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898090193): PASS.
- Security [52898090084](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898090084): IN PROGRESS at the time of this record.
- Guardrails [52898090120](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898090120): PASS.

### Updated gate classification

| Gate | Current classification | Evidence boundary |
|---|---|---|
| M15-01 PR ancestry / source identity | PASS for inspected PR head | PR #57 is open/draft; no merge or force-push |
| M15-02 JVM/unit, lint, ARM64 build | PASS on previous SHA; PENDING on 44edd2c | Previous run 52896037669; exact-head run 52898090038 |
| M15-03 emulator install / APK bundle | PASS on previous SHA; PENDING on 44edd2c | Previous artifact IDs 18302010800 and 18301152500 |
| M15-04 Android 15 instrumentation | FAIL on previous SHA (7/10); FIX COMMITTED, RETEST PENDING | Three UI assertion/scroll failures; no production safety behavior relaxed |
| M15-05 report schema, digest and app-private persistence | PASS on previous SHA; exact-head retest pending | Previous emulator evidence artifact 18302596152 |
| M15-06 diagnostic privacy / permission denial | PASS on previous SHA; exact-head retest pending | Permission-denial instrumentation passed; report excludes chats/prompts/media/location/credentials/unique IDs |
| M15-07 preview and Android Sharesheet | PARTIAL / CI evidence | Preview and Sharesheet screenshots captured; broader visual/device coverage pending |
| M15-08 direct GitHub report upload | SOURCE IMPLEMENTED; LIVE UPLOAD NOT RUN | Mocked HTTP and Keystore tests only; no real credential/upload |
| M15-09 safety / process recovery | PARTIAL; UI RETEST PENDING | JVM safety/journal tests exist; emulator emergency-stop and restart UI tests require a passing exact-head rerun |
| M15-10 final ARM64 candidate | PASS on previous SHA; PENDING on 44edd2c | Previous candidate is debug-signed/test package, not a production release |
| M15-11 physical HONOR ALI-AN00 | NOT RUN | No handset evidence |

**M1.5 remains NOT COMPLETE.** Do not award a percentage until all required exact-head evidence and physical-device gates are satisfied. The current Android and Security workflows must be checked to completion before this table is superseded again.


## 2027-01-01 — PR #57 exact-head M1.5 qualification update

**PR:** [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft, not merged.  
**Branch / source:** audit/engineering-companion-2026-12-28 / e88625ce90e084f503a84ac31855a47e2cfccbf1.  
**Base:** feature/live-camera-local-model-inspection at 854590a78b82b22641bf12e4f73a1b0b1c85e4d9.  
**Compare:** 47 commits ahead / 0 behind.

### Exact-head workflow evidence

| Gate | Evidence | Status |
|---|---|---|
| Android JVM/unit | [Run 53164770428](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770428); 46 XML suites / 331 tests / 331 passed / 0 failed / 0 errors / 0 skipped | PASS |
| Android lint | Same run; 25 warnings and 2 hints remain | PASS WITH WARNINGS |
| ARM64 candidate | Artifact 18412335946; package com.bochishido.nexus.skydive.m14test; version 0.1.0-alpha.33 / 33; min SDK 30 / target 35 / compile 36; arm64-v8a only | PASS |
| APK identity, signature and checksum | SHA-256 dc8630eda1ea10c65f0f82d74cc5b0bb593ef844388c43b7fbf0c3a7ab7bb630; v2 signature verified; ephemeral debug certificate SHA-256 cc2eb868a3c8e60edb46515e192bb8ea23ea4f50be17056fecebaffb1493f26f | PASS; debug-only |
| Emulator install bundle | Artifact 18411198882 | PASS |
| Android 15 emulator | 12 tests / 12 passed / 0 failures / 0 errors / 0 skipped; artifact 18412806993 | PASS |
| Node/Core CI | [Run 53164770442](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770442) | PASS |
| Security | [Run 53164770496](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770496); Gitleaks, Dependency Review, and CodeQL Actions, Java/Kotlin, JavaScript/TypeScript succeeded | PASS |
| Repository guardrails | [Run 53164770517](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770517) | PASS |

### Android 15 emulator coverage

The 12 passing tests cover five navigation tests, emergency-stop revocation, microphone/camera permission denial, YUV/JPEG encoding and cleanup, the existing CameraX live-video frame/model bridge, process-recovery preparation, post-restart approval revocation, and Keystore report-credential storage/forget. The archive contains 25 screenshot images and sanitized logs. The emergency-stop test still checks actual task creation; the repair scrolls to the result before asserting. No production approval, expiry, emergency-stop or no-replay rule was loosened.

The emulator produced a 4,226-byte nexus-device-self-test/v1 report. Runner checks for payload digest, field allowlist and privacy validation passed. Its diagnostic statuses were 7 PASS / 0 FAIL / 7 BLOCKED / 3 NOT_RUN. The device was Google sdk_gphone64_x86_64 / Android API 35, without an imported local model or configured Core endpoint. The diagnostic did not start microphone/camera/screen recording, make a network request, upload a report or dispatch a device action.

### Updated M1.5 gate classification

| Gate | Current classification | Evidence boundary |
|---|---|---|
| M15-01 branch ancestry / source identity | PASS | PR #57 is 47 ahead / 0 behind; remains draft and unmerged |
| M15-02 JVM/unit, lint, ARM64 build | PASS WITH WARNINGS | 331/331 unit tests and build pass; 25 lint warnings / 2 hints remain |
| M15-03 emulator install / APK bundle | PASS | Exact-head bundle produced and installed |
| M15-04 Android 15 instrumentation | PASS | 12/12 exact-head tests pass |
| M15-05 report schema, digest and persistence | PASS | Report generated, restored and validated; some device capability checks were blocked/not run |
| M15-06 diagnostic privacy / permission denial | PASS | Field allowlist/privacy checks and denied-permission instrumentation pass; not a blanket audit of future features |
| M15-07 report preview / Android Sharesheet | PASS for preview/open flow | Preview and Sharesheet were shown; no destination was selected or external share completed |
| M15-08 direct GitHub report upload | PARTIAL — LIVE UPLOAD NOT RUN | Source, mocked HTTP tests and Keystore credential lifecycle exist; no real token/upload |
| M15-09 safety / process recovery | PASS on emulator | Emergency stop and process-restart approval revocation passed; physical behavior untested |
| M15-10 ARM64 qualification candidate | PASS | Exact package/version/ABI/signature/checksum verified; debug-only, not production |
| M15-11 physical HONOR ALI-AN00 | NOT RUN | No physical handset evidence |

**M1.5 disposition: CI + Android 15 emulator qualification PASS; M1.5 overall NOT COMPLETE.** Physical HONOR qualification and live report upload remain open. Broader visual QA is partial: a subset of the 25 screenshots was reviewed; landscape, font/display scaling, keyboard/IME and full control-by-control review remain open. No local-model inference or live provider round-trip is proven by this run.

The previous exact-head failure on 0ffe45596f9116995726f1caa8e4688316357d03 and cancelled intermediate runs remain historical evidence. This overlay supersedes their gate classification only; it does not delete those failures.


## 2027-01-01 — VAI-M0 repository and architecture audit

**Audit document:** [VAI-M0 repository and architecture audit](../voice-access-intelligence/VAI_M0_REPOSITORY_AUDIT_2027-01-01.md)  
**Audit commit:** `b8e8fb07d28f856566067e196f2c32c4c2a8eaab` (documentation only; parent `73c5c08fbcf41e0413e763d2695cf1f37517695f`).  
**Underlying code source reviewed:** `e88625ce90e084f503a84ac31855a47e2cfccbf1`; last tested Android code source, not changed by the audit commit.  

### VAI-M0 gate classification

| Gate | Status | Evidence / limitation |
|---|---|---|
| Active source/PR lineage | PASS | PR #57 on PR #52 screen-share stack; main is a historical archive baseline |
| Accessibility source map | PASS | One-shot, bounded, read-only observer; no gesture capability or action executor |
| Task tools/approval boundary | PASS for current scope | Only `get_skydive_status` and `open_installed_app`; one-shot approvals and fail-closed gate |
| Persistence architecture gap | DOCUMENTED | M1.3 is JSON snapshot + checksum; ADR's SQLite/Room + Keystore design is not implemented |
| Android build/dependency inventory | PASS for source inventory | API 30/35/36; LiteRT-LM 0.20.1; ORT 1.31.1; CameraX 1.7.0; no new runtime added |
| Media/voice pipeline mapping | PASS for source mapping | MediaProjection and CameraX bounded frame paths; mic foreground capture; Nara SAR completed Burmese chunks; Nara English-capable TTS is chunked |
| English streaming ASR/licensing shortlist | PARTIAL | sherpa-onnx Apache-2.0 and 20M/68M English Zipformer candidates identified; no model installed/benchmarked; exact voice-asset licence review remains |
| Core/Gemini route inventory | PASS for source mapping | Core client exists but no live provider round trip; Gemini PR #33/#34 are disconnected drafts |
| Google Play Accessibility distribution compliance | BLOCKED — OWNER DECISION | General-purpose assistant cannot assume accessibility-tool exemption for autonomous AccessibilityService action planning/execution; current observer remains read-only |
| Privacy-safe app/UI test corpus | NOT BUILT | Existing 331 JVM and 12 emulator tests do not meet proposed 200 routine / 100 multi-step cross-app corpus |
| HONOR resource/performance baselines | NOT RUN | No physical HONOR ALI-AN00 / Android 15 / MagicOS 9 measurement |

**VAI-M0 disposition: technical source audit COMPLETE; milestone overall PARTIAL / OWNER DECISION REQUIRED.** M1+ implementation remains NOT STARTED. No Accessibility action executor, sherpa dependency, speech model weights or background voice session was added.

### Distribution-policy decision gate

Before VAI-M1 cross-app actions are implemented, the owner must select the distribution/product route. For Google Play, keep AccessibilityService read-only or within a narrow permitted scope, provide prominent in-app disclosure and affirmative consent, submit the Accessibility declaration, and prefer narrower APIs/app intents or user handoff. Do not set `isAccessibilityTool=true` unless the app's actual primary purpose is disability assistance. Official references: [AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en) and [Developer Program Policy effective 9 December 2026](https://support.google.com/googleplay/android-developer/answer/18977446?rd=1).
