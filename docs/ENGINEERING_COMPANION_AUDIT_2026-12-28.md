# NEXUS Skydive engineering companion audit

**Audit date:** 2026-12-28 (Asia/Yangon)  
**Repository:** `Bochishido/nexus-skydive-project`  
**Inspected active workstream:** PR #52, branch `feature/live-camera-local-model-inspection`  
**Audit branch:** `audit/engineering-companion-2026-12-28`  
**Scope:** architecture, acceptance criteria, risk register, and exact-evidence rules. This document does not authorize merge or release.

## Executive finding

The default `main` branch is a historical archive-migration baseline, not the current Android application. Android work is maintained in stacked draft pull requests. The current inspected PR #52 branch contains native screen-sharing and microphone-session work, while its PR title/body still describe connecting CameraX frames to local multimodal inference. The changed-file list and source do not match that description. Correct the PR metadata before review; do not infer the implementation from its title.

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
| Concurrent screen + voice | Mic permission, microphone FGS eligibility, visible notification, screen and mic remain independently stoppable | Source orchestration present; concurrency/lifecycle instrumentation and HONOR qualification required |
| Audio/video temporal reasoning | Shared monotonic timeline, measured clock relationship, bounded rolling context, useful temporal answers | NOT IMPLEMENTED as a unified model/session contract |
| Incremental voice | Partial ASR/VAD/turn detection/barge-in/echo control and responsive speech | NOT IMPLEMENTED; current ASR is completed-chunk transcription |
| Background task continuity | Durable tasks independent of Activity; user-visible notifications; no replay after process death | Metadata/recovery exists; full durable background execution session NOT IMPLEMENTED |
| Safety | Fresh action-bound approval, expiry/replay prevention, emergency stop, takeover precedence, no model self-authorization | Source implementation present; exact-head emulator and physical acceptance remain required |
| Physical target | HONOR ALI-AN00, Android 15/MagicOS 9: install, real model, screen share, mic concurrency, RAM, latency, heat, battery, OEM lifecycle | NOT RUN |
| Security | Gitleaks, CodeQL, Dependency Review | Dependency Review BLOCKED while repository Dependency Graph is disabled |
| Visual QA | Every primary route and safety workflow screenshot inspected on exact APK; defects fixed and retested | Mandatory workflow exists; current exact-head coverage/inspection remains open |
| Release | Production signing, branch protections, all release hard gates and owner approval | NOT AUTHORIZED; no release claim |

## Highest-risk gaps

1. **Scope and metadata drift (high).** PR #52 is titled/described as a CameraX-to-model integration, but its changed files are principally MediaProjection screen sharing, screen-frame transport, screen-share requirements, and microphone foreground-service coordination. This creates review and acceptance ambiguity.
2. **No unified AV timeline (critical for the product goal).** Screen frames have a monotonic capture timestamp. The current microphone chunk/ASR flow does not yet expose a verified common timestamped segment contract or synchronized rolling context. A common clock must be demonstrated, not assumed.
3. **Manual frame analysis is not continuous understanding (high).** Screen frames are sampled and the latest frame is made available, but model analysis requires an explicit Analyze action. This is a safe first slice, not the final live assistant experience.
4. **Foreground-service/lifecycle qualification (high).** The service has projection revocation and resource cleanup paths, but grant/deny/revoke/resize, microphone concurrency, repeated sessions, process death, and HONOR MagicOS behavior need exact-head tests.
5. **Device inference and resource uncertainty (critical).** No source or emulator result proves the selected model runs acceptably on the target HONOR handset. RAM, latency, thermal throttling, battery, camera/screen capture overhead and model compatibility remain unknown.
6. **Task durability is not full background autonomy (high).** Persisted task metadata and no-replay recovery do not equal a durable task worker that continues independently of Activity lifecycle.
7. **Security dependency coverage (medium-high).** CodeQL/Gitleaks do not substitute for Dependency Review; Dependency Graph must be enabled and the scan rerun.
8. **Historical acceptance register drift (high).** The acceptance register contains older Alpha/M1.3 snapshots. The newest evidence-gated overlay must explicitly supersede old snapshots without deleting history.

## Safe improvement plan

### Immediate (documentation and review integrity)
- Correct PR #52 title/body to describe the actual MediaProjection + bounded screen-frame + microphone-session changes.
- Keep this audit as a dated overlay. Preserve historical acceptance records and link the overlay from the current handoff/README.
- Record explicit NOT IMPLEMENTED / NOT RUN boundaries for AV synchronization, partial streaming ASR, continuous inference, physical HONOR qualification, and Dependency Review.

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
