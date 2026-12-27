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


### 2026-12-22 — full visual QA requirement and screenshot findings

- Added [docs/ANDROID_VISUAL_QA_WORKFLOW.md](ANDROID_VISUAL_QA_WORKFLOW.md) and rollout issue [#40](https://github.com/Bochishido/nexus-skydive-project/issues/40). Required loop: exact APK identity; install/launch; all primary routes plus Safety; positive/negative/cancel/lifecycle tests; screenshot capture and human/agent visual inspection; sanitized app logs, crash/ANR and JUnit evidence; per-defect issue + regression + exact-head retest. Emulator and HONOR evidence remain separate.
- Inspected M1.5 Android 15 run [51017368593](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51017368593), source SHA `92699d224a13f87a3dd0d02db2ecc9ade133ead2`, artifact ID `17530691665`. Instrumentation: **10 tests, 0 failures, 0 errors, 0 skipped**. Persisted diagnostic report: 4,219 bytes; schema `nexus-device-self-test/v1`, payload SHA-256 and field/privacy validation PASS.
- Inspected all five retained app screenshot files plus the final device screenshot. The report review screenshot exposes a readability defect: raw nested JSON is displayed instead of structured app/device/capability/check summaries. Tracked in [issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41). This is not a report-integrity failure.
- Inspected the 547,651-byte app Logcat artifact. No FATAL EXCEPTION, app ANR or native fatal-signal marker was found in the reviewed output. Several UiAutomator `ByMatcher` empty-node warnings were present and are not classified as an app crash without reproduction.
- The workflow's `final-screen.png` captured the launcher after test cleanup, not an in-app page; it is environment-state evidence only and must not be counted as an app screenshot. Product screenshots must be captured inside the app before cleanup.
- Live AV PR reruns after test-fixture fixes: PR #39 source `31519e1d57652408e48fb3b474e42c3fd761c2a9` Android build/unit/lint/ARM64 APK PASS (run [51121134734](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51121134734)); emulator suite was still running at this ledger update. PR #37 source `fb09dbb6cd379a48944bb648ac0351fc612bd3e3` Android build/unit/lint/ARM64 APK PASS (run [51121150712](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51121150712)); emulator suite was still running. Both branches' Node CI and repository guardrails passed. Their Gitleaks and three CodeQL analyzers passed; Dependency Review remains blocked by issue #31 because repository Dependency Graph is disabled.
- Test fixes committed: [#39 encoder fixture](https://github.com/Bochishido/nexus-skydive-project/commit/fe17a239bca1d78816e09f4220538deee1cce4eb), [#39 permission dialog assertion](https://github.com/Bochishido/nexus-skydive-project/commit/31519e1d57652408e48fb3b474e42c3fd761c2a9), and [#37 permission dialog assertion](https://github.com/Bochishido/nexus-skydive-project/commit/fb09dbb6cd379a48944bb648ac0351fc612bd3e3). Exact-head emulator reruns are the remaining proof.


### 2026-12-22 — screenshot-driven UI defects and fixes

- Reviewed actual screenshots from PR #39 Android evidence artifact `17573977302` and PR #37 artifact `17575365774`. Found Tasks/Overview page content visibly clipped behind fixed AppHeader and bottom navigation at scroll positions. See [issue #43](https://github.com/Bochishido/nexus-skydive-project/issues/43). Root cause: page composables using `fillMaxSize()` were direct Column children after AppHeader and therefore did not receive the remaining viewport.
- Fixed by hosting the selected page in `Box(Modifier.weight(1f).fillMaxWidth())`, propagated across M1.5/#36/#37/#38/#39 branches. Added a UiAutomator geometry assertion comparing Tasks title top to the persistent AppHeader anchor. Exact-head tests pending.
- Inspected M1.5 report-preview screenshot `13-device-self-test-report-restored-after-process-restart.jpg` from artifact `17530691665`: raw serialized JSON consumed the report review area. Fixed with a structured, validated display model grouped by app/build, device, capabilities, checks and limitations. Share/upload still use the original exact serialized bytes. Added regression assertions for the structured sections and absence of raw `schemaVersion`. See [issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41).
- The visual-QA workflow is now mandatory by policy and documented in [ANDROID_VISUAL_QA_WORKFLOW.md](ANDROID_VISUAL_QA_WORKFLOW.md). Rollout issue: [#40](https://github.com/Bochishido/nexus-skydive-project/issues/40).
- Current source heads and CI at observation: M1.5 `d4b3ccc8697fa6f2fef96487cb2e9400e6058987`; PR #36 `e27f0285d5ea83ffa76d46df2430d9e4ddd88bef`; PR #37 `04878495d453084f953a1314f9e9af10b4008d78`; PR #38 `66ba52f035f78af000cf2702bbc24f9e606943b2`; PR #39 `f2edce3253b24da1e8bd544f46c0dc561531c1ef`. Exact-head Node CI passed on #27/#36/#37/#38/#39; Android build/emulator runs were pending. Security CodeQL/Gitleaks still running on the latest heads; Dependency Review remains blocked by disabled Dependency Graph ([issue #31](https://github.com/Bochishido/nexus-skydive-project/issues/31)).
- Earlier M1.5 Android 15 baseline `92699d224a13f87a3dd0d02db2ecc9ade133ead2`: 10 tests passed. Do not use it as evidence for newer UI fixes.
- Cloud device runner install path was attempted but could not complete: the APK tool returned a local curl upload handoff and the isolated execution environment could not resolve the runner upload host. Actual app interaction was therefore verified through CI Android 15 instrumentation and its screenshots, not a separate manual ApkRunner install. Physical HONOR remains NOT RUN.


### 2026-12-23 — Gemini region and terms suitability blocker

- Opened [issue #45](https://github.com/Bochishido/nexus-skydive-project/issues/45) after checking Google’s current official docs. The official [Available Regions](https://ai.google.dev/gemini-api/docs/available-regions) list does not include Myanmar (checked 23 Dec 2026); direct Gemini API calls from Myanmar must not be attempted, and no VPN/proxy/alternate-egress workaround is acceptable.
- The official [Gemini API Additional Terms](https://ai.google.dev/gemini-api/terms), effective 23 Mar 2026, restrict the intended use to developers building for professional/business purposes, not consumer use. NEXUS’s personal assistant context is not cleared; BYOK does not settle the API Client obligations.
- Unpaid-tier prompts/images and outputs may be used for product improvement and human review; terms say do not submit sensitive, confidential or personal information. `store=false` affects Interaction retention/chaining, not those data-use terms.
- Updated `docs/GEMINI_PROVIDER.md` on the provider branch: status BLOCKED / NOT SHIPPABLE; remove prior wording suggesting direct API key use is approved for private personal use. PR #33/#34 remain drafts. LiteRT-LM remains the only user-facing provider. No live request, user key, billing change, paid fallback or regional workaround used.
- PR #34 Compose fallback commit `80dfbcc8` and buffer-wipe commit `8c57be54` are source fixes only. Latest exact-head Node run [51128236385](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51128236385) and Android run [51128236419](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51128236419) pending/queued at observation. CI success will not clear issue #45.
### 2026-12-23 exact-head status refresh

- M1.5 current head 5831f39469b7ad13556116a13a3878d4f0f59c0e: Android run [51129194754](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129194754) in build/JVM/lint; Node run [51129188790](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129188790) running; Security [51129189024](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129189024) has Gitleaks PASS and CodeQL in progress; Dependency Review blocked because repository Dependency Graph is disabled.
- PR #37 current head eb761911ca4c7f4ecf54f3b2fcdcbf3c8d8d6b12: Node PASS [51127857236](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857236); Android build/JVM/lint/ARM64 PASS with Android 15 emulator still in progress [51127857177](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857177); Gitleaks and all three CodeQL analyzers PASS; Dependency Review blocked [51127857227](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857227).
- PR #39 current head 74aeb94ece285a588ce405f8bbd7ccbdfd91dbc7: Node PASS [51127854963](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127854963); Android build/JVM/lint/ARM64 PASS with Android 15 emulator still in progress [51127854972](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127854972); Gitleaks and all three CodeQL analyzers PASS; Dependency Review blocked [51127855125](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127855125).
- PR #34 current head a9277096a75ebde47eee26ddfb68635a163462d1 includes documentation-only compliance update after code head 8c57be549d13686501bc373da7e1cd746e36e554. Node CI PASS [51129007757](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129007757); Android run [51128236419](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51128236419) covers the code-identical source and was still in progress. Compliance issue #45 blocks integration regardless of CI.
- Current visual QA fixes: report preview is parsed only after serialized validation and displayed as grouped sections; fixed app chrome is now outside a weighted remaining-height page viewport; navigation regression asserts the four main destinations clear the header, and Tasks tests capture/check top and bottom scroll boundaries. Exact screenshots remain pending the in-progress emulator suites.
- Exact interactive cloud-device installation was not completed: ApkRunner returned a local upload handoff and the isolated execution environment could not resolve its host. CI Android 15 instrumentation has launched the installed app; physical HONOR remains NOT RUN.
- Dependency Review is blocked by the repository setting, not an identified vulnerability. No milestone completion, merge, release or HONOR pass is claimed. The GitHub tool set does not expose milestone editing; the register is the current milestone record.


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
