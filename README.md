# NEXUS Skydive

**Product:** Android-first personal AI companion  
**Current checkpoint:** Alpha.33 · M1.5 CI + Android 15 emulator qualification PASS on e88625ce; physical HONOR and live voice/provider qualification remain open  
**Current follow-up PR:** [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57) on `audit/engineering-companion-2026-12-28`, based on `feature/live-camera-local-model-inspection`  
**Current screen-share work:** [PR #52](https://github.com/Bochishido/nexus-skydive-project/pull/52), stacked on the live-AV workstream. PR #52 metadata was corrected on 2026-12-28; the receiver lint fix and audit are in draft follow-up [PR #57](https://github.com/Bochishido/nexus-skydive-project/pull/57).  
**Target:** HONOR ALI-AN00 · Android 15 · ARM64  
**Policy:** Android-only, free-first; optional user-configured NEXUS Core for connected intelligence and optional local LiteRT-LM for offline inference; no automatic paid fallback.

NEXUS Skydive is a native Kotlin/Jetpack Compose Android application. Android owns device permissions, local task state, process lifecycle, the device-action gate, emergency stop and approved local execution. NEXUS Core can provide connected intelligence when the user configures a Worker endpoint, but a cloud plan is only a proposal and never becomes an executable phone task automatically.

The active implementation is on a stacked feature-branch chain. PR #57 is open/draft at source e88625ce90e084f503a84ac31855a47e2cfccbf1 (47 ahead / 0 behind its base); the Android implementation has not been merged to `main`. Exact-head Android build, 331 JVM tests, lint, 12/12 Android 15 emulator tests, Node CI, security and guardrails passed. This remains a debug/test candidate, not a released or physically device-qualified app.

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
