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
