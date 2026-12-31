# NEXUS Skydive Engineering Evidence Ledger

This file is the durable index for engineering decisions, implementation checkpoints, CI evidence, device qualification, defects, and milestone handoffs. Update it in the same pull request as the code or workflow change it documents.

## Evidence retention policy

For every milestone or qualification attempt, preserve:

1. Exact repository, branch, commit SHA, parent SHA, and pull request.
2. Date/time in UTC and the workflow trigger (push, pull request, manual, or scheduled).
3. Android and Node workflow run IDs, URLs, conclusion, and job-level outcomes.
4. Test totals and failures, with the exact failing test names and report artifact links.
5. Build outputs: artifact name, artifact ID, checksum, package/application ID, version, ABI coverage, signing identity, and whether the artifact is debug or release.
6. Device evidence separately from emulator/CI evidence: device model, Android version, app build, test procedure, result, timestamp, and any limitations.
7. Defects found, severity, reproduction steps, fix commit, and the first passing verification run.
8. Explicitly unverified items, remaining risks, and the next action.

Never write “passed” without a corresponding run or reproducible test result. Never treat a CI emulator as proof of physical HONOR-device compatibility. Preserve failed runs; do not overwrite history with only the latest green result.

## Evidence storage rules

- Keep concise, human-readable milestone summaries in `docs/evidence/` or this ledger.
- Keep machine-readable manifests beside the summary where practical (JSON is preferred for structured run/build metadata).
- Link to GitHub Actions runs, job logs, test-report artifacts, commits, PRs, and release assets instead of copying bulky raw logs into Git.
- Retain raw reports as GitHub Actions artifacts for the repository's configured retention period. If evidence must survive artifact expiry, attach a sanitized, compact report to the milestone record or a GitHub release.
- Do not commit secrets, access tokens, credentials, private user content, full unfiltered logcat, or unnecessary personal/device identifiers. Sanitize diagnostics before persistence.
- Every report must distinguish observed facts, inferred causes, and unverified hypotheses.
- A new session must read this ledger and the linked evidence before repeating audits or tests. Repeat only when the source changed, evidence expired/is inaccessible, or a result needs reproduction.

## M1.5 exact-head qualification — 2026-12-31

**Status at this snapshot: BUILD / UNIT TEST / NODE / SECURITY / GUARDRAILS PASS; ANDROID 15 EMULATOR IN PROGRESS; PHYSICAL HONOR NOT RUN.** This record applies only to the exact source/documentation head below. Older failed runs remain preserved.

| Field | Exact evidence |
|---|---|
| Repository | `Bochishido/nexus-skydive-project` |
| Active branch | `audit/engineering-companion-2026-12-28` |
| Exact source/documentation head | `6d94eb226a4d458ac975c8d5c938239b36d2b4be` |
| PR | [#57 — Stabilize Android screen-share, approval checks and dark UI](https://github.com/Bochishido/nexus-skydive-project/pull/57), open draft |
| Android workflow | [52898552040](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898552040) |
| Android build job | Completed successfully: JVM tests, lint, ARM64 debug APK build, package/permission/signature/checksum verification and emulator bundle assembly |
| Android emulator job | Job ID `163769878210`; instrumentation step was running at the time this record was written. No emulator pass is awarded until the job completes and evidence is inspected. |
| Node/Core CI | [52898552166](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898552166) — PASS |
| Security Analysis | [52898552047](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898552047) — PASS; Gitleaks, CodeQL Actions, CodeQL JavaScript/TypeScript, CodeQL Java/Kotlin and Dependency Review completed successfully |
| Repository guardrails | [52898552071](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898552071) — PASS |

### Android test and lint report

- JVM/unit tests: **331 tests across 46 suites; 0 failures, 0 errors, 0 skipped**.
- Lint task: PASS. HTML report summary: **25 warnings and 2 hints**. No warnings were suppressed.
- SARIF rule counts: `AutoboxingStateCreation` 2; `GradleDependency` 3; `NewerVersionAvailable` 3; `ObsoleteSdkInt` 5; `OldTargetApi` 1; `UsableSpace` 4; `UseKtx` 9. These are raw rule finding counts, not a one-to-one mapping to the HTML warning/hint severity totals.
- Report artifact: [18302721311](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898552040/artifacts/18302721311).
- The old issue #46 record of 19 warnings and 2 hints belongs to a prior source SHA. The exact-head report now supersedes those totals; issue #46 remains open for the current findings and their dispositions.

### ARM64 debug candidate identity

- Artifact: [18303016129](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898552040/artifacts/18303016129).
- Emulator install bundle: [18301978178](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52898552040/artifacts/18301978178).
- Package: `com.bochishido.nexus.skydive.m14test`; version: `0.1.0-alpha.33`; variant: debug; ABI: `arm64-v8a` only.
- Min SDK 30; target SDK 35; compile SDK 36.
- APK SHA-256: `93857ea8a98afec1eba2b52a1470826c4e1dd50f8ab8f261f03799e88445c1bf`.
- Signing identity: Gradle-generated ephemeral CI debug certificate. Not production-signed and not releasable.
- `BUILD_INFO.txt` records source commit `6d94eb226a4d458ac975c8d5c938239b36d2b4be` and workflow checkout commit `21515e3026aa58eaa31bf259204fe21de37c5076` (the pull-request merge ref used by GitHub Actions).

### Defect and re-test history

- Earlier Android 15 instrumentation run [52896037669](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52896037669), source `85082f3d47e50a89d952f56dbdca662c2a495ced`, completed **7 passed / 3 failed**. The failing assertions concerned emergency-stop status timing and process-recovery report-preview scrolling.
- Test correction commit [44edd2c3](https://github.com/Bochishido/nexus-skydive-project/commit/44edd2c3d97d0b38132e26357dc163ed4f475873) changed the tests to use durable pending-approval UI state and the correct report-preview section. It did not weaken the production approval scope, expiry, emergency stop or no-replay behavior.
- Exact-head rerun is in progress at the Android emulator job above. Its screenshots, JUnit and sanitized logs must be reviewed before marking the test fixes verified.

### Remaining acceptance

- Android 15 emulator: IN PROGRESS at snapshot time; must complete and pass, then screenshots and logs must be inspected.
- Physical HONOR ALI-AN00 / Android 15 / MagicOS 9: NOT RUN. Emulator does not prove handset compatibility.
- Real user-approved GitHub diagnostic upload: NOT RUN.
- Real local/cloud model-provider round trip and real-device inference performance: NOT RUN.
- Long-duration voice, continuous timestamp-aligned A/V reasoning and activity-independent background continuity: NOT IMPLEMENTED / separate milestone work.
- Production signing, PR merge and release: NOT AUTHORIZED.

**Next action:** finish the exact-head Android 15 emulator suite, inspect its evidence, update this ledger/register with the final result, and preserve all physical-device and live-provider requirements as NOT RUN until separately performed.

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
