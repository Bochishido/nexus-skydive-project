# NEXUS Skydive

**Product:** private, personal Android AI companion  
**Primary device:** HONOR X50 / ALI-AN00 · Android 15 · MagicOS 9 · ARM64  
**Distribution:** private personal-use APK sideload; Google Play distribution is not planned for the current scope  
**Architecture:** local-first hybrid; online intelligence is explicit and configured, local inference supports private/offline work, and there is no automatic paid fallback  
**Active M1.5 follow-up:** [PR #57](https://github.com/Bochishido/nexus-skydive-project/pull/57), open/draft/unmerged; branch `audit/engineering-companion-2026-12-28`; current head `e0a18f5487dd8744628c0642a4b126b29850aa7b`  
**Latest verified code/test checkpoint:** `d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e` — 331/331 JVM tests and 12/12 Android 15 emulator tests passed. PR #57's later docs head `e0a18f5` passed Android, Node/Core, Security and repository-guardrail workflows. Physical HONOR qualification remains NOT RUN.

NEXUS Skydive is a native Kotlin/Jetpack Compose Android application. Android owns device permissions, local task state, process lifecycle, the device-action gate, emergency stop and approved local execution. NEXUS Core can provide connected intelligence when the user configures a Worker endpoint, but a cloud plan is only a proposal and never becomes an executable phone task automatically.

The active implementation is maintained on stacked pull-request branches. The PR #57 code checkpoint is tested, but the Android implementation is not merged to `main`. The six commits from the verified code checkpoint to the current PR #57 head are documentation-only; they do not change production Android source or build scripts. Exact current branch and CI state must still be checked from GitHub before acting.

## Quick navigation

- **New to the project:** this README, then the [documentation guide](docs/README.md).
- **Contribute or open work:** [contribution and GitHub workflow guide](CONTRIBUTING.md).
- **See priorities and PR dependencies:** [project command center and milestones](docs/PROJECT_COMMAND_CENTER_2027-01-02.md).
- **Resume ongoing work:** [canonical continuation handoff](NEXUS_START_HERE.md).
- **Change repository-wide behavior:** [agent/contributor rules](AGENTS.md).
- **Change the Android app:** [Android engineering guide](android/README.md) and [Android-specific rules](android/AGENTS.md).
- **Understand the directory boundaries:** [repository layout and maintenance](docs/REPOSITORY_LAYOUT.md).
- **Check what is accepted:** [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md) and [engineering evidence ledger](docs/ENGINEERING_EVIDENCE_LEDGER.md).

## Active draft workstreams — 2027-01-02

These are separate review branches. They are open, draft and unmerged; source presence or a previous branch's passing tests does not qualify a newer head.

| Workstream | Current draft | What it covers | Boundary |
|---|---|---|---|
| Screen capture and observation lifecycle | [PR #67](https://github.com/Bochishido/nexus-skydive-project/pull/67) → [PR #68](https://github.com/Bochishido/nexus-skydive-project/pull/68) | MediaProjection session/reader isolation, microphone-stop handshake and fresh screen observations | Exact-head validation and physical-device behavior remain separate gates |
| Approval-bound Android action | [PR #64](https://github.com/Bochishido/nexus-skydive-project/pull/64) | One narrowly scoped semantic Accessibility click with exact target/observation binding and one-shot approval | Not a general cross-app executor; remains a draft |
| Local persistent memory | [PR #69](https://github.com/Bochishido/nexus-skydive-project/pull/69) and [PR #70](https://github.com/Bochishido/nexus-skydive-project/pull/70) | Two separate SQLite-based memory proposals, with different protection and lifecycle designs | Reconcile the two approaches before selecting an integration path |
| Task-evaluation protocol | [PR #71](https://github.com/Bochishido/nexus-skydive-project/pull/71) | An 18-case state-based Android task catalog and evaluation protocol | A test plan, not evidence that all scenarios have run |

PR #57 remains the shared base for several of these branches. Do not rebase, retarget, merge or delete branch history as part of routine cleanup.

## Implemented source capabilities

- **Android UI:** Nocturne Observatory Compose UI with Chat, Overview, Tasks, Activity and Settings routes, plus the Approvals/Safety flow.
- **Local chat and multimodal input:** LiteRT-LM Android 0.20.1, streamed text, cancellation, bounded history and explicitly selected image input.
- **Model management:** SAF import, bounded copies, SHA-256 verification, app-private storage, RAM admission guard and serialized CPU-first runtime initialization.
- **Audio:** user-started foreground microphone capture, bounded chunk handling, optional local Nara SAR Burmese/English ASR, and explicitly opted-in bounded Core/Whisper transcription. This is chunked recognition, not streaming partial ASR.
- **Speech output:** downloadable verified Nara TTS voice packs, manual Speak/Stop and optional complete-reply auto-read. This is not low-latency streaming TTS.
- **Camera:** CameraX foreground preview and bounded frame analysis remain a separate physical-camera path.
- **Screen sharing:** MediaProjection foreground service, fresh Android consent, bounded downscaled JPEG sampling and latest-frame transport are present in the inspected PR #52 source. The user explicitly taps Analyze latest frame for local inference; this is not continuous model reasoning.
- **Live voice:** user-started microphone capture can coexist with screen sharing when Listen is started before Share screen, so the microphone foreground-service type is active from session start. A late microphone start is rejected safely; recognition remains completed-chunk ASR, not partial streaming or synchronized AV fusion.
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
| M1.5 self-test and report bridge | Report, preview/export and optional direct GitHub upload are present in source | Exact-head CI + Android 15 emulator qualification PASS; physical HONOR and live user-authorized upload remain NOT RUN |

See [the Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md) for per-gate evidence and PASS/FAIL/BLOCKED/NOT RUN labels. No completion percentage is awarded from code presence alone.

## Explicitly unfinished

1. A live interruptible voice session with partial ASR, VAD/turn detection, barge-in, echo handling and speech while tasks continue in the background. Tracked in [issue #28](https://github.com/Bochishido/nexus-skydive-project/issues/28).
2. A durable user-visible background task runtime independent of the Activity lifecycle. The current engine persists task metadata and fails closed on restart; it does not provide the requested live background session.
3. Physical HONOR ALI-AN00 / MagicOS 9 qualification: real model import/inference, memory/thermal/battery, microphone/speaker, CameraX, OEM background behavior and long-duration task survival. Tracked in [issue #29](https://github.com/Bochishido/nexus-skydive-project/issues/29).
4. Continuous model reasoning over screen/video, local video-file decoding, timestamp-aligned audio/video fusion and partial live ASR. MediaProjection capture source exists in PR #52 but still requires exact-head emulator and physical HONOR qualification.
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

- [Documentation guide](docs/README.md)
- [Repository layout and maintenance](docs/REPOSITORY_LAYOUT.md)

- [Engineering Companion audit — 28 Dec 2026](docs/ENGINEERING_COMPANION_AUDIT_2026-12-28.md)
- [Karen hybrid implementation plan](docs/voice-access-intelligence/KAREN_HYBRID_IMPLEMENTATION_PLAN_2027-01-01.md)
- [Screen sharing + live voice requirements](docs/ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md)
- [Canonical continuation handoff](NEXUS_START_HERE.md)
- [Android engineering guide](android/README.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Engineering evidence ledger](docs/ENGINEERING_EVIDENCE_LEDGER.md)
- [M1.5 Android self-test and evidence bridge](docs/M1_5_ANDROID_SELF_TEST_BRIDGE.md)
- [Android-only product scope](docs/ANDROID_ONLY_SCOPE.md)
- [Alpha.29 bounded offline ASR QA](docs/ALPHA29_BOUNDED_OFFLINE_ASR_QA.md)

**Release status:** development/qualification only. No production release or physical HONOR acceptance is claimed.
