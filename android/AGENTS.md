# Android application engineering instructions

## Product and device target
- This is the native NEXUS Skydive Android application. Keep it Android-phone-first, free-first, local-first and usable without a PC, USB/ADB host, desktop relay or paid endpoint.
- Primary qualification device: HONOR ALI-AN00 / Android 15 / MagicOS 9 / ARM64. Hosted Android 15 API 35 x86_64 emulator results must be reported separately from physical HONOR results.
- Preserve package identity, app data, model files, approval state, Android Keystore boundaries and side-by-side debug suffix. Never recommend installation until exact-head tests, emulator suite, APK package/signature/checksum and provenance checks pass.
- Keep distribution ARM64 separate from emulator-only x86_64 builds. Never change package/version/signing identity just to make CI pass.

## Runtime and model boundaries
- The Android app owns local permissions, media capture, approvals, task checkpoints, cancellation, emergency stop and device-action execution. NEXUS Core plans and provider responses are proposals/data, not authority.
- Preserve the single-flight model runtime policy. Do not run conflicting chat, import, initialization, camera, audio, smoke-test or tool-return operations concurrently against a model session that is not thread-safe.
- The checked source uses LiteRT-LM Android 0.20.1 and a separate ONNX Nara SAR ASR runtime. Verify the exact Kotlin API, exact model bundle and target ARM64 runtime before assuming audio/video input support.
- Never treat model output as a registered Android tool call or user approval. Preserve the exact target/argument binding, expiry, approval invalidation, emergency stop and uncertain-outcome no-replay rules.
- Keep task execution independent from Activity lifecycle. Durable task checkpoints are separate from live media session state. WorkManager is for deferrable work, not an active microphone/camera session.

## Real-time audio/video
- One-off screenshots and camera stills remain useful for discrete questions; they are not a substitute for motion-aware video understanding.
- Real camera video analysis must use CameraX `ImageAnalysis` with bounded adaptive sampling and latest-frame backpressure (such as `STRATEGY_KEEP_ONLY_LATEST`), monotonic timestamps and guaranteed `ImageProxy.close()`. Never queue stale frames or retain camera-owned image buffers.
- Audio capture should use short timestamped PCM frames, partial ASR, VAD/end-of-turn handling, cancellation and immediate interruption. Do not call completed WAV chunk transcription "streaming ASR".
- Align audio segments, transcript updates and video frames on a validated timebase. Inspect `CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE`: camera timestamps share `elapsedRealtimeNanos()` only for `REALTIME`; for `UNKNOWN`, calibrate and verify an offset/drift mapping before fusion. Use a bounded session timeline rather than uploading unrelated screenshots.
- Begin with a measured low-rate video sample and bounded audio window; adapt frame rate/resolution based on model latency, RAM, thermal state, battery and dropped frames. Do not promise full-FPS model inference.
- Start any microphone/camera foreground service only from an Android state where while-in-use permission and foreground-service rules allow it, after explicit user action. Declare correct service types/permissions and show an ongoing notification with mic/camera status and pause/stop controls.
- Never auto-start capture after boot or silently resume microphone/camera after process death. Permission revocation, explicit Stop, service failure or low-resource policy must end capture safely.
- Raw media stays transient and local by default. No recording, persistence, cloud upload, public report or diagnostic artifact without distinct explicit consent and a disclosed destination.

## Build and test discipline
- Inspect `android/build.gradle.kts`, `android/app/build.gradle.kts`, manifest, dependency versions and model/runtime capabilities before changing APIs or dependencies.
- For relevant Android changes, run Gradle unit tests, lint, ARM64 debug assembly, APK identity/permission/signer/SHA checks, emulator assemble/install, and the relevant Android 15 UI Automator suites.
- Add JVM policy tests for deterministic bounds, cancellation, timestamp ordering and state transitions. Add emulator tests for permission denial, session notification, Activity recreation, process death and Stop. Use physical-device evidence for vendor-specific behavior.
- Measure partial transcript latency, first visual update, AV alignment, dropped/stale frames, queue depth, model cancellation, peak RAM, CPU/GPU, thermal and battery. No metric is a PASS without a recorded source SHA and test environment.
- Diagnostic/self-test reports must never include chat prompts, model output, raw audio/video, clipboard, contacts, notifications, location, credentials, private file data or unique device identifiers.

## Safety
- No hidden microphone/camera capture, silent always-listening, automatic paid fallback, unrestricted shell/file access, generic tap/type/swipe model executor, or action retry after uncertain side effects.
- Do not weaken approval expiry, target binding, allowlists, process-recovery safety, permission checks or emergency-stop semantics to satisfy a test.
- Do not edit user secrets, production signing material, deployed services, or repository settings. No merges, releases or destructive operations without approval.
