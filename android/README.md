# NEXUS Skydive — Android application

**Development version:** 0.1.0-alpha.28  
**Latest verified source:** `feature/nocturne-observatory-ui` · `ab948c736da18c45a0ab9b69ffd88e7f23701c46`  
**Qualification branch:** `feature/alpha29-qualification-hardening`  
**Package:** `com.bochishido.nexus.skydive`  
**Minimum Android:** API 30  
**Compile / target SDK:** 36 / 35  
**Device target:** HONOR ALI-AN00, Android 15  
**Runtime policy:** Android-only, local-first, optional user-consented free cloud, no paid fallback

## Latest qualification evidence — 2026-12-19

- Android CI [run 50250410990](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410990) passed on the exact source head above: **113/113 JVM tests**, lint, `assembleDebug`, ARM64-only packaging, app identity, INTERNET/RECORD_AUDIO/CAMERA permission checks, APK v2 signature verification, SHA-256 and artifact upload.
- Node CI [run 50250419220](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250419220) passed the Skydive normal/strict, Durable, Core, Agent Workflow and Core–Skydive integration jobs.
- APK artifact: [nexus-skydive-android-alpha-28-debug](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410990), artifact ID `17205573542`. It is a workflow-generated debug-signed test APK, not a production build.
- The Nocturne UI redesign includes keyboard/inset handling, the chat photo picker and the M2 model/speech/camera callbacks. The post-fix build is CI-verified; target-HONOR visual acceptance is not.
- No exact-head physical HONOR installation, real compatible model response, latency/RAM/thermal/battery benchmark, live Burmese-English voice qualification or end-to-end camera/microphone session is claimed.

## Current implementation boundaries

- Local chat and selected-photo analysis require an imported, compatible LiteRT-LM model. The import ceiling is 3,000,000,000 bytes; initialization preflight requires model file size plus 1 GiB of currently available RAM. These checks do not guarantee the runtime will fit or perform acceptably.
- Nara SAR currently processes bounded completed chunks; this is not low-latency continuous streaming ASR with VAD, end-of-turn or barge-in.
- Nara TTS supports downloaded offline voice packs and Speak/Stop, with optional reading of completed replies; it is not token-synchronous live voice.
- CameraX supports foreground preview and explicit still capture; continuous video understanding and timestamped audio/video fusion are not implemented.
- MediaProjection screen sharing and general Android accessibility observation/action execution are not implemented. The accessibility service currently reports lifecycle connection state only.
- No PR has been merged into `main`; no production release or stable signing identity exists.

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

## Alpha.21 CameraX source boundary

Alpha.21 adds a permission-gated CameraX back-camera preview and explicit one-shot still-image capture. JPEG EXIF orientation is normalized, then a captured image is resized to a maximum 1,280-pixel edge, bounded to 6 MiB for LiteRT-LM, processed through the existing local `streamMultimodal(imageFile=...)` API, and deleted from app cache after analysis. No cloud image upload is implemented. This remains unverified on the HONOR device; see [Alpha.21 CameraX QA](ALPHA21_CAMERAX_LOCAL_IMAGE_CAPTURE_QA.md).

## Alpha.21 Android CI and artifact proof

Final-head Android CI [run 50014418116](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50014418116) passed on `f16c334`: 71/71 JVM tests across 12 suites, zero failures/errors/skips; lint, Alpha.21 APK assembly, package identity, INTERNET/RECORD_AUDIO/CAMERA permission checks, APK signature, SHA-256 and artifact upload all passed. Node CI [run 50014418147](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50014418147) also passed. Final APK artifact ID `17097083919`; APK size 98,238,889 bytes; SHA-256 `b3955698fd3db04241e3800d70a169e246b89297ca5dca6f4bf5d8797f95abe8`. Signing certificate SHA-256 `97423d0fef9b1ae5519ab27180ac07f0b0ccce0d3508d69d5c5221057d98a2d7`. This is a debug-signed test APK. An Android 15 cloud device started, but the temporary APK upload host could not be resolved; no emulator install/runtime result was obtained.

## Current proof boundary

Alpha.20 adds an explicit cloud-transcription consent path on top of Alpha.18 foreground AudioRecord capture and Alpha.19 model admission. When enabled, 16 kHz mono PCM16 frames are assembled into bounded 1–10 second WAV chunks and sent to the authenticated Core Worker Whisper endpoint. The UI exposes the transcript; at most one request is active and there is no audio queue. Withdrawing consent clears the chunk buffer, stops further accumulation and cancels pending client work. An already transmitted request cannot be recalled by the app.

The Alpha.20 exact-head Android CI run [`50009248563`](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50009248563) passed on `bfe5d5fa187b341b6c010f600b8654a4f258c46e`: 67/67 unit tests passed with zero failures/errors/skips; lint and APK assembly passed; package/version identity, INTERNET and RECORD_AUDIO permissions, APK signature and SHA-256 checks passed. The installable debug artifact is `nexus-skydive-android-alpha-20-debug`, artifact ID `17095595009`; the extracted APK is 90,228,779 bytes with SHA-256 `f7a65d9908cf2257c7d8922f8b40304f749e2dbd3a2ff9bf5804a5d34bfd17d1`. Node CI run [`50009248321`](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50009248321) also passed on the same head: Agent Workflow sequential tests 171/171, strict mode 116/118 with two skipped and zero failures, and Durable tests 32/32. Alpha.20 also preserves partial PCM samples when an AudioRecord frame crosses a chunk boundary. No Core Worker has been deployed to the user's Cloudflare account, and no authenticated Worker call, real Whisper transcription, or physical HONOR microphone behavior has been demonstrated.

Alpha.16 passed automated Android CI on source checkpoint `e9a3616b904817bfbcecec0c7db541b44572679f`: **46/46 unit tests passed**, zero failures/errors/skips; lint completed with four non-blocking findings; APK identity, no-INTERNET permission check, v2 signature and SHA-256 checks passed. That artifact is Alpha.16 and predates the Core client. Alpha.17's INTERNET permission, new Core client and package version 17 require their own successful CI and APK artifact.

The source has a further native shutdown/cancellation race fix at `87c3e3b7419547bc90e98ea645bd058ae72c90e5`. Its Android CI rerun is required before treating the APK artifact as the final artifact for that source checkpoint.

**Real-model inference is not yet demonstrated.** No real compatible `.litertlm` file has been imported and run on Android in this QA cycle. Successful compilation and Engine initialization do not prove that the model has answered a prompt. Model compatibility, streamed model output, cancellation/recovery and performance must be verified on a running Android device.

Gemma 3n E2B int4 remains a candidate only. Its model weights are gated, separately downloaded and governed by Google's Gemma terms. They are not bundled in the APK or committed to GitHub. The user must review and accept model terms and provide/download an actually compatible model before real inference can be tested.

## Not implemented / not accepted

- Continuous CameraX ImageAnalysis/video understanding and timestamped A/V fusion remain unimplemented. Alpha.21 adds explicit one-shot CameraX still capture into the local LiteRT-LM image-input path; actual camera and model behavior on the HONOR device are not accepted yet.
- On-device/continuous streaming ASR, VAD, partial local transcription and sound-event classification remain unimplemented. Alpha.20 cloud transcription is chunk-based request/response, not a continuous streaming ASR session. Model sizes above 3.0 GB are rejected, and the Alpha.19 memory preflight may reject a model until the handset has enough currently available RAM.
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

Cloudflare's current Workers AI pricing page states 10,000 Neurons/day on Workers Free, with a published daily reset at 00:00 UTC; the general Workers Free plan separately allows 100,000 Worker requests/day and 10 ms CPU per invocation. The current Whisper table lists 41.14 Neurons per audio minute, or about 6.86 Neurons for a 10-second chunk. NEXUS's independent default cap of eight provider attempts/day is a request throttle, not a Neuron meter and not a billing-plan attestation. The app's readiness flag reflects Worker-owner configuration; it cannot verify the user's Cloudflare billing plan or actual quota. No Paid/BYOK/prepaid AI Gateway or paid-required fallback is permitted. Verify actual account usage in the dashboard. See [the deployment guard and model-specific budget note](../docs/CLOUDFLARE_FREE_FIRST_LIMITS_2026-12-17.md).


- [Alpha.20 bounded cloud audio transcription QA](ALPHA20_CLOUD_AUDIO_TRANSCRIPTION_QA.md)
- [Alpha.21 CameraX local image capture QA](ALPHA21_CAMERAX_LOCAL_IMAGE_CAPTURE_QA.md)


## Alpha.23 / Alpha.24 Chat and companion UI foundation

Alpha.23 introduces a real local text-chat screen backed by the existing LiteRT-LM streaming Conversation. Assistant deltas are displayed as they arrive; sending can be cancelled; chat history is bounded and persisted in app-private storage with UTF-8/Base64URL encoding and atomic replacement. Recent transcript context is supplied to a newly initialized model Conversation after process restart. This is text chat, not live speech.

Alpha.23 adds the top-centre in-app portal capsule, persistent Compose-drawn companion illustration, a compact chibi silhouette, and a user-selectable companion name stored locally. The visible state labels distinguish microphone capture from live conversational listening; there is no TTS or speaking state yet.

Alpha.24 extends the companion with lightweight Compose breathing/blink motion and a simple upper-body/hand silhouette. The CameraX session now accepts front- or back-facing selectors and the dashboard exposes a safe camera-switch control. Switching is blocked while a still capture or image analysis is active. This is an app-internal portal; it is not a native HONOR Magic Capsule integration or a system-wide floating overlay.

Alpha.23 exact-head Android CI passed on commit `6482ab6b79a5f9c163ed9e6e1c68a826e3166037`: 78/78 JVM tests, lint, APK package/version/permission, v2 signature and SHA-256 checks passed; debug APK SHA-256 `2d67a8529027dd38a5a33032468de27d0c8d0e436049b942cc893a129c7e8da8`, artifact ID `17111076010`. Alpha.24 adds the selectable-name policy tests and camera/character UI refinements; exact-head CI is pending final qualification in the current PR.

**Not implemented:** live ASR, VAD, Burmese/English TTS, barge-in, voice turn-taking, audio/video fusion, MediaProjection screen share, camera video/continuous frame analysis, native HONOR capsule integration, attachment pickers, and universal app action execution. The AccessibilityService remains a bootstrap, not an operator. No emulator or physical HONOR acceptance is claimed.
