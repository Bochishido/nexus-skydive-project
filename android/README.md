# NEXUS Skydive — Android application

**Version:** `0.1.0-alpha.33` (development / CI qualification)  
**Package:** `com.bochishido.nexus.skydive`  
**Minimum Android:** API 30  
**Compile / target SDK:** 36 / 35  
**Target handset:** HONOR ALI-AN00 · Android 15 · ARM64  
**Runtime policy:** local-first, optional user-consented cloud, no paid fallback

## Build

Pinned toolchain: JDK 17, Android Gradle Plugin 9.4.1, Gradle 9.6.0, compile SDK 36. The application packages `arm64-v8a` native libraries only.

```bash
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon
```

The Android GitHub Actions workflow runs JVM tests, lint, APK assembly, manifest/package/version checks, ARM64 ABI validation, APK signature verification, checksum generation and artifact upload. Always use an artifact generated from the exact commit being tested. The debug APK is signed by the CI runner's generated debug identity and is not a production release.

## Implemented source capabilities

### Local model and chat
- User-selected `.litertlm` import using Android's Storage Access Framework.
- Bounded streaming copy into app-private storage, checksum verification, content-addressed model storage and atomic active-model metadata.
- Distinct imported, verified and LiteRT-LM engine-ready states.
- LiteRT-LM Android 0.20.1 Engine/Conversation adapter with a dedicated serialized native thread, CPU-first backend, cancellation and interrupted Conversation replacement.
- Local text chat with incremental output, Stop handling, bounded app-private bilingual history and context rehydration after process restart.
- Explicit selected-image input through the local multimodal API. JPEG/PNG/WebP only; 24 MiB source cap; normalized/resized model input capped at 1,280 px and 6 MiB; temporary files are cleaned.

### Audio and speech
- Microphone capture starts only after explicit user action and Android runtime permission.
- Foreground-only 16 kHz mono PCM16 capture, with visible state and Stop. Capture stops when the Activity leaves the foreground.
- Nara SAR offline ASR uses a downloaded, revision-pinned and SHA-256-verified acoustic model and language model. Current behavior transcribes completed 1–10 second chunks; partial/live streaming hypotheses and VAD are not implemented.
- Alpha.29 adds at most one waiting completed offline chunk behind the active Nara SAR decode. Queue overflow rejects and counts the newest chunk rather than creating unbounded memory growth. PCM buffers are zeroed during cleanup.
- Optional cloud Whisper transcription requires explicit opt-in and a configured/tested Core Worker. It sends bounded request/response audio chunks, at most one request at a time. This is not continuous streaming; the Worker owner's Free-plan attestation is not independent account billing verification.
- Nara TTS voice packs are downloaded on demand, verified and stored privately. Manual Speak/Stop and optional complete-reply auto-read are available in source; continuous low-latency streaming speech output is not.

### Camera and UI
- CameraX foreground preview, front/back selection and explicit one-shot still capture for local image analysis.
- No continuous camera stream, video-file decoding, synchronized A/V fusion or screen sharing.
- Nocturne Observatory Compose redesign with Chat, Overview, Tasks, Approvals, Activity and Settings routes, one-tap Safety access and a persistent in-app portal companion.
- In-app portal is not native HONOR Magic Capsule integration.

## Model admission and performance boundaries

Model file import ceiling: 3,000,000,000 bytes. Engine initialization currently requires Android-reported available RAM of at least the model file size plus 1 GiB. This is a conservative preflight heuristic, not a guarantee that the runtime will fit. A model's disk size does not equal peak resident memory.

The engine is currently CPU-first and initializes on a dedicated native dispatcher. It already uses an app-private LiteRT-LM cache directory. Do not change to GPU/NPU, increase the file limit or recommend a model based only on the parameter count. Benchmark the exact artifact on the HONOR handset first: cold/warm initialization, time to first token, peak RAM, crash rate, temperature and battery.

## Safety and privacy boundaries

- Camera and microphone require explicit user action and Android permission.
- Microphone and camera capture are foreground-scoped and stop on lifecycle departure.
- Local image analysis does not upload the selected image.
- Offline ASR PCM is transient in memory; the Alpha.29 pending-chunk queue is fixed-size and scrubbed.
- Cloud transcription is opt-in; already transmitted network requests cannot be recalled.
- Core planning returns a proposal and `executed: false`; the Android app does not execute the plan.
- AccessibilityService supports one user-requested external-app text observation; password and editable-field values are omitted, and observations remain in memory only.
- Untrusted screen labels and model-generated app-launch approval reasons have Unicode bidirectional formatting controls removed before display; Myanmar ZWNJ/ZWJ shaping controls are preserved.
- LiteRT-LM automatic tool execution is disabled. Tool proposals require a separate approval card; `open_installed_app` additionally requires the armed gate and an exact installed-package check.
- A bounded private action journal stores only action IDs, tool names, package identifiers, states and timestamps. It stores no prompt, screen content, reason text, credential or media. Interrupted dispatches are marked unknown, never replayed.
- No generic click, swipe, typing, screenshot or continuous screen-share executor is implemented.

## Not implemented / not accepted

- True streaming ASR, partial hypotheses, VAD, voice activity/end-of-turn detection, barge-in, echo cancellation and live duplex voice conversation.
- Continuous camera/video understanding, local video decoding, timestamped A/V fusion and MediaProjection screen sharing.
- General app interaction (tap, swipe, text entry), screenshot/MediaProjection sharing, target re-verification, full multi-step task journaling and idempotent task recovery.
- Real local model output, Burmese-English recognition/speech quality and latency on HONOR ALI-AN00.
- Physical-device installation, camera/microphone interaction, font scaling, accessibility, memory, thermal, battery and long-run stability on HONOR.
- Production signing and Play Store release.

## Manual device qualification

Use the exact Alpha.29 APK artifact from a successful workflow on the exact tested commit.

1. Install and launch on Android 15; record device model, build fingerprint and available RAM.
2. Verify chat launch, keyboard/composer insets, all six routes, Safety access and text scaling.
3. Import a known-compatible model. Record exact artifact URL/revision/license/byte size/SHA-256; test import cancellation and low-storage handling.
4. Measure cold and warm initialization, first token, full response, peak memory and OOM recovery. A successful Engine initialization alone is not a real model response.
5. Run Burmese, English and code-switched transcription samples with consent. Measure WER/CER and chunk latency; verify queue order, overflow count, Stop and foreground-loss cleanup.
6. Verify TTS voice installation, Speak/Stop, Burmese pronunciation and playback interruption.
7. Test camera denial/grant, preview, still capture, local analysis and temporary-file cleanup.
8. Capture sanitized Logcat, screenshots, battery/thermal readings and repeat a long-run session.

Until this evidence is collected, Android runtime acceptance remains **0/100**. Do not claim HONOR compatibility from CI alone.

## Related records

- [NEXUS_START_HERE.md](../NEXUS_START_HERE.md)
- [Android-only acceptance register](../docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Alpha.29 bounded offline ASR QA](../docs/ALPHA29_BOUNDED_OFFLINE_ASR_QA.md)
- [Free-first multimodal architecture](../docs/ANDROID_MULTIMODAL_FREE_FIRST_ARCHITECTURE.md)
- [Nocturne Observatory design research](../docs/NOCTURNE_OBSERVATORY_DESIGN_RESEARCH.md)
