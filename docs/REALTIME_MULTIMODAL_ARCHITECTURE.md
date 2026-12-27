# NEXUS Skydive real-time audiovisual implementation

**Current branch:** `feature/live-av-camera-analysis`  
**Base:** M1.5 PR #27 source head `92699d224a13f87a3dd0d02db2ecc9ade133ead2`  
**Status:** live video capture foundation implemented; integration, build, emulator and device qualification are pending.  
**Nara policy:** optional Burmese recognition test only; not a mandatory runtime or download.

## Product goal

NEXUS should understand live, user-consented audio and video together, update while media is arriving, answer interruptions, and allow explicitly approved tasks to keep progressing independently where Android policies permit. Screenshot polling is for one-off screen questions; it is not the video-understanding path.

## Source truth before this branch

The M1.5 source line already contains:
- 16 kHz mono PCM16 AudioRecord frames with sequence numbers and monotonic timestamps.
- A completed-chunk Nara SAR ASR adapter. This is not partial streaming recognition.
- CameraX Preview and one-shot ImageCapture. There was no continuous ImageAnalysis path.
- A LiteRT-LM adapter accepting image/audio files and serializing all Conversation operations.
- Single-flight policy helpers and bounded one-frame/one-audio-segment requests.

It did not yet contain continuous video analysis, timestamp-aligned AV fusion, a persistent media foreground service or a complete live session controller.

## YUV-to-model image bridge

This branch adds a stride-aware conversion path between an owned CameraX `LiveVideoFrame` and the bounded in-memory LiteRT image API:

- `LiveVideoPlane.bufferOffset` preserves the original ByteBuffer position as well as rowStride/pixelStride.
- `Yuv420888FramePacker` validates the crop and plane bounds, aligns the crop inward to even 4:2:0 coordinates, and packs Y + interleaved VU bytes into NV21. Tests cover planar input, padded rows, interleaved chroma, crop alignment, nonzero buffer offsets, malformed input and wiping.
- `Yuv420888JpegEncoder` converts NV21 to JPEG, applies camera rotation, downsizes to 640 px maximum dimension and enforces a 2 MiB JPEG cap. Intermediate NV21, JPEG stream buffers, encoded intermediates and bitmap pixels are cleared/released; the returned JPEG belongs to the caller.
- An Android 15 instrumentation test decodes the emitted JPEG and checks rotation, output dimensions, size bound and source-plane wiping.

This still needs integration with the live session scheduler. It does not yet schedule encoded frames into `streamMultimodalBytes()`, nor does it provide AV clock synchronization, partial response handling or model-signature capability negotiation.

## Implemented in this branch

- `LiveVideoFrame`: owned short-lived YUV plane copies with dimensions, crop, rotation and raw CameraX timestamp. Close wipes the copied plane bytes.
- `LiveVideoFramePolicy`: validates timestamp monotonicity, one-second initial sample interval, dimensions and a 2 MiB frame-copy ceiling.
- `LatestOnlyLiveVideoFrameBuffer`: one-frame handoff. A new frame wipes and replaces stale queued media; depth cannot exceed one.
- `CameraXLiveAnalysisSession`: true CameraX ImageAnalysis source, requested VGA-class resolution via ResolutionSelector, `STRATEGY_KEEP_ONLY_LATEST`, one-image queue, dedicated single-thread analyzer, YUV_420_888 checks, bounded plane copies and guaranteed `ImageProxy.close()`.
- Unit tests cover sampling, timestamp rejection, plane/dimension bounds, one-frame handoff, stale replacement and data wiping.

The source still exposes this as a reusable foreground/lifecycle-bound capture component. It is not yet connected to the app UI or model scheduler; it does not yet encode sampled YUV frames into model inputs or perform live multimodal inference.

## Nara and recognition provider strategy

The product must not depend on Nara SAR. Nara remains an optional way to evaluate Burmese speech coverage because language quality matters, but its model size, installation, memory and latency are not justified as a mandatory runtime.

LiteRT-LM source compatibility was checked against the exact pinned v0.20.1 tag. Its Kotlin `Content` type includes both `AudioBytes(ByteArray)` and `AudioFile(absolutePath)`, and `ImageBytes(ByteArray)` / `ImageFile(absolutePath)`. This means a supported audio model can receive bounded WAV bytes without Nara. However, `Conversation.sendMessageAsync` sends a complete message and streams generated model output; it is not a continuously open PCM-ingest API. The exact model must support audio, the expected byte encoding must be validated, and a bounded chunk/rolling-context scheduler is still required.

The new `LiteRtMultimodalRuntime.streamMultimodalBytes()` path now accepts encoded image and complete audio-segment byte arrays in one serialized model request. It enforces a **2 MiB image cap**, **512 KiB audio cap** and **2.5 MiB combined cap**, copies caller media on an IO dispatcher, and zeroes those owned copies on completion, error or cancellation. This avoids temporary media files and avoids a mandatory Nara install.

This is a bounded message interface, not raw continuous PCM ingestion. The camera converter must preserve YUV strides/crop/rotation before producing encoded image bytes; the audio adapter must produce the exact format required by the selected model. An imported model without the relevant modality is not assumed compatible, and a failed local request does not trigger a paid/cloud fallback.

The live pipeline should depend on a provider-neutral audio interface:
- Accept short timestamped PCM frames.
- Emit partial text/events during speech where supported and final segments at end-of-turn.
- Expose language/confidence/segment timing when provider supports them.
- Support cancel/flush/close and report dropped audio.
- Avoid raw media persistence and cloud transmission by default.

Provider candidates should be evaluated against actual language accuracy, memory, first-partial latency, CPU/thermal/battery, offline behavior and ARM64 compatibility. General speech/audio understanding and Burmese language evaluation are separate gates. If a local multimodal model accepts audio natively with adequate latency/accuracy, it may make a separate ASR download unnecessary. Do not assume LiteRT-LM 0.20.1 supports a streaming PCM API merely because it accepts an AudioFile input.

## Intended pipeline

```text
Visible user action + permissions
  |
  +-- Live Session Controller (explicit start / pause / stop)
  |     - visible status and ongoing notification for background capture
  |     - resource, memory and thermal admission
  |
  +-- CameraX ImageAnalysis
  |     - 640x480 preference; validate actual dimensions
  |     - KEEP_ONLY_LATEST; sample and copy bounded YUV planes
  |     - close ImageProxy immediately
  |
  +-- AudioRecord short PCM frames
  |     - timestamp and account capture loss
  |     - provider-neutral partial audio understanding
  |
  +-- Clock-domain validation and synchronized rolling timeline
  |     - align timestamps only after source clock verification
  |     - retain bounded recent events, not raw unlimited media
  |
  +-- Single-flight multimodal model scheduler
        - encode newest useful visual sample and audio context
        - cancel stale work; prioritize Stop and user speech
        - stream partial useful answers
        - model proposals remain subject to local approval
```

## Remaining implementation phases

### AV1: Camera capture foundation
Code exists on this branch. Required before PASS: compile, unit tests, real camera instrumentation, permissions, lifecycle stop, image closure and bounded memory verification.

### AV2: model input and scheduler integration
Convert only the newest sampled YUV frame to a bounded JPEG or compatible tensor. Keep frame rotation/crop/stride correct. Add a latest-only inference request that uses the existing serialized LiteRT Conversation; cancellation must retire the native Conversation according to the pinned runtime contract. Do not queue inference requests.

### AV3: audio provider abstraction
Decouple UI/session state from the currently direct Nara call. Provide an adapter contract and at least one verified implementation. Do not make Nara a mandatory installation path. Streaming capability must be proven by observable partial events, not renamed chunk transcription.

### AV4: synchronized audiovisual fusion
Validate the CameraX sensor timestamp source and AudioRecord hardware timestamp. Map both to a common monotonic timeline or measure and correct their offset. Test audio/video correlation; do not compare unrelated clocks directly.

### AV5: interruptible background task continuity
Separate task checkpoints and task cancellation from a live media session. If capture continues while the app is backgrounded, the session must have a valid foreground service started while visible, correct Android 15 FGS type/permissions and a persistent notification. Tasks can outlive Activity state without silently restarting media capture.

### AV6: exact model/device qualification
Measure on ARM64 and on HONOR ALI-AN00: first partial speech update, first useful visual update, AV alignment, dropped frames/audio, queue depth, cancellation, memory peak, CPU/GPU, thermal and battery. Emulators are not HONOR performance evidence.

## Acceptance gates

| Gate | Required evidence |
|---|---|
| Video capture | CameraX ImageAnalysis frames, format/dimensions/rotation, sample/drop counts |
| Boundedness | Max copied bytes, queue depth <= 1, dropped frame wiping, no retained ImageProxy |
| Audio understanding | Partial and final events or an explicitly documented file/chunk limitation |
| AV synchronization | Clock source validation, offset/error measurement and paired media test |
| Latency | First partial audio, first visual update, first useful answer |
| Interruption | Stop/voice preemption, stale inference cancellation, no concurrent Conversation requests |
| Lifecycle | Permission deny/revoke, Activity recreation, notification, process death and no silent capture restart |
| Efficiency | RAM, CPU/GPU, thermal, battery, adaptive resolution/sample behavior |
| Privacy | Ephemeral media by default; no raw media/transcript in diagnostics or uploads |
| Physical device | Direct HONOR ALI-AN00 / Android 15 evidence distinct from emulator |

No video, AV, model, memory, performance or physical-device gate is claimed passed by adding source code alone.


## 2026-12-28 screen-sharing implementation update

The original sections above document the earlier CameraX live-analysis branch and remain as historical design/implementation context. The inspected PR #52 source adds the primary Android screen-sharing path separately:

- Android MediaProjection is owned by `ScreenCaptureService`; it requests foreground-service types for mediaProjection and, when requested, microphone.
- The service samples ImageReader output using a latest-image policy, bounds the longest edge to 1600 px, samples no faster than 2 FPS, and emits JPEG payloads no larger than 2 MiB.
- `ScreenFrameDelivery` and `ScreenFrame` provide a capacity-one handoff with explicit byte ownership and wiping.
- The UI retains the newest screen frame and only calls local LiteRT-LM after the user presses Analyze latest frame. This is one-frame-at-a-time analysis, not continuous AV reasoning.
- Microphone capture can coexist with the screen-share foreground service, but current Nara SAR processing remains completed-chunk transcription. No synchronized rolling AV context, partial streaming ASR, or barge-in is established.

**Acceptance boundary:** source presence does not qualify Android 15 grant/deny/revoke/resize/repeated-session behavior, simultaneous mic/screen lifecycle, real local model inference, or HONOR ALI-AN00/MagicOS 9 performance. These remain exact-head emulator and physical-device gates. See [ENGINEERING_COMPANION_AUDIT_2026-12-28.md](ENGINEERING_COMPANION_AUDIT_2026-12-28.md) and [ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md](ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md).
