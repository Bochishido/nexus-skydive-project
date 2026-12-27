# M1.5 — Android Self-Test and Evidence Bridge

**Status:** implementation in progress; exact-head software qualification pending  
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

Schema identifier implemented by the app: `nexus-device-self-test/v1`. The serialized document contains `payload` and `payloadSha256`; the payload contains `schemaVersion`, `source`, `reportId`, `createdAtEpochMs`, `app`, `device`, `capabilities`, `checks[]`, and `limitations[]`.

Required fields:
- `payload.schemaVersion`, `source`, `reportId`, `createdAtEpochMs`;
- `payload.app` identity including version, package, source SHA/branch, build type and ABI;
- `payload.device` API/device-class/resource/thermal snapshot;
- `payload.capabilities` readiness flags;
- `payload.checks[]` with stable ID, status, bounded summary, duration and optional sanitized failure code;
- `payload.limitations[]` and top-level `payloadSha256`.

The app currently uses `PASS`, `FAIL`, `BLOCKED`, and `NOT_RUN`. Report size is capped at 32 KiB, checks at 32, summaries at 240 characters and limitations at 12 entries. The SHA-256 digest covers the serialized payload. The app does not claim to implement the broader relay envelope until a relay exists.

## 5. Security requirements

- Never store a GitHub PAT, GitHub App private key or Cloudflare API credential in the Android application.
- Reuse Android Keystore-backed app credential storage for the app-to-relay credential.
- Use TLS, least-privilege server credentials, strict JSON schema, bounded payloads, replay/idempotency controls, rate limits and audit logging.
- Reports and logs are untrusted data. They never trigger commands or device actions.
- No silent screen capture, recording, permission grant, app install, app update or remote-control path.
- Android app updates require normal user/managed-device installation flow. NEXUS cannot silently replace its own binary.

## 6. Current implementation in this branch

The current M1.5 implementation across PRs #26 and #27 contains:
- an emulator-only x86_64 ABI option while the normal distribution variant remains ARM64-only;
- AndroidX Test + UI Automator instrumentation and Android 15/API 35 emulator CI;
- app launch and navigation coverage for Chat, Overview, Tasks, Activity, Settings and Safety → Approvals;
- a Settings Device Self-Test screen with app/build/source identity, private storage round-trip, Android Keystore provider, memory/storage/thermal and permission/service/Core/model readiness checks;
- a bounded `nexus-device-self-test/v1` JSON report with strict validation, 32 KiB cap, SHA-256 payload digest and allowlisted fields;
- app-private report persistence and a scrollable full-report preview before the Android Sharesheet is opened;
- an optional user-started local text-only inference smoke test with no cloud fallback;
- instrumentation assertions for persisted report schema/digest, privacy-denied camera/microphone state, text-share handler availability and the pre-share preview;
- a deterministic Android UI scenario that creates and accepts a local read-only task proposal, requests its one-time approval, denies it, activates emergency stop, force-stops/relaunches the app and verifies the fresh process is disarmed.

Remaining implementation/qualification work:
- add an Android UI approval-grant path only with a non-side-effecting test adapter; the current UI test intentionally denies its task approval so no external app is launched;
- verify exact-head JVM task-policy regression suites and Android instrumentation, including the new task denial/emergency-stop/process-recreation scenario;
- deploy no direct relay by default: authenticated server-side GitHub report publishing remains unconfigured;
- physical HONOR ALI-AN00 execution remains a separate user-device gate.

## 7. Acceptance gates

| Gate | Required evidence | Current status |
|---|---|---|
| G1 JVM/Node baseline | Exact-head Node and Android JVM test reports | PENDING exact-head run 50825601676 / Android run 50825601916 |
| G2 Android build/lint/APK | Exact-head build, lint, package, ABI, signature and checksum evidence | PENDING exact-head Android run |
| G3 Android 15 emulator | Install both APKs, start instrumentation, XML, screenshots and sanitized logs | PENDING exact-head Android run; previous failure was before instrumentation |
| G4 Expanded functional coverage | Instrumentation plus deterministic task/safety/recovery fixtures | PARTIAL; JVM policy/journal suites exist, broader UI coverage remains |
| G5 In-app self-test and local report | Serializer tests, report persistence/digest, preview and Sharesheet availability | IMPLEMENTED; exact-head execution pending |
| G6 Direct GitHub relay | Fine-grained token encrypted with Android Keystore; exact report preview; user-confirmed upload to dedicated branch; no default-branch writes | IMPLEMENTED IN SOURCE; exact-head tests, APK and emulator qualification PENDING; no real token or physical upload used |
| G7 HONOR physical qualification | Real device report, version and app logs | NOT VERIFIED ON DEVICE |
| G8 Final ARM64 candidate | Package, version, ABI, signature, checksum, provenance and uploaded artifact | NOT RUN for final M1.5 head |
| G9 PEC triage loop | Failure → fix branch/PR → exact-head re-test evidence | PARTIAL; emulator failure diagnosed and source fix committed, final rerun pending |

## Performance telemetry adopted for M1.5

The in-app report now preserves bounded timing evidence from the most recent, separately initiated local text-only smoke test:

- **Total local inference duration** from request start until stream completion/failure.
- **First readable token latency** from request start until the first non-empty model text arrives.
- **Safe local check-collection runtime** for the self-test's local check-collection phase.

The self-test only copies timing values already measured by the separate local inference action. It does not start inference, request a network connection, transmit prompts or generated text, or capture media. A first-token value is accepted only when it is non-negative and no greater than the corresponding total inference duration. Tests validate this relationship both before serialization and when reading a persisted report.

This adopts SkySurf's useful emphasis on measuring first-action/first-response latency without adopting its external paid API dependency or weakening NEXUS's action approval boundary. These timings are measurements, not performance targets; target-device qualification still needs real HONOR runs with controlled model, thermal and memory conditions.

## 8. Completion policy

Do not ask the user to install an APK while G1–G6 remain incomplete and software-controlled. When G1–G6 pass, prepare one consolidated candidate and a short physical-device run plan. G7 then requires the user to install/start the candidate on the HONOR device because cloud CI cannot access that phone. If G7 reveals a source defect, create a corrected candidate and rerun the software gates; do not claim 100% completion until the required device criteria pass.

A software-complete but phone-unverified milestone must be reported as SOFTWARE-COMPLETE / DEVICE-QUALIFICATION-PENDING, never 100% complete.


## Implementation update — device self-test and report export

The dependent `feature/m1-5-device-self-test` branch adds a visible Settings diagnostic screen. It runs bounded local checks for build identity, app-private storage round-trip, Android Keystore provider availability, memory/storage/thermal snapshots, current permission state, Accessibility service connection state, Core configuration state and local model readiness. It records the app's separate local inference smoke-test outcome if that test was previously run; generated model text is never included.

The report uses schema `nexus-device-self-test/v1`, an allowlisted JSON structure, bounded strings/check counts/report size, and an integrity digest. It includes non-unique device class metadata only. It excludes chat content, raw media, clipboard, contacts, notifications, location, credentials, Core URL and unique device identifiers. The app saves the report in its private diagnostics directory and offers an explicit Android Sharesheet action to send it to PEC. No background upload is performed.

The safe diagnostic itself makes no network request. A separate optional GitHub report relay is now present in source: it accepts a user-provided fine-grained token in Settings, stores it with Android Keystore AES-256-GCM, verifies the exact repository, and uploads only the reviewed schema-validated report after an explicit user tap. It writes to the isolated `nexus-device-reports` branch, never to the default branch. The Android Sharesheet remains available as a separate explicit export path. Exact-head CI, emulator and physical HONOR qualification are still required before this relay is accepted.


## Current continuation record — 2026-12-21

- Repository: `Bochishido/nexus-skydive-project`.
- PR #26 remains open/draft: `feature/m1-5-android-self-test` at `3a32d466dbd141dd407b5168e35686e7fd8c547f`.
- PR #27 remains open/draft: `feature/m1-5-device-self-test`; its branch now contains merge commit `a19cf4db581bdb9dfcfed6351dfa075e3d6a9ee0` with parents `d17c7a5f0abf828e450a1195efc80945ff8f095c` and PR #26 head `3a32d466dbd141dd407b5168e35686e7fd8c547f`. PR #27 is now 42 commits ahead and 0 behind its base; no PR was merged and no force-push was used.
- Failed Android run `50776409960` on `3603a86107aaa72781c66239ea3dc226704d2ccb`: build/unit/lint/ARM64 APK checks passed; emulator booted; script failed before APK install because the action shell had no `GITHUB_WORKSPACE` value. The previous script's required variable expansion therefore produced an empty workspace path. This was an action environment propagation failure, not an app crash.
- Fixes committed on PR #27: resolve the workspace from `pwd -P` with optional consistency checking, checksum and install both emulator APKs, capture instrumentation status without treating normal `INSTRUMENTATION_CODE: -1` as failure, and collect screenshots/logcat/output in an EXIT trap. Report persistence, schema, size, digest and forbidden-field checks are also exercised by CI.
- The Device Self-Test now exposes a scrollable report preview before opening the Sharesheet. The instrumented test checks the persisted report and digest, verifies a text-share handler exists, and captures the preview screen.
- Exact-head Node/Android runs for reconciled head `a19cf4db581bdb9dfcfed6351dfa075e3d6a9ee0` are `50826671088` and `50826671052` respectively; Node was queued and Android pending when this record was written. No emulator pass or final APK is claimed yet.
- The direct authenticated GitHub relay is not configured. The Android Sharesheet remains the explicit, user-selected fallback. Physical HONOR evidence remains separate and has not been collected.


### Expanded Android 15 instrumentation scenario

The current instrumentation source includes two test methods. The navigation/self-test test exercises first launch, primary destinations, Settings → Device Self-Test, app-private report persistence, schema and SHA-256 verification, denied camera/microphone permission state, share-handler availability and the full report preview before canceling the chooser path. The safety test creates and accepts a deterministic local `get_skydive_status` task, requests approval, denies it without dispatch, activates emergency stop, then force-stops/relaunches the app and checks that the new process is disarmed. Screenshots are written to the app-specific `pec-m1-5` evidence directory for CI extraction.

Existing JVM tests cover approval expiry at its exact monotonic deadline, one-time consumption, concurrent duplicate consumption, explicit denial, permission loss before dispatch, emergency-stop races, process-death recovery and no replay after uncertain dispatch. Those are deterministic local/mocked logic tests; the emulator scenario proves the UI and Android process boundary only. It does not prove a physical HONOR device action.


### Report validation regression additions

The serializer test suite now explicitly rejects malformed source SHAs, duplicate diagnostic IDs, excess limitation entries, inconsistent local-model readiness and invalid thermal labels. The workflow artifact name is `nexus-skydive-m1-5-arm64-debug-candidate`; the APK filename is `NEXUS_Skydive_M1_5_Alpha33_ARM64_debug.apk`. The APK remains a CI-generated debug candidate with the side-by-side test package identity, not a production-signed release.


### PR #26 independent workflow repair

PR #26 had the same confirmed workspace failure in Android run `50776399465`: its Android build/unit/lint/ARM64 artifact job passed, emulator booted, then the script failed on empty `GITHUB_WORKSPACE` before install. The same `pwd -P` resolution and EXIT-trap evidence collection were committed to PR #26 at `3a32d466dbd141dd407b5168e35686e7fd8c547f`. PR #27 now has that PR #26 head as its second parent in merge commit `a19cf4db581bdb9dfcfed6351dfa075e3d6a9ee0`, and is 42 ahead / 0 behind its base. PR #26 Android requalification run `50826646244` was in progress; PR #27 exact-head Android run `50826671052` was pending at record time.


### CI event-concurrency and final stack checkpoint

The Android workflow concurrency group now includes `github.event_name` as well as the branch, so a `push` run cannot cancel its corresponding `pull_request` run. This correction is present in both stacked PRs.

- PR #26 head: `d8f962541c82243d9f37188f67f007fb3b86bb53` (open/draft; base M1.4).
- PR #27 head: `b8e84bd92c827dc867a3e97f664cdcafb53b310d` (open/draft; base is PR #26 head).
- PR #27's reconciliation commit `b8e84bd92c827dc867a3e97f664cdcafb53b310d` has parents `7707e3aabd1dcb56abf399fa883a3ca5fb11532c` and `d8f962541c82243d9f37188f67f007fb3b86bb53`; compare is 47 ahead / 0 behind.
- Exact-head PR #27 Android run `50826884958` and Node run `50826885011` were queued at record time. PR #26 Android run `50826848661` was in progress. Earlier runs on older heads are not final-head acceptance evidence.


### Exact-head Node regression trigger

The Node CI workflow previously ignored documentation-only commits, which meant the final M1.5 documentation head could not receive an exact-SHA Node run. PR #27 now removes that ignore filter so the normal Skydive/Core Node regression suites run for documentation and evidence changes as well. This is an evidence-qualification change, not a change to application runtime behavior. The follow-up documentation commit will trigger both Android and Node workflows on the same final branch head.


### Corrected emulator action execution model — final runner fix

The first `pwd -P` repair was insufficient. The follow-up job log proved that `reactivecircus/android-emulator-runner` executes each line supplied in its `script` input as an independent `/usr/bin/sh -c` invocation. Shell variables and multi-line control-flow blocks therefore did not persist between lines; the observed empty `GITHUB_WORKSPACE` was only part of the symptom. The multi-line `if` failed with `Syntax error: end of file unexpected (expecting "fi")` before APK installation.

The final repair moves all stateful shell work into `scripts/ci/run-android-emulator-tests.sh` and invokes it with one command from the action, passing `${{ github.workspace }}` explicitly as an argument. The script itself runs under Bash with `set -Eeuo pipefail`, installs and checksum-verifies both APKs, runs instrumentation, correctly evaluates JUnit/Instrumentation outcomes, validates the persisted report on PR #27, and collects sanitized logcat, screenshots and output from an EXIT trap. PR #26 calls it with report validation disabled; PR #27 requires the report.

Latest branch heads after this repair: PR #26 `c8ac5cb307d88d4323e541750782de064649eaf9`; PR #27 `a312bae23304193e9c32554079f9955ea336bb7a`, parents `af4613a1290c7590d8c6afa124c0b8f54ba1bd8d` and `c8ac5cb307d88d4323e541750782de064649eaf9`. PR #27 is 57 ahead / 0 behind and GitHub reports it mergeable. No PR was merged.


### M1.5 debug candidate identity

The debug launcher and accessibility-service labels now identify the app as `NEXUS Skydive M1.5 Test`, replacing the stale M1.4 label. The package ID remains `com.bochishido.nexus.skydive.m14test` and app version remains `0.1.0-alpha.33` / versionCode 33; this is the existing test-package identity, not a production release package. The APK remains debug-signed.


### Android navigation locator regression and repair

The extracted single-process runner now proves the workspace and APK installation path is correct: the emulator bundle checksums matched, both APKs installed successfully, and `AndroidJUnitRunner` started. PR #26 run `50828648578` then failed inside the navigation test with `ElementNotFoundException` on the first primary destination. The captured home screenshot shows the Overview/Tasks/Activity/Settings labels are present, but the test required the label node itself to have `isClickable`; Compose exposes the text label separately from its clickable parent. The test now locates the visible label by text and taps its bounds without requiring the text node to report clickability. Fix commit: `8fa37155e4552746dd16828bb03ed6103f56a139`. This is a test-locator repair, not an app navigation failure. Exact-head rerun is pending.

### 2026-12-21 exact emulator failure and corrective work

The persistent Bash runner resolved the earlier action-shell/path issue and ran both APK checksum checks and installations before instrumentation. On run [50829000112](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50829000112), Android build, JVM tests, lint, ARM64 packaging and Node CI passed for `7b335cc0920373927d4b306fd9c43a8c92747063`. Instrumentation then failed because the Compose navigation labels were not found by the existing UiAutomator DSL selectors. Both tests stopped at their first navigation action. The self-test report was therefore not generated in that run; its subsequent absence is a consequence, not an independent storage defect.

The initial emulator screenshot and logs are preserved in evidence artifact [17449692725](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50829000112/artifacts/17449692725). The initial screenshot confirms the app launched and rendered the Chat screen and bottom navigation. It does not prove navigation succeeded.

The corrective implementation replaces DSL matcher/click handling with AndroidX UiAutomator `By.text`, `By.textContains` and `By.textStartsWith` visible-node lookup/clicks. A small CI converter now emits JUnit XML from AndroidJUnitRunner status records. The emulator runner independently recomputes the JSON payload SHA-256 after validating the report field allowlist. These changes are in commits `8a5a1f7db76540d955ab423cec6248fde49a46df`, `de4995f9802755684b4c94e7062a238ff53de3e6` and `04a5af179e0c46b6525574799038d9e7663f10f4`.

The existing 278 passing JVM tests include deterministic coverage for approval expiry, one-time/duplicate approval consumption, emergency stop, permission loss and process-death/interrupted-action recovery. The Android instrumentation currently exercises app navigation, report generation/preview and the deny/emergency-stop/process-restart flow when those tests pass. Do not conflate JVM policy tests with actual Android runtime UI coverage.

At the earlier 2026-12-21 checkpoint, no direct GitHub relay was configured; that statement was superseded by the 2026-12-22 source implementation recorded below. The app still contains no hard-coded GitHub credential and never uploads automatically. Users must configure an encrypted fine-grained token, review a report and explicitly upload it or choose an Android Sharesheet destination. Physical HONOR evidence remains a separate gate.


## Emulator test isolation repair — 2026-12-22

The first isolation repair was incorrect: it called `pm clear` from inside AndroidJUnitRunner. Instrumentation runs in the target app process, so clearing the app's data kills the process executing the tests. Run `50897487311` confirmed this: navigation, permission-denial, emergency-stop and process-recovery preparation all reported `Process crashed`; the independent verifier then failed because the self-test report had never been written. This was a test-harness defect introduced by the attempted repair, not an app runtime regression.

The corrected approach moves app-data reset into `scripts/ci/run-android-emulator-tests.sh`, which runs outside AndroidJUnitRunner. It clears the isolated test package only **between completed suites**, immediately before the emergency-stop and process-recovery preparation scenarios. No reset is performed from instrumented code. The process-recovery verifier deliberately retains the report and approval state produced by its preparation scenario across the runner's explicit force-stop/relaunch boundary.

The navigation and permission-denial suites keep their existing clean-emulator flow. App runtime code, approval semantics, device permissions, action dispatch rules and release settings are unchanged. Acceptance remains exact-head Android 15 instrumentation with all nine cases passing, plus inspectable evidence artifacts. Physical HONOR qualification remains separate.


## Optional authenticated GitHub evidence relay — implementation checkpoint

The local device self-test remains non-networked and produces the same bounded `nexus-device-self-test/v1` report. An optional, separate upload path is implemented on this branch:

- User enters a fine-grained GitHub token in Settings. The app verifies that it can read the exact target repository and stores it with Android Keystore AES-256-GCM. No token is embedded in source, BuildConfig, resources, diagnostics, logs or APK constants.
- Upload is never automatic. The user first reviews the exact serialized report, then explicitly taps **Upload to GitHub**.
- Only the schema-validated JSON report is uploaded through HTTPS to `Bochishido/nexus-skydive-project`, on isolated branch `nexus-device-reports`, path `qa/device-self-tests/<timestamp>-<report-id>.json`. It does not write to the default branch. Existing report paths are treated idempotently.
- CI uses mocked HTTP responses and a synthetic credential fixture. CI never receives a real GitHub token and makes no GitHub write request through the app.
- The current target repository is public. Uploaded diagnostic reports are therefore publicly readable and contain the app/source identity, device model/manufacturer, Android API, bounded RAM/storage and thermal metadata, capabilities and diagnostic statuses. They exclude chats, prompts, model output, media, location, clipboard, contacts, notifications and unique device IDs. The app shows this warning next to token setup and upload actions.
- The relay is implemented but has not yet passed exact-head build, unit, Android 15 instrumentation, secret-scan and APK checks at this checkpoint. No report upload from a physical HONOR device is claimed. A live upload will require the user to configure the token in-app and explicitly approve a reviewed report.

Acceptance remains pending until the exact branch-head CI and emulator evidence pass. Physical HONOR qualification is separate.


## Structured failure evidence and validator hardening — 2026-12-22

The report now attaches bounded machine-readable failure codes to local identity, memory/storage and failed local inference checks. It intentionally excludes raw exception messages, file paths and Logcat so uploads remain useful without leaking private runtime data.

The export/upload validator now reconstructs the complete report object and re-runs all creation-time semantic rules: report ID/timestamp, app/source identity, device resource ranges, allowed thermal state, capability consistency, check IDs/statuses/summary lengths/duration/failure-code format, and limitation bounds. It also requires the expected `in_app` source, exact allowlisted JSON keys, SHA-256 integrity and the 32 KiB bound. Recomputed digests do not make semantically malformed content valid.

Regression tests mutate the failure code and app metadata, recompute the digest, and verify rejection before upload.


### 2026-12-22 inference diagnostics correction

The last local smoke-test result is now tracked explicitly rather than inferred from display text. Preflight-blocked attempts preserve the previous actual test result; active or user-cancelled tests are `NOT_RUN`; completed output is `PASS`; empty output, interrupted streams, Android OOM and runtime exceptions receive separate bounded failure codes. Raw exception messages are shown locally but never exported in the report. JVM policy tests cover these outcome branches.


### 2026-12-22 existing-report integrity

When the report path already exists, the relay now fetches and decodes its base64 content and compares the exact UTF-8 bytes with the report being uploaded. An identical file is idempotently recognized; a mismatching or unverifiable file produces a conflict and is never overwritten. The new mocked regression confirms a different file at the same report path is not reported as a successful upload.


## 2026-12-22 — mandatory visual and interaction QA

The required workflow is now documented in [ANDROID_VISUAL_QA_WORKFLOW.md](ANDROID_VISUAL_QA_WORKFLOW.md) and tracked by [issue #40](https://github.com/Bochishido/nexus-skydive-project/issues/40). It requires installing the exact PR-head APK on Android 15, visiting every primary route and Safety/Approvals, exercising safe controls and lifecycle states, capturing screenshots before/after interactions and failures, reviewing screenshots for visual defects, sanitizing app logs, creating issues with exact source SHA/evidence, adding regression tests and rerunning the exact affected scenarios.

The existing M1.5 Android 15 run [51017368593](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51017368593) passed 10/10 instrumentation tests on source SHA `92699d224a13f87a3dd0d02db2ecc9ade133ead2`. Its report schema/digest/privacy checks passed. Visual inspection of artifact `17530691665` found that the diagnostic report preview presents raw JSON rather than a readable summary; this is tracked in [issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41). The preview is not considered visually accepted until fixed and rechecked with before/after screenshots.

Full route/control visual coverage remains in rollout. Physical HONOR, real-model, live upload and background voice/task qualification remain separate gates. Do not award completion based on the M1.5 emulator pass alone.


## 2026-12-22 visual QA findings and current verification checkpoint

The prior Android 15 screenshots were manually inspected and revealed two real UI defects:

1. **Diagnostic report preview readability** — the review dialog rendered the full serialized JSON as a dense text block. The UI now parses only after `DeviceSelfTestReportSerializer.isValidSerialized` succeeds and renders grouped App & Build, Device, Capabilities, Check Results and Limitations sections. The original serialized report remains the exact payload used by Share/GitHub upload; the display model is never reserialized for export. Implementation: [`5326d216`](https://github.com/Bochishido/nexus-skydive-project/commit/5326d216472254de991c8a6cc360ff29126c0977). The M1.5 navigation test now asserts these sections and rejects raw `schemaVersion` rendering: [`d4b3ccc8`](https://github.com/Bochishido/nexus-skydive-project/commit/d4b3ccc8697fa6f2fef96487cb2e9400e6058987). Tracked in [issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41).
2. **Fixed chrome overlapping scroll pages** — screenshots from PR #37/#39 showed Tasks and Overview content clipped behind the persistent AppHeader and bottom navigation. The selected destination is now hosted in a `Box(Modifier.weight(1f).fillMaxWidth())`, constraining each page to the remaining viewport. Regression assertions compare the Tasks heading's screen coordinate with the persistent header anchor. Tracked in [issue #43](https://github.com/Bochishido/nexus-skydive-project/issues/43).

The visual-QA workflow is mandatory and documented in [`docs/ANDROID_VISUAL_QA_WORKFLOW.md`](ANDROID_VISUAL_QA_WORKFLOW.md); rollout tracking is [issue #40](https://github.com/Bochishido/nexus-skydive-project/issues/40).

### Exact source commits and current workflow results

As of 22 December 2026, the latest commits with the report/viewport UI fixes and geometry/report preview regression checks are:

| PR | Exact source head | Node CI | Android build/emulator | Security |
|---|---|---|---|---|
| #27 M1.5 | `d4b3ccc8697fa6f2fef96487cb2e9400e6058987` | PASS — [51126018647](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018647) | PENDING — [51126018642](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018642) | CodeQL / Gitleaks running; Dependency Review blocked — [51126018665](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018665) |
| #36 CameraX foundation | `e27f0285d5ea83ffa76d46df2430d9e4ddd88bef` | PASS — [51125819227](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125819227) | PENDING — [51125819216](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125819216) | Partial — [51125819195](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125819195) |
| #37 CameraX emulator test | `04878495d453084f953a1314f9e9af10b4008d78` | PASS — [51126032289](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032289) | PENDING — [51126032340](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032340) | CodeQL / Gitleaks running; Dependency Review blocked — [51126032317](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032317) |
| #38 Bounded multimodal bytes | `66ba52f035f78af000cf2702bbc24f9e606943b2` | PASS — [51125836906](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125836906) | PENDING — [51125837057](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125837057) | In progress — [51125836974](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125836974) |
| #39 YUV/JPEG bridge | `f2edce3253b24da1e8bd544f46c0dc561531c1ef` | PASS — [51126025988](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025988) | PENDING — [51126025816](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025816) | CodeQL / Gitleaks running; Dependency Review blocked — [51126025751](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025751) |

Repository engineering guardrails completed PASS on current #27/#37/#39 update paths. Dependency Review continues to fail at repository configuration because Dependency Graph is disabled; this is not a vulnerability finding and does not establish dependency cleanliness ([issue #31](https://github.com/Bochishido/nexus-skydive-project/issues/31)). Do not classify any latest Android run as PASS until the exact source-head build and emulator jobs complete.

The earlier M1.5 source `92699d224a13f87a3dd0d02db2ecc9ade133ead2` remains a separately verified baseline: 10/10 Android 15 instrumentation tests passed and the diagnostic report integrity/privacy checks passed. It is not evidence for the newer report-preview or viewport fixes.

### Interactive inspection boundary

The PR evidence artifacts were extracted and screenshots/logs were inspected. The Android 15 instrumentation harness launched and exercised the installed app in CI. A separate interactive cloud-device APK transfer was attempted, but the runner provided a local `curl` upload handoff and the execution environment could not resolve the runner upload host. Therefore no separate hand-driven ApkRunner install is claimed. The exact-head CI emulator run and screenshot artifact remain the acceptance path for these changes. Physical HONOR qualification stays NOT RUN.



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
