# NEXUS Skydive — Android-only acceptance register

**Register version:** 1.0  
**Date:** 2026-12-16  
**Target:** HONOR ALI-AN00 / Android 15  
**Scope:** Native phone-only app; no PC connectivity or desktop dependency  
**Starting earned score:** **0 / 100**

This register replaces the old cross-platform register for future Android release decisions. It does not overwrite the historical alpha.12 score, test records, or release package.

## Scoring rules

Points require implementation, Android-specific tests, runtime evidence, and documentation. Unit tests alone do not prove system permission behavior. A Gradle build alone does not prove device control works. Emulator results and physical HONOR-device results must be reported separately. If acceptance depends on a missing device, API key, or unavailable environment, mark it blocked/inconclusive and award no points.

| ID | Weight | Acceptance area | Current state | Earned |
|---|---:|---|---|---:|
| A1 | 10 | Native Android project, app shell, navigation, stable package identity, pinned build and repeatable debug APK artifact | Gradle tests, lint, APK build, identity, v2 signature and SHA-256 pass in Actions; emulator install, launch and visual navigation remain pending | 0 |
| A2 | 15 | Accessibility permission onboarding, actual enabled/connected detection, lifecycle/process restart handling, fail-closed service state | Gate logic and observer unit tests are included in the passing build; real Android permission/service lifecycle and process restart acceptance remain pending | 0 |
| A3 | 15 | Bounded UI-tree observation, API 30+ screenshot capture where permitted, sensitive-field redaction, observation freshness and target binding | Not implemented/verified | 0 |
| A4 | 20 | Exact-action approvals, policy/scope validation, cancellation, emergency stop/user takeover, and no automatic replay of uncertain actions | Not implemented/verified | 0 |
| A5 | 15 | Android-native task journal/checkpoints/idempotency, crash recovery, Android Keystore-backed identity and secret handling | Not implemented/verified | 0 |
| A6 | 10 | Free-only, on-device multimodal AI: real speech/audio understanding, live audio events, video-frame understanding, fused timestamped A/V context, streamed responses, model licensing/download lifecycle and measured resource use | Not implemented/verified; model/runtime selection is documented as a candidate only. No audio/video inference is implemented or scored in the APK | 0 |
| A7 | 5 | Battery, thermal, memory, foreground/background restrictions, lifecycle, and long-run stability | Not implemented/verified | 0 |
| A8 | 10 | Android unit/instrumentation coverage, API 35/36 emulator testing, physical HONOR Android 15 acceptance, install/startup/workflow screenshots, signed APK and SHA-256 release evidence | Not implemented/verified | 0 |
|  | **100** | **Total** |  | **0** |

## Additional multimodal acceptance gates

- Audio and video file analysis must run locally and correctly on supported formats.
- Live microphone and camera sessions must be explicit, visibly indicated, stoppable, and denied safely when runtime permissions are absent.
- Partial speech transcripts, audio events, sampled visual observations and assistant token updates must be timestamped and delivered without stale-frame queue growth.
- Audio/video fusion must preserve timestamp ordering and must not retain raw media after the session unless the user explicitly saves it.
- The selected model's license, access gate, exact download size, checksum, storage requirements and update/removal behavior must be documented.
- The local-only mode must perform no media uploads and must function with networking disabled after the model is installed.
- Thermal, memory, battery, frame-sampling and response-latency tests must be run on HONOR ALI-AN00; no generic benchmark substitutes for this.
- Unsupported hardware/model combinations must fall back to explicitly described local capabilities, never to a paid provider.

## Release hard gates

Even at 100 points, release is blocked unless all hard gates pass:
- APK installs and starts on Android 15.
- Accessibility permission is visibly user-enabled and accurately reported.
- No device action occurs without a current approved session and exact-action approval.
- Emergency stop disarms the session and blocks subsequent actions.
- Sensitive UI values and screenshots are not silently stored or transmitted.
- Local task state recovers without unauthorized replay after process death.
- Android Keystore integration is verified.
- Debug/release APK signature, package identity, version, and SHA-256 are recorded.
- Physical HONOR ALI-AN00 validation is complete before claiming target-device compatibility.

## Excluded from the Android score

Linux/X11 desktop control, PC connectivity, desktop Playwright, host-side proxy/namespace acceptance, and PC-based visual testing are optional historical components and receive no credit in this register.

## Evidence updates

For every accepted area, record: commit SHA, workflow run, command/device/API level, test counts, screenshots/log paths, signature/checksum where relevant, failure cases, and remaining limitations.
