# NEXUS Skydive — Android application

**Development version:** 0.1.0-alpha.19  
**Package:** `com.bochishido.nexus.skydive`  
**Minimum Android:** API 30  
**Compile / target SDK:** 36 / 35  
**Device target:** HONOR ALI-AN00, Android 15  
**Runtime policy:** phone-only, cloud-first via user-configured Core Worker, optional local inference, no paid fallback

## Implemented foundation

Alpha.16 fixes imports from Android document providers that omit `OpenableColumns.SIZE`. Alpha.17 adds a configurable NEXUS Core Worker client: Such files now stream into app-private storage with the 3.0 GB actual-byte ceiling, 256 MiB free-space reserve, SHA-256 calculation and atomic activation. Known declared sizes remain strictly verified. Unknown totals display copied bytes rather than a fabricated percentage. The added JVM tests cover unknown-size success, undersized input and storage-headroom failure.

The client validates HTTPS Worker origins, rejects URL paths/userinfo/query strings and non-standard ports, blocks redirects, applies bounded request/response sizes and timeouts, and sends a bearer token only to the configured origin. Core URL and token are stored as an AES-GCM encrypted record using a non-exportable Android Keystore key. The Tasks view submits `/api/plan` and validates 3–6 structured steps. The app treats the returned plan as a proposal and rejects an unexpected `executed=true` response.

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
- Android-reported available RAM and allocatable storage diagnostics, low-memory guard and OOM reporting. Alpha.19 adds a 3.0 GB model-file ceiling and a 1 GiB available-RAM reserve check immediately before native Engine initialization; this is deliberately conservative and is not a model-fit guarantee.
- INTERNET permission is used for explicit Core HTTPS requests. RECORD_AUDIO is requested only after the user starts microphone capture; the Activity cancels capture when it leaves the foreground. Cleartext remains disabled.
- Android backup and device-transfer exclusions for app-private files.

## Current proof boundary

Alpha.17 Android and Core Node CI passed on commit `75ebd3a09b8f086aa37ac4a82c9195c9295f2716`. Alpha.18 adds foreground AudioRecord capture at 16 kHz mono PCM16 with an explicit runtime permission request, visible status and Stop control. Alpha.19 limits model imports to 3,000,000,000 bytes and requires a fresh Android available-RAM snapshot showing at least model file size + 1 GiB before LiteRT-LM initialization. Alpha.18 Android CI and Alpha.19 CI must pass on their exact branch heads before the new source is marked CI-verified. No Core Worker has been deployed to the user's Cloudflare account and no real Worker authentication or live plan request has been demonstrated on the handset.

Alpha.16 passed automated Android CI on source checkpoint `e9a3616b904817bfbcecec0c7db541b44572679f`: **46/46 unit tests passed**, zero failures/errors/skips; lint completed with four non-blocking findings; APK identity, no-INTERNET permission check, v2 signature and SHA-256 checks passed. That artifact is Alpha.16 and predates the Core client. Alpha.17's INTERNET permission, new Core client and package version 17 require their own successful CI and APK artifact.

The source has a further native shutdown/cancellation race fix at `87c3e3b7419547bc90e98ea645bd058ae72c90e5`. Its Android CI rerun is required before treating the APK artifact as the final artifact for that source checkpoint.

**Real-model inference is not yet demonstrated.** No real compatible `.litertlm` file has been imported and run on Android in this QA cycle. Successful compilation and Engine initialization do not prove that the model has answered a prompt. Model compatibility, streamed model output, cancellation/recovery and performance must be verified on a running Android device.

Gemma 3n E2B int4 remains a candidate only. Its model weights are gated, separately downloaded and governed by Google's Gemma terms. They are not bundled in the APK or committed to GitHub. The user must review and accept model terms and provide/download an actually compatible model before real inference can be tested.

## Not implemented / not accepted

- CameraX live camera capture or image analysis.
- Streaming ASR, VAD, partial transcription and sound-event classification. Alpha.18 provides microphone PCM capture only; no audio understanding is claimed. Model sizes above 3.0 GB are rejected, and the Alpha.19 memory preflight may reject a model until the handset has enough currently available RAM.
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

GitHub Actions runs Android unit tests, lint and APK assembly, then checks package/version identity, presence of required `INTERNET` and (for Alpha.18+) `RECORD_AUDIO` permissions, APK signature and SHA-256. Artifacts are uploaded for 30 days. The APK is debug-signed, not production-signed.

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
- [Alpha.18 foreground audio capture QA](ALPHA18_AUDIO_CAPTURE_QA.md)
- [Alpha.19 model memory admission QA](ALPHA19_MODEL_MEMORY_QA.md)
- [Android-only acceptance register](../docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Alpha.15 local inference hardening QA](../qa/android/ALPHA15_LOCAL_INFERENCE_HARDENING_2026-12-16.md)


## Cloudflare Free-first account boundary

Cloudflare documents a Free Workers AI allocation of 10,000 Neurons/day. NEXUS applies a separate server-side provider-attempt gate (default 8 attempts/day, max 10; max 2 concurrent) and never treats token counts as Neuron usage. This throttle is not a proof that an account with an unknown billing configuration cannot incur charges. Deploy only under Workers Free, do not enable Paid/BYOK/prepaid AI Gateway or paid-required models, and verify actual account usage in the Cloudflare dashboard. See [the deployment guard and reset caveat](../docs/CLOUDFLARE_FREE_FIRST_LIMITS_2026-12-17.md).
