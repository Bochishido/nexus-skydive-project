# NEXUS Skydive engineering companion audit

**Audit date:** 2026-12-28 (Asia/Yangon)  
**Repository:** `Bochishido/nexus-skydive-project`  
**Inspected active workstream:** PR #52, branch `feature/live-camera-local-model-inspection`  
**Audit branch:** `audit/engineering-companion-2026-12-28`  
**Scope:** architecture, acceptance criteria, risk register, and exact-evidence rules. This document does not authorize merge or release.

## Executive finding

The default `main` branch is a historical archive-migration baseline, not the current Android application. Android work is maintained in stacked draft pull requests. The current inspected PR #52 branch contains native screen-sharing and microphone-session work. Its original PR title/body incorrectly described connecting CameraX frames to local multimodal inference; the mismatch was identified during this audit and the PR metadata was corrected on 2026-12-28 to describe MediaProjection screen sharing and explicit local frame analysis.

The product is a native Android app with Android as the authority for permissions, session lifecycle, task state, approvals, emergency stop, and local device execution. NEXUS Core is optional connected intelligence; LiteRT-LM is the local/offline model route. Model output remains untrusted and cannot approve or execute itself.

## Architecture map

| Boundary | Current implementation | Contract / limitation |
|---|---|---|
| Product shell | Kotlin, Jetpack Compose, Android app module | Android-only; no PC runtime requirement |
| Platform identity | package `com.bochishido.nexus.skydive`; API 30 minimum; target SDK 35; compile SDK 36; ARM64 distribution | Current version in inspected branch is Alpha.33; CI test APK uses a side-by-side package suffix |
| UI and lifecycle | `MainActivity`, Compose dashboard, retained runtime ViewModel | Activity-owned UI/session state must be reconciled with foreground-service state |
| Physical camera | CameraX preview, front/back selection, sampled ImageAnalysis, bounded YUV/JPEG bridge | Separate secondary source; does not constitute Android screen sharing |
| Screen sharing | `MediaProjection` in `ScreenCaptureService`; virtual display + ImageReader; sampled/downscaled JPEG frames | User must grant fresh Android consent per session; foreground service and projection revocation own lifecycle |
| Screen frame transport | `ScreenFrame`, `ScreenFrameDelivery`, capacity-one/latest-frame handoff | Frames are transient, bounded to 2 MiB JPEG, stale frames are replaced/wiped; current UI retains one latest frame |
| Screen reasoning | Explicit `Analyze latest frame` action calls local `LiteRtMultimodalRuntime.streamMultimodalBytes` | One selected frame per explicit request, not automatic continuous video reasoning |
| Audio capture | `AndroidMicrophoneCapture`, foreground Activity session and `ScreenCaptureService` microphone FGS support | 16 kHz mono PCM16; capture is user-started; ASR is completed-chunk, not partial streaming |
| Speech | Nara SAR offline ASR and Nara TTS voice packs | Optional model assets; actual HONOR language quality and latency not qualified |
| Local inference | LiteRT-LM Android 0.20.1, serialized native Engine/Conversation lane, CPU-first | Model must be imported and initialized; model modality compatibility and memory/thermal behavior are device gates |
| Connected inference | Optional configured NEXUS Core Worker | Explicit user configuration/consent; no automatic paid fallback |
| Task runtime | Bounded task graphs, JSON snapshots, revision checks, restart reconciliation, execution journal | Initial persistence is JSON, not the ADR's final Room/SQLite + Keystore target |
| Authorization | One-shot approval coordinator, ExecutionGate, allowlisted tools, emergency stop | No generic tap/type/swipe executor; AI proposals never confer permission |
| Diagnostics | M1.5 self-test, validated bounded report, local preview/export, optional explicit GitHub upload | Public repository means uploaded reports are public; no live user-token upload is proven |
| CI/evidence | Node CI, Android JVM/lint/ARM64 APK, Android 15 emulator, security workflows | Every result must match the exact source SHA; emulator does not qualify HONOR hardware |

## Acceptance criteria and present state

| Gate | Required evidence | Current classification |
|---|---|---|
| Android build and package integrity | Exact-head Gradle tests, lint, ARM64 APK, package/version/permissions/signature/SHA-256 | CI must be re-read for the current head; historical passes are not current proof |
| Screen-share consent | Fresh Android system consent for every session; deny path captures nothing | Source path present; current-head emulator evidence required |
| Projection lifecycle | Grant, revoke, stop, app-window close, resize/rotation, repeated sessions, cleanup of projection/display/reader/thread | Source callbacks/cleanup present; full instrumentation and HONOR evidence required |
| Frame bounds | Max 1600 px dimension, max 2 MiB JPEG, sample interval at least 500 ms, latest-only handoff, wipe on replace/stop | Policy and JVM tests present; device memory behavior still unmeasured |
| Local screen analysis | Explicit user action, fresh frame, initialized compatible local model, serialized operation, cancellation and buffer wipe | Source path present; real model output on HONOR NOT RUN |
| Concurrent screen + voice | Mic permission, microphone FGS eligibility, visible notification, screen and mic remain independently stoppable | Source supports concurrency when Listen starts before Share screen; late microphone start is now rejected unless the microphone FGS type was already active. Exact-head instrumentation and HONOR qualification required |
| Audio/video temporal reasoning | Shared monotonic timeline, measured clock relationship, bounded rolling context, useful temporal answers | NOT IMPLEMENTED as a unified model/session contract |
| Incremental voice | Partial ASR/VAD/turn detection/barge-in/echo control and responsive speech | NOT IMPLEMENTED; current ASR is completed-chunk transcription |
| Background task continuity | Durable tasks independent of Activity; user-visible notifications; no replay after process death | Metadata/recovery exists; full durable background execution session NOT IMPLEMENTED |
| Safety | Fresh action-bound approval, expiry/replay prevention, emergency stop, takeover precedence, no model self-authorization | Source implementation present; exact-head emulator and physical acceptance remain required |
| Physical target | HONOR ALI-AN00, Android 15/MagicOS 9: install, real model, screen share, mic concurrency, RAM, latency, heat, battery, OEM lifecycle | NOT RUN |
| Security | Gitleaks, CodeQL, Dependency Review | Dependency Review PASS on `d590cb2ecf5b4bbba32bc850e72f4ec47075000c` (run `52153551467`): no vulnerable packages at low-or-higher severity and no denied packages. Gitleaks/CodeQL were still running at audit time; fresh exact-head security run `52153720036` is pending. |
| Visual QA | Every primary route and safety workflow screenshot inspected on exact APK; defects fixed and retested | Mandatory workflow exists; current exact-head coverage/inspection remains open |
| Release | Production signing, branch protections, all release hard gates and owner approval | NOT AUTHORIZED; no release claim |

## Highest-risk gaps

1. **Scope and metadata drift (mitigated, evidence recorded).** PR #52's original title/body did not match its MediaProjection/screen-share changed files. The PR title and description were corrected on 2026-12-28. The remaining gate is exact-head verification, not scope ambiguity.
2. **No unified AV timeline (critical for the product goal).** Screen frames have a monotonic capture timestamp. The current microphone chunk/ASR flow does not yet expose a verified common timestamped segment contract or synchronized rolling context. A common clock must be demonstrated, not assumed.
3. **Manual frame analysis is not continuous understanding (high).** Screen frames are sampled and the latest frame is made available, but model analysis requires an explicit Analyze action. This is a safe first slice, not the final live assistant experience.
4. **Foreground-service/lifecycle qualification (high).** The service has projection revocation and resource cleanup paths. Microphone concurrency depends on starting Listen before Share screen so the microphone FGS type is included at service start; a late microphone start is rejected rather than silently continuing without the required type. Grant/deny/revoke/resize, repeated sessions, process death, and HONOR MagicOS behavior still need exact-head tests.
5. **Device inference and resource uncertainty (critical).** No source or emulator result proves the selected model runs acceptably on the target HONOR handset. RAM, latency, thermal throttling, battery, camera/screen capture overhead and model compatibility remain unknown.
6. **Task durability is not full background autonomy (high).** Persisted task metadata and no-replay recovery do not equal a durable task worker that continues independently of Activity lifecycle.
7. **Security exact-head coverage (medium-high).** Dependency Review passed on `d590cb2ecf5b4bbba32bc850e72f4ec47075000c` with no vulnerable or denied packages, but that run does not qualify the later README-only commit. Gitleaks and CodeQL results must also be read from the exact candidate SHA.
8. **Historical acceptance register drift (high, partially mitigated).** A dated 28 Dec overlay now supersedes the old M1.3 snapshot in both the canonical handoff and acceptance register while retaining all historical records. Future work must continue updating the overlay rather than silently treating old snapshots as current.

## Safe improvement plan

### Immediate (documentation and review integrity)
- Correct PR #52 title/body to describe the actual MediaProjection + bounded screen-frame + microphone-session changes.
- Keep this audit as a dated overlay. Preserve historical acceptance records and link the overlay from the current handoff/README.
- Record explicit NOT IMPLEMENTED / NOT RUN boundaries for AV synchronization, partial streaming ASR, continuous inference, and physical HONOR qualification; record security results only against their exact source SHA.

### Next code qualification (no policy weakening)
- Add Android 15 instrumentation for projection grant/deny/revoke, repeated session consent, resize/app-window termination, Stop during active frame delivery, and screen+mic concurrency.
- Assert the microphone and screen indicators can be stopped independently and that no frame/audio is retained after Stop.
- Add deterministic tests for timestamp-domain mapping before implementing AV fusion.
- Exercise cancellation/OOM paths for screen-frame encoding and model inference.
- Run the full visual audit on the exact APK and inspect screenshots/logs before accepting UI changes.

### Device acceptance
- Install only an exact-SHA ARM64 debug candidate after package/signature/checksum verification.
- On HONOR, measure cold/warm model initialization, first-token latency, peak memory, frame cadence/drop rate, mic transcription latency, temperature, battery drain and long-duration stability.
- Record each unavailable or unsupported capability as NOT RUN/BLOCKED. Do not award acceptance points from code presence alone.

## Exact-commit evidence rules

For each change or qualification attempt, preserve:
- repository, branch, exact 40-character source SHA, parent SHA, PR and UTC timestamp;
- workflow run IDs/URLs and per-job conclusions tied to that SHA;
- JVM/instrumentation totals, failed test names and report artifact references;
- APK artifact ID/name, SHA-256, package/version, ABI, signing certificate and build type;
- screenshots, sanitized logs, device/API/MagicOS identity and test procedure;
- defect, severity, reproduction, fix SHA and first passing exact-head retest;
- NOT RUN/BLOCKED items and the next owner/action.

Never overwrite failed evidence with a newer green run. Never call a historical run an exact-head pass. Never treat an emulator as HONOR qualification.

## Approval boundary

This audit branch is review-only. No merge, release, tag, branch deletion, force push, paid service, credential change, or live external upload is authorized by this document.


## Exact baseline failure and corrective follow-up — 2026-12-28

- PR #52 source head: `854590a78b82b22641bf12e4f73a1b0b1c85e4d9`.
- Android workflow [52150064465](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52150064465): **FAIL** in `lintDebug`. The exact error was `UnspecifiedRegisterReceiverFlag` at `MainActivity.kt:1613` for the app-private screen-share status receiver. The Android 15 emulator job was skipped because the build/lint job failed.
- Node CI [52150064442](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52150064442): PASS.
- Security [52150064492](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52150064492): PASS.
- Repository engineering guardrails [52150064506](https://github.com/Bochishido/nexus-skydive-project/actions/runs/52150064506): PASS.
- Corrective source commit: `162c6c3b1fc28e66e42f3628caee4e98f36643bd`. It replaces the split API-level registration with `ContextCompat.registerReceiver(..., ContextCompat.RECEIVER_NOT_EXPORTED)`, preserving the private-broadcast boundary without suppressing lint.
- Follow-up draft PR: [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), based on #52 source head `854590a...`; GitHub compare confirms 5 commits ahead / 0 behind, with no history rewrite.
- PR #57 exact source head: `162c6c3b1fc28e66e42f3628caee4e98f36643bd`. Fresh Android/Node/security/guardrail results have not yet been observed at the time of this audit update. Do not mark the fix verified until those checks complete.

The current follow-up changes only the receiver registration and documentation. The source fix is plausible from API contract and addresses the observed lint diagnostic, but its successful compile/lint and emulator behavior remain **PENDING exact-head CI**.


### Additional source-level lifecycle safeguard — 2026-12-28

A code review found an ordering hazard: `ScreenCaptureService.startMicrophoneForeground()` returns when a MediaProjection is already active, while `MainActivity.beginMicrophoneCapture()` could otherwise start AudioRecord after screen sharing had begun. In that order the foreground service might not hold the microphone FGS type even though Activity lifecycle logic intentionally allows capture to continue while screen sharing is active.

The follow-up now:
- Records whether the screen-share session was started with microphone capture requested and permission granted; the same request flag is passed to the service that chooses its foreground-service types.
- Uses `ScreenCapturePolicy.canStartMicrophoneDuringScreenShare` to reject a late microphone start when the microphone foreground-service type was not requested at session start.
- Requires the user to start Listen first, then start Share screen, for concurrent background-capable screen + microphone operation.
- Adds a pure policy regression test for this ordering rule.

This is a fail-closed safety correction, not full dynamic promotion of an already-running MediaProjection service. Permission revocation resets the remembered session admission flag. Exact-head Android CI and emulator verification remain pending; physical HONOR qualification remains NOT RUN.


## Repository write-scope incident — 2026-12-28

A GitHub contents-API update intended for `audit/engineering-companion-2026-12-28` unexpectedly created `android/app/src/main/java/com/bochishido/nexus/skydive/screen/ScreenCaptureService.kt` on the default `main` branch instead. The file was not present on `main` before the write. The mistake was detected immediately and the file was deleted from `main` in the follow-up commit.

- Accidental add commit: `5b48539e04904a34e47ac2734053bdf1ffd8132b`.
- Revert/delete commit: `8eeee652353fddd40f0501b4b426e6a703d7990b`.
- Verification: fetching the same path from `main` now returns 404; the Android app/source paths and audit documentation remain absent from `main`; the main README contains none of this audit's edits.
- Result: the file tree on `main` is restored for this path, but the add/delete pair remains in commit history. No force push or history rewrite was used.

This was an operational error. Future edits to files absent from the default branch must use a verified Git-tree/commit/ref workflow, not the contents update wrapper.