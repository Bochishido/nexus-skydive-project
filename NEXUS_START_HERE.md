# NEXUS SKYDIVE — CANONICAL CONTINUATION HANDOFF

**Snapshot date:** 2026-12-20  
**Repository:** Bochishido/nexus-skydive-project  
**Product:** NEXUS Skydive Android  
**Package:** `com.bochishido.nexus.skydive`  
**Target:** HONOR ALI-AN00 / Android 15 / ARM64  
**Current development version:** 0.1.0-alpha.32 (integration branch; CI pending)  
**Current integration branch:** `feature/gotcha-observation-adoption`  
**Current branch head at handoff creation:** `d5b4c4136a21488ac0ca6fb8c5fd9d701431b494`  
**Base:** Nocturne Observatory head `ab948c736da18c45a0ab9b69ffd88e7f23701c46`

## Operating instructions

1. Refresh the live head of `feature/alpha29-bounded-offline-asr` and exact-head Android/Node CI before editing.
2. Continue from the latest verified Android implementation branch, not `main`. `main` still carries the historical/legacy tree and does not contain the current Android module.
3. Do not merge all open draft PRs together. This branch is a child of Nocturne; reconcile the draft branch graph deliberately.
4. Preserve existing LiteRT-LM, chat history, Nara SAR, Nara TTS, Core client, CameraX and Nocturne UI work.
5. Do not infer Android runtime success from compilation or JVM tests. Keep physical HONOR acceptance evidence-gated.
6. Do not claim unsupported live voice, live video, screen sharing, general app automation or native HONOR Capsule behavior.
7. Keep the app free-first: no mandatory paid APIs, no hidden billing and no automatic paid fallback.
8. Never upload model weights, user recordings, personal photos, tokens or secrets to GitHub.

## Latest implementation checkpoint

Alpha.29 adds bounded offline Nara SAR backpressure. Alpha.30 adds model startup/first-token performance summaries. Alpha.31 adds a Gotcha-referenced, independently implemented one-shot accessibility text observer. Alpha.32 adds Box/LiteRT-LM-inspired local tool calling with automatic tool execution disabled and explicit per-request approval.

- New `BoundedAudioChunkQueue<T>` implements a synchronized bounded FIFO.
- Offline Nara SAR allows one active decode and one pending completed chunk.
- Chunks that exceed the one-item pending capacity are rejected and counted rather than retained without bound.
- Accepted chunks are transcribed sequentially.
- PCM WAV arrays are zeroed after processing, rejected input, queue clear, disabling offline ASR and lifecycle cleanup.
- Three queue unit tests cover FIFO/capacity, draining and invalid capacity.
- Version and CI artifact identity are updated to Alpha.29 / versionCode 29.

**Current validation boundary:** Node CI has passed on `d5b4c4136a21488ac0ca6fb8c5fd9d701431b494`. Android CI for that exact head was still running at the last status check. Do not mark Alpha.29 CI-qualified or distribute an APK until that exact-head Android workflow succeeds and its artifact/checksum are inspected.

## Implemented source capabilities

- Native Kotlin / Jetpack Compose app with Nocturne Observatory UI.
- LiteRT-LM 0.20.1 local text-chat streaming, cancellation and bounded history.
- Local selected image input with bounded normalization and temporary-file cleanup.
- Nara SAR local **chunked** 1–10 second ASR; Alpha.29 bounded one-item backlog. Not streaming.
- Optional user-consented Core Worker Whisper request/response transcription. Not streaming and no verified billing-plan check.
- Nara TTS offline voice packs, manual Speak/Stop and optional completed-reply readout. Not live token-streaming TTS.
- CameraX foreground preview and one-shot still input. Not video.
- Core task-plan proposals only.
- LiteRT-LM `ConversationConfig(automaticToolCalling=false)` with bounded NEXUS tool descriptors. Model tool calls are routed to the Approvals UI; only individually approved, allowlisted requests run. `open_installed_app` requires the device-action gate. Pending approvals survive Activity recreation in the ViewModel but are intentionally not persisted across process death. Interrupted requests are never replayed; if the process ends after an approved action dispatch but before its result is saved, the outcome is reported as unknown and must be checked manually.
- AccessibilityService: one-shot user-requested external-window text observation with bounded extraction and editable/password-value omission. Approved app launch is available only with an armed session gate; no click, typing, or scroll executor is included.
- Execution gate/emergency stop state, but no general device action executor.

## Device and model constraints

- Model import ceiling: 3,000,000,000 bytes.
- LiteRT-LM memory admission currently requires available RAM >= model file size + 1 GiB. It is a heuristic, not a measured fit guarantee.
- LiteRT-LM uses a dedicated native dispatcher, CPU-first backend and private cache directory. Do not switch GPU/NPU or raise admission limits without measured target-device qualification.
- The currently referenced Gemma 3n candidate is above the app's file import ceiling according to earlier project documentation. Verify exact downloadable artifact metadata before recommending it; do not assume it can be imported.
- The user's device has previously shown low available RAM during model tests. Always measure current available memory on device.

## Release and acceptance status

- No production release has been published.
- Debug CI APKs use a generated debug signing identity; production signing and upgrade continuity are not configured.
- No current-head physical HONOR ALI-AN00 runtime acceptance has been captured.
- Android-only acceptance remains **0/100** until installation, real model output, device permissions, UI, camera/audio behavior, performance and stability are evidenced on the target device.
- No full live duplex voice, VAD, MediaProjection screen sharing, continuous video/A/V fusion, general app operator or durable task journal is complete.

## Next milestones (priority order)

1. Complete Alpha.29 exact-head Android CI and inspect its XML test counts, lint report, APK signature, SHA-256 and uploaded artifact.
2. Update the Android acceptance register with the Alpha.29 source/CI evidence while keeping runtime points at 0/100.
3. Profile local model SHA verification, cold/warm initialization and first-token latency; measure memory/thermal/battery on HONOR. Do not make unsupported GPU/NPU changes.
4. Add a separately tested lightweight VAD gate and evaluate streaming ASR runtimes. Preserve Nara SAR for Burmese until a streaming model is demonstrated to support Burmese/code-switching.
5. Build true streaming voice turn-taking: partial hypotheses, VAD, end-of-turn, TTS streaming, barge-in, echo handling and cancellation.
6. Add MediaProjection screen sharing, continuous CameraX frame sampling, local video decoding and timestamped audio/video fusion.
7. Implement the Android operator as separate observation, planner, policy/approval, execution, verifier and durable journal layers. Fail closed on service disconnect, stale target or lost approval.
8. Add instrumentation/UI tests, emulator install/launch, HONOR screenshots/logs/performance, then release signing and reproducible production package.

## Useful project records

- [Android app engineering guide](android/README.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Alpha.29 bounded offline ASR QA](docs/ALPHA29_BOUNDED_OFFLINE_ASR_QA.md)
- [Nocturne Observatory design research](docs/NOCTURNE_OBSERVATORY_DESIGN_RESEARCH.md)
- [Android-only product scope](docs/ANDROID_ONLY_SCOPE.md)
