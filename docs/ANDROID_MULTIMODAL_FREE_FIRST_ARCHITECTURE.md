# NEXUS Skydive — free-first Android multimodal AI architecture

**Decision date:** 2026-12-16  
**Target device:** HONOR ALI-AN00 / Android 15  
**Product policy:** no paid API, subscription, mandatory cloud inference or PC dependency  
**Status:** architecture decision and technology validation; implementation and device acceptance remain pending

## 1. Product definition

NEXUS Skydive must act like a native AI assistant that can understand what the user shows, says, records or imports. The product must support:
- Text conversation and contextual reasoning.
- Image and Android screen observation.
- Local video-file understanding, including scene changes, objects, on-screen content and spoken audio.
- Local audio-file understanding, including speech, language, speakers where supported, and environmental sound events.
- Explicit live camera and microphone sessions.
- Timestamp-aligned multimodal context and continuously refreshed observations.
- Incremental/streamed assistant responses rather than waiting for a complete response.
- An offline mode after model assets are present on the device.

A visible control without actual inference is not a completed feature. Model presence, initialization, successful inference and correct result rendering all require evidence.

## 2. Free-only policy and model licensing

The required runtime may not call paid hosted model APIs. No subscription, billing account, server deployment or PC is required.

The product must distinguish:
1. Open-source runtime libraries.
2. Open-weight models under a model-specific license.
3. External model repositories that require user account access or terms acceptance.

Candidate stack:

| Layer | Candidate | Role | Cost and license notes |
|---|---|---|---|
| Multimodal reasoning | LiteRT-LM Android + Gemma 3n E2B-IT int4 | Local text/image/audio reasoning; timestamped video frame sequence can be presented as visual context | Runtime source is Apache-2.0; model uses Google's Gemma terms, not an OSI-approved open-source license. Model files are gated and approximately 3.66 GB for the standard int4 artifact. No inference fee, but user must accept model terms and download the file. |
| Streaming speech | sherpa-onnx Android | Offline streaming ASR, VAD and related speech tasks | Apache-2.0 runtime; model licenses must be checked individually. |
| Audio event detection | MediaPipe Audio Classifier (optional) | Fast live sound category events independent of generative reasoning | Open runtime; selected model file and label metadata must be license-checked. AUDIO_STREAM mode is documented. |
| Live camera | CameraX | Camera preview and bounded image analysis | AndroidX library; OS camera permission and visible user control required. |
| Video-file decoding | Media3 / Android media codecs | Decode selected video and sample frames by timestamp; extract audio track for local transcription/analysis | Android media APIs/libraries; no cloud transcoding. |
| Live updates | Kotlin Flow / StateFlow | Partial transcript events, perception events, model token deltas and session status | Local app event stream; no network polling required. |

The model must be downloaded separately from the APK. On first setup, show:
- Exact model identifier and source.
- License and access-gate notice.
- Exact file size and SHA-256.
- Available free storage requirement with safe headroom.
- Wi-Fi-only default, pause/resume and cancel.
- User-visible delete/replace operation.
- Offline status after installation.

Never silently download several gigabytes or bundle the model into the APK. Do not redistribute a gated model without checking its terms.

## 3. Multimodal engine

### 3.1 Primary reasoning model

Prototype LiteRT-LM's Android Kotlin API with Gemma 3n E2B instruction-tuned int4. The official LiteRT-LM Android API exposes a Kotlin Engine/Conversation and multimodal message content including image bytes/files and audio bytes/files. Streaming response output can be collected as a Kotlin Flow.

The E2B model is the first candidate because Gemma 3n is designed for mobile-class devices and supports multimodal input. A candidate is not a final hardware selection. Do not assume the model's advertised capability automatically means acceptable latency, thermals or memory on this HONOR device.

### 3.2 Video representation

The Android application will decode video locally. It will not push every encoded frame into a language model at 24/30/60 FPS.

For a selected video:
1. Read duration, track formats, frame rate, orientation and audio-track availability.
2. Extract a representative thumbnail and sample frames at bounded timestamps.
3. Downscale frames to the model's supported dimensions and bound the number of frames per analysis batch.
4. Decode audio in short windows and run local VAD/ASR/audio-event recognition.
5. Attach timestamps to every frame, transcript segment and event.
6. Send a limited set of images plus timestamped transcript/audio context to the multimodal reasoning conversation.
7. Render a timeline summary, answer questions about the clip, and keep source timestamps so the user can jump back to evidence.

For a live camera:
- CameraX ImageAnalysis uses STRATEGY_KEEP_ONLY_LATEST to avoid an unbounded stale-frame queue.
- Use adaptive sampling, initially aiming for 1–2 inference frames per second rather than full frame-rate LLM analysis.
- Drop visual samples when inference is behind; preserve current preview responsiveness.
- Keep the camera preview independent from the slower reasoning path.

### 3.3 Audio representation

For live audio:
- Capture only after an explicit user action and RECORD_AUDIO permission.
- Start with a bounded PCM input path at the sample rate required by the chosen recognizer/model.
- Run VAD and streaming ASR on-device; publish partial and final transcript segments with timestamps.
- Optionally run local sound-event classification in a separate bounded stream.
- Keep short rolling audio windows in memory. Erase them after feature extraction unless the user chooses to save a recording.
- Do not store raw audio, transcript or speaker profile by default.

For audio in a video:
- Demux/decode the audio track locally.
- Keep timestamp alignment with video samples.
- Run the same offline recognizer and event pipeline as the live audio path.

### 3.4 A/V synchronization and reasoning

Every media event uses a monotonic session clock and a media timestamp. A bounded synchronization buffer associates:
- Video frame timestamp and image.
- Audio segment start/end timestamp.
- Transcript partial/final text.
- Audio event labels and confidence.
- Model observation/request ID and response deltas.

A multimodal reasoning request receives a compact, time-ordered context rather than the unbounded raw stream. Repeated identical frames/events are deduplicated. The context window is capped. Late observations are marked stale and cannot be used to justify a device action.

## 4. Meaning of real-time updates

"Real-time" means:
- Live partial speech transcription.
- Incremental sound-event detection.
- New sampled visual observations and detected scene changes.
- Timestamped event/timeline updates.
- Streaming assistant token output.
- Live task/session state changes through local flows.

It does not mean every camera frame receives a new generative answer. The visual sampling rate and reasoning interval adapt to measured latency, temperature, RAM pressure and battery level. The UI must show the timestamp and age of its latest observation so stale context is obvious.

## 5. Device profile and performance qualification

Third-party device records associate HONOR ALI-AN00 with the HONOR X50 and Qualcomm SM6450 / Snapdragon 6 Gen 1. A recent Geekbench record for this device reports Adreno 710 and approximately 11.19 GB memory, but benchmark records are not an authoritative inventory of this specific handset's RAM variant, firmware or available AI accelerators.

At first run, query Android for:
- Total/available memory and low-memory state.
- ABI/CPU features and core count.
- GPU/OpenCL/Vulkan capabilities as exposed.
- Storage space and filesystem limits.
- Battery state and thermal status.
- Camera formats/resolutions and microphone capabilities.
- Current model/runtime backend compatibility.

Do not assume Qualcomm NPU availability through LiteRT-LM. Start with a tested CPU backend and optional GPU backend, then benchmark before enabling any NPU-specific runtime. If the E2B model cannot sustain acceptable latency or memory use, keep a smaller offline audio model and lightweight vision models available and explicitly mark full multimodal reasoning as unsupported on that device profile until another compatible model passes.

The standard Gemma 3n E2B int4 LiteRT-LM file is approximately 3.66 GB. This is a model-download/storage figure, not a claim about peak RAM. Measure runtime memory separately. Do not promise continuous multimodal inference at a target FPS before the physical test.

## 6. Android permission and privacy model

Initial live A/V sessions are foreground-only:
- The user taps Start Live Session.
- Android camera and/or microphone permissions are requested separately with clear rationale.
- An in-app recording/vision indicator and a one-tap Stop action remain visible.
- Stopping terminates capture, closes the audio/video pipeline and clears rolling buffers.
- No auto-start after reboot or app launch.
- No background capture in the first milestone.

If background capture is later justified, implement a separately reviewed foreground-service lifecycle with the correct camera/microphone service types and permissions. Android 14+ requires foreground-service type declarations and corresponding permissions; camera and microphone use are subject to while-in-use restrictions. A service must not be launched from the background to bypass these restrictions.

The required on-device path does not request Internet permission for inference. Optional model downloads are an explicit, separately documented network feature. No screenshots, camera frames, audio, transcripts or prompts leave the device in local-only mode.

## 7. Implementation sequence

1. **Model catalogue and storage manager:** explicit model terms, model metadata, checksums, download/resume/cancel/delete, storage guard and offline readiness.
2. **Audio foundation:** permission UX, AudioRecord, VAD, streaming sherpa-onnx ASR, partial transcript UI, cancellation and resource cleanup.
3. **Audio understanding:** optional sound-event classifier and timestamped audio event feed; evaluate spoken-language accuracy in English, Burmese, Japanese and Chinese rather than assuming equal quality.
4. **Video-file analysis:** SAF/Photo Picker import, Media3 frame extraction, audio-track decode, timestamp alignment, bounded frame selection and multimodal question answering.
5. **Live camera:** CameraX preview, ImageAnalysis latest-frame strategy, adaptive sampling, explicit start/stop and thermal-aware pacing.
6. **A/V fusion and streamed reasoning:** persistent LiteRT-LM engine/conversation lifecycle, multimodal messages, bounded context, token streaming and evidence timestamps.
7. **Device qualification:** benchmark model load time, peak PSS/RSS, GPU/CPU utilization where available, frame latency, transcript latency, battery drain, thermal throttling and crash recovery on HONOR ALI-AN00.
8. **Privacy/security QA:** model download integrity, permission revocation, active-call interruption, screen off, process death, stop controls, no-network mode, memory buffer clearing and no unexpected media persistence.
9. **Release:** reproducible debug/release builds, APK signature/checksum, model terms notice, bundled dependency licenses and a separate model download manifest.

## 8. Release acceptance tests

A multimodal feature is accepted only after all relevant tests pass:

- Real speech file is transcribed locally and transcript timestamps are inspected.
- Live microphone produces partial and final updates; stopping capture terminates the recorder and clears buffers.
- Non-speech sound categories are recognized where a supported model exists; unsupported categories are not fabricated.
- Video file analysis produces timestamped frame observations and uses the accompanying audio track.
- The model correctly answers questions that require both an audio clue and a visual clue from a test clip.
- Live camera preview remains responsive while frame inference is slower; backlog remains bounded to latest frames.
- Live A/V timeline has monotonically ordered timestamps and visible staleness.
- The assistant streams partial output without blocking the Android main thread.
- Revoking camera/mic permission immediately closes the affected stream and presents a recoverable status.
- Airplane-mode inference works after all required local model assets are installed.
- No raw A/V upload, log leakage or silent persistent media storage occurs.
- Battery, thermal and peak-memory budgets are measured on the physical target device.
- Model license/terms, version, file size, SHA-256 and deletion behavior are verified.

## 9. Current implementation status

This document records the required architecture and candidate stack only. Alpha.13 has no microphone capture, camera capture, video decoder pipeline, audio recognizer, sound classifier, multimodal model, model download manager or real-time A/V event bus. No A/V capability receives acceptance points yet. The model stack must be prototyped and built in CI before it is merged into the app.
