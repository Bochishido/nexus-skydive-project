# Android Live Multimodal Foundation — Implementation Plan

> **For agentic workers:** Execute this plan task-by-task with TDD. Steps use checkbox syntax.

**Goal:** Deliver the first native Android NEXUS Skydive build with a phone-local Gemma 3n E2B multimodal runtime boundary, live camera/audio capture, explicit consent, and a reproducible free CI APK.

**Architecture:** Kotlin Android app, CameraX frame capture, bounded AudioRecord chunks, LiteRT-LM Kotlin API, and one serial inference lane that combines the newest timestamped camera frame with a recent audio segment. A user-imported model file is stored in app-private storage. The app has no model API key or paid/cloud inference path.

**Tech stack:** Android Gradle Plugin 9.5.3, Gradle 9.6.0, AGP 9.5.3 built-in Kotlin (KGP 2.2.10 default), compile/target SDK 36, min SDK 31, CameraX 1.6.2, LiteRT-LM 0.20.1, JUnit 4.

**Spec:** `docs/ANDROID_FIRST_FREE_SCOPE.md`; architecture: `docs/ADR-0001-ANDROID-LOCAL-RUNTIME.md`.

## Global Constraints

- Android phone is the only required runtime and the user must not need a PC, ADB host, root, Shizuku, desktop control, or remote server.
- No paid API, paid subscription, TinyFish, or hidden cloud fallback.
- Baseline model: user-imported Google Gemma 3n E2B int4 LiteRT-LM model; disclose the Gemma usage terms and approximate 3.66 GB model size before download/import.
- No model weights are bundled inside the APK; they are imported from a user-selected local file into app-private storage.
- Audio and camera capture are explicit, permission-gated, foreground-visible, bounded, and stopped on user takeover or app lifecycle exit.
- Live model requests are serialized. When inference is busy, stale frames/audio chunks are dropped rather than queued without bound.
- No screenshot, raw audio, or video data is written to ordinary logs or audit history.
- Android-only completion starts at 5/100. This increment earns no model/device credit until actual runtime and device tests pass.
- Build CI uses free GitHub-hosted runners; all user-facing inference remains on-device.

## Review Focus

- Model import of a renamed, truncated, oversized, or non-LiteRT-LM file must fail without replacing a previously verified model.
- Storage exhaustion or process death during a multi-gigabyte import must leave no file marked ready.
- CameraX analyzer backlog must not grow; only the latest eligible frame is retained.
- Microphone capture must stop on permission revocation, Activity stop, explicit Stop, and recorder error.
- If the model is missing, incompatible, too slow, or fails to initialize, no cloud inference is attempted and the UI explains the actual state.

---

### Task 1: Android project and free CI

**Files:**
- Create: `android/settings.gradle.kts`
- Create: `android/build.gradle.kts`
- Create: `android/gradle.properties`
- Create: `android/app/build.gradle.kts`
- Create: `android/app/src/main/AndroidManifest.xml`
- Create: `android/app/src/main/java/ai/nexus/skydive/MainActivity.kt`
- Create: `android/app/src/main/res/values/strings.xml`
- Create: `android/app/src/main/res/values/styles.xml`
- Create: `.github/workflows/android-ci.yml`
- Create: `android/app/src/androidTest/java/ai/nexus/skydive/StartupSmokeTest.kt`

**Interfaces:**
- Produces: application ID `ai.nexus.skydive`, launch Activity `ai.nexus.skydive.MainActivity`, Gradle project `:app`, debug APK at `android/app/build/outputs/apk/debug/app-debug.apk`.

- [ ] Add the empty Android module and a basic launch screen.
- [ ] Add an emulator startup smoke test that asserts the NEXUS dashboard is visible.
- [ ] Add free GitHub Actions build, unit/instrumentation tests, APK signature/checksum checks, and screenshot/logcat artifacts.
- [ ] Run the GitHub Android workflow and inspect the full job result and uploaded artifact metadata.

### Task 2: Session safety policy (TDD)

**Files:**
- Create: `android/app/src/test/java/ai/nexus/skydive/policy/LiveSessionPolicyTest.kt`
- Create: `android/app/src/main/java/ai/nexus/skydive/policy/LiveSessionPolicy.kt`

**Interfaces:**
- Produces: `LiveSessionPolicy.canStart(modelReady, cameraGranted, microphoneGranted): Boolean`, `shouldCaptureFrame(nowMs, lastFrameMs, intervalMs): Boolean`, and `shouldSubmitInference(isProcessing): Boolean`.

- [ ] Write tests for each gate and stale/busy behavior.
- [ ] Run tests first and confirm they fail for the missing policy.
- [ ] Implement the smallest deterministic policy.
- [ ] Run the full Android unit-test task and confirm green.

### Task 3: Local model import and LiteRT-LM runtime

**Files:**
- Create: `android/app/src/main/java/ai/nexus/skydive/model/LocalModelStore.kt`
- Create: `android/app/src/main/java/ai/nexus/skydive/model/LiteRtMultimodalRuntime.kt`
- Create: `android/app/src/test/java/ai/nexus/skydive/model/ModelFilePolicyTest.kt`

**Interfaces:**
- Produces: validated app-private model path + SHA-256 metadata; a single engine/conversation lifecycle; streaming response callback for text, image-file, and audio-file input.
- The model import accepts a SAF-selected local file, enforces extension/size/free-space limits, streams to a temporary file, fsyncs, hashes, and atomically renames only after the import completes. Failed imports do not overwrite the last good model.

- [ ] Write model-file policy tests first.
- [ ] Verify the tests fail because the policy is not implemented.
- [ ] Implement safe import validation and atomic model replacement.
- [ ] Integrate LiteRT-LM 0.20.1 with one reusable Engine/Conversation.
- [ ] Use a single background executor; never initialize or infer on the UI thread.
- [ ] Build/test and inspect dependency resolution. Actual model inference remains blocked until the model is imported on a device.

### Task 4: Bounded live audio/video ingestion

**Files:**
- Create: `android/app/src/main/java/ai/nexus/skydive/live/AudioChunkRecorder.kt`
- Create: `android/app/src/main/java/ai/nexus/skydive/live/CameraFrameAnalyzer.kt`
- Create: `android/app/src/main/java/ai/nexus/skydive/live/LiveMultimodalCoordinator.kt`

**Interfaces:**
- Produces: timestamped 16 kHz mono WAV chunks and sampled JPEG frames; pairs the latest eligible frame with bounded audio and asks the model for an incremental update.
- Camera sampling starts at 2 seconds; audio chunks start at 4 seconds. These are tunable defaults, not a promise of inference latency or FPS.

- [ ] Write tests for PCM/WAV header generation, queue/drop policy, sample interval, and cancellation.
- [ ] Verify red tests before implementation.
- [ ] Implement bounded AudioRecord capture and WAV output.
- [ ] Implement CameraX ImageAnalysis using KEEP_ONLY_LATEST and bounded JPEG conversion.
- [ ] Implement one-at-a-time audio+frame multimodal submissions and delete ephemeral files after use.
- [ ] Test permission denial, recorder failure, camera loss, busy inference, cancellation, and Activity lifecycle cleanup.

### Task 5: Native live operator UI

**Files:**
- Modify: `android/app/src/main/java/ai/nexus/skydive/MainActivity.kt`
- Modify: `android/app/src/main/AndroidManifest.xml`
- Create: any small UI/controller helpers required under `android/app/src/main/java/ai/nexus/skydive/`

**Interfaces:**
- Produces: model import action, model readiness state, permission status, live camera/audio controls, streaming observation panel, and an always-visible Stop button.
- Starting a session requires a ready local model and both permissions; stopping cancels capture/inference and removes temporary media.

- [ ] Write UI/controller tests for unavailable model, denied permissions, stop, and stream-state updates.
- [ ] Implement onboarding, live dashboard, camera preview, model import, and explicit permission flow.
- [ ] Verify the app contains no network permission or cloud model configuration.
- [ ] Run emulator UI tests, capture screenshots and inspect them.

### Task 6: Release qualification and hardware boundary

**Files:**
- Create: `android/QA_REPORT.md`
- Create: `android/DEVICE_COMPATIBILITY.md`
- Modify: `docs/ANDROID_FIRST_FREE_SCOPE.md` only after evidence passes.

- [ ] Inspect APK package identity, target/min SDK, manifest permissions, signature, and SHA-256.
- [ ] Install and launch on Android 16/API 36 emulator; test permission, Stop, model-missing, and error flows.
- [ ] Record app screenshots, Logcat, build logs and test reports under QA artifacts.
- [ ] Run physical HONOR ALI-AN00 Android 15 testing when device access exists; report inference speed, memory, temperature, battery and model-load success. Do not infer device success from emulator tests.
- [ ] Award Android-only scope points only for the requirements whose full acceptance evidence exists.

## Definition of Done for this increment

A buildable Android app shell, a CI-produced debug APK, working permission-gated live capture components, local model import/initialization code, bounded on-device multimodal submission, emulator smoke evidence, and honest unresolved hardware/model-inference gates. This does not equal final product completion or physical-device acceptance.
