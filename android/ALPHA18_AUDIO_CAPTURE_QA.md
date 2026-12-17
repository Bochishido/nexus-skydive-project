# NEXUS Skydive Alpha.18 — foreground microphone capture QA

**Target:** Android 15 / HONOR ALI-AN00 / ARM64  
**Version:** `0.1.0-alpha.18` (versionCode 18)  
**Branch:** `feature/alpha18-foreground-audio-capture`  
**Base:** Alpha.17 `75ebd3a09b8f086aa37ac4a82c9195c9295f2716`

## Implemented in source

- Adds `RECORD_AUDIO`; Android runtime permission is requested only after the user presses **Start microphone**.
- Rechecks permission in the capture source immediately before opening AudioRecord.
- Captures mono 16 kHz PCM16 in nominal 100 ms frames.
- Emits transient in-memory frames with sequence numbers and frame-start timestamps derived from Android monotonic elapsed-realtime time. Timestamp is an estimate from read completion and sample count, not a hardware audio-clock timestamp.
- Bounds the AudioRecord buffer allocation to at most 1 MiB.
- Displays the capture state, frame count and normalized RMS level on Dashboard.
- Offers an explicit Stop control and cancels capture when the Activity leaves the foreground or is destroyed.
- Does not write audio files, upload media, call cloud inference, transcribe, classify or claim audio understanding.

## Automated verification

Alpha.18 CI must complete on the exact branch head before this slice is marked CI-verified. The Android workflow runs unit tests, lint, debug APK assembly, package/version/permission checks, APK signature verification and SHA-256 generation.

New JVM policy tests cover permission admission, duplicate-start rejection, PCM format, buffer allocation limits and timestamp bounds. They do not prove that a device microphone functions.

## Not implemented or accepted

- Streaming ASR, VAD, partial transcription or sound-event classification.
- CameraX capture, local video decoding or synchronized A/V fusion.
- Sending audio into LiteRT-LM or to NEXUS Core.
- AudioRecord hardware qualification on an emulator or HONOR ALI-AN00.
- Physical permission UX, OEM restrictions, background stop, battery/thermal behavior or long-duration capture.
- Physical-device or emulator acceptance points.

The Android-only acceptance register remains evidence-gated. Source changes and a green CI run do not prove microphone operation on the target handset.

## Manual target-device check

1. Install Alpha.18 on Android 15.
2. Open Dashboard and confirm the microphone is Off.
3. Press Start and deny permission. Confirm capture does not begin.
4. Press Start again and grant permission. Confirm the active indicator, frame counter and RMS level update.
5. Press Stop and confirm the active indicator turns off.
6. Start capture again, switch away until the Activity stops, then return. Confirm capture did not continue in the background.
7. Review sanitized Logcat and monitor battery/thermal behavior. Do not record or share private audio.
