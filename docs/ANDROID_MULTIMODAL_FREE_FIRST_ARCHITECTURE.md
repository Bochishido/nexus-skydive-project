# NEXUS Skydive — free-first Android multimodal AI architecture

**Decision date:** 2026-12-16  
**Target device:** HONOR ALI-AN00 / Android 15  
**Product policy:** no paid API, subscription, mandatory cloud inference or PC dependency  
**Status:** Architecture and Alpha.15 local text runtime foundation implemented; real-model/device acceptance pending

## 1. Product definition

NEXUS Skydive is intended to become a native Android AI assistant with local text reasoning, image understanding, audio understanding, video-file analysis, explicit live camera/microphone sessions, timestamp-aligned A/V context and streamed incremental responses. A visible control without real inference is not an accepted feature.

## 2. Free-only policy and model licensing

The required runtime may not call paid hosted model APIs. No subscription, billing account, server deployment or PC is required. Runtime libraries, model weights and model-specific terms must be distinguished. Gated model weights require user review and acceptance of their terms.

Candidate stack:
- LiteRT-LM Android + Gemma 3n E2B-IT int4 for local text/image/audio reasoning. LiteRT-LM runtime is Apache-2.0; the Gemma model uses Google's Gemma terms, not an OSI-approved open-source model license. The model file is gated and must be supplied/downloaded separately.
- sherpa-onnx Android for offline streaming ASR/VAD (selected model licenses must be reviewed).
- Optional MediaPipe Audio Classifier for non-speech sound events (model licenses must be reviewed).
- CameraX for explicit camera preview and bounded image analysis.
- Media3 / Android codecs for local video frame/audio decoding.
- Kotlin Flow / StateFlow for timestamps, partial transcripts and response deltas.

No model weights, credentials, private model files or user media are committed to GitHub. Do not silently download multi-gigabyte assets or redistribute gated weights without checking their terms.

## 3. Current Alpha.15 local inference implementation

The Android application pins `com.google.ai.edge.litertlm:litertlm-android:0.20.1`. The import flow uses Android SAF to copy a selected `.litertlm` file into private storage with bounded buffering, size/storage checks, byte-count/SHA-256 validation, content-addressed model naming and an atomic active metadata pointer. Before model initialization, SHA-256 is recomputed.

The runtime owns one LiteRT-LM Engine and Conversation on a dedicated single-thread dispatcher. A mutex serializes initialization, streamed requests, cancellation, Conversation replacement and disposal. `sendMessageAsync(contents, maxOutputToken)` is used with the pinned Android API. The UI has a text-only diagnostic smoke-test control. A bounded accumulator filters to model-authored text and distinguishes empty output, normal completion, display truncation and interruption.

LiteRT-LM v0.20.1 Flow cancellation only detaches the Kotlin collector, so the runtime explicitly calls `Conversation.cancelProcess()`. The native contract says a cancelled Conversation is poisoned and must not be reused; Alpha.15 disposes it and creates a fresh Conversation before the next request. The runtime is retained across Activity configuration changes by a ViewModel and is disposed on final screen removal. A subsequent shutdown-race fix ensures native cancellation still runs when Activity teardown and inference cancellation happen concurrently.

Android also reports allocatable private storage and available/total RAM. It blocks model initialization when Android reports low memory and handles out-of-memory errors explicitly. These diagnostics do not guarantee the model will fit. CPU is the conservative default pending HONOR measurements.

**Acceptance boundary:** Alpha.15 has CI evidence for source compilation, 42 JVM unit tests, lint and APK package/signature/checksum verification (source checkpoint `81d3fac`). No compatible model has yet been imported and run to produce a real response on an Android device. The later runtime shutdown-race fix at `87c3e3b` requires its own final Android CI verification. Engine initialization alone does not prove text generation.

## 4. Video representation

Decode video locally. Do not feed every encoded frame at 24/30/60 FPS into a language model. For selected video:
1. Read duration, formats, frame rate, orientation and audio tracks.
2. Extract a representative thumbnail and sample bounded frames by timestamp.
3. Downscale to model-supported dimensions and cap the number of frames per batch.
4. Decode audio in short windows and run local VAD/ASR/audio-event detection.
5. Attach timestamps to every frame, transcript segment and event.
6. Send a limited set of frames plus timestamped text/audio context into the local reasoning conversation.
7. Render source-linked timeline summaries.

For live camera:
- CameraX ImageAnalysis with `STRATEGY_KEEP_ONLY_LATEST`.
- Start around 1–2 inference frames/second and adapt to measured latency/thermal state.
- Drop stale frames when inference is busy; keep preview responsive.
- Keep camera preview independent of slower reasoning.

These are planned, not implemented capabilities.

## 5. Audio representation

For live audio, request RECORD_AUDIO only after explicit user action. Capture bounded PCM windows, run VAD and streaming ASR locally, publish partial/final transcript segments with timestamps, optionally classify sound events, and clear raw rolling buffers after feature extraction unless the user saves a recording. For audio in video, demux/decode locally and preserve media timestamps.

No audio capture or ASR pipeline is implemented in Alpha.15.

## 6. A/V synchronization

Use a monotonic session clock and media timestamps. Associate video frame time/image, audio window start/end, partial/final transcript, event labels/confidence, request ID and response deltas. Keep context bounded, deduplicate repeated events and mark stale observations. No timestamped A/V event bus or fusion layer is implemented in Alpha.15.

## 7. Device profile and performance qualification

Query Android for total/available memory, low-memory state, ABI/CPU features, GPU/accelerator capabilities, allocatable storage, battery and thermal status, camera/microphone formats and runtime backend availability. Do not assume HONOR NPU access through LiteRT-LM. Start CPU-first and benchmark; do not infer performance from unrelated device benchmarks.

The standard Gemma 3n E2B int4 model file is multi-gigabyte. This is storage, not peak RAM. Measure model-load peak PSS/RSS, generation latency, thermal throttling and battery drain on the physical HONOR ALI-AN00 before accepting model compatibility.

## 8. Android permission and privacy model

Live A/V sessions must be foreground-only in the initial implementation, explicitly user-started, visibly indicated and stoppable. Permissions are requested separately. Stopping closes capture and clears rolling buffers. Do not auto-start capture. No network permission exists in the current Android manifest; no cloud inference client is included. Future model download, if added, must be a separately disclosed user-controlled workflow.

## 9. Implementation sequence

1. **Model catalogue/storage:** explicit terms, metadata, checksums, download/resume/cancel/delete, storage headroom and offline readiness.
2. **Local text inference:** real model import, validation, engine initialization and a real streamed text answer; cancellation/retry and lifecycle recovery.
3. **Audio foundation:** permission UX, AudioRecord, VAD, streaming offline ASR, partial transcript, cleanup.
4. **Audio understanding:** optional sound classifier and timestamped event feed; evaluate English, Burmese, Japanese and Chinese quality separately.
5. **Video-file analysis:** local frame extraction, audio decode, bounded samples and timestamp alignment.
6. **Live camera:** CameraX preview, latest-frame policy, adaptive sampling and explicit controls.
7. **A/V fusion:** bounded timestamped context, single-flight reasoning and streaming responses.
8. **Device/privacy qualification:** benchmark HONOR memory, thermal, battery, latency, cancellation, process death, airplane mode and no media upload.
9. **Release:** reproducible APK, signature/checksum, model license notice, bundled dependency licenses and separate model manifest.

## 10. Release acceptance tests

- A real compatible model is imported and SHA-verified.
- LiteRT-LM initialization succeeds on Android.
- A real text prompt returns model-authored streamed output.
- Cancel stops native generation; a fresh Conversation answers a subsequent request.
- Activity rotation does not lose or leak the native runtime.
- Live microphone/camera permissions and stop behavior work.
- Video and audio-file analyses run locally with timestamps.
- A/V fusion preserves order and does not retain raw media unexpectedly.
- Airplane-mode inference works after model assets are installed.
- No raw A/V upload or silent persistent media storage occurs.
- Battery, thermal, peak memory and latency are measured on HONOR ALI-AN00.
- Model license, version, file size, SHA-256, storage and delete behavior are verified.

## 11. Current acceptance status

Alpha.15 implements the Android local model import/runtime foundation, native streaming/cancellation lifecycle, bounded response display and JVM unit coverage. **Real model inference has not yet been demonstrated on an Android device**, and the final shutdown-race fix requires CI verification. Camera, microphone, ASR, video decoding, A/V fusion and live perception remain future work. No A/V capability receives acceptance credit yet.
