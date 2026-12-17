# NEXUS Skydive — Android application

**Development version:** 0.1.0-alpha.16  
**Package:** `com.bochishido.nexus.skydive`  
**Minimum Android:** API 30  
**Compile / target SDK:** 36 / 35  
**Device target:** HONOR ALI-AN00, Android 15  
**Runtime policy:** phone-only, local-first, no paid/cloud inference

## Implemented foundation

Alpha.16 fixes imports from Android document providers that omit `OpenableColumns.SIZE`. Such files now stream into app-private storage with the existing 6 GiB actual-byte ceiling, 256 MiB free-space reserve, SHA-256 calculation and atomic activation. Known declared sizes remain strictly verified. Unknown totals display copied bytes rather than a fabricated percentage. The added JVM tests cover unknown-size success, undersized input and storage-headroom failure.

The app is a native Kotlin/Jetpack Compose Android application. The existing NEXUS Core and Skydive Node/desktop source is preserved in the repository but is not required as a PC companion or runtime dependency.

The current Android source contains:
- SAF file selection for a user-supplied `.litertlm` model.
- Bounded model copying into private application storage.
- Model name/extension and size checks, storage headroom validation, byte-count and SHA-256 verification, content-addressed files, and atomic active-model metadata.
- A distinct model-imported / integrity-verified / engine-ready state.
- LiteRT-LM Android 0.20.1 Engine and Conversation adapter using `sendMessageAsync()`.
- A CPU-first single-thread native runtime owner with serialized init, streaming, cancellation, Conversation replacement and close.
- Native cancellation through `Conversation.cancelProcess()`; a cancelled Conversation is disposed and not reused.
- Bounded model-authored text extraction and a UI text-stream smoke-test control.
- ViewModel retention of the native runtime across Activity configuration changes.
- Android-reported available RAM and allocatable storage diagnostics, low-memory guard and OOM reporting.
- No `INTERNET` permission in the current implementation. No cloud client or automatic network fallback is implemented; the requested cloud-first product architecture is not yet delivered.
- Android backup and device-transfer exclusions for app-private files.

## Current proof boundary

Alpha.15 has passed automated Android CI on source checkpoint `81d3fac63572116330298ddd35498524ec33a433`: **42/42 unit tests passed**, zero failures/errors/skips; lint reported four findings; the debug APK identity, no-INTERNET permission check, v2 signature and SHA-256 checks passed.

The source has a further native shutdown/cancellation race fix at `87c3e3b7419547bc90e98ea645bd058ae72c90e5`. Its Android CI rerun is required before treating the APK artifact as the final artifact for that source checkpoint.

**Real-model inference is not yet demonstrated.** No real compatible `.litertlm` file has been imported and run on Android in this QA cycle. Successful compilation and Engine initialization do not prove that the model has answered a prompt. Model compatibility, streamed model output, cancellation/recovery and performance must be verified on a running Android device.

Gemma 3n E2B int4 remains a candidate only. Its model weights are gated, separately downloaded and governed by Google's Gemma terms. They are not bundled in the APK or committed to GitHub. The user must review and accept model terms and provide/download an actually compatible model before real inference can be tested.

## Not implemented / not accepted

- CameraX live camera capture or image analysis.
- AudioRecord microphone capture, VAD or offline speech recognition.
- Local video-file decoding, frame sampling or audio-track processing.
- Timestamped A/V event fusion or live multimodal reasoning.
- Physical HONOR ALI-AN00 qualification, device performance benchmarks, or completed Android app screenshot/log inspection.
- Production signing or Play Store release.

Do not market this build as a completed live multimodal assistant.

## Build

Pinned toolchain: JDK 17, AGP 9.4.1, Gradle 9.6.0, compile SDK 36, target SDK 35, minimum API 30, Compose BOM 2026.06.01, LiteRT-LM Android 0.20.1.

```bash
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon
```

GitHub Actions runs Android unit tests, lint and APK assembly, then checks package/version identity, absence of `INTERNET`, APK signature and SHA-256. Artifacts are uploaded for 30 days. The APK is debug-signed, not production-signed.

## Manual device acceptance procedure

1. Install the debug APK produced from the final successful Android workflow on Android 15.
2. Obtain an actual compatible LiteRT-LM `.litertlm` model from an official source and personally review/accept its model-specific terms.
3. Import the model with the in-app picker and wait for the byte-count/SHA-256 verification to complete.
4. Initialize LiteRT-LM. Treat parser/engine initialization as a compatibility check, not proof of generation.
5. Run the text smoke test. A clean response requires normally completed model-authored output; an empty stream, exception, cancellation or truncated response is not a complete inference pass.
6. Cancel a longer request, then send another prompt to validate native cancellation and fresh Conversation recovery.
7. Rotate the Activity and repeat to validate ViewModel retention.
8. Capture sanitized Logcat and screenshots. Repeat on HONOR ALI-AN00 and measure load time, response latency, peak memory, thermal state and battery impact.

Cloud Android 15 device QA has been attempted. The emulator session could start, but the APK upload host was not resolvable through DNS, so the app was not installed in that attempt. Physical HONOR testing remains pending.

## Related records

- [Free-first multimodal architecture](../docs/ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md)
- [Android-only acceptance register](../docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Alpha.15 local inference hardening QA](../qa/android/ALPHA15_LOCAL_INFERENCE_HARDENING_2026-12-16.md)
