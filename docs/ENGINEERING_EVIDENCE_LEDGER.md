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
