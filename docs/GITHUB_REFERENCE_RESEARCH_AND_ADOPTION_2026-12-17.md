# GitHub Reference Research and Adoption Blueprint

**Research date:** 2026-12-17  
**Project:** NEXUS Skydive  
**Repository baseline:** feature/android-live-alpha14, previously verified at 2cef4fa7f92d1810ec86d8b0ab584376349d1662  
**Purpose:** Identify mature open-source projects with reusable Android, multimodal, realtime-agent, local-inference, tool-safety and evaluation work; define what NEXUS should adopt, adapt or avoid.

> This document records source research and an engineering adoption plan. It does not claim that third-party code, models, binaries or services have already been integrated. Any code reuse must be pinned to a reviewed commit, accompanied by license notices, and validated by NEXUS CI.

---

## 1. Executive decision

NEXUS should not become a clone of one GitHub project. It should combine proven components from several projects around the existing NEXUS Core control plane and native Android application.

The strongest references are:

1. **Google AI Edge Gallery** — best Android reference for LiteRT-LM model management, model import/download state, device-specific model selection, tool-calling demos, audio features and video-frame analysis. Its Android code is Apache-2.0.
2. **sherpa-onnx** — best directly reusable native Android speech layer for offline ASR, VAD and optional TTS. Its source is Apache-2.0 and it contains Kotlin/Java Android samples.
3. **Freefall** — best agent-architecture reference for a persistent live session, separate fast decision model, planner, streamed action dispatch, safety gate, stop behavior and detailed latency instrumentation. Its code is MIT, but the desktop platform implementation is not portable to Android.
4. **Operit AI** — strongest Android-native product reference for AccessibilityService tools, model/provider settings, permission controls, MCP, skills, workflow composition, memory and user-facing agent workspace. Its repository is LGPL-3.0; study its design first, do not copy substantial application code without a license review.
5. **Mobile-Agent / GUI-Owl** — useful research reference for mobile GUI perception, planner/executor/verifier roles, task progress, reflection, memory and Android UI benchmarks. The checked mobile deployment path uses ADB and a remote vLLM endpoint, so it is not a drop-in Android-only, zero-cost implementation.
6. **Pipecat** — useful reference for realtime voice/video processing pipelines, transport abstraction, event-driven processors and multi-agent handoff. The main runtime is Python and is not a direct Cloudflare Workers dependency.
7. **LiteRT-LM and LiteRT samples** — authoritative reference for on-device LLM/VLM inference, tool calling, accelerator qualification and model-specific benchmarks. NEXUS already uses LiteRT-LM, so these should guide qualification and implementation rather than trigger an unnecessary runtime rewrite.

The recommended product architecture is:

- NEXUS Core remains the authenticated control plane, durable task state, budget/quota authority and provider gateway.
- Android remains the native capture, user interaction, device-action and optional local-inference client.
- A timestamped media event pipeline joins local speech observations, sound events and sampled camera/video frames.
- A realtime conversational session is separate from the long-running task planner.
- A deterministic, fail-closed Android action gate remains the final authority for device actions.
- Optional local ASR/VAD and LiteRT-LM fallback improve privacy and resilience but do not become prerequisites for cloud chat.
- Zero-spend operation is enforced by server-side hard quotas and no silent paid fallback.

## 2. NEXUS baseline and constraints

The prior repository audit found:

- Main branch: 0d582c814bba57f349be75fd292d41519203a76d.
- Android development branch: feature/android-live-alpha14.
- Android source checkpoint: 2cef4fa7f92d1810ec86d8b0ab584376349d1662.
- Separate multimodal development branch: feature/android-live-multimodal-alpha1.
- Alpha.15 Android CI at the inspected checkpoint passed 42 JVM unit tests, lint and APK build/package checks.
- That CI did not prove installation/launch on the HONOR handset, successful Gemma inference, or working camera/microphone streaming.
- The Android manifest at the inspected checkpoint had no INTERNET permission or cloud client.
- The Android app used LiteRT-LM 0.20.1 and a CPU backend for the current local runtime path.
- The Alpha.15 model import copies a selected file into app-private storage, computes SHA-256 and uses an atomic active-model pointer. However, the import path did not compare the bytes to a trusted official model digest, and missing/negative OpenableColumns.SIZE caused the picker path to reject the file.
- The product documentation on that branch still described an Android-only/local-first product. The user's later product decision is cloud-first with a hard zero-spend default. Documentation and architecture contracts must be reconciled without rewriting historical reports.

User constraints that remain authoritative:

- Android phone is the primary and only required operator device.
- Do not require PC, desktop pairing, ADB, root or Shizuku for normal operation.
- Cloud-first architecture, but hard zero-spend default.
- Optional local model fallback; no model import required for cloud chat.
- Real camera, audio and video understanding, not placeholder UI.
- Explicit capture consent, visible indicators and immediate stop.
- The HONOR ALI-AN00 / Android 15 target must be tested directly before claiming device qualification.
- No hidden paid provider fallback or unbounded model usage.

## 3. Repository comparison and adoption matrix

| Project | Repository license | Relevant work | NEXUS decision |
|---|---|---|---|
| Google AI Edge Gallery | Apache-2.0 | Android LiteRT-LM, model manager, model downloads/import, custom model URLs, Agent Skills/MCP, FunctionGemma mobile actions, video moment analysis | Highest-priority code and design reference. Port only small, reviewed Android components that solve a NEXUS gap. |
| sherpa-onnx | Apache-2.0 | Android streaming/offline ASR, VAD, TTS, Java/Kotlin APIs, native runtime | Highest-priority optional Android dependency candidate for local speech processing. Validate model size, language quality, ABI and memory. |
| LiteRT-LM | Apache-2.0 | Android/iOS inference runtime, multimodal input, tool calling, CPU/GPU/NPU backend behavior | Retain current runtime; use its current Android API and benchmark guidance. Do not upgrade without a compatibility test. |
| LiteRT samples | Apache-2.0 | End-to-end on-device multimodal, voice assistant, camera, decision and model benchmark examples | Reference implementation and test methodology for local inference and device qualification. |
| Freefall | MIT | Persistent live multimodal session, planner/decider separation, stream deduplication, action safety, cancellation, telemetry | Adopt architecture patterns and selected algorithms. Do not copy macOS ScreenCaptureKit/Swift/Rust desktop code into Android. |
| Operit AI | LGPL-3.0 | Android-native agent product, AccessibilityService operations, tool permissions, model configuration, MCP, skills and memory | Study product and permission architecture. Avoid substantial source copying until LGPL obligations are reviewed. Do not adopt its optional root/Shizuku paths as requirements. |
| Operit2 | AGPL-3.0 | Cross-device CoreNode/Host capability design, task handoff, synchronized durable context, plugin/skill contracts | Architecture study only. Do not copy AGPL implementation into NEXUS without explicit license approval. It is also labeled a preview with evolving interfaces. |
| Mobile-Agent / GUI-Owl | MIT repository code; model and dataset terms must be checked separately | Mobile GUI grounding, planner/executor/verifier roles, progress, reflection and AndroidWorld evaluation | Use agent decomposition and evaluation ideas. Do not use its PC/ADB deployment as NEXUS's runtime. Do not assume GUI-Owl weights are MIT-licensed or suitable for the handset. |
| Tencent AppAgent | MIT | App exploration, app-specific knowledge and grid-based target grounding | Historical research reference only. Its README requires PC/ADB and paid multimodal model access; last observed push was 2025-03-19. |
| Pipecat | BSD-2-Clause | Realtime audio/video event pipelines, transport/provider abstraction, multi-agent coordination and Android client SDK documentation | Learn the pipeline contracts and realtime processing. Do not embed its Python server runtime in Cloudflare Workers. |
| LiveKit Android Agent Starter | MIT | Native Android voice client and token-server integration pattern | Optional transport reference only. Requires an agent and token service plus a LiveKit media server/cloud path; not automatically zero-cost. |

Repository links:

- https://github.com/google-ai-edge/gallery
- https://github.com/k2-fsa/sherpa-onnx
- https://github.com/google-ai-edge/LiteRT-LM
- https://github.com/google-ai-edge/litert-samples
- https://github.com/walidboulanouar/freefall
- https://github.com/AAswordman/Operit
- https://github.com/AAswordman/Operit2
- https://github.com/X-PLUG/MobileAgent
- https://github.com/TencentQQGYLab/AppAgent
- https://github.com/pipecat-ai/pipecat
- https://github.com/livekit-examples/agent-starter-android

## 4. Detailed findings and what to adopt

### 4.1 Google AI Edge Gallery — model manager and multimodal Android reference

Repository: https://github.com/google-ai-edge/gallery  
License: Apache-2.0  
Relevant Android source paths:

- Android/src/app/src/main/java/com/google/ai/edge/gallery/data/ModelDownloadInfo.kt
- Android/src/app/src/main/java/com/google/ai/edge/gallery/data/ModelDownloadStatus.kt
- Android/src/app/src/main/java/com/google/ai/edge/gallery/data/ModelDownloader.kt
- Android/src/app/src/main/java/com/google/ai/edge/gallery/data/LiteRtLmModelDownloader.kt
- Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/modelmanager/ModelDownloadPlanner.kt
- Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/modelmanager/ModelImportDialog.kt
- Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/agentchat/AgentTools.kt
- Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/mobileactions/MobileActionsViewModel.kt
- Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/videomomentfinder/VideoMomentFinderViewModel.kt

Useful implementation ideas:

1. Model download state is explicit: not downloaded, partial, in progress, unzipping, succeeded, failed and unavailable.
2. Model metadata can represent an unknown static size and record a discovered runtime size later.
3. Download planning accounts for remaining bytes, partial downloads, ZIP expansion, other downloads already in flight and free-storage shortfall.
4. Downloader behavior is an interface, allowing a runtime-specific implementation and cancellation.
5. Agent tools are registered behind a tool interface and use action channels to report work/results.
6. Video Moment Finder copies the selected video through a safe content URI stream, extracts metadata and thumbnails, accounts for fragmented MP4 files, samples frames by windows and stores timestamps.
7. FunctionGemma-powered Mobile Actions demonstrates small-model tool selection as a distinct task from general conversational reasoning.

Important caveat: the Gallery code should not be treated as a complete fix for NEXUS's model integrity requirements. The inspected URI import helper can represent unknown size as 0 and the shown import flow calculates progress from that size; it is not evidence that every imported model is checked against an official SHA-256 manifest. NEXUS should preserve its own stronger content verification and atomic model activation.

NEXUS adoption:

- Adapt its model download state model and in-flight storage reservation logic.
- Support unknown declared file size by counting bytes during bounded streaming copy; do not reject a file solely because a document provider omits OpenableColumns.SIZE.
- Keep NEXUS's trusted model manifest and official digest comparison.
- Add pause/resume and retry only when the downloader can actually resume.
- Keep old working model selected until the new file passes size, digest and runtime validation.
- Adapt timestamped window-based video extraction and fragmented-MP4 normalization, but keep the first live-camera implementation independent from heavy LLM inference.
- Consider a small-model/local-decider lane only after measuring memory use on the HONOR target.

### 4.2 sherpa-onnx — native Android local speech layer

Repository: https://github.com/k2-fsa/sherpa-onnx  
License: Apache-2.0  
Relevant Android examples include:

- android/SherpaOnnxSimulateStreamingAsr/
- android/SherpaOnnxVad/
- android/SherpaOnnxVadAsr/
- android/SherpaOnnxTtsEngine/
- android/SherpaOnnxAar/

Capabilities include offline/streaming speech recognition, VAD, TTS and related speech processing. The Android source exposes Kotlin/Java APIs, including a VAD API that accepts float PCM samples and emits detected speech segments. The sample configurations use 16 kHz audio and can be configured for CPU execution.

NEXUS adoption:

- Define a small SpeechEngine interface so NEXUS does not couple its UI or session system to sherpa-onnx classes.
- Add an optional Sherpa implementation for local VAD and streaming ASR.
- Use the phone microphone through Android AudioRecord with explicit RECORD_AUDIO permission.
- Keep a bounded PCM ring buffer and publish partial/final transcript events with monotonic timestamps.
- Run inference on a dedicated dispatcher; expose cancellation and deterministic native-resource release.
- Download model files separately, show exact model size/license/languages and validate their hashes.
- Keep model assets out of the APK and Git repository.
- Test Burmese, English, Japanese and Mandarin separately; never infer language quality from a model's broad language list.
- Measure native library size, model size, cold start, real-time factor, PSS/RSS, thermal impact and battery use on the target phone before enabling it by default.

Do not bundle a large ASR model by default. The library and its model weights have different size and licensing implications.

### 4.3 Freefall — realtime agent architecture and safety

Repository: https://github.com/walidboulanouar/freefall  
Inspected source checkpoint: 8fc22dd0255aebf05d1aa777dd2920ebdcdd472a  
License: MIT

Relevant source:

- src/freefall/live/agent.py
- src/freefall/live/base.py
- src/freefall/live/gemini.py
- src/freefall/live/openai.py
- src/freefall/brain/loop.py
- src/freefall/brain/stream_guard.py
- src/freefall/decide/base.py
- src/freefall/decide/local.py
- src/freefall/safety/gate.py
- src/freefall/safety/killswitch.py
- src/freefall/telemetry.py

Adopt:

- Persistent realtime session interface with audio, frames, text, tool calls and explicit close/cancel operations.
- Independent fast decision backend and slower general planner.
- Bounded structured action outputs rather than unrestricted text execution.
- Stream deduplication and ordering protection so retransmitted deltas do not repeat actions.
- Action-level risk checks, a deterministic policy floor and user confirmation for irreversible operations.
- Immediate user takeover and cancellation.
- Six-stage latency instrumentation: observation, transport, inference, dispatch, application response and feedback.

Do not adopt:

- macOS ScreenCaptureKit, Swift, CoreGraphics or desktop input injection as Android dependencies.
- A paid BYOK runtime as the default NEXUS operating mode.
- The claim that a live-preview implementation proves production live media reliability.

The inspected Freefall README labels Live mode as a preview. Its inspected CI run also had platform-specific failing jobs, so its architecture is a reference, not a qualification certificate.

### 4.4 Operit AI — Android product and capability architecture

Repository: https://github.com/AAswordman/Operit  
License: LGPL-3.0

Relevant source:

- app/src/main/java/com/ai/assistance/operit/core/tools/defaultTool/accessbility/AccessibilityUITools.kt
- app/src/main/java/com/ai/assistance/operit/ui/permissions/ToolPermissionSystem.kt
- app/src/main/java/com/ai/assistance/operit/data/preferences/ModelConfigManager.kt
- app/src/main/java/com/ai/assistance/operit/data/mcp/MCPLocalServer.kt
- app/src/main/java/com/ai/assistance/operit/core/tools/mcp/MCPServerConfig.kt

The project demonstrates a broad Android agent product: cloud and local model configuration, tools, UI automation, browser integration, MCP, extensions, workflows and memory. Its permission model includes ALLOW, ASK and FORBID, with ASK as the default for unknown tools.

NEXUS adoption:

- Build an explicit per-tool permission registry with DENY / ASK / ALLOW semantics.
- Default new and unknown tools to ASK.
- Make capability availability depend on Android permission state and device support.
- Use AccessibilityService to obtain semantic UI nodes first, then use screenshot/vision grounding only as a fallback.
- Keep actions typed, scoped and validated before dispatch.
- Expose model configuration by task role, not a single global model only.

Do not copy the complete app or its large modules without reviewing LGPL-3.0 obligations. Do not require Shizuku, root or ADB for the NEXUS release. Accessibility and ordinary Android APIs must remain the normal path.

### 4.5 Operit2 — cross-device durability concepts

Repository: https://github.com/AAswordman/Operit2  
License: AGPL-3.0; preview-stage interfaces

Useful concepts:

- CoreNode capability descriptions.
- Host abstraction between agent logic and platform capabilities.
- Explicit handoff boundaries.
- Persisted task facts and context before another node continues.
- Clear separation between synchronized durable state and live processes that cannot be migrated.

NEXUS can use the conceptual boundary: persist a task checkpoint and tool result before allowing recovery or continuation. NEXUS is currently Android-first, so a general multi-device mesh is not a release priority.

Do not copy AGPL code into NEXUS without explicit license approval.

### 4.6 Mobile-Agent / GUI-Owl — mobile GUI agent reasoning and evaluation

Repository: https://github.com/X-PLUG/MobileAgent  
Repository license: MIT; check model weights and data licenses independently.

The v3.5 design presents agent roles including planner, executor, verifier and notetaker, along with long-horizon memory, progress management, reflection and GUI grounding. The repository includes AndroidWorld evaluation code and accessibility-forwarding utilities.

Limitations for NEXUS:

- The inspected mobile deployment instructions require a computer/ADB connection.
- The example deployment calls a model service through a configured API endpoint.
- Large GUI-Owl model weights are not a suitable assumed local runtime for the HONOR phone.
- Model weights do not automatically inherit the source repository's MIT license.

NEXUS adoption:

- Use its task decomposition and verification concepts.
- Build an Android-only acceptance suite with deterministic scenarios and screenshots.
- Evaluate Accessibility node extraction and visual fallback separately.
- Add post-action verification: action dispatched does not mean action succeeded.
- Maintain an explicit task progress model and checkpoint after each verified step.

Do not import the ADB runner as a runtime dependency.

### 4.7 Pipecat — realtime pipeline architecture

Repository: https://github.com/pipecat-ai/pipecat  
License: BSD-2-Clause

Pipecat provides an event/pipeline-oriented design for realtime voice and multimodal systems, transports, STT/TTS/LLM service adapters, structured flows and multi-agent handoff.

NEXUS adoption:

- Learn from its modular processor pipeline and transport/provider abstractions.
- Represent audio chunks, video frames, transcripts, assistant deltas, tool calls and cancellation as typed events.
- Keep transport, recognition, reasoning and speech output as separate processors.
- Consider multi-agent handoff only after the single live conversation path is reliable.

Do not add the Python Pipecat runtime inside the existing Cloudflare Worker. NEXUS already has a JavaScript Worker and Durable Object control plane. An additional always-on Python service would increase hosting and operational complexity and could break the zero-spend goal.

### 4.8 AppAgent — app exploration and target grounding

Repository: https://github.com/TencentQQGYLab/AppAgent  
License: MIT

It demonstrates app-specific exploration, task knowledge and a grid overlay for ambiguous screen targets. It is useful as an older research reference for how agents learn unfamiliar app interfaces.

The checked README requires PC/ADB and a paid multimodal model API path. Its observed last push was 2025-03-19. Prefer current Android accessibility and GUI-agent research over copying its deployment scripts.

### 4.9 LiveKit Android Agent Starter — media transport reference

Repository: https://github.com/livekit-examples/agent-starter-android  
License: MIT

The starter demonstrates a native Android client connecting to an agent using a token server. It is useful if NEXUS later selects a WebRTC/SFU-based media transport.

However, a working deployment still needs an agent, secure token issuance and a media server or hosted LiveKit service. The starter does not make those services free. Do not add LiveKit as a required dependency until a self-hosted/free deployment, Android resource impact, network reliability and operational costs are demonstrated.

## 5. NEXUS target design informed by the research

### Android perception layer

- CameraX capture and preview.
- AudioRecord capture.
- Optional local sherpa-onnx VAD/ASR.
- Media3/MediaExtractor for video file processing.
- Adaptive video frame sampling.
- Timestamped observation/event stream.
- Bounded queues and explicit backpressure.

### Realtime session layer

Create a provider-neutral LiveSession interface with:

- connect(session config)
- sendAudio(timestamp, PCM)
- sendVideoFrame(timestamp, encoded frame)
- sendText(text)
- receiveEvents()
- sendToolResult(call ID, result)
- cancelResponse()
- close()

Model capabilities must be declared individually. A model that accepts image requests must not be advertised as supporting continuous video. A transcript engine must not be advertised as full environmental audio understanding.

### Intelligence lanes

1. **Fast decision lane:** deterministic rules first; optional tiny local classifier for intent/risk/turn decisions only after handset benchmarks.
2. **Realtime conversation lane:** streams the user's audio/video context and returns partial transcripts, observations and streamed conversational responses.
3. **Planner lane:** handles longer multi-step work and uses NEXUS Core task/checkpoint facilities.
4. **Verifier lane:** checks action results against UI state or tool results; never assumes success from a tool call.
5. **Memory lane:** stores approved conversation/task facts and compacts context within explicit size/retention limits.

### Action and tool lane

- Use Android AccessibilityService and native Intents/Media APIs.
- Define a typed DeviceAction schema.
- Enforce permission, scope, risk, approval, session and freshness rules before dispatch.
- Keep emergency stop independent of the model.
- Use the existing NEXUS Core controlled tool gateway where appropriate.
- Add MCP/skills only behind server- and client-side permission controls.

### Cloud control plane

Extend the existing NEXUS Core Worker/Durable Object architecture rather than creating a second scheduler.

- Device enrollment and revocation.
- Session authorization.
- Provider routing.
- Free quota reservation and settlement.
- Rate limits and concurrency limits.
- Idempotency and cancellation.
- Durable task/event state.
- No provider secret in APK.
- No automatic paid fallback.

A long-lived media plane is a separate deployment decision. Cloudflare Workers should initially handle authentication, signaling/control, routing and task state. If true low-latency bidirectional media needs an SFU or persistent media server, prove the hosting and zero-spend story before selecting it.

## 6. Implementation backlog — recommended order

| Priority | Work | Reference | Acceptance evidence |
|---|---|---|---|
| P0 | Add this third-party research and license inventory to the project | All references | Reviewed documentation committed; no runtime changes |
| P1 | Harden model import/download state machine | Google AI Edge Gallery + existing NEXUS LocalModelStore | Unknown-size URI import; streaming byte cap; available-storage and in-flight reservation checks; trusted SHA-256 match; interrupted copy recovery; atomic activation; tests |
| P1 | Introduce SpeechEngine abstraction and evaluate sherpa-onnx | sherpa-onnx | Android compile; unit/instrumentation tests; actual microphone VAD/ASR benchmark; model license/size; measured target-device memory/latency |
| P1 | Create shared timestamped MediaObservation model | Google AI Edge Gallery + Freefall | Audio/video event ordering tests; monotonic clock; bounded queues; stale event rejection |
| P2 | Implement video-file indexing and sampling | Google AI Edge Gallery Video Moment Finder | Test clips; timestamped sampled frames; audio-track alignment; fragmented-MP4 tests |
| P2 | Implement LiveSession provider interface and streaming event protocol | Freefall + Pipecat | Mock transport tests; reconnect/cancel/dedup tests; live provider qualification |
| P2 | Add independent decision/verifier lane | Freefall + Mobile-Agent | Fast-path latency metrics; deterministic safety tests; post-action verification tests |
| P2 | Add Android accessibility observation/action adapter | Operit + Mobile-Agent | UI-node mapping tests; screen-coordinate fallback; action permission tests; user takeover |
| P3 | Add typed skills/MCP capability registry | Google Gallery + Operit concepts + NEXUS Core gateway | Schema validation, per-tool permission state, audit and revocation |
| P3 | Add task memory/context compaction and checkpoint recovery | Google Gallery + Operit2 design concepts + NEXUS Core | Long-conversation compaction tests; restart/recovery tests; bounded memory |
| P3 | Build Android GUI/agent evaluation suite | Mobile-Agent / AndroidWorld methods | Scripted app tasks, verifier checks, failure/recovery metrics, real-device report |

Do not start P1 and P2 simultaneously without isolating branches and defining interfaces first. Keep each integration behind a small interface and feature flag.

## 7. What should be copied, adapted, learned or rejected

### Directly reusable after review

- Apache-2.0 sherpa-onnx Android library/API as an optional dependency.
- Small Apache-2.0 utilities from Google AI Edge Gallery where they solve a concrete gap and do not bring unwanted service dependencies.
- MIT/BSD-2-Clause sample client code or adapters where dependencies, Android versions and security fit.
- Freefall MIT stream guard / timing concepts after adapting the design to typed Android actions and NEXUS session events.

Every source copy must retain the applicable copyright/license notice and be recorded in the third-party inventory.

### Learn and reimplement natively

- Operit's permission registry and Android agent workspace patterns.
- Mobile-Agent planner/executor/verifier/reflection patterns.
- AppAgent app exploration and target-grounding approach.
- Pipecat event-driven realtime processing architecture.
- Operit2 durable task handoff semantics.

### Do not import as a NEXUS dependency now

- Operit2 AGPL implementation.
- Operit LGPL application modules without a license review.
- Desktop-only macOS/Windows/Linux capture and input code from Freefall.
- ADB/PC orchestration from Mobile-Agent/AppAgent.
- Pipecat's Python server runtime inside Cloudflare Workers.
- LiveKit server/cloud deployment before proving a zero-spend media path.
- GUI-Owl/large VLM checkpoints as assumed local HONOR models.
- Any model file whose separate model license, checksum, size and device requirements are not verified.

## 8. Third-party license and supply-chain rules

Repository code license does not automatically license model weights, datasets, fonts, images, native binaries or generated assets.

Before adding any code or binary:

1. Pin repository and commit.
2. Record exact file paths copied or dependency coordinates added.
3. Read the applicable license and NOTICE files.
4. Check transitive dependency licenses.
5. Check model and dataset terms separately.
6. Add required license/NOTICE files.
7. Update the project dependency inventory/SBOM.
8. Record SHA-256 for downloaded model and native artifacts.
9. Run license and vulnerability scans.
10. Keep imported code isolated so it can be removed or upgraded safely.

LGPL-3.0 and AGPL-3.0 require special review; do not treat them as MIT/Apache equivalents.

## 9. Explicit non-goals

- Do not replace NEXUS Core with Freefall, Operit, Operit2, Pipecat or OpenHands.
- Do not turn NEXUS into a desktop-first or cross-platform rewrite.
- Do not make ADB, root or Shizuku mandatory.
- Do not bundle multiple large local models.
- Do not promise unlimited free cloud inference.
- Do not use a mock as proof of realtime media functionality.
- Do not claim local ASR language support without testing.
- Do not claim 30 FPS AI reasoning.
- Do not send all camera frames continuously when adaptive sampling is sufficient.
- Do not silently upload raw audio/video or retain it by default.

## 10. Definition of done for this research-driven adoption phase

This research phase is complete when:

- The candidate matrix and license inventory are committed.
- The architecture map is linked from the Alpha.16 planning/QA documentation.
- Each proposed dependency has a version/commit, license and purpose.
- The team chooses one first implementation slice: model import hardening or local ASR integration.
- A dedicated branch and draft PR isolate the work from the current Android baseline.
- No third-party source, model or dependency is claimed as integrated until build/test evidence exists.

Runtime adoption is complete only after the individual backlog items pass their acceptance tests and the actual HONOR target is qualified.

## 11. Primary source links

- Freefall repository and source: https://github.com/walidboulanouar/freefall
- Operit Android agent: https://github.com/AAswordman/Operit
- Operit2 architecture: https://github.com/AAswordman/Operit2
- Google AI Edge Gallery Android source: https://github.com/google-ai-edge/gallery/tree/main/Android
- Gallery model download planner: https://github.com/google-ai-edge/gallery/blob/main/Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/modelmanager/ModelDownloadPlanner.kt
- Gallery model import flow: https://github.com/google-ai-edge/gallery/blob/main/Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/modelmanager/ModelImportDialog.kt
- Gallery video moment finder: https://github.com/google-ai-edge/gallery/blob/main/Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/videomomentfinder/VideoMomentFinderViewModel.kt
- sherpa-onnx: https://github.com/k2-fsa/sherpa-onnx
- sherpa Android streaming ASR sample: https://github.com/k2-fsa/sherpa-onnx/tree/master/android/SherpaOnnxSimulateStreamingAsr
- LiteRT-LM: https://github.com/google-ai-edge/LiteRT-LM
- LiteRT samples: https://github.com/google-ai-edge/litert-samples
- Mobile-Agent: https://github.com/X-PLUG/MobileAgent
- AppAgent: https://github.com/TencentQQGYLab/AppAgent
- Pipecat: https://github.com/pipecat-ai/pipecat
- LiveKit Android Agent Starter: https://github.com/livekit-examples/agent-starter-android
- NEXUS Skydive Android branch: https://github.com/Bochishido/nexus-skydive-project/tree/feature/android-live-alpha14
