# M1.5 — Android Self-Test and Evidence Bridge

**Status:** implementation in progress  
**Base source:** `feature/m1-4-safe-execution` at `b658967a55db49426e57c0bb4f61565b16c337dd`  
**Parent implementation:** [PR #23 — M1.4 safe execution](https://github.com/Bochishido/nexus-skydive-project/pull/23)  
**Target device:** HONOR ALI-AN00 / Android 15 / MagicOS 9  
**Goal:** make NEXUS Skydive testable by repeatable Android automation before the user is asked to install a consolidated final candidate, then allow the installed app to produce an inspectable device report that PEC can retrieve and act on through GitHub.

This document defines a staged mission. A passing cloud emulator test is not a physical HONOR pass, and an in-app self-test cannot silently install or replace its own APK.

## 1. Desired closed loop

1. PEC inspects the exact repository/branch/commit and milestone acceptance criteria.
2. GitHub Actions runs JVM/Node checks, lint, APK identity validation and Android 15 emulator instrumentation.
3. Emulator tests launch NEXUS, navigate important screens, exercise bounded test flows, and capture screenshots/logs.
4. GitHub retains machine-readable test reports and evidence artifacts tied to the exact source SHA.
5. PEC reads every report, triages failures, creates source fixes and regression tests, and re-runs the full pipeline.
6. Once software-side gates pass, produce one consolidated ARM64 candidate APK containing the in-app Device Self-Test screen and report generator.
7. The candidate is installed on the HONOR phone once for physical qualification. NEXUS runs its own explicitly started, non-destructive diagnostics and generates a previewable device report.
8. NEXUS uploads the approved report through an authenticated HTTPS relay. PEC reads the report from GitHub, fixes software defects and repeats CI/emulator qualification. No GitHub credential is embedded in the APK.

## 2. Test layers

### A. Hosted Android emulator (automatic)

- Android API 35 / Android 15, x86_64 emulator.
- Use a separate emulator-only build flag that adds x86_64 while preserving ARM64-only distribution APKs.
- Run AndroidX instrumentation using UI Automator.
- First coverage: app launch, visible app window, Chat/home, Overview, Tasks, Activity, Settings and Safety → Approvals navigation.
- Capture one screenshot per meaningful screen, attach screenshots to instrumentation results, capture app/crash logcat, and upload the complete test reports as a GitHub Actions artifact.
- Do not request microphone, camera, Accessibility, screen-capture, paid-provider or model-download permissions in the smoke suite.
- The workflow fails on a missing screen, unresponsive navigation element, test crash or instrumentation failure.

### B. Expanded functional and adversarial coverage

Add testable fakes and instrumentation scenarios for:
- first launch, lifecycle recreation, background/foreground and process restart;
- model registry, import validation, initialization and inference using a small deterministic QA fixture (never download a multi-gigabyte model in CI);
- Core endpoint validation, encrypted credential-store behavior and mocked authenticated API success/failure without real secrets;
- task creation, dependency validation, approval, denial, expiry, duplicate dispatch prevention, emergency-stop invalidation and uncertain-outcome recovery;
- microphone/camera permission denied, granted and revoked states without capturing real user media;
- offline behavior, network unavailable, timeout, cancellation, malformed response and corrupted local state;
- crash/ANR capture, accessibility/service state boundaries, storage pressure and low-memory behavior where reproducible.

Every test must state its exact environment. A mocked adapter pass cannot prove physical device-action success.

### C. NEXUS in-app Device Self-Test (physical phone)

A visible Diagnostics / Device Test screen should run an explicit versioned catalog and produce:
- app version, package, source commit, build variant and ABI;
- Android API/device class and compatibility flags;
- memory/storage snapshots, thermal status when available, operation latency and crash/ANR indicators;
- app module initialization, task-store read/write/recovery, Keystore availability (never key material), Core configuration state (never URL/token), model metadata and optional small-fixture inference;
- permission state for microphone/camera/Accessibility/MediaProjection without granting permissions or starting captures itself;
- per-test ID, result, duration, bounded failure code and safe cleanup.

The user must explicitly begin a diagnostic session. Each test category requiring interaction with another app, screen recording, microphone or camera needs its own clear permission and must be skipped as BLOCKED when not granted. No background collection of chat content, audio, images, notifications, contacts, clipboard, location or identifiers.

## 3. Report delivery and PEC feedback

### Preferred secure delivery

- NEXUS creates a bounded JSON report using a versioned schema, random report ID and SHA-256 manifest.
- The app displays exactly what will be uploaded and obtains one explicit upload consent.
- Upload occurs over HTTPS to the authenticated NEXUS Core diagnostic relay.
- The relay validates schema, report size, app/build identity, consent, idempotency and rate limits; sanitizes logs; stores the report and creates a GitHub issue/comment or evidence commit using a server-side GitHub App installation credential.
- GitHub credentials and private keys remain server-side. They are never shipped in the APK or logged.
- PEC monitors/read-checks the corresponding GitHub record, verifies the report, maps failures to acceptance criteria, prepares a feature-branch fix and reruns CI/emulator tests.

### Fallback

If the relay/GitHub server credential is not deployed, NEXUS saves an exportable report locally and exposes the Android Sharesheet. CI emulator evidence still goes directly to GitHub Actions artifacts. The app must label delivery as BLOCKED rather than claim it uploaded a report.

## 4. Report schema

Schema identifier: `nexus-device-test-report/v1`.

Required fields:
- `reportId`, `schemaVersion`, `createdAt`, `consent`, `source`;
- `repository`, `branch`, `commitSha`, `prNumber`, `workflowRunId`;
- `app` identity and `device` environment;
- `testCatalogVersion`, `results[]`, `metrics`;
- `screenshots[]`, `logs[]`, `redactions[]`, `limitations[]`;
- `manifestSha256`.

Result states are only `PASS`, `FAIL`, `BLOCKED`, `NOT_RUN`, `SKIPPED`, and `NOT_APPLICABLE`. Bound report size, attachment count/size, log lines, string lengths, run time and retries. Make upload idempotent.

## 5. Security requirements

- Never store a GitHub PAT, GitHub App private key or Cloudflare API credential in the Android application.
- Reuse Android Keystore-backed app credential storage for the app-to-relay credential.
- Use TLS, least-privilege server credentials, strict JSON schema, bounded payloads, replay/idempotency controls, rate limits and audit logging.
- Reports and logs are untrusted data. They never trigger commands or device actions.
- No silent screen capture, recording, permission grant, app install, app update or remote-control path.
- Android app updates require normal user/managed-device installation flow. NEXUS cannot silently replace its own binary.

## 6. Current implementation in this branch

This first code slice adds:
- an emulator-only x86_64 ABI option without changing the default ARM64 distribution target;
- AndroidX Test + UI Automator instrumentation dependencies;
- an Android 15 emulator workflow job;
- a navigation smoke test for Chat, Overview, Tasks, Activity, Settings and Safety → Approvals;
- real emulator screenshots attached to instrumentation results and log/crash evidence uploaded to GitHub Actions.

Implemented by the dependent device self-test slice:\n- a Settings diagnostics screen with a privacy-bounded, versioned self-test report;\n- app identity, private storage round-trip, Android Keystore provider, memory/storage/thermal and permission-state checks;\n- source commit/branch embedded into BuildConfig;\n- local report persistence plus Android Sharesheet export to PEC;\n- optional user-started text-only local model inference smoke test with no cloud fallback.\n\nNot yet implemented by these slices:
- expanded feature-level instrumentation;
- an in-app Device Self-Test UI/catalog;
- report generation and consent preview on the phone;
- secure Core relay and server-side GitHub report publisher;
- physical HONOR execution.

## 7. Acceptance gates

| Gate | Required evidence | Status at mission start |
|---|---|---|
| G1 JVM/Node baseline | Exact-head CI results | Existing M1.4 evidence only |
| G2 Android build/lint | Exact-head workflow and APK checks | Existing M1.4 evidence only |
| G3 Android 15 emulator install/launch/navigation | Instrumentation XML + screenshots + logs | NOT RUN |
| G4 Expanded app functional tests | Instrumentation + deterministic fixtures | NOT RUN |
| G5 In-app safe self-test and local report | Report serializer tests, emulator UI screenshot, bounded diagnostics and Sharesheet export | IN PROGRESS |
| G6 Direct physical-device GitHub relay | Authenticated server-side GitHub publisher | NOT CONFIGURED; use Android Sharesheet to PEC as the safe fallback |
| G7 HONOR physical qualification | Real device report, version and app logs | NOT VERIFIED ON DEVICE |
| G8 Candidate APK integrity | ARM64 package, signature, checksum and install identity | NOT RUN for M1.5 candidate |
| G9 PEC triage loop | Failure → fix branch/PR → exact-head re-test evidence | NOT RUN |

## 8. Completion policy

Do not ask the user to install an APK while G1–G6 remain incomplete and software-controlled. When G1–G6 pass, prepare one consolidated candidate and a short physical-device run plan. G7 then requires the user to install/start the candidate on the HONOR device because cloud CI cannot access that phone. If G7 reveals a source defect, create a corrected candidate and rerun the software gates; do not claim 100% completion until the required device criteria pass.

A software-complete but phone-unverified milestone must be reported as SOFTWARE-COMPLETE / DEVICE-QUALIFICATION-PENDING, never 100% complete.


## Implementation update — device self-test and report export

The dependent `feature/m1-5-device-self-test` branch adds a visible Settings diagnostic screen. It runs bounded local checks for build identity, app-private storage round-trip, Android Keystore provider availability, memory/storage/thermal snapshots, current permission state, Accessibility service connection state, Core configuration state and local model readiness. It records the app's separate local inference smoke-test outcome if that test was previously run; generated model text is never included.

The report uses schema `nexus-device-self-test/v1`, an allowlisted JSON structure, bounded strings/check counts/report size, and an integrity digest. It includes non-unique device class metadata only. It excludes chat content, raw media, clipboard, contacts, notifications, location, credentials, Core URL and unique device identifiers. The app saves the report in its private diagnostics directory and offers an explicit Android Sharesheet action to send it to PEC. No background upload is performed.

The safe diagnostic makes no network request. Direct GitHub delivery from the physical phone is not configured because the APK must not contain a GitHub PAT or app private key. The report can be shared to PEC from the Android Sharesheet; emulator reports and screenshots are uploaded automatically by GitHub Actions. A server-side GitHub relay remains a separate deployment/configuration task, not something this APK pretends is enabled.
