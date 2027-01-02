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

## Latest verified milestone checkpoint — 2027-01-01 (PR #57 head a4f51d4)

This is the latest completed exact-head CI checkpoint. Older ledger entries remain historical; do not reinterpret them as current status.

**Repository / PR:** Bochishido/nexus-skydive-project / [PR #57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft.  
**Branch:** `audit/engineering-companion-2026-12-28`.  
**Exact PR documentation head tested:** `a4f51d4edd678a254855b2596cb18123402c7701`.  
**Last code-bearing source tested:** `e88625ce90e084f503a84ac31855a47e2cfccbf1`. Compare e88625c...a4f51d4 is 3 ahead / 0 behind; all changed paths are documentation. No Android source, tests or build scripts changed.

### Exact-head workflows and evidence

| Workflow | Run / artifact | Result |
|---|---|---|
| Android build/JVM/lint/ARM64 + Android 15 emulator | [53169604327](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327) | **SUCCESS — both jobs passed** |
| JVM/unit report | [18413477391](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18413477391) | 331 tests / 46 suites on unchanged code source; 0 failures/errors/skips |
| Android lint | Same report | Task PASS; 25 warnings and 2 hints remain; no suppressions |
| ARM64 debug candidate | [18412719191](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18412719191) | APK identity, permissions, signature and checksum verification passed |
| Emulator install bundle | [18413948482](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18413948482) | Uploaded |
| Android 15 emulator evidence | [18413897617](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18413897617) | **12 tests; 0 failures, 0 errors, 0 skipped** |
| Node/Core CI | [53169604337](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604337) | PASS |
| Security Analysis | [53169604466](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604466) | PASS — Gitleaks, Dependency Review, CodeQL Actions, Java/Kotlin and JavaScript/TypeScript |
| Repository guardrails | [53169604447](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604447) | PASS |

The Android job executed `testDebugUnitTest lintDebug assembleDebug` and completed successfully. The emulator report uses schema `nexus-device-self-test/v1`, 4,227 bytes, payload SHA-256 `39ee4441cf28e15ee09501b6898388e6223a737cd51e69aeee819f114fcce4f3`; digest verification, field allowlist and privacy-field validation all passed. Device: Google Android API 35 x86_64 emulator, not HONOR.

### Milestone status

| Milestone | Evidence-backed disposition |
|---|---|
| M1 — action outcome distinction | Implementation/JVM policy paths pass; PARTIAL overall pending physical-device and broader real-action outcome qualification |
| M1.2 — bounded task graph policy | Implementation/JVM and selected UI paths pass; PARTIAL overall |
| M1.3 — durable snapshots/restart | Emulator restore/revocation gate PASS; actual store remains bounded JSON snapshot + checksum, not Room/SQLite + Keystore; physical durability open |
| M1.4 — one-shot approval/ExecutionGate/emergency stop | Current emulator suite PASS for expiry, duplicate consumption, single-use approval, emergency-stop revocation and no-replay recovery; no generic gesture executor |
| M1.5 — self-test/report bridge | Exact-head CI + Android 15 emulator gates PASS; milestone overall NOT COMPLETE |
| VAI-M0 — repository/architecture audit | Technical source audit COMPLETE; overall architecture closure PARTIAL / OWNER DECISION REQUIRED |
| VAI-M1+ | NOT STARTED; no streaming English ASR runtime/model, VAD, or background live-voice session added |

### Remaining qualification boundaries

- Physical HONOR ALI-AN00 / Android 15 / MagicOS 9: NOT RUN.
- Actual MediaProjection consent/grant/deny/revoke/repeat-session lifecycle: NOT RUN in this suite.
- Dedicated simultaneous screen-share + microphone foreground-service lifecycle: NOT RUN.
- Full visual audit (landscape, small screens, font/display scaling, keyboard/IME and every control): PARTIAL.
- Real GitHub diagnostic upload: NOT RUN; repository visibility is public and upload requires preview plus explicit owner authorization.
- Real local model inference, live provider round trip, HONOR performance/thermal/battery measurement: NOT RUN.
- Streaming English ASR, VAD, barge-in, synchronized A/V reasoning and independent background voice continuity: NOT IMPLEMENTED.
- AccessibilityService distribution route: OWNER DECISION REQUIRED. Current observer remains read-only; no Play accessibility exemption is assumed.

Issue [#46](https://github.com/Bochishido/nexus-skydive-project/issues/46) tracks the 25 warnings and 2 hints. Four redundant-`toString()` CodeQL annotations on instrumentation tests remain non-blocking review comments. No warnings were suppressed and no dependency/SDK update was made.

**Release boundary:** PR #57 remains open and draft. No merge, production signing, release, public diagnostic upload or device installation was performed.

---

# NEXUS Skydive Engineering Evidence Ledger

This file indexes engineering decisions, implementation checkpoints, CI evidence, device qualification and defects. Preserve exact refs, failed/cancelled attempts, test totals, artifacts, APK identity/checksum, device details and remaining risks. Do not treat emulator results as physical HONOR compatibility. Do not commit credentials, private content or unsanitized logs.

## Current M1.5 qualification checkpoint — 2026-12-31

**Accepted code source:** fda898befa6e0857bf266a11f6b206dfbf7fbc19  
**Prior documentation snapshot:** d447e4443c1acd7f58aa7b77ecbf26276d4c56b4  
**PR:** [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft  
**Branch:** audit/engineering-companion-2026-12-28

### Workflow results

| Workflow | Run | Result |
|---|---|---|
| Android build/JVM/lint/APK/emulator, attempt 2 | [52946630342](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342) | SUCCESS; both jobs passed |
| Node/Core CI | [52946630351](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630351) | PASS |
| Security Analysis | [52946630303](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630303) | PASS — Gitleaks, Dependency Review and CodeQL |
| Repository guardrails | [52946630273](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630273) | PASS |

### Android build and lint

- JVM/unit tests: **331 tests / 46 suites; 0 failures, 0 errors, 0 skipped**.
- Android lint task PASS; 25 warnings and 2 hints remain. No suppressions.
- ARM64 APK [18321718047](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18321718047); emulator bundle [18321209522](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18321209522); test/lint report [18322576261](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18322576261).
- Package com.bochishido.nexus.skydive.m14test; version 0.1.0-alpha.33; debug/test-only; ARM64 only; min SDK 30, target SDK 35, compile SDK 36.
- APK SHA-256: e32ab44c1da536254088f471542fa9392025458f6e8544ef1cb3d06bee21dc69.
- Ephemeral CI debug certificate; not production signed.

### Android 15 emulator — PASS

Run [52946630342](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342), attempt 2; evidence [18323322552](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18323322552).

Combined JUnit: **12 tests; 0 failures, 0 errors, 0 skipped**. Navigation/task/approval (5), permission denial, YUV/JPEG cleanup, live-video bridge, emergency stop, recovery preparation, post-restart verification and GitHub credential storage all passed. The restart verifier restored the report and confirmed the previous task approval and local AI approval were absent. Credential instrumentation proves local Keystore storage/forget behavior only, not a live upload.

Report schema nexus-device-self-test/v1, payload digest, strict field allowlist and privacy validation passed. The report had 17 checks (7 PASS, 7 BLOCKED, 3 NOT_RUN) and five limitations; no permission prompts, inference or network request occurred. Device was Google API 35 x86_64 emulator, not HONOR.

### Milestone qualification

| Milestone | Qualification |
|---|---|
| M1 action outcome distinction | Covered action outcomes/no-replay paths pass; physical behavior open |
| M1.2 bounded task graph | JVM and selected UI flows pass; broad product qualification partial |
| M1.3 durable snapshots/restart | Prepare and external restart restore/revocation pass; physical test open |
| M1.4 one-shot approval/ExecutionGate/emergency stop | Expiry, duplicate consumption, single-use approval and emergency-stop revocation pass |
| M1.5 self-test/report bridge | CI + Android 15 emulator qualification PASS for source fda898befa6e0857bf266a11f6b206dfbf7fbc19; physical/live integration open |

### Visual evidence and remaining gates

Portrait screenshots from artifact 18323322552 show navigation, tasks, approvals, permission denial, emergency stop, report preview/share and post-restart no-pending-approval state. Primary headings/controls are legible; visual hierarchy is consistent. Supporting copy is compact; no definite clipping or contrast failure was found in reviewed screens. Landscape, small screens, large font/display scaling, IME and exhaustive control review remain open.

Attempt 1 was cancelled during recovery verification after 10 tests and remains an incomplete historical record: [artifact 18323056307](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342). Attempt 2 passed 12/12.

Physical HONOR ALI-AN00 / Android 15 / MagicOS 9: NOT RUN. Real GitHub diagnostic upload: NOT RUN. Real model/provider round trip and on-device performance: NOT RUN. Long-duration voice, continuous A/V reasoning, partial ASR/VAD/barge-in and independent background continuity: NOT IMPLEMENTED / separate work. Production signing, merge and release: NOT AUTHORIZED.

**Next action:** physical HONOR qualification and separately authorized upload/provider tests.

---

## Baseline evidence — M1.4 qualification attempt

**Recorded from the repository inspection on 2026-12-20.** This is a historical snapshot; re-fetch the links before treating it as the current branch state.

| Field | Recorded evidence |
|---|---|
| Repository | `Bochishido/nexus-skydive-project` |
| Branch | `feature/m1-4-safe-execution` |
| Inspected commit | `394cc9dc795cc41dd7346a3043b4d00e749cf002` |
| Pull request | [PR #23 — M1.4 safe execution](https://github.com/Bochishido/nexus-skydive-project/pull/23), open draft at inspection |
| Dependency | [PR #22 — M1.3 durable task storage](https://github.com/Bochishido/nexus-skydive-project/pull/22), open draft at inspection |
| Node CI | [Run 50667769469](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50667769469) — success for the inspected commit |
| Android CI | [Run 50667769417](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50667769417) — failed for the inspected commit |
| Android unit tests | 264 completed; one failure reported |
| Report artifact | Artifact ID `17382741940`; fetchable from the run's Artifacts section while retained |
| Reported failing test | `AgentTaskExecutionCoordinatorTest.processDeathBeforeDispatchRevokesApprovalAndCancelsTask` |
| Failure source location | `AgentTaskExecutionCoordinatorTest.kt:925` (as surfaced by the CI test report) |
| APK qualification | Not established by this failed run; do not claim an installable APK was produced or qualified |
| Physical HONOR test | Not performed / not evidenced in this snapshot |

### Initial defect hypothesis — not yet a verified fix

The investigation suggested that a stale in-memory approval capability could remain visible across a simulated process-session boundary after persisted approval recovery revoked the old capability. This was a working diagnosis, not a passing verification result.

A source change was attempted to bind in-memory issued approval state to a process-session identifier and clear stale state during coordinator initialization. Its correctness must be established by the exact-head Android tests and a review of the diff. Do not mark the defect resolved until the named test and full relevant suite pass.

## M1.4 Safe Local Task Execution — automated device-test build qualification

**Recorded:** 2026-12-20. This entry supplements, and does not replace, the historical failed baseline above.

- Status: **AUTOMATED CI PASSED; PHYSICAL DEVICE TEST PENDING**.
- Repository / branch: `Bochishido/nexus-skydive-project` / `feature/m1-4-safe-execution`.
- Qualified code commit / parent: `6f4edd931e84ce5e512d6e9231d697ccd996090d` / `72812dd7768af3a62835f5a55aa84606fbc613fa`.
- Pull request: [PR #23 — M1.4 safe local task execution](https://github.com/Bochishido/nexus-skydive-project/pull/23), open draft, not merged. Base PR #22 remains an unmerged prerequisite.
- Android push CI: [Run 50673193779](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50673193779) — success; test, lint, assemble, APK identity/ABI/permission/signature/checksum verification and artifact uploads passed.
- Android PR CI: [Run 50673199523](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50673199523) — success; same Android stages passed.
- Node push CI: [Run 50673194697](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50673194697) — success.
- Node PR CI: [Run 50673199520](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50673199520) — success.
- Android unit tests: 268 tests, 0 failures, 0 errors, 0 skipped on each Android run. Report artifact IDs: push `17385430963`; PR `17385038287`.
- Node test outcomes: normal and strict Skydive suites each 116/118 passed, 0 failed, 2 skipped; durable task suite 32/32; Core root 360/360; sequential integration 173/173; Core–Skydive API integration 4/4. Both push and PR workflows passed.
- Installable artifact: push artifact ID `17385092366`, name `nexus-skydive-m14-test-alpha-33-debug`; artifact ZIP SHA-256 `6cb5159bd921a0499dac177a415d06d2ba137c04a9d5b9ea7e4c776c48e1eff6`.
- APK SHA-256: `62ba6291700326a3a054af195be888dca494025e296829ec3021251795489f1a` (re-computed after extraction and matched `SHA256SUMS.txt`).
- Package / version / ABI: `com.bochishido.nexus.skydive.m14test`, `0.1.0-alpha.33`, debug/test-only, `arm64-v8a` only; min SDK 30, target SDK 35, compile SDK 36. Release application ID remains `com.bochishido.nexus.skydive`.
- Signing identity: Android v2 signature verified; push-run debug certificate SHA-256 `71ca62fc10ca5693d39133dfe3c32ea2f56c77f098cbe7fbec67e3a5e5f10d2a`. Certificate is ephemeral per CI runner. The `.m14test` package allows this candidate to coexist with the prior app without removing its app-private data; a future CI-signed replacement of the test package may itself require uninstalling that test package first.
- Lint: `lintDebug` passed; SARIF contains 19 advisory findings, retained for follow-up rather than treated as a CI blocker.
- Physical device: **not performed**. The target HONOR ALI-AN00 / Android 15 must still be tested by the user; no runtime success, performance or compatibility claim is inferred from CI.
- Defects and fixes: the `2f53f3e` attempt had one failing Android test because its assertion expected a post-dispatch failure even though the coordinator now revokes approval and cancels before dispatch when the gate is unarmed. Commit `c9ec40db1486ea2da9d159f027e5fb7c58e03560` corrected the test to assert `DEVICE_ACTION_GATE_NOT_ARMED`, zero adapter dispatch, cancelled task/step, revoked approval and no receipt. The side-by-side package was added at `40abafed141a1e14b1ce499c2c5051320441c6ca`; the checksum target mismatch was corrected at `6f4edd931e84ce5e512d6e9231d697ccd996090d`.
- Scope and limitations: only `get_skydive_status` and `open_installed_app` are registered native task tools. No arbitrary shell, taps, swipes, typing, generic accessibility automation or automatic retry. This debug candidate is not a production release; no M1.5 observation/verification capability is claimed.
- Next action: install the side-by-side M1.4 APK on the HONOR device, configure its separately labelled Accessibility service only when the user explicitly chooses to, and complete the controlled device-test checklist. Keep PR #23 draft pending that device test and prerequisite sequencing.

## Milestone handoff template

Copy this section for each new qualification attempt and replace every placeholder. Do not delete prior historical entries.

### [Milestone / qualification name] — [YYYY-MM-DD]

- Status: NOT RUN / IN PROGRESS / PASSED / FAILED / BLOCKED
- Repository / branch:
- Commit SHA / parent SHA:
- Pull request:
- Android workflow run and URL:
- Node workflow run and URL:
- Android job outcomes:
- Node job outcomes:
- Unit/integration test totals:
- Failed tests and report links:
- Build artifact name / ID / checksum:
- Package ID / version / ABI / signing identity:
- Device model / Android version / physical test result:
- Security and privacy checks:
- Defects found:
- Fix commits:
- First passing verification run:
- Known limitations / unverified claims:
- Next action and owner:

## Device Test Bridge evidence requirements

When the Android-native Device Test Bridge is implemented, record its evidence separately from CI:

- Explicit user opt-in and session start/stop events.
- Diagnostic bundle schema/version and checksum.
- App version, build commit, package identity, ABI, Android API level.
- Only bounded, privacy-filtered app diagnostics and resource measurements.
- Test names, timestamps, outcomes, and reproducible failure identifiers.
- Upload destination, authentication mode, consent scope, and upload result.
- No silent installation, unrestricted remote control, credential collection, or raw personal-data logging.
- A clear statement that device-side reports are not proof of capabilities that were not actually exercised.

The bridge must not upload anything until the user explicitly starts a diagnostic session and reviews the data scope. Every session must be stoppable, and the report must be inspectable before upload.


## M1.4 UI routing correction — exact-head qualification evidence (2026-12-20)

**Code change:** [637cb3f7b44992efdc2f00104b6e914fb639a239](https://github.com/Bochishido/nexus-skydive-project/commit/637cb3f7b44992efdc2f00104b6e914fb639a239)  
**Parent:** `b1331be54664c1ee82a2a53437bac1715cf158f7`  
**Pull request:** [#23 — M1.4: Android one-shot approved task execution](https://github.com/Bochishido/nexus-skydive-project/pull/23)  
**Branch:** `feature/m1-4-safe-execution`  
**State:** PR remains open and draft; no merge or release.

### Defects corrected

1. The Approvals destination only rendered the legacy model-tool approval queue. The M1.4 native task-step approval capability was rendered inside Tasks, so the header's Safety route did not expose the approval needed to continue an M1.4 task. The native task approval now appears on Approvals with task/step/tool/target/argument/risk/revision/expiry information, a live monotonic expiry countdown, and explicit one-shot Approve / Deny actions. Tasks links to this canonical approval destination.
2. Activity rendered only the legacy agent action journal. Native M1.4 execution receipts were not visible there. Activity now includes the durable M1.4 task execution receipts and labels adapter acceptance as unverified rather than claiming outcome verification.

This change is routing and presentation of existing M1.4 state/callbacks; it does not add tools, automatic execution, generic accessibility gestures, or independent outcome verification.

### Exact-head automated evidence

All four workflows completed successfully against this exact code commit:

| Workflow | Run | Conclusion |
|---|---:|---|
| Android push | [50675704112](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50675704112) | Success |
| Node push | [50675704084](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50675704084) | Success |
| Android pull request | [50675710554](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50675710554) | Success |
| Node pull request | [50675710542](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50675710542) | Success |

Both Android XML reports contain **268 tests, 0 failures, 0 errors, 0 skipped**. `testDebugUnitTest`, `lintDebug`, and `assembleDebug` passed in both workflows. The Android identity/permission/ABI/signature/checksum verification and both artifact uploads passed. The lint SARIF contains 20 advisory findings; no lint error blocked the build. Review them individually in future dependency/compatibility work rather than treating a successful lint job as evidence that no advisories exist.

Node push and PR jobs each report:
- Skydive normal: 116/118 passed, 0 failed, 2 skipped.
- Skydive strict: 116/118 passed, 0 failed, 2 skipped.
- Skydive durable: 32/32.
- Core root: 360/360.
- Core Agent Workflow sequential: 173/173.
- Core–Skydive API integration: 4/4.

The two Skydive skips are the Linux network-namespace integration cases; the runner cannot create unprivileged user/network namespaces (`unshare` is denied). They are environmental skips, not passing network-namespace tests.

### Installable debug candidate

Push artifact: [Android APK artifact 17386156814](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50675704112)  
Report artifact: [Android test/lint reports 17385618067](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50675704112)

- Version: `0.1.0-alpha.33`, versionCode `33`.
- Package: `com.bochishido.nexus.skydive.m14test`; launcher label: `NEXUS Skydive M1.4 Test`.
- Build type: debug/test-only; debug signing identity is generated by CI and is not stable between runs.
- ABI: `arm64-v8a` only.
- Min SDK 30; target SDK 35; compile SDK 36.
- APK SHA-256: `f0f225af1a64a254906006ca139ddaada17ca7d93b791928a672ec2651df9826`.
- APK size: 103,576,776 bytes.
- Push-run signer certificate SHA-256: `c879af76bda0302e56411658ac351c8d366ba07d5f89f9dc0f92a974048fc2c4`.

The `.m14test` suffix is intentional: this build is side-by-side with `com.bochishido.nexus.skydive` and must not replace the existing installation or its data. The PR-run APK has a different ephemeral debug signer and is not the selected install candidate.

### Runtime qualification limitation

An Android 15 cloud test device could be started. The APK Runner accepted the local path only by returning a shell upload command; the execution container could not resolve the runner upload host, so installation and Compose interaction tests were not completed. No HONOR ALI-AN00 physical-device run is recorded. Therefore this is **automatically qualified source + debug APK candidate**, not a device-validated or production release. User-reported UI/runtime defects beyond the two source-level routing defects remain unreplicated until device evidence is collected.

### Next qualification actions

1. Test the `NEXUS Skydive M1.4 Test` package (not the original `NEXUS Skydive`) on HONOR ALI-AN00 / Android 15.
2. Exercise navigation, chat composer gating, model import/initialization, Core settings, camera/microphone permissions, Tasks create/accept/approval, Emergency Stop and Activity receipts.
3. Capture privacy-filtered screenshots and exact error messages; map every visible control to an enabled state and callback; add Compose UI/instrumented tests for these paths.
4. Keep PR #23 draft and do not merge or release the debug APK until actual UI/device qualification and prerequisite PR sequencing are resolved.


## M1.5 continuation — emulator failure, self-test preview and branch reconciliation

**Observation date:** 2026-12-21 UTC  
**Repository:** `Bochishido/nexus-skydive-project`  
**Scope:** Continue M1.5 only. No M1.6 work, PR merge, release publication, force-push or destructive action.

### Existing failure preserved

- Android workflow run [50776409960](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50776409960), source SHA `3603a86107aaa72781c66239ea3dc226704d2ccb`.
- Android unit/lint/ARM64 build job: SUCCESS. Emulator job: FAILURE.
- Emulator boot completed. The emulator action's script did not receive a usable `GITHUB_WORKSPACE`; the required expansion resolved empty and `mkdir -p "$evidence_dir"` failed before APK installation or instrumentation.
- This is a workflow action execution-environment defect. No Android app crash or test assertion failure was observed in this run.
- Historical artifacts retained: ARM64 debug artifact ID `17426947133`, emulator install bundle `17426947125`, JVM/lint reports `17426807448`. These are historical M1.5 run outputs, not the final candidate.

### Implementation changes

- Workflow fix commit: `8e7c2f5a12147ff45ea9e10641128d4d8fdfc31d`. Workspace is derived from the action's actual `pwd -P`; `GITHUB_WORKSPACE` is optional and only used for consistency checking.
- Report preview UI commit: `c26e55e326f5493ecf9de542470358b70f474f80`; complete report can be inspected in a scrollable preview before launching the Android Sharesheet.
- Activity integration commit: `0131c39c80d99bade10445aa07995541989c92bf`.
- Instrumentation commit: `cb3c94886520f55782e6dbd3d3956c4a8f4f2ab3`; test checks app-private report persistence, 32 KiB bound, schema identifier, SHA-256 digest, text-share handler availability and preview UI.
- CI report-validation commit: `d17c7a5f0abf828e450a1195efc80945ff8f095c`; workflow validates persisted report size, JSON structure, payload digest and privacy field allowlist.
- Emulator script now installs both app and test APKs, verifies both SHA-256 checksums, preserves instrumentation output and uses an EXIT trap to collect screenshots and sanitized logs even after failures. Normal `INSTRUMENTATION_CODE: -1` is no longer treated as a failure; JUnit failure/error markers and missing success summaries fail the job.

### Branch lineage reconciliation

- PR #26 head: `d31a96e16f561af69b246dc66c7d82d7d02059d2`.
- PR #27 pre-reconciliation head: `d17c7a5f0abf828e450a1195efc80945ff8f095c`.
- PR #27 reconciliation merge commit: `777572a720fb37168c6ce00058dcfa63e4912d7b`, parents in order: PR #27 head then PR #26 head.
- PR #27 now compares as 29 commits ahead / 0 behind PR #26 base. The branch update was a fast-forward from its previous head; no force-push or PR merge occurred.
- PR #26 and PR #27 remain open and draft.

### Exact-head qualification state at record time

- Node CI run [50825601676](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50825601676): QUEUED for reconciliation head `777572a720fb37168c6ce00058dcfa63e4912d7b).
- Android CI run [50825601916](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50825601916): PENDING for the same head.
- These runs predate the documentation-only follow-up commits and must not be used as final-head proof. Final exact-head runs must be inspected after the evidence docs are committed.
- The relay is not configured. The Android Sharesheet is the explicit local export fallback; no GitHub upload is claimed.
- Physical HONOR ALI-AN00 / Android 15 qualification remains separate and NOT VERIFIED ON DEVICE.
- No M1.5 final candidate APK, final checksum, emulator screenshot or passing emulator report is claimed at this checkpoint.


### Expanded Android safety instrumentation — source checkpoint

- Instrumentation source commit: `95760cd4c17a1c190d73ef6a6cc35ae11a42d95d`.
- The navigation/self-test scenario now asserts camera and microphone remain denied, verifies those report checks are BLOCKED, reads the app-private report and verifies its SHA-256 digest, checks text-share handler availability, and captures the pre-share report preview.
- A second Android instrumentation scenario creates and accepts a deterministic local read-only `get_skydive_status` task, requests its one-time approval, denies it without dispatch, triggers emergency stop, force-stops/relaunches the app, and verifies the fresh process is disarmed.
- Screenshots from the safety scenario are written to the app-specific `pec-m1-5` directory and collected by the workflow's EXIT trap.
- Existing JVM regression sources include exact approval expiry, one-shot consumption, concurrent duplicate consumption, permission loss, emergency-stop race, process death before/after dispatch and uncertain-outcome no-replay cases. These are mocked/local logic tests, not external app launch proof.
- Documentation updates for this expanded scenario are on the same M1.5 branch. The latest exact-head CI run must be inspected before any PASS status is awarded; no Android instrumentation result is claimed for this source checkpoint yet.

### Final M1.5 source expansion before exact-head requalification

- Additional Android safety instrumentation source commit: `95760cd4c17a1c190d73ef6a6cc35ae11a42d95d` (task denial, emergency stop and process restart scenario).
- Additional serializer regression source commit: `1d57e07974b52efd15cebaec64576f0396b92bf6` (malformed source SHA, duplicate check IDs, limitation bound, inconsistent model readiness and invalid thermal label).
- M1.5 candidate artifact naming update: `92e98d6caec86bc3c6590c9255e26c19d50ea809`; expected artifact name `nexus-skydive-m1-5-arm64-debug-candidate`, APK filename `NEXUS_Skydive_M1_5_Alpha33_ARM64_debug.apk`.
- The final exact-head CI must include these commits and the evidence-document follow-up. Earlier in-progress/cancelled workflow runs are not acceptance evidence for the final branch head.


### PR #26 and #27 stacked branch follow-up

- PR #26 independently exhibited the same empty workspace failure in Android run [50776399465](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50776399465): its Android build/unit/lint/ARM64 artifact job passed, while the Android 15 emulator job failed before APK installation/instrumentation.
- PR #26 workflow fix commit: `3a32d466dbd141dd407b5168e35686e7fd8c547f`. This applies `pwd -P` workspace resolution and EXIT-trap screenshot/log capture to the base emulator pipeline.
- PR #27 now includes PR #26's updated head as second parent in merge commit `a19cf4db581bdb9dfcfed6351dfa075e3d6a9ee0`. Parent SHAs: PR #27 prior head `61e7f2a37714b79ea09d9cf10788ddb19125ae1f`, PR #26 head `3a32d466dbd141dd407b5168e35686e7fd8c547f`.
- PR #26 remains open/draft and is based on M1.4 safe execution. PR #27 remains open/draft and is based on PR #26. The PR #27 comparison is 42 ahead / 0 behind.
- PR #26 Android requalification run [50826646244](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50826646244) was in progress at record time. PR #27 Android run [50826671052](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50826671052) was pending; Node run [50826671088](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50826671088) was queued. These do not include this later documentation-only commit.

### Android workflow event-concurrency repair and final stack checkpoint

- Repeated cancelled Android runs were traced to `concurrency.group` using only the branch name while both `push` and `pull_request` events trigger the same workflow. Each event could cancel the other event's run.
- Both PR #26 and PR #27 now use `nexus-skydive-android-${{ github.event_name }}-${{ github.head_ref || github.ref_name }}`. This isolates event types while retaining cancellation of superseded runs within the same event/branch.
- PR #26 workflow commit: `d8f962541c82243d9f37188f67f007fb3b86bb53`.
- PR #27 head after incorporating PR #26: `b8e84bd92c827dc867a3e97f664cdcafb53b310d`, parents `7707e3aabd1dcb56abf399fa883a3ca5fb11532c` and `d8f962541c82243d9f37188f67f007fb3b86bb53`; 47 ahead / 0 behind its base.
- PR #27 exact-head Android run [50826884958](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50826884958) and Node run [50826885011](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50826885011) were queued. PR #26 Android run [50826848661](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50826848661) was in progress. No PASS is awarded from these pending states.

### Exact final-head Node CI qualification

- The Node CI workflow previously excluded Markdown/docs-only commits, so it could not produce a run on the final evidence-document SHA. PR #27 removes that ignore filter in commit `9fb9482b24c390046db5e3c3bf5d1a28069b6d4c`.
- The subsequent documentation commit will be the final source head for this mission and will trigger both Android and Node workflows. Only those exact-head results will be used for final software acceptance.

### Final emulator action-shell diagnosis and script extraction

- PR #26 emulator run [50826848661](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50826848661) and PR #27 run [50827096258](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50827096258) disproved the earlier `pwd -P` multi-line repair. Logs showed the action executing each supplied script line as a separate `/usr/bin/sh -c` process. The first `if` line failed with `Syntax error: end of file unexpected (expecting "fi")`; variable state was not preserved. The original empty `GITHUB_WORKSPACE` was not the only cause.
- Final implementation adds `scripts/ci/run-android-emulator-tests.sh`. The action's `script` input is now exactly one `bash ...` command and passes `${{ github.workspace }}` explicitly as argument one. Bash owns the entire procedure, variables, trap and report validation in one process.
- PR #26 final runner commit: `c8ac5cb307d88d4323e541750782de064649eaf9`.
- PR #27 final runner stack commit: `a312bae23304193e9c32554079f9955ea336bb7a`, parent PR #27 pre-merge head `af4613a1290c7590d8c6afa124c0b8f54ba1bd8d` plus PR #26 head `c8ac5cb307d88d4323e541750782de064649eaf9`.
- GitHub compare reports PR #27 57 ahead / 0 behind and mergeable. Both PRs remain open/draft.
- New exact-head runs must verify the extracted runner. Earlier emulator jobs that failed at the multi-line script syntax error are historical failures, not evidence for the extracted runner.

### M1.5 debug candidate launcher identity

- Commit `5bf1648cf8d5adcf53649dc71c8b136298a2f79d` updates the debug launcher and accessibility-service labels from the stale `NEXUS Skydive M1.4 Test` to `NEXUS Skydive M1.5 Test`.
- Package remains `com.bochishido.nexus.skydive.m14test`; version remains `0.1.0-alpha.33` / versionCode 33. The build is debug-signed. Final APK identity must be re-verified after this change.

### Android navigation locator repair

- PR #26 run [50828648578](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50828648578) confirmed the extracted Bash runner worked: explicit workspace resolved, both emulator APK SHA-256 checks passed, app and instrumentation APKs installed, and `AndroidJUnitRunner` started.
- Instrumentation then failed on the first primary navigation element with `ElementNotFoundException`. Screenshot `00-home.png` in artifact [17449368781](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50828648578/artifacts/17449368781) shows the navigation labels. The test locator incorrectly required `isClickable` on the Compose text node, although click handling is on its parent. This was a test locator defect, not an app navigation failure.
- Fix commit `8fa37155e4552746dd16828bb03ed6103f56a139` removes the clickability requirement and taps the visible text node bounds. The new exact-head run must verify navigation and all subsequent flows.

### 2026-12-21 M1.5 emulator qualification diagnosis and repair

- Current PR #26 head: `c8ac5cb307d88d4323e541750782de064649eaf9`, based on M1.4 `b658967a55db49426e57c0bb4f61565b16c337dd`; compare: 22 ahead / 0 behind.
- Current PR #27 head at this record: `04a5af179e0c46b6525574799038d9e7663f10f4`, based on PR #26 `c8ac5cb307d88d4323e541750782de064649eaf9`; compare: 71 ahead / 0 behind. No merge or force-push performed.
- Exact-head baseline run before the latest instrumentation selector correction: [Android run 50829000112](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50829000112), tested commit `7b335cc0920373927d4b306fd9c43a8c92747063`. Android JVM/unit + lint + ARM64 APK job PASS. Node run [50829000247](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50829000247) PASS on the same SHA.
- Retrieved and inspected the unit-test artifact (ID `17450815190`): 37 JUnit XML suites, 278 tests, 278 passed, 0 failures, 0 errors, 0 skipped. This includes explicit coordinator tests for approval expiry, one-time consumption, duplicate concurrent consumption, emergency stop, permission loss, process death and interrupted-dispatch recovery, plus serializer privacy/schema/digest tests.
- ARM64 debug candidate artifact ID `17449747208`: package `com.bochishido.nexus.skydive.m14test`, version `0.1.0-alpha.33`, versionCode 33, ABI `arm64-v8a` only, v2 signature valid, debug certificate SHA-256 `5304dbde5ea9adbedb010e721151347967ca75daa0123d9528124a772eb16e62`, APK SHA-256 `3616990a55949db95b67fae790c14d41873edef310a348032dcdef1d97e6eea6`. This is a historical pre-fix artifact, not the final candidate.
- Emulator job on run 50829000112 FAIL: both instrumentation tests failed with `ElementNotFoundException` while looking up Compose navigation labels using the UiAutomator Kotlin DSL (test lines 58 and 166). The app did launch and the genuine initial screenshot was captured; the test did not reach self-test generation, so the persisted-report check also failed as a consequence. The failure is not an app crash and not the prior workspace-path failure.
- Genuine failure evidence artifact ID `17449692725`: [Android 15 emulator evidence](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50829000112/artifacts/17449692725). It contains initial UI screenshot, final emulator screenshot, instrumentation output, runner output and app logcat. Initial screenshot shows the running app and primary navigation. Final screen is the Android launcher after the failed tests.
- Repair commits: `8a5a1f7db76540d955ab423cec6248fde49a46df` changes test interaction to explicit UiAutomator visible-text selectors; `de4995f9802755684b4c94e7062a238ff53de3e6` adds JUnit XML conversion for raw AndroidJUnitRunner status output; `04a5af179e0c46b6525574799038d9e7663f10f4` wires XML generation and independently recomputes the persisted report payload SHA-256.
- Exact-head reruns for `04a5af179e0c46b6525574799038d9e7663f10f4` were queued/in progress at the time of this entry; no emulator PASS is claimed. The extracted single-process Bash runner fixes the earlier action-shell issue, but its end-to-end pass is still pending.
- Physical HONOR ALI-AN00 evidence remains separate and NOT RUN. No server-side GitHub diagnostic relay is configured; Android Sharesheet is the honest local export path.


## 2026-12-22 — M1.5 self-test reporting continuation

- The earlier M1.5 self-test already generated a digest-protected JSON report locally and exposed the Android Sharesheet, but had no direct GitHub upload path. This was confirmed from source; “shareable” was not treated as “uploaded”.
- Added a user-configured fine-grained GitHub report token store using Android Keystore AES-256-GCM, repository identity verification, strict HTTPS `api.github.com` client, bounded response sizes/timeouts, report schema/digest validation, and a dedicated `nexus-device-reports` branch writer. Upload is per-report, user-confirmed after the exact report preview; no default-branch writes.
- The report relay only uploads the existing allowlisted diagnostic JSON. It does not collect/upload chats, prompts, generated model output, screenshots, media, location, clipboard, contacts, notifications or unique device identifiers.
- Mocked HTTP unit tests cover branch bootstrap, exact report serialization upload, idempotent duplicate handling, invalid-report rejection, authentication failure and missing Contents write permission. Android instrumentation checks that the synthetic token is encrypted in Keystore-backed preferences and can be forgotten. No real token is used in CI.
- The repository is currently public. The app now warns that uploaded reports are publicly readable, including device model/manufacturer, Android version, memory/storage snapshot, thermal state, build/source identity and diagnostic results.
- **Qualification at record time:** implementation source blobs are prepared but not yet committed to the M1.5 branch. Exact-head workflows, test results, APK integrity and emulator results are therefore NOT RUN for the relay implementation. Physical HONOR device qualification is NOT RUN. No remote device report has been uploaded.
- The Compose plugin resolution rule is being corrected to fall back to the exact root-pinned Kotlin/Compose version `2.4.21` when Gradle omits the version from the app subproject plugin request. The previous run `50996115354` at SHA `bd92f1941e0526197df71e076eaf80a343c8b6f2` failed during configuration before application compilation; its emulator job was skipped.


### 2026-12-22 — self-test failure-code and semantic-integrity hardening

- Added stable, bounded failure codes for app identity, memory snapshot, storage snapshot and a previously attempted local inference failure. Raw exception text and device file paths are not exported.
- Strengthened `DeviceSelfTestReportSerializer.isValidSerialized` to rebuild the typed report and rerun all semantic validation constraints before export/upload. Exact keys, source, IDs, timestamps, device ranges, capability consistency, test status/failure code formats, field lengths, limitations, 32 KiB size and payload digest are checked.
- Added tamper regressions for invalid failure-code and app metadata content even when the payload SHA-256 is recomputed. Exact-head CI has not yet run for this follow-up commit.


### 2026-12-22 — local inference diagnostic outcome accuracy

- Replaced inference-result inference from a mutable UI status string with explicit attempted/passed/running/cancelled/failure-code state.
- User cancellation and active inference map to `NOT_RUN`, not `FAIL`. Preflight blocks do not overwrite the last actual inference result. OOM, empty output, interrupted stream and runtime exception have distinct stable codes.
- Added pure JVM policy tests for cancellation, active state, pass, failure code and fallback behavior. Exact-head CI is pending for this follow-up.


### 2026-12-22 report duplicate-path integrity

The GitHub relay now byte-compares any existing report file before returning an "already uploaded" result. If contents differ or the existing file cannot be verified, it fails with a conflict/unverifiable error and does not overwrite. A mocked test covers path collision. This follow-up awaits exact-head CI.

## 2026-12-31 — PR #57 M1.5 exact-head retest and UI evidence

### Previous exact-head attempt

- Repository / branch: `Bochishido/nexus-skydive-project` / `audit/engineering-companion-2026-12-28`.
- Tested commit: `85082f3d47e50a89d952f56dbdca662c2a495ced`.
- PR: [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft, not merged.
- Android run: [52896037669](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669).
- Android build/JVM/lint/ARM64 APK identity/signature/checksum job: PASS.
- Android 15 instrumentation: 7 passed / 3 failed (10 total). Navigation, permission-denial, YUV/JPEG, live-video bridge and GitHub credential-store passed. Emergency-stop and process-recovery preparation failed on transient UI text assertions; process-recovery verification failed to scroll the report preview to the DEVICE section.
- Node [52896037694](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037694), Security [52896037682](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037682), and guardrails [52896037727](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037727): PASS.
- Artifact IDs: ARM64 candidate `18301152500`; emulator install bundle `18302010800`; unit/lint reports `18300289604`; emulator evidence `18302596152`.

### Test-only repair

- Commit: [44edd2c3d97d0b38132e26357dc163ed4f475873](https://github.com/Bochishido/nexus-skydive-project/commit/44edd2c3d97d0b38132e26357dc163ed4f475873).
- Replaced the transient `accepted locally` assertion with the next actionable request-approval control.
- Opened Approvals from the pending-approval card rather than relying on transient status copy or repeated navigation swipes.
- Scrolled the report preview to the DEVICE section before asserting it.
- These are instrumentation changes only. Approval scope, expiry, emergency stop, no-replay behavior and production code were not weakened.

### Exact-head retest

- Android run [52898090038](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898090038): IN PROGRESS at the time this entry was prepared.
- Node run [52898090193](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898090193): PASS.
- Security run [52898090084](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898090084): IN PROGRESS at the time this entry was prepared.
- Guardrails run [52898090120](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898090120): PASS.

### Visual review and remaining boundaries

The native-resolution portrait screenshots in artifact `18302596152` show consistent dark styling, mint/copper accents, readable primary headings and controls, and structured diagnostic report sections. Scrolled Tasks evidence respects the fixed header and bottom navigation. Supporting copy/status labels are compact. Landscape, larger font/display scaling, small-screen layouts, keyboard/IME obstruction and full control-by-control visual review remain unverified.

Physical HONOR ALI-AN00 / Android 15 / MagicOS 9 qualification remains NOT RUN. No real GitHub report upload or real local-model round trip is proven by these runs. M1.5 is NOT COMPLETE until the exact-head emulator retest passes and remaining owner/device gates are addressed.


## 2027-01-01 — Exact-head M1.5 evidence package (PR #57)

**Source:** e88625ce90e084f503a84ac31855a47e2cfccbf1  
**Branch / PR:** audit/engineering-companion-2026-12-28 / [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft  
**Base:** feature/live-camera-local-model-inspection at 854590a78b82b22641bf12e4f73a1b0b1c85e4d9; 47 ahead / 0 behind.

- Android build/JVM/lint/ARM64/emulator: [53164770428](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770428) — SUCCESS; both jobs succeeded.
- Node/Core CI: [53164770442](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770442) — SUCCESS.
- Security: [53164770496](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770496) — SUCCESS; Gitleaks, Dependency Review and all CodeQL jobs succeeded.
- Repository guardrails: [53164770517](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770517) — SUCCESS.
- JVM artifact 18411897157: 46 XML suites, 331 tests, 331 passed, 0 failure/error/skip.
- Emulator evidence artifact 18412806993: 12 instrumentation tests, 12 passed, 0 failure/error/skip; 25 screenshot images; sanitized logs and per-suite JUnit XML.
- ARM64 candidate artifact 18412335946; emulator install bundle 18411198882.
- APK: com.bochishido.nexus.skydive.m14test, 0.1.0-alpha.33 / versionCode 33, arm64-v8a only; SHA-256 dc8630eda1ea10c65f0f82d74cc5b0bb593ef844388c43b7fbf0c3a7ab7bb630; v2 signature valid; signer certificate SHA-256 cc2eb868a3c8e60edb46515e192bb8ea23ea4f50be17056fecebaffb1493f26f. This is an ephemeral debug-signed side-by-side test build, not a production release.
- Lint passed with 25 warnings and 2 hints; no blanket suppression.
- Report: nexus-device-self-test/v1, 4,226 bytes; runner logged digest, field allowlist and privacy verification PASS; 7 diagnostic checks PASS / 0 FAIL / 7 BLOCKED / 3 NOT_RUN. Device identity in this report is the Google API 35 emulator.

Evidence does not qualify physical HONOR behavior, MediaProjection grant/revoke, concurrent screen + microphone service lifecycle, actual provider/model round-trip, local inference performance, live report upload, partial streaming ASR, VAD/barge-in, timestamp-aligned AV, or durable background voice continuity. No real GitHub token/report was used; the repository is public and any eventual uploaded diagnostic will be publicly readable.


## 2027-01-01 — VAI-M0 source and policy audit record

- **Audit document:** `docs/voice-access-intelligence/VAI_M0_REPOSITORY_AUDIT_2027-01-01.md` (added in commit `b8e8fb07d28f856566067e196f2c32c4c2a8eaab`).
- **Commit parent:** `73c5c08fbcf41e0413e763d2695cf1f37517695f`; the audit commit changes documentation only. It does not change Android source, tests or build scripts.
- **Code source audited/tested:** `e88625ce90e084f503a84ac31855a47e2cfccbf1`.
- **Repository/PR:** PR #57, branch `audit/engineering-companion-2026-12-28`, base PR #52 stack. PR remains open/draft/unmerged.

### Findings

1. Current AccessibilityService path is user-enabled, read-only, one-shot and bounded. It does not dispatch gestures or actions. The only two local task tools are `get_skydive_status` and `open_installed_app`.
2. M1.3 task state is a bounded JSON snapshot with an unkeyed SHA-256 corruption checksum, not the ADR's Room/SQLite + Keystore target.
3. MediaProjection frame capture is bounded/latest-only and current UI analysis is explicit one-frame-at-a-time. CameraX has a bounded frame bridge and emulator test; continuous fused screen/audio model reasoning is not present.
4. Microphone uses 16 kHz mono PCM16 and is lifecycle/foreground scoped. Nara SAR is Burmese-specific completed-chunk ASR (1–10 seconds), not English partial streaming. Nara Mini has English phonemization and chunked TTS; voice-pack distribution terms need exact review.
5. LiteRT-LM 0.20.1 and ONNX Runtime 1.31.1 are present. Core client is configurable but has no live round-trip evidence. Gemini PRs #33/#34 remain disconnected older drafts.
6. sherpa-onnx and two Apache-2.0 English streaming Zipformer candidates are shortlisted; no dependency/model was added and no model was benchmarked on HONOR.
7. Google Play's Accessibility API rules are a critical product distribution decision: a general-purpose assistant must not claim the disability-assistance exemption or implement an LLM-driven AccessibilityService action planner/executor for Play. Current read-only observation still requires the appropriate Play declaration and prominent disclosure/consent review.
8. The proposed synthetic UI/action corpus and physical HONOR performance baseline do not yet exist.

### Official policy/platform sources reviewed

- Google Play AccessibilityService policy: https://support.google.com/googleplay/android-developer/answer/10964491?hl=en
- Google Play Developer Program Policy (effective 2026-12-09): https://support.google.com/googleplay/android-developer/answer/18977446?rd=1
- Android foreground-service types: https://developer.android.com/develop/background-work/services/fgs/service-types
- Android background FGS start restrictions: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- Android MediaProjection: https://developer.android.com/media/grow/media-projection
- sherpa-onnx: https://github.com/k2-fsa/sherpa-onnx
- English model cards: https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17 and https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-2023-06-26

**Disposition:** VAI-M0 technical source audit COMPLETE; overall architecture closure PARTIAL / OWNER DECISION REQUIRED. VAI-M1+ NOT STARTED. Physical HONOR qualification NOT RUN. No new runtime dependency/model was introduced.

### CI status of documentation commits

- Code-bearing source `e88625c`: Android/JVM/lint/ARM64 and 12/12 emulator tests passed in run [53164770428](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770428); Node [53164770442](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770442), security [53164770496](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770496) and guardrails [53164770517](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53164770517) passed.
- Documentation head `73c5c08`: Node and guardrails passed; security passed; Android run [53167860461](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53167860461) was cancelled when the next documentation commit superseded it. Its build/JVM/lint job had succeeded; emulator stage had not completed.
- Current audit head `b8e8fb0`: Android [53169477127](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169477127), Node [53169477098](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169477098), and security [53169477138](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169477138) were in progress when this record was prepared; guardrails [53169477103](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169477103) passed. Do not claim current-head Android/security completion until the exact workflows finish.
