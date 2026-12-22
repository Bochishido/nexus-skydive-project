# Android application engineering instructions

## Target and product boundaries
- Android-phone-first, local-first, free-first. Primary device: HONOR ALI-AN00 / Android 15 / MagicOS 9 / ARM64; emulator tests are separate evidence.
- Preserve current package IDs, version identity, debug side-by-side install suffix, Android Keystore boundaries, user data, model files and approval state.
- Do not request installation until exact-head CI, emulator tests, APK identity/signature/checksum and provenance checks pass.
- Keep NEXUS Core orchestration separate from Android local authority. Core/provider responses are proposals, never permission to invoke a device action.

## Capture and session lifecycle
- One-off still images remain separate from continuous video analysis.
- Continuous camera analysis uses CameraX ImageAnalysis, adaptive bounded sampling, KEEP_ONLY_LATEST, explicit frame ownership and guaranteed ImageProxy closure.
- Copy YUV plane buffers only after dimension/byte limits pass. Preserve rowStride/pixelStride. Wipe dropped/replaced/consumed buffers and ensure every consumer closes its owned LiveVideoFrame.
- Camera sensor timestamps are not automatically interchangeable with elapsedRealtimeNanos. Read and validate the actual timestamp source before audio/video fusion.
- Microphone frames are ephemeral; keep short frame sizes, explicit drop accounting and robust cancellation. Do not describe completed WAV chunk inference as streaming recognition.
- Nara SAR is optional, not a required live-session dependency. Do not download, initialize, retain or start Nara just to make video or generic audio capture work. Burmese recognition is an optional language-coverage test.
- Any background mic/camera capture must be started from an allowed visible state, with runtime permission, correct foreground-service type/permissions, ongoing notification and explicit Stop. Do not start on boot or silently recover capture after process death.
- Keep the task scheduler alive independently only where Android policy permits. A task can continue in the background without retaining media capture.

## Model runtime
- Current source uses LiteRT-LM Android 0.20.1 for local image/audio-file inputs and one serialized Conversation. Verify the exact API and model input signature before assuming live-stream media input.
- Keep all native operations serialized. Stop/interrupt must cancel or retire stale inference and must not wait behind a backlog of frames.
- Use a pluggable, optional audio understanding provider. It may be on-device speech recognition, an audio-native multimodal model, or another reviewed local adapter. No paid/cloud fallback without explicit user choice.

## Quality gates
- Unit-test resolution bounds, sampling, malformed planes, timestamp rejection, replacement/wipe behavior, close races and frame ownership.
- Run Gradle testDebugUnitTest, lintDebug, assembleDebug, APK identity/ABI/permission/signature/SHA checks, Android 15 API 35 emulator instrumentation and physical HONOR checks separately.
- Track per-device frame sampling/drop counts, audio capture loss, first partial transcript latency, visual update latency, AV clock alignment, inference cancellation, RAM/thermal/battery and offline mode.
- Raw media, transcript text, prompts, model output, private files, clipboard, contacts, notifications, location and unique device IDs never enter diagnostic reports by default.
