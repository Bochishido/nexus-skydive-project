## Owner clarification — private personal build (2027-01-02)

NEXUS Skydive is being built **for the repository owner alone**, for personal use on their own HONOR X50, with private sideload installation. It is not currently intended for Google Play, public release, commercial distribution or a multi-user audience. Do not spend project effort on Play submission, public onboarding or generalized distribution packaging unless the owner changes this direction.

This private-use decision does not remove Android OS permission, MediaProjection, foreground-service, secure-window or API constraints. For cross-app input, the current direction is public Android APIs first and a narrowly scoped Shizuku UserService evaluation; do not turn the general-purpose AccessibilityService into an action executor. Preserve NEXUS's exact-action approvals, emergency stop, independent verification and no-replay guarantees.

**Current architecture record:** [ADR-0002 — Private sideload distribution and Shizuku-backed device control](docs/voice-access-intelligence/ADR-0002-PRIVATE-SIDELOAD-SHIZUKU-CONTROL.md), tracked in [draft PR #61](https://github.com/Bochishido/nexus-skydive-project/pull/61). PR #61 is documentation-only at this stage. Shizuku is not yet integrated or device-qualified. Main M1.5/PR #57 remains separate and unchanged.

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

## Latest verified continuation checkpoint — 2027-01-01 (M1.5 exact-head CI complete)

This checkpoint supersedes the earlier handoff overlays below for current milestone evidence. Earlier records remain historical.

- **Repository / PR:** Bochishido/nexus-skydive-project / [PR #57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft, not merged.
- **Branch:** `audit/engineering-companion-2026-12-28`.
- **Latest fully tested PR documentation head:** `a4f51d4edd678a254855b2596cb18123402c7701`.
- **Last code-bearing Android source:** `e88625ce90e084f503a84ac31855a47e2cfccbf1`. Compare e88625c...a4f51d4 is 3 commits ahead / 0 behind and changes documentation files only; no Android source, tests or build scripts changed.
- **Product direction:** English-first, local-first hybrid Android companion; explicit user control of capture, cloud transmission and device actions; no silent upload or automatic paid fallback.
- **VAI-M0 audit:** technical source audit COMPLETE; overall architecture closure PARTIAL / OWNER DECISION REQUIRED. VAI-M1+ NOT STARTED.

### Latest completed exact-head CI — a4f51d4

| Gate | Run / artifact | Result |
|---|---|---|
| Android build, JVM tests, lint and ARM64 debug APK | [53169604327](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327); JVM/lint [18413477391](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18413477391); APK [18412719191](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18412719191) | PASS |
| Android 15 emulator instrumentation | Same Android run; evidence [18413897617](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18413897617) | **12/12 passed; 0 failures, 0 errors, 0 skipped** |
| Emulator install bundle | [18413948482](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604327/artifacts/18413948482) | Uploaded |
| Node/Core CI | [53169604337](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604337) | PASS |
| Security Analysis | [53169604466](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604466) | PASS — Gitleaks, Dependency Review and CodeQL (Actions, Java/Kotlin, JavaScript/TypeScript) |
| Repository guardrails | [53169604447](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53169604447) | PASS |

The Android job ran `testDebugUnitTest lintDebug assembleDebug` successfully. The unchanged code source has 331 JVM tests across 46 suites; the refreshed lint baseline is 25 warnings and 2 hints, with no suppressions or dependency/SDK upgrades. The emulator ran all 12 instrumented tests successfully. The generated `nexus-device-self-test/v1` report was 4,227 bytes; digest verification, field allowlist and privacy-field validation passed. This is Google Android API 35 x86_64 emulator evidence, not HONOR qualification.

### Current milestone disposition

- **M1 and M1.2:** implementation/JVM and selected UI policy paths pass; overall product qualification remains PARTIAL.
- **M1.3:** bounded JSON snapshot/restart recovery passes the current emulator gate. It is not the planned Room/SQLite + Keystore store; physical durability remains unqualified.
- **M1.4:** one-shot approval, expiry, duplicate-consumption rejection, emergency-stop revocation and no-replay recovery pass current tests. No generic tap/type/swipe executor exists.
- **M1.5:** exact-head CI and Android 15 emulator qualification PASS. M1.5 overall remains NOT COMPLETE because physical HONOR qualification, real public diagnostic upload and full visual QA remain open.
- **VAI-M0:** source audit COMPLETE; architecture closure PARTIAL / OWNER DECISION REQUIRED.
- **VAI-M1+:** NOT STARTED. No sherpa-onnx dependency, English streaming ASR model, VAD or background live-voice session was added.

### Remaining acceptance gates

1. Physical HONOR ALI-AN00 / Android 15 / MagicOS 9 qualification: NOT RUN.
2. Real GitHub diagnostic upload: NOT RUN. The repository is public; do not upload a report without preview and explicit authorization.
3. Real local-model inference, live provider round trip and HONOR latency/RAM/thermal/battery measurements: NOT RUN.
4. Full visual QA across landscape, small screens, increased font/display scaling, keyboard/IME and every interactive control: PARTIAL.
5. Dedicated MediaProjection consent/grant/revoke/repeat-session and simultaneous screen-share + microphone lifecycle tests: NOT RUN.
6. English streaming ASR, VAD, endpointing/barge-in, timestamp-aligned A/V reasoning and durable background voice continuity: NOT IMPLEMENTED.
7. Google Play Accessibility distribution route remains an owner decision. Keep the current observer read-only; do not claim the disability-assistance exemption or add an LLM-driven AccessibilityService action executor.
8. Issue [#46](https://github.com/Bochishido/nexus-skydive-project/issues/46) remains open for 25 lint warnings and 2 hints. Four non-blocking CodeQL review annotations for redundant `toString()` calls in instrumentation tests also remain unresolved.

Keep PR #57 draft. No merge, production signing, release, branch deletion or broad accessibility action executor is authorized. Preserve the existing package and user data.

---

## Current continuation overlay — 2027-01-01 (VAI-M0 technical audit completed; distribution gate open)

This is the newest product/engineering decision checkpoint. Older dated snapshots below remain historical.

- **Repository / PR:** Bochishido/nexus-skydive-project / [PR #57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft, not merged.
- **Branch / head:** `audit/engineering-companion-2026-12-28` / `73c5c08fbcf41e0413e763d2695cf1f37517695f` before the M0 documentation commit.
- **Last tested code source:** `e88625ce90e084f503a84ac31855a47e2cfccbf1`; the intervening commit is documentation-only.
- **Current direction:** English-first, local-first hybrid Android companion, with visible/consented cloud reasoning when configured.
- **VAI-M0 audit:** [VAI-M0 repository and architecture audit](docs/voice-access-intelligence/VAI_M0_REPOSITORY_AUDIT_2027-01-01.md).
- **VAI status:** technical source audit COMPLETE; overall M0 PARTIAL / OWNER DECISION REQUIRED; VAI-M1+ NOT STARTED.

### Critical distribution gate

Google Play's current AccessibilityService policy prohibits a general-purpose assistant from autonomously initiating/planning/executing actions through AccessibilityService. The accessibility-tool exception requires disability assistance to be the app's primary purpose. NEXUS is currently specified as a general assistant; do not set `isAccessibilityTool=true` or implement an LLM-driven AccessibilityService executor under the assumption it will be accepted. If Play distribution is intended, keep the observer read-only or use narrower APIs, user-directed handoff and deterministic user scripts; add the required prominent disclosure and Play declaration. The owner must select the distribution/product route before VAI-M1 cross-app actions are designed.

### Current project evidence and gaps

- Existing M1.5 code source e88625c passed 331/331 JVM tests and 12/12 Android 15 emulator tests. Physical HONOR qualification and live report upload remain NOT RUN.
- The tested source supports bounded MediaProjection frames for explicit one-shot analysis, not continuous temporal reasoning.
- Microphone ASR is completed-chunk Burmese Nara SAR, not streaming English ASR. Nara English-capable TTS is chunked and not token streaming.
- LiteRT-LM and NEXUS Core paths exist, but no physical HONOR inference or live provider round trip is proven. Gemini PRs #33/#34 remain disconnected drafts.
- Only `get_skydive_status` and `open_installed_app` are registered native local tools. No generic Accessibility gesture/action executor exists.
- Task persistence is a bounded JSON snapshot, not the ADR's SQLite/Room plus Keystore design.
- No sherpa-onnx dependency or English ASR model is installed; streaming Zipformer candidates remain benchmark candidates.
- Physical HONOR ALI-AN00 / Android 15 / MagicOS 9: NOT RUN.

No broad action executor, Play policy exemption, model selection, voice asset redistribution licence or physical-device capability is approved by this audit. Keep PR #57 draft and preserve the existing package/data. Do not merge/release.

---

## Current continuation overlay — 2027-01-01 (M1.5 exact-head emulator qualification passed)

This is the newest operational checkpoint. Older dated snapshots below are historical.

- **Repository:** Bochishido/nexus-skydive-project
- **PR:** [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft, not merged.
- **Branch / head:** audit/engineering-companion-2026-12-28 / e88625ce90e084f503a84ac31855a47e2cfccbf1.
- **Base:** feature/live-camera-local-model-inspection at 854590a78b82b22641bf12e4f73a1b0b1c85e4d9; compare 47 ahead / 0 behind.
- **Product direction:** Karen / NEXUS hybrid Android companion; English first, local-first hybrid intelligence, screen sharing and voice as core capabilities; no silent cloud transmission and no automatic paid fallback.
- **Plan:** [Karen hybrid implementation plan](docs/voice-access-intelligence/KAREN_HYBRID_IMPLEMENTATION_PLAN_2027-01-01.md).

### Exact-head evidence

| Gate | Evidence | State |
|---|---|---|
| Android JVM/unit | 331/331 pass, 46 suites; artifact 18411897157 | PASS |
| Lint | 25 warnings, 2 hints | PASS WITH WARNINGS |
| ARM64 debug candidate | Artifact 18412335946; SHA-256 dc8630eda1ea10c65f0f82d74cc5b0bb593ef844388c43b7fbf0c3a7ab7bb630 | PASS; debug signed |
| Android 15 emulator | Run 53164770428; 12/12 passed; evidence artifact 18412806993 | PASS |
| Node/Core CI | Run 53164770442 | PASS |
| Security | Run 53164770496 | PASS |
| Repository guardrails | Run 53164770517 | PASS |

M1.5 CI + Android 15 emulator qualification is PASS. M1.5 overall remains NOT COMPLETE: physical HONOR qualification and an explicitly approved real diagnostic upload are still NOT RUN. Broad visual QA remains partial. The emulator diagnostic reported 7 PASS / 0 FAIL / 7 BLOCKED / 3 NOT_RUN checks; no local model or configured Core provider was present, and no inference or network request occurred.

### Remaining work

1. Physical-device gate: qualify the side-by-side debug candidate on HONOR ALI-AN00 / Android 15 / MagicOS 9. Do not replace the existing app package or its data.
2. Privacy gate: decide separately whether to perform a real GitHub diagnostic upload. The repository is public, so uploaded reports are publicly readable; a configured token and explicit confirmation after preview are required.
3. Triage the 25 lint warnings and 2 hints without blanket suppressions.
4. Finish broad visual QA: landscape, small screens, increased font/display scaling, keyboard/IME and every interactive control.
5. Complete VAI-M0 before VAI-M1+. English streaming ASR remains a model/runtime candidate only; sherpa-onnx and model weights have not been integrated.
6. Keep PR #57 draft. No merge, production signing, release or branch cleanup is authorized.

Canonical current records: docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md, docs/ENGINEERING_EVIDENCE_LEDGER.md, docs/ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md and docs/voice-access-intelligence/KAREN_HYBRID_IMPLEMENTATION_PLAN_2027-01-01.md.

---

## Current continuation overlay — 2026-12-31 (M1.5 emulator qualification passed)

This is the operational handoff. Older dated snapshots below are historical.

- **Repository:** Bochishido/nexus-skydive-project
- **PR:** [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft.
- **Branch:** audit/engineering-companion-2026-12-28
- **Accepted code source:** fda898befa6e0857bf266a11f6b206dfbf7fbc19
- **Prior documentation snapshot:** d447e4443c1acd7f58aa7b77ecbf26276d4c56b4
- **Accepted Android workflow:** [52946630342](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342), attempt 2 — build and Android 15 emulator jobs both SUCCESS.

### Verified results

| Area | Result |
|---|---|
| Android JVM/unit tests | 331/331 passed; 46 suites; 0 failures/errors/skips |
| Android lint | PASS; 25 warnings and 2 hints remain; no suppressions |
| ARM64 debug APK | Identity, permissions, signature and checksum PASS |
| Android 15 emulator | **12/12 passed**, 0 failures/errors/skips |
| Node/Core CI | [52946630351](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630351) — PASS |
| Security analysis | [52946630303](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630303) — PASS |
| Repository guardrails | [52946630273](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630273) — PASS |

### Android candidate

- ARM64 APK [18321718047](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18321718047); emulator bundle [18321209522](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18321209522); JVM/lint report [18322576261](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18322576261); emulator evidence [18323322552](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52946630342/artifacts/18323322552).
- Package com.bochishido.nexus.skydive.m14test; version 0.1.0-alpha.33; ABI arm64-v8a; min SDK 30, target SDK 35, compile SDK 36.
- APK SHA-256: e32ab44c1da536254088f471542fa9392025458f6e8544ef1cb3d06bee21dc69.
- Ephemeral CI debug certificate; not production signed.

### Milestone status

M1.3 durability/restart, M1.4 one-shot approval/emergency stop and M1.5 self-test/report bridge passed their current Android 15 emulator suites for source fda898befa6e0857bf266a11f6b206dfbf7fbc19. M1 and M1.2 implementation/JVM and selected UI paths pass; overall product qualification remains partial.

M1.5 **CI + Android 15 emulator qualification: PASS**. The Android product is not fully device-qualified because physical HONOR testing, real diagnostic upload and real model/provider round trip remain unrun.

### Remaining work

1. Physical HONOR ALI-AN00 / Android 15 / MagicOS 9 qualification. NOT RUN.
2. Real owner-authorized GitHub diagnostic upload. NOT RUN; local Keystore tests do not prove upload.
3. Real model/provider round trip and on-device latency/memory/thermal/battery measurements. NOT RUN.
4. Broader visual QA: landscape, small screens, increased font/display scaling, keyboard/IME and full control audit.
5. Long-duration voice, partial ASR/VAD/barge-in, continuous timestamp-aligned A/V and independent background continuity remain separate unimplemented work.
6. Safely triage 25 lint warnings and 2 hints; no suppressions or unreviewed dependency/SDK changes.
7. Keep PR #57 draft. No merge, production signing or release without explicit owner authorization.

---

### Previous exact-head evidence and failures

Run [52896037669](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669), source `85082f3d47e50a89d952f56dbdca662c2a495ced`:
- Android JVM/unit tests, lint, ARM64 debug build, APK identity/signature/checksum and emulator bundle assembly: PASS.
- Node CI, Security Analysis and repository guardrails: PASS.
- Android 15 instrumentation: **7 passed / 3 failed (10 total)**. Navigation (5), microphone/camera permission-denial (1), YUV/JPEG (1), live-video frame bridge (1) and GitHub credential-store (1) passed. Emergency-stop and process-recovery preparation failed on transient UI status assertions; process-recovery verification failed to scroll the report preview to its DEVICE section.
- Emulator evidence artifact: [18302596152](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669/artifacts/18302596152).
- Installable ARM64 debug candidate: [18301152500](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669/artifacts/18301152500).
- Emulator app/test install bundle: [18302010800](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669/artifacts/18302010800).
- JVM/lint reports: [18300289604](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669/artifacts/18300289604).

### M1.5 status

M1.5 is **NOT COMPLETE**. The latest code head is awaiting exact-head Android/emulator and security results. Physical HONOR ALI-AN00 / Android 15 / MagicOS 9 qualification remains **NOT RUN**. No emulator evidence proves handset compatibility. A real GitHub diagnostic upload and live model/provider round trip are also not accepted by these CI runs.

### Visual review

The native-resolution Android 15 screenshots show consistent dark styling, mint/copper accents, readable primary headings and controls, and structured report-preview sections. Remaining visual coverage includes landscape, larger font/display scaling, small-screen layouts, keyboard/IME obstruction, and broader control-by-control review. The screenshot artifact is CI evidence, not a complete visual audit.

### Next gates

1. Complete the exact-head Android build and Android 15 instrumentation; repair any remaining real failures and rerun.
2. Inspect all required screenshots and sanitized logs from the passing exact-head artifact.
3. Record APK package/version/ABI/signature/checksum against the same source SHA.
4. Finish CodeQL/security checks and record Dependency Review status separately.
5. Keep the physical HONOR, real-model, long-running voice and continuous AV requirements marked NOT RUN / NOT IMPLEMENTED until tested.
6. Keep PR #57 draft. No merge or release until the owner explicitly authorizes it and all applicable gates pass.

---

# NEXUS SKYDIVE — CANONICAL CONTINUATION HANDOFF

## Current continuation overlay — 2026-12-28

This dated overlay supersedes the 22 Dec snapshot below for current branch, architecture and qualification status. The older record is retained as historical evidence.

- **Active workstream:** draft PR [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), branch `audit/engineering-companion-2026-12-28`, stacked on [PR #52](https://github.com/Bochishido/nexus-skydive-project/pull/52) and source branch `feature/live-camera-local-model-inspection`.
- **Audited source baseline:** `5f50fff8296e356c9fe5530cfbafa6991e3baad2`. This snapshot records evidence for that exact SHA; any later SHA needs its own check results.
- **Architecture and risk register:** [Engineering Companion audit — 28 Dec 2026](docs/ENGINEERING_COMPANION_AUDIT_2026-12-28.md).
- **Screen-share and voice contract:** [Android Screen Sharing + Live Voice Requirements](docs/ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md).

### Current acceptance snapshot (source SHA `5f50fff8296e356c9fe5530cfbafa6991e3baad2`)

| Gate | Evidence | State |
|---|---|---|
| Workflow syntax/security guardrails | Run [52153794246](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52153794246) | PASS |
| Node/Core CI | Run [52153794284](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52153794284) | IN PROGRESS at last inspection |
| Android JVM/lint/ARM64 package and emulator | Run [52153794297](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52153794297) | IN PROGRESS at last inspection; emulator is gated on build completion |
| Security | Run [52153794304](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52153794304) | Dependency Review PASS; Gitleaks and CodeQL IN PROGRESS |
| Physical HONOR ALI-AN00 / Android 15 / MagicOS 9 | No device evidence for this SHA | NOT RUN |
| Production signing, merge and release | No owner approval | NOT AUTHORIZED |

### Product acceptance boundaries

- MediaProjection screen capture is the primary visual input; CameraX remains secondary.
- Screen capture is bounded and user-consented. Current model analysis is an explicit one-frame action, not continuous video reasoning.
- Concurrent microphone capture requires Listen before Share screen so the microphone foreground-service type is requested at service start. A late microphone start is rejected.
- Timestamp-aligned audiovisual context, partial streaming ASR/VAD/barge-in, continuous temporal reasoning, and durable background task execution remain NOT IMPLEMENTED.
- Real local model compatibility, memory, latency, thermal/battery behavior, OEM lifecycle, and long-duration stability on the HONOR device remain NOT RUN.
- Never treat an emulator result as physical-device qualification. Preserve failures and exact source SHAs.

PRs remain drafts. Do not merge, release, tag, force-push, delete branches, or enable paid services without explicit owner approval.

---

**Snapshot:** 2026-12-22  
**Repository:** `Bochishido/nexus-skydive-project`  
**Product:** NEXUS Skydive Android  
**Package:** `com.bochishido.nexus.skydive` (the CI debug candidate uses the side-by-side `.m14test` suffix)  
**App version:** `0.1.0-alpha.33`  
**Target:** HONOR ALI-AN00 / Android 15 / ARM64  
**Active branch:** `feature/m1-5-device-self-test`  
**Current source checkpoint:** `341d0a07761c7ed18597556ea0e6a4cd6bee4daf`  
**Draft PR:** [#27 — M1.5 self-test and diagnostic report](https://github.com/Bochishido/nexus-skydive-project/pull/27)  
**Base PR:** [#26 — Android 15 emulator/evidence pipeline](https://github.com/Bochishido/nexus-skydive-project/pull/26)

## Authority and boundaries

- Android owns local permissions, task state, device-action authorization, emergency stop and local execution.
- NEXUS Core remains optional for connected intelligence. A Core plan remains a proposal, not a device command.
- LiteRT-LM remains the local/offline model runtime when a compatible model is installed.
- Free-first only. No automatic paid model, paid retry or paid fallback.
- No merges, releases, branch deletion, force pushes or destructive actions were performed during this continuation.
- The active Android implementation lives in stacked feature branches. Default `main` remains at archive-migration commit `cb2129b51e9f6caab85eb1863753ce156f3e01c4`; active Android PRs have not been merged.

## Implemented source

- Alpha.29 bounded offline Nara SAR completed-chunk queue and PCM cleanup.
- Alpha.30 local model runtime lifecycle/performance summaries.
- Alpha.31 one-shot, user-requested external-app text observation.
- Alpha.32 bounded local tool proposals; automatic execution disabled.
- Alpha.33 private action journal and no-replay recovery for uncertain actions.
- M1/M1.2 policy-derived task execution state, bounded local task graphs and registered tool allowlist.
- M1.3 app-private durable task snapshots, checksum validation, revision control and process restart reconciliation.
- M1.4 one-shot approval coordinator, armed ExecutionGate, emergency stop and restricted tools. No generic tap/type/swipe executor.
- M1.5 in-app device self-test, `nexus-device-self-test/v1` JSON report, strict typed validation, payload SHA-256, app-private persistence, visible preview, explicit Android Sharesheet and optional explicit GitHub upload.

The direct GitHub upload path stores a user-provided fine-grained token with Android Keystore AES-256-GCM, verifies the repository identity, uploads only the bounded diagnostic JSON to the dedicated `nexus-device-reports` branch, and checks existing file bytes before idempotent success. The repository is public; uploaded reports are publicly readable. No real token or live upload is used in CI.

## Current qualification and known failures

- **Node CI:** PASS on source SHA `341d0a07761c7ed18597556ea0e6a4cd6bee4daf`, run [51005447499](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51005447499).
- **Android exact-head CI:** run [51005447471](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51005447471) was in progress at this snapshot. The push event also launched a duplicate Android run [51005442129](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51005442129).
- **Security:** Gitleaks PASS; CodeQL Actions and JavaScript/TypeScript PASS. Java/Kotlin CodeQL was still running. Dependency Review fails before scanning because repository Dependency Graph is disabled (`GITHUB_DEPENDENCY_GRAPH_ENABLED=false`), tracked in [issue #31](https://github.com/Bochishido/nexus-skydive-project/issues/31). This is not a clean dependency audit.
- **Previous Android source SHA:** `5771b77556990e7fe517de2c245958f17f996ee0`, run [51003524276](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51003524276). Android JVM/unit tests, lint and ARM64 debug APK build/verification passed. Emulator install/checksum checks passed, but instrumentation ran 10 tests with 4 failures:
  - Navigation/self-test report preview button was not scrolled into view.
  - Emergency-stop and process-recovery preparation exceeded the 30-second one-shot approval TTL before the UI assertion.
  - Process-recovery verifier likewise did not scroll the restored-report preview button into view.
- **Fixes in current source checkpoint:** the report tests now scroll the review button into view; approval/recovery tests use the fixed bottom navigation rather than six slow swipes. The 30-second TTL, safety gate and app behavior are unchanged. Exact-head Android rerun is pending.
- **Physical HONOR:** NOT RUN. No emulator result counts as physical device evidence.
- **Live report upload:** NOT RUN. Mocked HTTP tests and an Android Keystore credential lifecycle test are in source; a real, user-reviewed report upload has not been performed.

## Milestone state

| Milestone | Source | Evidence / exit state |
|---|---|---|
| M1 | Action outcome distinction | Implemented on stacked branch; not release-qualified |
| M1.2 | Bounded task graph policy | Implemented; policy tests exist; Android qualification partial |
| M1.3 | Durable task snapshots/restart reconciliation | Implemented with bounded JSON store; not an encrypted Room/SQLite store; qualification incomplete |
| M1.4 | One-shot approvals, ExecutionGate, restricted tools and emergency stop | Implemented in source; UI/emulator and HONOR qualification incomplete |
| M1.5 | Self-test/report and evidence bridge | Implemented in source; exact-head Android requalification pending |

M1.5 gate-level PASS/FAIL/BLOCKED/NOT RUN labels and the evidence IDs live in `docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md` and `docs/ENGINEERING_EVIDENCE_LEDGER.md`. Do not award a percentage until the exact acceptance criteria have been independently verified.

## Outstanding blockers and separate work

- [Issue #28](https://github.com/Bochishido/nexus-skydive-project/issues/28): live interruptible voice session and durable background task execution are not implemented.
- [Issue #29](https://github.com/Bochishido/nexus-skydive-project/issues/29): physical HONOR ALI-AN00 / MagicOS 9 qualification is NOT RUN.
- [Issue #30](https://github.com/Bochishido/nexus-skydive-project/issues/30): duplicate push/PR Android builds still consume extra GitHub Actions minutes.
- [Issue #31](https://github.com/Bochishido/nexus-skydive-project/issues/31): enable GitHub Dependency Graph to unblock Dependency Review.
- [Issue #32](https://github.com/Bochishido/nexus-skydive-project/issues/32): optional Gemini provider scope; separate from M1.5.
- PR #33 is an earlier Gemini implementation draft; PR #34 is the clean candidate but is based on an older M1.5 base SHA and GitHub reports it non-mergeable. Neither is included in this branch.

## Next gates

1. Finish exact-head Android build/unit/lint/ARM64 APK checks and inspect their reports.
2. Finish the Android 15 emulator suite, inspect all ten test results, screenshots and sanitized logs, then repair any remaining genuine failures.
3. Re-run exact-head security analysis; enable Dependency Graph in repository security settings before treating Dependency Review as PASS.
4. Verify APK identity, package, ABI, signature and SHA-256 from the same source SHA as the emulator tests.
5. Keep emulator and physical HONOR results separate. The owner must install/qualify a final candidate on HONOR only after CI and APK integrity gates pass.
6. Keep PRs #26 and #27 draft until all M1.5 acceptance gates pass. Do not start M1.6 or merge/release without explicit approval.

## Key records

- [Android engineering guide](android/README.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Engineering evidence ledger](docs/ENGINEERING_EVIDENCE_LEDGER.md)
- [M1.5 self-test bridge](docs/M1_5_ANDROID_SELF_TEST_BRIDGE.md)
- [Android architecture decision](docs/ADR-0001-ANDROID-LOCAL-RUNTIME.md)

---

## Voice Access-inspired Android Intelligence — continuation overlay (2026-12-28)

The owner approved a hybrid Android-control architecture, high safety-bounded autonomy, full useful Voice Access-inspired feature scope, English launch language, fused accessibility/screen/camera perception, persistent availability subject to Android/OEM restrictions, adaptive local/cloud intelligence, and compatibility goals for all accessible apps.

**Read first:**
- [Voice Access-inspired architecture specification](docs/voice-access-intelligence/ARCHITECTURE_SPEC.md)
- [PEC milestone-update prompt](docs/voice-access-intelligence/PEC_MILESTONE_UPDATE_PROMPT.md)
- [Document index](docs/voice-access-intelligence/README.md)

This is a proposed architecture, not implementation evidence. VAI-M0 must inspect the live active branch, source, permissions, dependencies, existing task engine, tests and exact SHA before implementation. VAI-M1+ implementation requires separate owner approval. "Persistent" never means unrestricted background recording; Android 15 and HONOR lifecycle limits apply. Do not copy proprietary Voice Access source/assets or rely on private APIs.

