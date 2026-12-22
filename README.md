# NEXUS Skydive

**Product:** Android-first personal AI companion  
**Current checkpoint:** Alpha.33 · M1.5 device self-test and evidence qualification  
**Active branch:** `feature/m1-5-device-self-test`  
**Current PR:** [#27 — M1.5 in-app device self-test and diagnostic report](https://github.com/Bochishido/nexus-skydive-project/pull/27), stacked on [#26 — Android 15 emulator and evidence pipeline](https://github.com/Bochishido/nexus-skydive-project/pull/26)  
**Target:** HONOR ALI-AN00 · Android 15 · ARM64  
**Policy:** Android-only, free-first; optional user-configured NEXUS Core for connected intelligence and optional local LiteRT-LM for offline inference; no automatic paid fallback.

NEXUS Skydive is a native Kotlin/Jetpack Compose Android application. Android owns device permissions, local task state, process lifecycle, the device-action gate, emergency stop and approved local execution. NEXUS Core can provide connected intelligence when the user configures a Worker endpoint, but a cloud plan is only a proposal and never becomes an executable phone task automatically.

The active implementation is on a stacked feature-branch chain. The default `main` branch remains at the Project Singularity archive-migration checkpoint; the Android implementation has not been merged to `main`. PRs remain drafts. This README describes the active M1.5 branch, not a released app.

## Implemented source capabilities

- **Android UI:** Nocturne Observatory Compose UI with Chat, Overview, Tasks, Activity and Settings routes, plus the Approvals/Safety flow.
- **Local chat and multimodal input:** LiteRT-LM Android 0.20.1, streamed text, cancellation, bounded history and explicitly selected image input.
- **Model management:** SAF import, bounded copies, SHA-256 verification, app-private storage, RAM admission guard and serialized CPU-first runtime initialization.
- **Audio:** user-started foreground microphone capture, bounded chunk handling, optional local Nara SAR Burmese/English ASR, and explicitly opted-in bounded Core/Whisper transcription. This is chunked recognition, not streaming partial ASR.
- **Speech output:** downloadable verified Nara TTS voice packs, manual Speak/Stop and optional complete-reply auto-read. This is not low-latency streaming TTS.
- **Camera:** CameraX foreground preview and explicit one-shot still capture for local image analysis. Continuous video understanding and synchronized A/V are not implemented.
- **Native task engine:** bounded task graphs, durable app-private snapshots, policy-derived transitions, revision checks, registered tool allowlist, short-lived one-shot approval, emergency stop, process restart reconciliation and no automatic replay of uncertain actions.
- **M1.5 device self-test:** versioned `nexus-device-self-test/v1` report, strict field validation, SHA-256 payload digest, 32 KiB cap, app-private persistence, visible report preview, Android Sharesheet and optional explicit GitHub report upload.
- **GitHub report upload:** user-supplied fine-grained token encrypted with Android Keystore AES-256-GCM; HTTPS-only client; fixed repository/path/branch; report validation; duplicate-content comparison. Upload is never automatic. This repository is public, so uploaded device reports are public.

## Milestone status

| Milestone | Source status | Qualification status |
|---|---|---|
| M1 action outcome policy | Implemented on stacked feature branch | Not independently release-qualified |
| M1.2 bounded native task graph | Implemented with JVM policy tests | Android end-to-end acceptance remains partial |
| M1.3 durable task store | Implemented as bounded app-private JSON snapshots | Not a Room/SQLite encrypted database; process/device qualification remains incomplete |
| M1.4 safe execution | One-shot task approval, ExecutionGate, registered tools and emergency stop are present | No generic taps/swipes/typing; live external app outcome verification and physical-device qualification remain incomplete |
| M1.5 self-test and report bridge | Report, preview/export and optional direct GitHub upload are present in source | Exact-head Android 15 requalification is in progress; physical HONOR and live user-authorized upload are not run |

See [the Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md) for per-gate evidence and PASS/FAIL/BLOCKED/NOT RUN labels. No completion percentage is awarded from code presence alone.

## Explicitly unfinished

1. A live interruptible voice session with partial ASR, VAD/turn detection, barge-in, echo handling and speech while tasks continue in the background. Tracked in [issue #28](https://github.com/Bochishido/nexus-skydive-project/issues/28).
2. A durable user-visible background task runtime independent of the Activity lifecycle. The current engine persists task metadata and fails closed on restart; it does not provide the requested live background session.
3. Physical HONOR ALI-AN00 / MagicOS 9 qualification: real model import/inference, memory/thermal/battery, microphone/speaker, CameraX, OEM background behavior and long-duration task survival. Tracked in [issue #29](https://github.com/Bochishido/nexus-skydive-project/issues/29).
4. Continuous camera/video analysis, local video-file decoding, synchronized audio/video and MediaProjection screen sharing.
5. Independent post-action verification for arbitrary app actions. Android accepting an app-launch request is not proof that the requested result occurred.
6. A production signing/release process and merged, protected default branch.

Gemini is a separate optional-provider proposal on draft PR #34. It is not part of the current M1.5 branch, and its branch is not reconciled with the latest M1.5 head. The earlier PR #33 remains open as a duplicate predecessor.

## Build and evidence

Pinned Android toolchain: JDK 17, AGP 9.3.2, Kotlin/Compose 2.4.21, Gradle 9.6.0, compile SDK 36, target SDK 35, minimum API 30. Normal distribution builds are ARM64-only; a separate CI property enables x86_64 for emulator qualification.

```bash
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon
```

A CI debug APK is a test artifact, not a production release or proof of HONOR compatibility. Always tie evidence to the exact source SHA. The latest status is recorded in the acceptance register and evidence ledger.

## Canonical records

- **Mandatory Android visual QA:** [docs/ANDROID_VISUAL_QA_WORKFLOW.md](docs/ANDROID_VISUAL_QA_WORKFLOW.md) — install, inspect every screen/control, capture and review screenshots, sanitize logs, file reproducible defects and verify fixes. Rollout: [issue #40](https://github.com/Bochishido/nexus-skydive-project/issues/40).

- [Canonical continuation handoff](NEXUS_START_HERE.md)
- [Android engineering guide](android/README.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Engineering evidence ledger](docs/ENGINEERING_EVIDENCE_LEDGER.md)
- [M1.5 Android self-test and evidence bridge](docs/M1_5_ANDROID_SELF_TEST_BRIDGE.md)
- [Android-only product scope](docs/ANDROID_ONLY_SCOPE.md)
- [Alpha.29 bounded offline ASR QA](docs/ALPHA29_BOUNDED_OFFLINE_ASR_QA.md)

**Release status:** development/qualification only. No production release or physical HONOR acceptance is claimed.
\n- **Mandatory Android visual QA workflow:** [docs/ANDROID_VISUAL_QA_WORKFLOW.md](docs/ANDROID_VISUAL_QA_WORKFLOW.md), with screenshot-verified defects tracked in [#41](https://github.com/Bochishido/nexus-skydive-project/issues/41) and [#43](https://github.com/Bochishido/nexus-skydive-project/issues/43).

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
