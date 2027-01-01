# Android Screen Sharing + Live Voice Requirements

Status: accepted product direction; implementation and device qualification are not yet complete.
Target: NEXUS Skydive Android, package `com.bochishido.nexus.skydive`, Android 15 / HONOR ALI-AN00.

## Product priority

The primary visual input is **live Android screen sharing**. The physical CameraX camera remains a secondary visual input for looking at the outside world. The product must not describe a CameraX preview or a one-off screenshot as screen sharing.

The primary interaction is a user-started, ongoing multimodal session:

1. The user taps **Share screen** in Skydive.
2. Android's system capture sheet asks the user to approve the screen or app-window capture session.
3. Skydive captures a bounded, downscaled stream of screen frames while the user moves to other apps.
4. The user can speak naturally through the phone microphone during the same session.
5. Skydive associates screen frames, audio segments, timestamps, and conversation context so the model can reason about what is happening over time.
6. Skydive can answer by text and, when a verified offline voice pack is installed, local speech synthesis.
7. A persistent status and an always-available Stop action make capture state obvious. Stopping or Android revoking projection ends capture and releases resources immediately.

## Required input modes

### A. Screen video (primary)

- Implement with Android `MediaProjection`, not CameraX.
- Support Android's full-device and app-window capture choices where the OS offers them.
- Use a foreground service with the `mediaProjection` foreground-service type and required manifest permissions.
- Request fresh user consent for every new projection session. A projection token is single-use for creating a virtual display; never cache/reuse a prior token to restart capture.
- Register `MediaProjection.Callback.onStop`; handle user revocation, app-window closure, lock/screen transitions, orientation/size changes, and service shutdown.
- Use a bounded frame pipeline: latest-frame-wins or another explicitly bounded policy, adaptive sampling/downscaling, strict maximum dimensions/bytes, and short-lived in-memory buffers.
- No continuous video recording or persistent frame history by default. Frames are supplied to inference only under an explicit, visible live-session policy.
- Do not silently capture secure/DRM-protected content; honor Android's blacked-out or unavailable capture output.
- Do not claim that all screen content is readable. Banking, DRM, secure windows, overlays, and app-specific protections can limit capture.

### B. Live voice (primary companion input)

- Use the phone microphone as the default live voice source.
- Allow microphone capture and screen projection to run concurrently in one clearly visible user-started session.
- Request `RECORD_AUDIO` while the activity is visible. If microphone capture must continue after the user leaves Skydive, use a correctly declared microphone foreground-service type and satisfy Android's while-in-use permission rules.
- Bound PCM duration, queue depth, sample rate, and memory. Drop stale chunks rather than allowing unbounded latency or memory growth.
- Local ASR is the default privacy-preserving route when the required model is installed and device memory admission succeeds. Cloud transcription remains a separately configured and explicitly consented option; never silently fall back to cloud.
- Distinguish live microphone input from audio playing inside other apps. Capturing other apps' playback is a separate optional feature, subject to Android AudioPlaybackCapture restrictions and the source app's capture policy. It must not be implied by microphone permission or screen sharing permission.

### C. Physical camera (secondary)

- Keep the existing CameraX front/back camera path as a separate, explicitly user-started source.
- Share a common bounded visual-frame contract with screen capture where practical, but retain source identity (screen vs front camera vs back camera), timestamps, rotation, and dimensions.
- Do not require camera permission to use screen sharing.

## Multimodal understanding contract

The product must progress beyond one-frame-at-a-time demonstrations.

- Maintain a bounded rolling context of timestamped visual samples and audio segments/transcripts for one active session.
- Associate each sample with monotonic capture time and source metadata.
- Support temporal questions such as "what changed?", "what happened after I tapped that?", and "explain what I'm looking at while I speak."
- Use adaptive sampling and resolution to respect the HONOR device's thermal, memory, and inference limits.
- If the local model cannot process live video/audio natively, Skydive may use a bounded on-device frame sampler plus local ASR and temporal prompt assembly as an interim bridge. It must label that accurately and must not claim native continuous AV inference until the runtime/model actually supports it.
- Do not run concurrent inference requests without explicit scheduling/backpressure. Keep only bounded pending input and cancel stale work.
- Keep capture, transcription, inference, and speech-output states distinct in the UI.

## Privacy and safety

- Show persistent, truthful screen-share and microphone indicators while active.
- Provide a prominent Stop button in Skydive and stop automatically on projection revocation.
- Ask for Android's consent on every screen-capture session. Never bypass or obscure the system consent flow.
- Never upload screen frames or microphone audio by default. Any cloud route requires explicit opt-in, clear destination/status, bounded payloads, and a way to disable it.
- Do not store raw screen frames or microphone audio by default. Wipe transient buffers after use, cancellation, error, or stop.
- Treat on-screen content and speech as untrusted input. Content seen in another app must not grant tools, permissions, or actions. Existing approval and emergency-stop gates remain mandatory.
- Exclude screen contents, transcripts, audio, and media from diagnostics and GitHub self-test reports.

## Android implementation gates

1. Add the MediaProjection capture service and manifest permissions/types.
2. Add an activity-owned consent flow and one-use projection-token handoff to the service.
3. Add a bounded screen-frame producer and encoder with deterministic unit tests.
4. Add a unified session coordinator for screen frames + microphone chunks + cancellation/backpressure.
5. Add UI controls: Share screen, Stop sharing, microphone state, source indicator, model readiness, and live-session status.
6. Add Android instrumentation for consent denial, grant, projection revocation, service cleanup, screen rotation/resizing, app-window stop, simultaneous mic + screen session, and emergency stop.
7. Run Android 15 emulator tests and inspect screenshots/logs.
8. Qualify on the actual HONOR ALI-AN00 / Android 15 / MagicOS 9 for stability, memory, heat, latency, screen-share behavior, mic concurrency, and stop/revoke handling.

## Acceptance criteria

- Screen sharing works while the user is outside Skydive, subject to Android's system-selected capture scope.
- Microphone voice input works concurrently and is correctly timestamped with visual samples.
- Stop/revoke releases the projection, virtual display, image reader/surface, executors, audio recorder, buffers, and foreground service.
- Repeated sessions require fresh consent and do not reuse a MediaProjection token.
- Frame/audio queues remain bounded under slow inference and model stalls.
- No camera permission is required for screen sharing.
- No network transmission occurs unless the user separately enabled a clearly identified cloud feature.
- Emulator tests pass, followed by physical HONOR qualification.

## Platform references

- Android MediaProjection guide: https://developer.android.com/media/grow/media-projection
- Android foreground-service types: https://developer.android.com/develop/background-work/services/fgs/service-types
- Android capture of video and audio playback: https://developer.android.com/media/platform/av-capture
- Android 14 MediaProjection behavior changes: https://developer.android.com/about/versions/14/behavior-changes-14



## 2026-12-28 implementation snapshot (supersedes the generic "not yet implemented" summary above)

The inspected PR #52 source now contains a **partial MediaProjection implementation**. This snapshot distinguishes source presence from acceptance; it does not claim exact-head CI or device qualification.

| Requirement | Source observation | Acceptance state |
|---|---|---|
| Fresh Android consent | Activity Result launches Android's MediaProjection system consent flow; token is passed to the service | Source present; grant/deny/repeat-session instrumentation required |
| Foreground projection service | `ScreenCaptureService` declares mediaProjection and optional microphone service types; visible ongoing notification has Stop action | Source present; Android 15 lifecycle qualification required |
| Bounded screen sampling | ImageReader uses acquireLatestImage; dimensions capped at 1600 px; sample interval at least 500 ms; JPEG cap 2 MiB | Policy/unit tests present; real-device memory/cadence not measured |
| Frame handoff | Capacity-one channel, latest-frame semantics, transient ScreenFrame and wipe on replacement/clear | Source present; stress/cancellation instrumentation required |
| Local screen analysis | Latest frame is sent to LiteRT-LM only after explicit Analyze action and runtime readiness checks | One-frame analysis source present; no automatic continuous inference |
| Concurrent microphone | Activity capture can be paired with microphone foreground-service type while screen projection runs | Source present; simultaneous mic/screen and background transitions need Android 15 instrumentation and HONOR tests |
| Timestamped audiovisual context | Screen frame has elapsed-realtime timestamp; microphone chunk flow is not yet unified through a verified common timeline | NOT IMPLEMENTED |
| Incremental voice | Current ASR consumes completed chunks | NOT IMPLEMENTED: partial ASR, VAD, barge-in and echo handling |
| Physical HONOR | No handset evidence attached to this source snapshot | NOT RUN |

The current implementation is a safe capture-and-explicit-analysis foundation, not yet the final live audiovisual companion. Keep the original acceptance criteria above as the target. The current architecture/risk overlay is [ENGINEERING_COMPANION_AUDIT_2026-12-28.md](ENGINEERING_COMPANION_AUDIT_2026-12-28.md).


### Session start ordering limitation

In the current source snapshot, start **Listen** before **Share screen** when both inputs are required. The microphone foreground-service type is established when the screen-share service starts. If screen sharing is already active without that type, the app now rejects a late microphone start and explains the required restart order rather than attempting background microphone capture without the correct service type. Dynamic promotion of an existing projection service is not yet implemented.


## 2027-01-01 — source and exact-head qualification overlay

The current PR #57 source contains the MediaProjection screen-capture foundation: fresh Android consent handoff, ScreenCaptureService, bounded JPEG sampling, latest-frame delivery, explicit Analyze action and Stop/revocation cleanup. Exact-head PR #57 build/JVM/lint/ARM64 and the 12-test Android 15 instrumentation suite passed on e88625ce90e084f503a84ac31855a47e2cfccbf1.

**Test boundary:** the passing suite includes the existing CameraX live-video frame/model bridge and YUV/JPEG encoder test. It does not include a dedicated MediaProjection consent/grant/deny/revoke/repeat-session test, nor a simultaneous MediaProjection + microphone foreground-service test. Therefore the 12/12 result is M1.5/general emulator evidence, not screen-share acceptance.

- MediaProjection source: IMPLEMENTED; direct screen-share runtime acceptance: PARTIAL / NOT RUN in this exact-head suite.
- Microphone source: user-started PCM capture; current ASR consumes completed chunks, not streaming partial results.
- Concurrent screen + microphone background operation: source requires Listen-before-Share ordering; dedicated instrumentation and physical HONOR validation NOT RUN.
- Shared monotonic AV timeline, partial ASR/VAD, turn detection, barge-in and echo handling: NOT IMPLEMENTED.
- Real model/provider round-trip and model analysis over the shared screen: NOT RUN.
- Physical HONOR ALI-AN00 / Android 15 / MagicOS 9: NOT RUN.

Do not interpret the 12/12 instrumentation pass as a screen-share pass. Keep consent, permission, lifecycle, buffer-cleanup and no-silent-upload requirements unchanged.
