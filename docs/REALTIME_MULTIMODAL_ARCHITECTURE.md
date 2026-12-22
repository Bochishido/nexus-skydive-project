# NEXUS Skydive real-time audio/video architecture

**Status:** architecture and source-gap assessment; no continuous audio/video feature is claimed complete by this document.  
**Audit date:** 22 December 2026 (Asia/Yangon).  
**Relevant product issue:** [#28 — live interruptible voice session with durable background task execution](https://github.com/Bochishido/nexus-skydive-project/issues/28).  
**Inspected implementation line:** `feature/m1-5-device-self-test`, PR #27 head `92699d224a13f87a3dd0d02db2ecc9ade133ead2` (source files verified on that branch).

## Product requirement

NEXUS must understand a live, user-consented camera/video stream and microphone/audio stream together. It must be able to describe what is happening, recognize what is being said, connect speech to visible events, answer while capture is active, and accept interruptions/new instructions while a user-started task continues safely.

Repeated screenshots are still useful for one-off screen questions and bounded UI observation. They are not an adequate substitute for video understanding when motion, sequence, timing, or transient events matter. A video pipeline should process a bounded, adaptive sample of a live stream, not blindly run high-resolution full-rate model inference on every frame.

## Exact source inspection: what exists now

The M1.5 Android source line contains:

- `AndroidMicrophoneCapture.kt`: a 16 kHz, mono, PCM16 `AudioRecord` Flow that emits small frames with sequence numbers, frame start timestamps from `elapsedRealtimeNanos()`, duration and RMS. Its KDoc explicitly says foreground-only; owner cancellation stops capture. It has no storage, network or model dependency.
- `NaraSarAsrRuntime.kt`: a local CPU ONNX runtime that accepts a completed canonical 1–10 second PCM16 WAV chunk and returns a completed transcript. It is not a streaming partial-transcript/VAD/turn-detection API.
- `CameraXStillCaptureSession.kt`: Activity/lifecycle-bound CameraX preview plus one-shot `ImageCapture`. It explicitly does not record video and does not provide a continuous `ImageAnalysis` frame stream.
- `LiveSessionPolicy.kt`: deterministic helpers with a one-second minimum frame interval, four-second audio chunk duration and single-flight inference admission.
- `MultimodalRequestPolicy.kt`: bounded pending policy (one replaceable frame and one audio segment) to avoid stale unbounded queues.
- `AndroidManifest.xml`: camera and microphone runtime permissions exist, but no microphone/camera foreground service, foreground-service permissions or ongoing live-session service is declared in this source snapshot.
- `MainActivity` owns the current microphone collection in the Activity scope; the Activity lifecycle stops capture/transcription/TTS. This is independently recorded in issue #28.

**Conclusion:** Skydive has useful local audio capture, ASR, still-image capture, policy and task-journal foundations. It does not yet implement continuous CameraX video analysis, incremental/partial Nara ASR, a persistent user-visible live capture service, or end-to-end synchronized audiovisual inference. The helper policies alone do not make the product real-time.

## Target pipeline

```text
User explicitly starts a live session while the app is visible
  |
  +-- Session Controller / foreground service
  |     - session ID and state machine
  |     - ongoing notification: mic/camera active, pause, stop
  |     - permission + thermal + memory + resource guards
  |
  +-- Audio input (AudioRecord, 16 kHz mono PCM16)
  |     - short timestamped frames
  |     - voice activity / speech endpoint detection
  |     - partial ASR + final transcript segments
  |     - echo suppression / audio focus / barge-in coordination
  |
  +-- Video input (CameraX ImageAnalysis)
  |     - sampled frames + camera timestamps and validated clock-domain metadata
  |     - STRATEGY_KEEP_ONLY_LATEST / bounded backpressure
  |     - adaptive resize and sampling interval
  |     - always close ImageProxy; never retain camera-owned buffers
  |
  +-- Synchronized session timeline
  |     - align transcript segments and visual frames by monotonic time
  |     - compact event summaries, not a raw unlimited stream
  |     - retain only the recent context needed for the current task
  |
  +-- Multimodal scheduler and model adapters
  |     - validate exact model/API modality capability
  |     - prioritize Stop, user speech and urgent task updates
  |     - one active request per non-thread-safe model session
  |     - cancel stale work; keep only newest useful visual context
  |     - emit partial transcript, scene event and answer updates
  |
  +-- Task coordinator (independent of Activity)
        - durable checkpoints for task state only
        - live user-visible session state
        - approvals remain local, fresh, exact-target and revocable
        - no automatic replay of uncertain device side effects
```

## Implementation sequence

### AV1 — session ownership and lifecycle
Create a dedicated session controller and the appropriate Android foreground service boundary. Start only from a user-visible allowed state after the relevant microphone/camera permissions are granted. Use the correct microphone/camera foreground-service types, declarations and notification controls for the app's target SDK. Support Pause, Stop, permission revocation, process death and user-visible failure states. Never auto-start media capture after reboot or process recreation.

### AV2 — continuous camera analysis
Add a CameraX `ImageAnalysis` use case separate from the current one-shot still-capture path. Start with a bounded, low-rate sample (the existing policy proposes at least a one-second interval), adapt resolution/interval to RAM, model latency, thermal and battery conditions, and keep only the latest pending frame. Close every `ImageProxy` on every path. A still capture remains a separate explicit one-shot operation.

### AV3 — incremental audio understanding
Keep the existing PCM framing foundation, then add voice activity detection, partial transcription, final segment events, end-of-turn detection and cancellation. The current completed-chunk Nara runtime must not be represented as streaming. Benchmark first partial transcript and final transcript latency on the actual ARM64 target. Bilingual Burmese/English accuracy must be measured rather than inferred from a model card.

### AV4 — audiovisual alignment and event context
Use audio frame timestamps from `elapsedRealtimeNanos()` and CameraX frame timestamps from `ImageProxy.imageInfo.timestamp`, but do not assume their clocks are comparable. Inspect the active camera's `CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE`: `REALTIME` means camera sensor timestamps share the `elapsedRealtimeNanos()` timebase; `UNKNOWN` means they are monotonic only within that camera source and cannot safely be compared directly with other system clocks. For `UNKNOWN`, establish and validate a per-session offset/drift mapping (or a suitable capture synchronization mechanism) before AV fusion. Keep sequence numbers and measure alignment error. The same clock-domain check is required on the physical HONOR camera. See [CameraCharacteristics timestamp source](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics#SENSOR_INFO_TIMESTAMP_SOURCE), [CaptureResult.SENSOR_TIMESTAMP](https://developer.android.com/reference/android/hardware/camera2/CaptureResult#SENSOR_TIMESTAMP) and [CameraMetadata timestamp constants](https://developer.android.com/reference/android/hardware/camera2/CameraMetadata#SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME).

### AV5 — interruption and task concurrency
The user must be able to speak while an existing task is running. The system should immediately surface the partial instruction, acknowledge it, and either safely fold it into the task or ask whether to pause/replace it. Stop and safety interrupts outrank inference. Never let concurrent model requests mutate one conversation/model state. A pending side-effect approval is invalidated by the existing safety rules; a model response is never execution authority.

### AV6 — exact model/runtime qualification
Do not assume the current `litertlm-android:0.20.1` dependency supports a model's audio/video input path just because the broader LiteRT-LM project advertises vision/audio capabilities. Verify the Android Kotlin API, exact package version, exact model input signature and model license. A separate vision/audio encoder or signal-processing adapter may be more appropriate than forcing all media through one chat model. Keep local inference as default and no paid fallback.

### AV7 — performance and privacy qualification
Measure audio capture loss, partial ASR latency, visual update latency, AV alignment error, queued/stale work, model cancellation, RAM peak, CPU/GPU use, temperature, battery drain and offline behavior. Use adaptive sampling and resolution rather than unbounded capture. Raw frames/audio stay ephemeral by default; no cloud transmission or diagnostics upload without separate explicit consent and a disclosed provider/data path.

## Android platform constraints

- CameraX `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` drops stale frames while one frame is being analyzed. This is a better starting point than building an unbounded queue when the inference engine is slower than camera frame production. See the [Android ImageAnalysis API](https://developer.android.com/reference/androidx/camera/core/ImageAnalysis) and [CameraX image analysis guide](https://developer.android.com/media/camera/camerax/analyze).
- Android foreground services require correct type declarations and permissions for the supported use case. Microphone/camera access is subject to while-in-use permission and foreground-service start restrictions. Start from the visible, user-consented UI; never try to resurrect capture silently after reboot. See [foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types), [Android 15 foreground-service changes](https://developer.android.com/about/versions/15/changes/foreground-service-types), and [background foreground-service start restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start).
- WorkManager is for deferrable/recoverable work, not a substitute for an active microphone/camera session. The live service and persistent task coordinator have separate responsibilities.

## Model/runtime compatibility evidence

The repository pins `com.google.ai.edge.litertlm:litertlm-android:0.20.1`. The LiteRT-LM v0.20.1 release README describes vision/audio capability at the project level, but that is not evidence that the Android Kotlin API, a particular model bundle, or the target ARM64 phone supports a specific audio/video request. The current Android app also uses a separate ONNX Nara ASR runtime. A real multimodal adapter must be compiled and exercised with its exact model before the feature can earn acceptance credit.

Useful upstream references:
- [LiteRT-LM v0.20.1 source](https://github.com/google-ai-edge/LiteRT-LM/tree/v0.20.1)
- [LiteRT-LM Kotlin API guide](https://ai.google.dev/edge/litert-lm/android)
- [LiteRT-LM repository](https://github.com/google-ai-edge/LiteRT-LM)

## Acceptance evidence (must be real)

| Gate | Required evidence |
|---|---|
| Continuous audio | Partial/final ASR events, VAD/turn-end tests, capture-loss counters, immediate cancellation |
| Continuous video | CameraX ImageAnalysis frames, timestamps, adaptive sampling and bounded latest-frame behavior |
| AV fusion | Measured timestamp alignment and a real question-answer test that uses both media streams |
| Responsiveness | First partial transcript, first visual event and first useful answer latency |
| Interruption | User barge-in, task instruction update, Stop priority and stale inference cancellation |
| Lifecycle | Visible foreground notification, pause/stop, Activity recreation, process death and no silent capture restart |
| Safety | Permission denial/revocation, secure-window limitations, uncertain side effects, fresh approvals |
| Efficiency | Peak RAM, CPU/GPU, thermal, battery, stale-frame count and queue depth on emulator and physical HONOR |
| Privacy/offline | Raw media remains local and ephemeral by default; network provider explicitly selected; offline mode tested |

No FPS, latency, accuracy, memory or battery target is declared passed until measured on the exact build and device. Emulator evidence is not physical HONOR evidence.
