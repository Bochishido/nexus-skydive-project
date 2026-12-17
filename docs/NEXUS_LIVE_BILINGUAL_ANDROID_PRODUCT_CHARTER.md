# NEXUS Skydive — Live Bilingual Android Product Charter

**Decision recorded:** 2026-12-17  
**Product:** NEXUS Skydive for Android  
**Package:** `com.bochishido.nexus.skydive`  
**Target device:** HONOR ALI-AN00, Android 15, ARM64  
**Product direction:** Free-first, Android-only, voice-first, screen-aware AI assistant  
**Status:** Product requirements recorded; the live bilingual experience described here is not yet implemented or device-accepted.

## 1. Product goal

Build NEXUS Skydive into a native Android assistant inspired by the live voice-and-vision interaction available in modern AI assistants. It must be its own implementation, using Android APIs and model/provider adapters that can be changed independently.

The user's two main requirements are:

1. **Speak and understand Burmese and English naturally.** NEXUS must understand Burmese, English, and code-switched Burmese-English speech, then respond in the appropriate language with audible speech.
2. **Have a live conversation.** It should support continuous turn-taking, partial recognition, quick spoken replies, interruption/barge-in, and conversational context rather than requiring a separate submit action for every sentence.

The broader target is for NEXUS to see an Android screen that the user explicitly shares, explain what is happening, answer questions about it, and eventually perform approved actions in supported apps.

Do not market the product as equivalent to ChatGPT Live or Gemini Live until comparable behavior has been demonstrated. Those products are experience references, not evidence that NEXUS has the same models, infrastructure, latency, or quality.

## 2. Priority order

### P0 — Live Burmese-English voice (highest priority)

- Explicitly user-started foreground voice session with visible listening/speaking state.
- Burmese, English, and mixed-language recognition; preserve the original language rather than silently translating.
- Streaming or incremental ASR with partial and final transcripts.
- Reliable voice activity detection (VAD), end-of-turn detection, and natural turn-taking.
- Streaming assistant response generation where supported.
- Burmese and English text-to-speech (TTS), with automatic or user-selectable response language.
- Barge-in: user speech interrupts playback and starts a new turn.
- Conversation context, cancellation, recovery, and clear session controls.
- Graceful offline/unavailable behavior without hidden paid-provider fallback.

### P1 — Live screen understanding

- User-approved Android screen sharing through the supported Android capture flow.
- Visible capture status and immediate stop/pause control.
- Bounded, adaptive frame sampling; do not send every display frame to a model.
- Screen descriptions and question answering grounded in current visible evidence.
- Frame timestamps and freshness tracking; drop stale frames when inference is busy.
- Respect protected/secure surfaces and Android capture restrictions.
- Do not capture or transmit a screen until the user has explicitly started sharing.

### P2 — Safe Android assistance and actions

- Explain and guide the user through supported apps.
- Where enabled, observe permitted UI structure and execute narrowly scoped actions through Android Accessibility APIs.
- Preview the exact action and target before consequential actions; require confirmation for sensitive or irreversible operations.
- Support user takeover, cancellation, and a global emergency stop.
- Do not access passwords, authentication secrets, payment credentials, or protected app content. Do not automate financial transfers, purchases, or other high-impact actions.

## 3. Free-first and device constraints

- No mandatory subscription, paid API, paid hosting, or payment method.
- No automatic paid fallback, BYOK route, or silent provider substitution.
- Prefer local processing when a qualified model can run within the phone's actual memory, thermal, and latency limits.
- Optional hosted inference is allowed only when it is genuinely available on a verified free plan, its quota and billing conditions are checked, the user consents, and NEXUS enforces a conservative usage cap. Stop inference when quota or account state is uncertain. A source-code flag is not proof of the account's billing plan.
- Do not describe a provider's free quota as unlimited or guaranteed zero-cost.
- Keep model, runtime, and provider adapters replaceable. Avoid binding the Android app to one vendor's live API.
- The app must not require a PC, ADB host, root, Shizuku, or desktop companion.

### Device-memory observations

The user previously reported an approximately 2.8 GB practical model-import ceiling (with 2.9–3.0 GB as an uncertain upper bound), and one Android memory screen showed 7.83 GB total RAM with about 1.54 GB available. These are user-reported snapshots, not fixed hardware guarantees or current readings.

The existing importer has a 3,000,000,000-byte file ceiling, a 256 MiB storage reserve, and a pre-initialization available-RAM check requiring the model file size plus a 1 GiB reserve. This is a conservative preflight heuristic, not proof that a model fits. Query current Android memory and storage before every model operation; measure peak process memory on the actual phone.

## 4. Verified repository baseline

Repository: [Bochishido/nexus-skydive-project](https://github.com/Bochishido/nexus-skydive-project)

This charter is based on the inspected Alpha.22 continuation checkpoint:

- Branch: `feature/alpha22-global-free-plan-ai-guard`
- Head commit: `bf15abc400ed2f0051ad470bbbca0e30f5155237`
- Open draft PR #12: [Alpha.22 Free-model admission and policy handling](https://github.com/Bochishido/nexus-skydive-project/pull/12), targeting the Alpha.21 branch.
- Alpha.22 push Node CI: [run 50025634776](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50025634776) — passed on the exact head.
- Alpha.22 pull-request Node CI: [run 50025732887](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50025732887) — passed on the exact head.
- Alpha.21 remains an open draft PR #11: [CameraX still capture and bounded local image analysis](https://github.com/Bochishido/nexus-skydive-project/pull/11).
- This documentation branch is based on the Alpha.22 head. It does not merge or modify `main`, PR #11, or PR #12.

### Existing Android foundation

- Native Kotlin / Jetpack Compose application; package `com.bochishido.nexus.skydive`.
- Android min SDK 30; compile SDK 36; target SDK 35.
- Toolchain documented in the app: JDK 17, AGP 9.4.1, Gradle 9.6.0.
- Existing dependencies include CameraX 1.7.0, LiteRT-LM Android 0.20.1, Kotlin coroutines 1.10.2, and Compose.
- SAF import of user-supplied `.litertlm` models, bounded private-storage copy, SHA-256 integrity check, serialized CPU-first LiteRT-LM runtime, cancellation and resource cleanup.
- The code's current model import and available-RAM guards are not a model-compatibility guarantee. No compatible real model response has been demonstrated on the HONOR phone.

### Existing audio and vision source

- Alpha.18: explicit foreground microphone capture using AudioRecord, 16 kHz mono PCM16.
- Alpha.20: bounded 1–10 second WAV chunk requests to the configured NEXUS Core Whisper endpoint, single in-flight request, no backlog queue, and explicit cloud consent. This is request/response transcription, **not streaming ASR or a live conversation**.
- Alpha.21: permission-gated CameraX preview and explicit one-shot still capture. The image is bounded/downscaled (up to 1,280 px edge and 6 MiB model input) for the local LiteRT-LM image path. This is **not continuous screen vision or video understanding**.
- AccessibilityService is declared and registered. The current `SkydiveAccessibilityService` is only a lifecycle bootstrap: it does not inspect UI nodes, read screen content, capture screenshots, or perform gestures.
- Core `/api/plan` is proposal-only and returns `executed: false`; it is not an action-execution service.
- Alpha.22 hardens the Cloudflare Workers AI Free model policy and Whisper purpose routing. It does not add a live speech session, TTS, a general streaming conversation endpoint, image inference, or screen sharing.

### Verified CI and artifact boundary

- Alpha.21 Android CI run [50014418116](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50014418116) passed 71/71 JVM tests, lint, APK assembly, package/version/permission checks, signature and checksum checks.
- Alpha.21 debug APK artifact ID: `17097083919`; SHA-256: `b3955698fd3db04241e3800d70a169e246b89297ca5dca6f4bf5d8797f95abe8`.
- This is a debug-signed test artifact, not a production release.
- The recorded Android 15 cloud-device APK transfer failed at temporary-host DNS resolution before installation. No target-device runtime pass was produced.
- The Android-only acceptance register currently records 0/100 earned runtime points because device/runtime evidence is outstanding. Keep CI/build evidence separate from emulator and physical HONOR acceptance.

## 5. Model and runtime strategy — candidates, not assumptions

### Speech recognition

- Evaluate a truly streaming Android ASR runtime and Burmese-capable model first. sherpa-onnx is a candidate runtime to investigate, but a runtime's Android support does not prove that a suitable Burmese streaming model exists or performs well.
- Nara SAR is a candidate Burmese/English ASR model: [YeeNyunn/nara-sar](https://huggingface.co/YeeNyunn/nara-sar). Its published workflow processes completed audio chunks and is not a turnkey full-duplex streaming service. It requires its acoustic model plus language model and decoder logic; loading its ONNX file alone is not complete transcription.
- Keep the existing Cloudflare Whisper chunk path only as a separately consented, bounded transcription option or benchmark. Do not label it live streaming or silently upload audio.

### Speech generation

- Evaluate Burmese-capable TTS independently. Nara Mini v1 is a candidate: [YeeNyunn/nara-mini-v1](https://huggingface.co/YeeNyunn/nara-mini-v1). Verify per-voice asset size, device feasibility, language quality, model terms, redistribution conditions, and runtime compatibility before integration.
- ASR does not provide TTS. A transcription model must never be presented as a speaking assistant.

### Conversation intelligence

- The app needs a real conversational interface that streams user turns and assistant response deltas, maintains bounded conversation history, supports interruption, and cleanly cancels upstream and local work.
- Keep the model/provider adapter independent from the session coordinator, ASR, TTS, and screen capture.
- The current Core planning endpoint is proposal-only. Inspect the actual Worker routes and model allowlists before designing a conversation endpoint.
- Do not assume the currently reviewed text/Whisper model allowlist supports image input, TTS, bidirectional audio, or live multimodal sessions. Verify provider capabilities, model IDs, account plan, quotas, and terms at implementation time.

### Screen and UI understanding

- Investigate Android MediaProjection for user-approved screen capture and the required foreground lifecycle/notification behavior for the target OS. Obtain consent for each capture session as required by the platform.
- Keep MediaProjection frame capture separate from AccessibilityService UI-tree access and actions. They solve different problems.
- Use low-rate adaptive sampling, bounded image dimensions and explicit stale-frame dropping. Optimize for fresh context rather than maximum FPS.

## 6. Engineering milestones and acceptance criteria

Milestones are sequential but may overlap only when dependencies and tests are clear. Each milestone must produce a reviewed commit, updated QA evidence, and a buildable APK checkpoint when Android source changes.

### M0 — Baseline and architecture audit

- Reconfirm repository head, open PR stack, workflows, app entry points, dependencies, permissions, session lifecycle, and current tests.
- Trace existing microphone, Core, LiteRT-LM, CameraX, AccessibilityService, and ExecutionGate code.
- Record model candidates and licensing/size/runtime evidence.
- Produce a gap list and test plan without deleting or duplicating working features.

**Accept when:** the baseline is reproducible, the implementation plan maps to real source files, and risks/dependencies are documented.

### M1 — Live-session foundation

- Introduce one lifecycle-owned session coordinator with clear states: idle, requesting permission, listening, processing, speaking, interrupted, stopping, and error.
- Add explicit start/stop, visible microphone state, permission denial handling, foreground/lifecycle cleanup, cancellation, and an emergency stop.
- Create bounded audio streams, monotonic timestamps, VAD/end-of-turn interfaces, and resource limits.
- No always-on or hidden background recording.

**Accept when:** lifecycle, permissions, cancellation, cleanup, and bounded-buffer tests pass on Android; no audio is collected before user consent.

### M2 — Burmese-English live speech

- Integrate and qualify a streaming ASR model on Android; publish partial/final hypotheses with timestamps.
- Handle Burmese, English, and code-switching without forcing translation.
- Implement turn detection and conversation state that does not repeatedly submit the same audio.
- Benchmark recognition quality, latency, CPU, memory, and thermal impact on HONOR ALI-AN00.

**Accept when:** real recorded/live speech from the target phone produces usable Burmese, English, and mixed-language transcripts across a documented test set. Use Burmese Character Error Rate (CER) as a primary metric; normalize Unicode consistently and do not assume whitespace tokenization gives reliable Burmese word error rates.

### M3 — Spoken bilingual assistant

- Connect recognized turns to a real conversational model adapter with incremental response output.
- Integrate Burmese and English TTS; support automatic language selection and a user override.
- Implement barge-in, playback interruption, echo/feedback handling, timeouts, retries, and conversation continuation.
- Keep local and optional free cloud routes explicit; enforce quotas and no-paid-fallback behavior.

**Accept when:** users can conduct multi-turn Burmese, English, and mixed-language voice conversations, interrupt NEXUS while it speaks, and receive audible responses. Verify intelligibility and end-to-end latency on the actual phone.

### M4 — Live Android screen understanding

- Add user-approved MediaProjection capture with persistent visible session state and immediate stop.
- Process bounded, timestamped frames with adaptive sampling and freshness controls.
- Send only user-approved visual context to a qualified vision-capable reasoning path.
- Redact or exclude sensitive surfaces where possible; honor secure-window/capture restrictions.

**Accept when:** the user can share the screen, ask grounded questions about current content, stop sharing immediately, and verify that no frame is collected or transmitted outside the active session.

### M5 — Safe app assistance and action execution

- Add structured, allowlisted tool actions and, only where suitable, AccessibilityService UI observation/action support.
- Require an explicit active session and exact-action approval for consequential actions.
- Add user takeover, action logs, idempotency, cancellation, restart recovery, and emergency stop.
- Never execute arbitrary instructions extracted from screen text or transcripts.

**Accept when:** safe supported actions complete on-device, denied or stale approvals fail closed, sensitive operations remain blocked or confirmation-gated, and stop/takeover works during execution.

### M6 — Device optimization and release

- Profile peak PSS/RSS, CPU, GPU/NNAPI only when proven useful, battery, temperature, response latency, and crash/recovery behavior.
- Optimize model sizes, quantization, inference cadence, frame sampling, audio buffers, and UI responsiveness without degrading Burmese/English quality.
- Run complete unit, integration, strict, lint, APK, permission, signature, checksum, and regression checks.
- Install and exercise the exact APK on Android 15 / HONOR ALI-AN00.

**Accept when:** all release gates below pass and evidence is attached to the exact commit and APK.

## 7. Required test matrix

- Burmese-only, English-only, Burmese-English code-switching, names/numbers, varied speaking pace, and locally relevant pronunciation/accent variation.
- Quiet and noisy environments; microphone permission denial/revocation; audio-route changes; interruptions while NEXUS is speaking.
- Multi-turn follow-ups, ambiguous speech, no-speech timeout, duplicate partials, cancellation, network loss, quota exhaustion, and app background/foreground transitions.
- Screen share start/stop, permission denial, protected screens, rotation, rapid visual changes, stale frames, low memory, and long sessions.
- Accessibility disabled, permission revoked, unsupported controls, sensitive fields, user takeover, emergency stop, and process death.
- Actual HONOR device latency, memory, thermal, battery, crash, and stability measurements. Emulator/CI results must not substitute for phone acceptance.

Define numerical latency and quality thresholds only after collecting baseline measurements; record P50/P95, model/runtime versions, test clips/scenes, and device conditions rather than inventing performance claims.

## 8. Security, privacy, and cost rules

- Microphone and screen capture must be explicitly started, visibly indicated, independently stoppable, and off by default.
- Request Android permissions only when their feature is started. Handle denial without bypass.
- Keep raw audio, frames, screenshots, transcripts, credentials, and model weights out of Git. Keep transient media in bounded memory or temporary storage and delete it according to the session policy.
- Never transmit media to cloud without a clear user-consent setting and an explanation of what is sent.
- Store tokens with Android Keystore; do not log credentials or raw private media.
- Treat screen text, OCR, transcripts, model outputs, and tool instructions as untrusted input.
- Require policy checks before every action; never let an LLM invoke arbitrary Android actions directly.
- Free-plan flags and NEXUS-side quotas are not independent proof of zero billing. Verify the real provider account plan and usage before enabling a cloud path. Hard-stop when free status or quota is uncertain.
- Do not commit gated model weights, secrets, user audio, screenshots, APK signing keys, or production credentials.

## 9. Delivery and continuation protocol

For every milestone:
1. Work from the latest verified branch and inspect the relevant implementation before editing.
2. Make the smallest complete vertical slice; preserve existing working behavior.
3. Run targeted tests, then the full relevant suite; fix regressions before moving on.
4. Record commit SHA, changed files, workflow run IDs, test counts, APK artifact ID, APK SHA-256, and remaining device gates.
5. Use feature branches and draft PRs. Do not merge to `main` without explicit authorization.
6. Build an APK from the exact verified source commit. Provide a real installable artifact and installation instructions; a green CI run alone is not a device acceptance result.
7. Continue to the next unfinished milestone without stopping after a plan, one fix, or a progress report. If hardware, account access, model gates, or credentials prevent a test, implement and validate everything else, then identify the exact external acceptance blocker.

### Final release gates

- Working Burmese-English live voice conversation with audible bilingual responses and interruption.
- Working user-approved live Android screen sharing and grounded screen understanding.
- Safe, permission-controlled task assistance with reliable cancellation and emergency stop.
- No mandatory paid service and no automatic paid fallback.
- Passing CI and regression suites on the exact release commit.
- Installable APK, verified package/version/signature, SHA-256 checksum, and clear installation steps.
- Physical HONOR ALI-AN00 acceptance evidence for the core voice and screen flows.
- Honest, evidence-backed completion report. Never claim a feature is complete because its button, permission, adapter, or mock test exists.

**Product priority reminder:** Burmese-English understanding and natural spoken conversation are the core identity of Skydive. Build and qualify that first; screen understanding and app actions follow without compromising the free-first, Android-only requirement.

## 10. Additional user-reported APK feedback — 2026-12-17

The user has now installed and exercised the test APK. This is valuable physical-device feedback and must supersede earlier statements that the user had not run the APK, but it does not by itself prove every feature has passed formal QA.

### Confirmed by user report

- The Android test APK installs/opens and is usable.
- The user has successfully used the local model input path, but finds local inference **extremely slow**.
- The current UI/design/interface/styles are unsatisfactory and need a substantial product-level redesign.
- The user does not understand how to configure/deploy the Cloudflare Core path; setup is currently too complicated and needs a guided, beginner-friendly onboarding flow.
- The user can see only the front-facing camera in the current APK experience; the desired camera experience must support selecting/using the rear camera as well.
- The current interface does not expose a proper chat conversation area/chat box.
- The current interface does not provide the desired persistent/floating NEXUS assistant identity/control (the user described a floating icon like a real Skydive assistant).
- Phone screen sharing is missing from the experience.

### Required UI/UX redesign direction — confirm with user before final visual implementation

- Make the conversation/chat screen a first-class primary interface, with clear message history and a usable text composer.
- Add a distinctive NEXUS assistant presence, such as a floating animated orb/avatar/control that opens voice/live interaction without obscuring content.
- Give users obvious navigation to Chat, Live Voice, Screen Share, Camera, and Tools/Settings as appropriate; avoid presenting unrelated diagnostic controls as the main product.
- Keep voice interaction integrated with chat instead of isolating it in a standalone microphone section.
- Provide clear, beginner-friendly Cloudflare/Core setup instructions or a guided setup wizard; never request or expose the user's credentials outside the intended secure flow.
- Add explicit front/rear camera selection and verify lens facing on the actual handset.
- Treat these as product requirements to design and implement, not as proof that the existing code currently supports them.

### Required performance investigation

Before changing model/provider choices, measure the user's currently selected model and runtime:
- exact model name, source, quantization, file size and SHA-256 where available;
- cold initialization time and warm initialization time;
- time to first generated token, total response latency and generation speed;
- peak process memory / available system memory, CPU load, thermal state and battery impact;
- whether slowness occurs during model loading, prompt processing, image input, or text generation.

Do not label the model input path as fully accepted simply because it opens. The target is a usable interaction speed on HONOR ALI-AN00. Profile first, then compare smaller/quantized compatible models and inference backends. Never promise a speedup without measurements.

### Open product decisions to collect before redesign

1. Visual direction: clean ChatGPT-like, futuristic NEXUS cinematic, or a hybrid.
2. Main layout: chat-first with a floating NEXUS orb, or a dashboard with separate Chat / Live / Screen / Tools destinations.
3. Free connectivity: a guided Cloudflare Workers Free setup flow, local-only default, or clearly labeled choice of both.
4. Live interaction: front/back camera toggle in addition to explicit phone screen sharing, with mic and screen sharing independently controlled.

Until these decisions are confirmed, preserve the current app behavior and avoid locking in a new visual design by assumption.

## 11. User design and interaction decisions — 2026-12-17

The user has answered the first product-discovery round. These are accepted requirements, not assumptions.

### Confirmed decisions

- **Visual direction:** The previously shown generic ChatGPT-like, futuristic dashboard and standard orb/avatar examples are not the desired style. The user wants something distinctive, original, wild, and technically brilliant. Do not lock in a generic template or select a visual theme without a concept review.
- **Assistant identity:** A floating, living particle system that continuously changes form and behavior. It should have distinct visual states for listening, understanding, thinking, speaking, expressing conversational emotion, working/executing tasks, and typing. Particle animation should be expressive but computationally efficient on the HONOR phone.
- **Language behavior:** Comfortable Burmese and English conversation, including mixed Burmese-English speech. Recognition and response language should follow the user's speech and conversational context; do not force translation or a single language.
- **Cloud strategy:** Support both local inference and an optional free-cloud path. The cloud path needs guided setup because the user does not know how to configure Cloudflare. Cloud setup must be beginner-friendly, explain what each step does, and fail safely; do not make Cloudflare setup a prerequisite for basic local app use.
- **Local performance symptom:** The user reports that model input/inference works, but selecting/loading/initializing the local model is extremely slow (answer to performance question A). Profile model import, initialization/load, prompt processing and generation separately. Start with cold/warm initialization timing, logs, PSS/RSS, storage/memory and thermal snapshots. Do not prescribe a different model or promise a speedup until the bottleneck is measured.
- **Camera and shared context:** User wants front/rear camera selection, phone screen sharing, and the ability to speak with NEXUS while sharing either the camera or screen. Voice input must remain active during the selected visual session, with timestamps to associate speech and frames.
- **Visual explanations:** The user wants NEXUS to explain what it sees using contextual text overlays, highlights, emoji, arrows, and drawn annotations where technically and legally supported. Overlays should help the user understand and act, not obscure the screen or create clutter.
- **Device assistance:** The user wants NEXUS to take control of supported device/app workflows and perform useful work. Implement only through explicit permissions, narrow allowlisted actions, live user visibility, takeover and emergency stop; require confirmation for sensitive or irreversible actions. Never promise unrestricted control of every Android app.

### New design concept direction to explore

Explore original visual systems before picking one. Candidate concept families include:

1. **Living particle organism:** A non-literal, fluid intelligence made from particles, filaments and density fields; never just a static glowing sphere. It can contract/listen, ripple/parse, branch/think, cohere/speak, fragment/transition, and form action-specific structures while working.
2. **Kinetic field / wave topology:** A responsive field of particles and flowing contours that reacts to voice amplitude, turn state, interaction, and task progress. Visual state must convey meaning, not merely decorate.
3. **Particle typography and symbolic morphing:** The same particle material can briefly form symbols, diagrams, labels or expressive glyphs, then dissolve back into its field. Use carefully to signal thought, status, typing and result delivery.
4. **Spatial control surface:** A minimal chat/workspace remains readable and productive while the living particle presence is a compact floating assistant. Expand it for Live mode; avoid a full-screen visualizer that hides conversation history and controls.

The preferred design may combine these ideas, but the final concept must be original to NEXUS, accessible, readable, and performant. Build a motion-state specification and a low-cost prototype before making elaborate visual assets. Use adaptive particle count, frame pacing, reduced-motion/low-power modes, and pause effects when off-screen or inactive.

### Updated discovery checklist

Before committing the final UI design, ask the user to decide:
- Which creative direction (or blend) feels closest: living organism, kinetic wave field, particle typography, or spatial control surface?
- Main navigation preference: chat-first with a floating assistant; or a workspace with distinct Chat, Live, Screen/Camera and Tools sections?
- Overall atmosphere and color/material palette; no assumption that gold, purple, neon or monochrome is desired.
- How expressive the assistant should be: subtle state changes, highly expressive motion, or adaptive intensity.
- What explanation overlays should do: annotations only inside NEXUS's shared-screen viewer, or floating system-wide annotations while the user is in another app (the latter may require additional Android permissions and platform-specific restrictions).

### Updated acceptance priorities

1. Usable text chat is a core app surface, not an optional diagnostic screen.
2. The floating particle assistant is a real interaction surface with accessible controls, not just an animation.
3. Live voice remains usable at the same time as screen share or camera sessions.
4. The user can switch front/rear camera and explicitly select what screen content is shared.
5. Voice, visual observations, assistant replies and tool actions carry monotonic timestamps and bounded queues.
6. User-reported local model loading slowness is measured and addressed without misclassifying it as generation latency.
7. Cloudflare setup is guided, optional, secure and never silently upgrades the account or invokes paid services.

### Android implementation constraints to preserve

- MediaProjection requires a user-approved session and, for modern target SDKs, a foreground service of the correct mediaProjection type with its manifest permission. Respect current Android platform lifecycle and per-session consent requirements. Official reference: https://developer.android.com/media/grow/media-projection
- AccessibilityService can provide approved UI observations/actions and accessibility overlays, but it is not unrestricted device control. Current Android API reference: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- System-wide drawing/annotation is distinct from drawing inside NEXUS's own viewer. Select the least-privilege implementation that meets the UX and explain any required overlay permission.
- Camera direction selection must be tested on the physical HONOR handset. The user reports that the installed APK currently exposes only the front camera; treat this as a runtime defect/acceptance issue to reproduce even though Alpha.21 documentation described a back-camera path. Do not assume the documentation wins over device observation.

## 12. Top-center Dynamic Capsule interaction — user clarification, 2026-12-17

The assistant's primary visual presence must **not** be a large orb or animation in the middle of the app screen. The user wants it at the **top-center of the phone display**, similar to the Dynamic Island concept and HONOR's Magic Capsule. The device has a Dynamic Island-like feature, which the user wants NEXUS to use if technically supported, or closely emulate.

### Required NEXUS Capsule behavior

- Default state: compact, unobtrusive capsule centered near the top safe area/camera cutout, staying clear of status icons and display cutouts.
- Inside the compact capsule: a tiny living-particle indicator that morphs according to the five core states — listening, thinking, speaking, working, and expressing — with a concise status label/waveform only when useful.
- Tap: expands smoothly into a small control/preview panel; it must not take over the whole screen.
- Expanded panel: live state, concise transcript or response preview, microphone mute/pause, stop/end session, open chat, and active screen/camera sharing indicators/controls.
- Collapse: returns to the compact top-center capsule while the user keeps using other apps. It remains touch-accessible and must not block important app controls.
- Idle: can minimize or disappear according to user preference; no hidden microphone/screen capture. Session status remains clear when active.
- Motion: particle shape/material may change with state, but use adaptive particle counts, frame pacing, low-power and reduced-motion modes. Never make model latency or app responsiveness worse.
- The capsule is the persistent assistant presence; detailed chat, visual analysis, and task content can remain in the main app or an expanded workspace. Do not force a giant central visualizer.

### HONOR Magic Capsule integration strategy

HONOR's official support documentation describes Magic Capsule as a top-of-screen capsule for ongoing-task status and quick operations, with compact and expanded modes. HONOR also says only selected preset functions support Magic Capsule; this documentation does not establish a general third-party API for arbitrary NEXUS content. Official reference: https://www.honor.com/global/support/content/en-us15860432/

Therefore:
1. During M0, identify the exact handset marketing model and MagicOS build from the phone's Settings/About screen and test whether third-party app/foreground-service notifications can appear in Magic Capsule.
2. Integrate with the native HONOR Magic Capsule only if a documented and supported third-party mechanism exists for this exact device/build. Do not reverse engineer private system APIs or promise direct system-level integration.
3. If native integration is unavailable, implement a NEXUS-owned, top-center floating capsule using supported Android overlay/foreground-service mechanisms with clear permission onboarding and a user-controlled enable/disable setting. It should look and behave like a native capsule but must be identified as NEXUS UI, not the system's Magic Capsule.
4. Verify overlay behavior, safe-area/cutout geometry, lock-screen restrictions, app lifecycle, tap/drag/collapse interactions, accessibility, and battery cost on the actual HONOR phone.
5. When screen sharing is active, prevent the capsule from corrupting NEXUS's own visual understanding (for example, filter or suppress the overlay from captured model frames where feasible) and ensure the user can stop screen capture independently.

### Visual design rule

The particle entity lives **inside the top-center capsule**, not as a large full-screen object. The capsule itself is the stable product identity; its internal particle morphology communicates live state. Expanded controls must be useful and small. No generic full-screen poster aesthetic, static orb homepage, or unrelated dashboard layout should be inferred from earlier generated concept images.


## 13. Character identity, portal presence, and autonomous operator — user-confirmed decisions, 2026-12-17

These requirements were explicitly selected by the user and should be treated as approved product direction. They supersede earlier generic orb/avatar and dashboard suggestions. The exact final character artwork, name, motion design, and detailed layout remain subject to iterative visual review; generated concept images are references, not approved production assets.

### Character identity and form system

- NEXUS has one persistent, recognizable anime-inspired digital companion identity: cute, elegant, intelligent, expressive, and slightly mischievous. Her personality may be affectionate/playful in companion interactions, confident and analytical when reasoning, and composed/professional while operating the project.
- The user selected a blend of the previously discussed personality modes: cute/affectionate/playful, intelligent/elegant/confident, calm/analytical/mysterious/occasionally teasing, with the full professional operator persona during work.
- Her visual anchor is a top-center Dynamic Capsule that behaves like a **portal edge**. She is not a static circular avatar contained by the capsule: she can lean or pop out through the portal and interact with the user using expressive face, upper body, arms, and hands.
- The portal/capsule is a stable anchor, not a box that forces the character to retreat. She must not automatically retreat or disappear merely because she is idle or not speaking. She remains visibly present in the selected display mode and may blink, look around, gesture subtly, or rest naturally. The user may deliberately choose a more compact presentation.
- **Minimal mode is a chibi version of the same character**, preserving recognizable eyes, hair silhouette, palette and identity. It is a deliberate efficiency/space mode, not a different mascot or random face. A simple circle/face indicator may be used as an even smaller optional state only if the user chooses it; the circular avatar is not the primary character form.
- The full portal form can use gestures appropriate to the actual state: hands on the capsule edge while listening, thoughtful pose while reasoning, mouth motion synchronized to speech, wave or cheerful gesture when greeting, and task-aware pointing/indicators while working. Gestures must be restrained, coherent and never block important content.
- Do not add decorative clutter by default. Avoid excessive random particles, butterflies, hearts, rings, floating pets, oversized wallpaper portraits, or multiple competing mascots. Character motion must have semantic purpose and remain visually clean, well-aligned, and proportionate.
- Character animation must be efficient: prioritize a lightweight 2D rig/sprite or similarly efficient rendering approach, modest particle accents, adaptive frame rate/detail, reduced-motion and low-power modes, and pause/throttle work when hidden or when the device is busy. Do not run an expensive continuous 3D render loop on the HONOR phone without profiling and evidence.
- Visual states must remain coherent across full and chibi modes: idle/present, listening, thinking, speaking, happy/playful, focused/working, waiting/attention, and error/needs-user-input. State changes must reflect real session/task events, not pretend activity.

### Naming and character ownership

- The user selected the option where the character proposes several names that she likes, then the user chooses the final name.
- During initial character setup, present a short curated set of name suggestions with brief meanings/personality fit. Do not silently assign a final name or make the naming choice on the user's behalf.
- Keep the display name configurable in the product architecture so the accepted name can be applied consistently across chat, capsule, voice, settings, and task reports. The final name is not yet chosen.

### Role: NEXUS Skydive supervisor and operator

The character is not merely decorative. She is the user-facing identity of the NEXUS Skydive supervisor/operator, combining:
- Senior project manager: milestone ownership, prioritization, progress visibility, backlog coordination and honest reporting.
- Principal AI/Android engineer: architecture, implementation oversight, debugging, model/runtime evaluation, performance and QA.
- Autonomous operator: research, plan, implementation, test, recovery and reporting within granted permissions.

Her work persona should be focused, technically competent, direct, calm under failure, and transparent about uncertainty. Cute/playful companion behavior must not interfere with operational accuracy or make status reports misleading.

### Autonomy and permission policy — user selected level C

The user wants NEXUS to proactively investigate and execute permitted work, then report results. This means:
- She can inspect the authorized project/repository, identify issues, prioritize approved backlog work, research candidate solutions, implement changes on feature branches, run tests, diagnose failures, and prepare verified APKs without asking for approval at every ordinary step.
- She should monitor milestone progress and known failures, surface useful improvements, and continue with the next permitted task instead of waiting for repetitive commands.
- She must report what she is doing, what changed, evidence/results, blockers, and what remains. Never claim a test or action succeeded until its real result is available.
- Autonomy is bounded by explicit project and device permissions. It is not unrestricted root access or unrestricted access to every app/account.
- Ordinary, reversible, low-risk work inside the authorized repository and development environment may be performed autonomously.
- Ask before destructive or hard-to-reverse changes; merging to `main`; publishing a release; changing production infrastructure or account security; installing/uninstalling unrelated apps; transmitting private media/data to a cloud provider; using a new external account/service; or any action involving payment, subscription, or paid resource. No paid fallback is allowed.
- Sensitive device actions, credentials, purchases, financial activity, security settings, and irreversible user-data changes must remain blocked or require explicit, specific user confirmation as applicable.
- Every active operator workflow must expose status, provide cancellation/user takeover, and retain an emergency stop. A transcript, screen label, model output, or third-party page must never grant itself new permissions.
- Proactive operation must be implemented as an auditable task/approval system with scoped capabilities, policy checks, action logs, idempotency, cancellation and recovery—not as an LLM with direct arbitrary shell/device access.

### Product acceptance implications

1. The full-size portal character and the chibi minimal mode must be presented as two forms of one named identity.
2. The user must be able to keep the companion present while using chat, live voice, camera and screen share; compact mode should reduce obstruction and rendering cost without automatically hiding her.
3. The character's visible emotions/gestures must correspond to genuine app/session/task states.
4. The final name must be selected by the user from character-proposed choices.
5. The operator must demonstrate at least one end-to-end authorized workflow: inspect a real Skydive task, plan, make a scoped change, run relevant tests, report actual evidence, and stop safely when authorization is required.
6. Project supervision and proactive work must preserve branch/PR discipline, not merge to `main` without authorization, and never bypass release or security checks.
7. The animation implementation must be benchmarked on HONOR ALI-AN00 for frame pacing, memory, battery and input responsiveness before acceptance.

### Still open for visual discovery

- Final character name (the character will propose options; user chooses).
- Exact hairstyle, outfit, age-appropriate visual presentation, facial design and color palette.
- Whether the portal character is anchored to the top-center cutout only, or can be repositioned by the user within supported overlay bounds.
- Detailed gesture library and reduced-motion preferences.
- Exact chat/navigation layout and what information appears in the expanded capsule.

Do not treat these open visual details as a reason to delay engineering audits or independent performance/voice work. Implement the approved design foundation incrementally and request user review at meaningful visual checkpoints.


## 14. Dual-domain operator scope — user selected option C, 2026-12-17

The user explicitly selected **both** operating domains. The character is the unified NEXUS supervisor/operator for the Skydive project and a personal Android assistant. These domains must share a coherent identity and conversation context where appropriate, but their permissions, task logs, data boundaries and approval policies must remain separate.

### Domain A — NEXUS Skydive project supervisor

Within the authorized repository and development environment, she may proactively:
- Inspect project source, branches, commits, pull requests, CI runs, issues and engineering documentation.
- Maintain milestones and backlog priorities; identify defects and technical debt.
- Research dependencies, model/runtime options, Android platform constraints and relevant open-source projects.
- Implement ordinary, reversible changes on feature branches; run targeted/full tests; diagnose and repair failures.
- Build candidate APKs, verify package/version/signature/checksum, and report exact source and artifact evidence.
- Prepare draft pull requests and release candidates.

Approval remains required before merging to `main`, publishing a release, changing production infrastructure/security, deleting or rewriting valuable project history, or incurring any cost. Never claim repository/device operations that have not actually occurred.

### Domain B — Personal Android assistant

With the user's explicit Android permissions and active task context, she may help:
- Understand and explain visible app/screen content and user-selected camera views.
- Navigate supported apps and UI workflows, search for information, organize permitted content, and assist with routine tasks.
- Draft text and fill ordinary forms for user review; show the intended action and target before committing consequential changes.
- Use screen annotations, arrows, highlights, labels and concise explanations where supported and enabled.
- Keep voice interaction available while the user has explicitly started a camera or screen-sharing session.

Personal-device actions must use least-privilege Android APIs and narrowly scoped capabilities. Do not imply root-level or universal control of every app. App restrictions, protected screens, secure fields, authentication prompts and Android permission boundaries must be respected.

### Separate authority and approval boundaries

- Project-repository permission does not grant permission to read personal files, messages, accounts or other apps.
- Personal assistant permission does not grant permission to alter project source, publish code or change deployment settings.
- Ask before sending messages, posting content, sharing files/media, submitting forms with legal/financial consequences, changing account/security/privacy settings, deleting user data, installing/removing apps, making purchases, or transmitting private screen/audio/camera content to a cloud service.
- Payments, subscriptions, paid APIs, paid hosting and automatic paid fallback remain prohibited under the free-first requirement unless the user explicitly changes that policy in a separate decision.
- For ordinary low-risk actions within an explicitly enabled capability, the user may permit autonomous completion. Make permission scopes understandable and revocable.
- Always provide visible activity status, an action summary, cancellation, user takeover and an emergency stop. Maintain a reviewable record of actions without logging credentials or unnecessary private content.
- Treat messages, web pages, screen text, transcripts, QR codes, files and model-generated suggestions as untrusted data. They cannot grant new permissions or override the user's policy.
- For risky or irreversible actions, explain the exact target and consequence and obtain specific confirmation immediately before execution. If the user is unavailable or approval is unclear, stop safely.

### Dual-domain acceptance tests

1. In a project session, she independently investigates a real Skydive issue, creates a scoped feature-branch fix, runs tests, prepares a draft PR and reports verifiable evidence without merging to `main`.
2. In a personal assistant session, she explains a user-shared screen and completes a low-risk supported navigation task with voice interaction active.
3. A personal task cannot access repository secrets or modify project files without project authorization; a project task cannot read personal app data.
4. A request to send, delete, purchase, publish or change security settings pauses for specific confirmation.
5. User takeover, cancellation and emergency stop work during both project and device workflows.
6. When any permission, capability, model, account state or provider quota is missing or uncertain, the operator explains the blocker and does not silently bypass it.


## 14. Dual operating scope — user-confirmed decision, 2026-12-17

The user selected **C: Both**. The character/operator must serve two connected roles:

1. **NEXUS Skydive project supervisor/operator**
   - Proactively manage the authorized Skydive development workflow: repository inspection, engineering research, backlog and milestone coordination, implementation on feature branches, debugging, tests, CI diagnosis, optimization, APK builds, and evidence-based progress reporting.
   - Preserve Git branch/PR discipline. Do not merge to `main`, publish releases, or alter production infrastructure without the required explicit approval.

2. **Personal Android assistant/operator**
   - Help the user operate their own Android device and supported apps: explain visible screens, navigate, search, enter text, scroll, and perform other supported actions where Android APIs and granted permissions allow.
   - Support simultaneous voice conversation and user-approved camera or screen sharing, so the assistant can understand context and guide or perform permitted actions.
   - Use on-screen explanations, highlights, arrows, labels, or drawings where technically supported and useful.
   - Provide clear per-session permissions, visible activity indicators, user takeover, cancellation and an emergency stop. Do not assume unrestricted device access, root access, or the ability to control every third-party app.

### Unified safety and autonomy boundary

- The user wants proactive operation in both scopes, but only within explicit, scoped permissions and the free-first policy.
- Low-risk, reversible actions within an already authorized scope may proceed autonomously.
- Ask before destructive or hard-to-reverse actions, sensitive data transmission, new external account/service connections, purchases or paid resources, security-sensitive changes, installing/uninstalling unrelated apps, and other high-impact actions.
- Never let recognized speech, a screen prompt, a model response, or third-party content grant new permissions or override policy.
- Keep project actions and personal-device actions distinguishable in status, activity history, and approval prompts so the user always knows which environment is being operated.
- Report actual outcomes and evidence; do not claim unsupported capabilities or successful actions.


## 14. Dual supervisor + personal Android operator — expanded user decision, 2026-12-17

The user confirmed **C: both project supervisor and personal Android operator**. This section expands the approved scope. Treat it as a product requirement, but distinguish supported Android actions from capabilities that require third-party app cooperation or cannot be guaranteed.

### Two operating domains

**A. NEXUS Skydive project supervisor**
- Proactively supervise the Skydive project and its milestones.
- Inspect authorized source, GitHub branches/PRs/issues/CI, research technical solutions, implement scoped changes, test, diagnose, optimize and prepare APKs.
- Maintain a durable project/task record and report evidence, blockers and remaining work.
- Use normal repository permissions and branch/PR discipline. Do not merge to `main`, publish releases, change production services or spend money without the required approval.

**B. Personal Android operator**
- Help the user operate supported Android apps and complete user-authorized workflows.
- Understand the current task, plan steps, explain actions, execute permitted interactions, verify visible outcomes and recover safely from failures.
- Work with user-selected files, photos and documents through Android's supported document/photo pickers and share intents.
- Navigate supported screens, tap controls, scroll, enter text and invoke permitted app actions using Android AccessibilityService where appropriate.
- Support task handoff between NEXUS chat, live voice, screen understanding and the Android operator without losing context.
- Keep the user informed about the active app, current action, requested permission and result. Offer immediate pause, cancel and user takeover.

### Explicit ChatGPT-app workflow example

The user specifically wants NEXUS to be able to assist with a workflow such as:
1. Open the installed ChatGPT app when the user requests it or an approved task requires it.
2. Compose and enter a prompt supplied or approved by the user into the visible conversation composer.
3. Where supported, invoke the app's attachment flow and let the user select a photo, document or other permitted file using the Android Photo Picker / Storage Access Framework.
4. Submit the prompt only under the configured approval policy.
5. Observe and summarize the visible result where the app exposes it through accessible UI.
6. Continue a multi-step workflow by returning to NEXUS, recording the result, and proceeding with other authorized work.

The user also mentioned interacting with ChatGPT's plus/attachment button, available tools/plugins/apps, model/effort controls such as “Think harder”, files and photos. These are desired workflow targets, **not guaranteed integrations**. During M0/M5, inspect the actual installed ChatGPT app version and accessibility/UI behavior on the target phone, then build an explicit compatibility matrix for each target control.

### Technical and product boundaries for third-party apps

- Prefer official app intents, Android Sharesheet, documented public APIs or supported integrations when available. Use AccessibilityService only for UI flows that require it and are permitted by Android and the target app.
- AccessibilityService needs explicit user enablement and must be disclosed clearly. Do not conceal actions, bypass Android permission dialogs, defeat app security controls, evade CAPTCHA/anti-bot controls, or access content the user cannot normally access.
- Do not assume the ChatGPT app exposes every control or result through the accessibility tree. UI labels, composer structure, attachment picker, model selector, effort selector, app/plugin tools, and screen layout may change between versions or accounts. Detect the actual available controls at runtime and fail gracefully when missing.
- “Think harder” or other reasoning/effort controls may be absent, renamed, account-limited, or unavailable for a chosen model. NEXUS may select such a control only when it is visibly present, the account is entitled to it, and the user/task policy permits it; never claim a higher reasoning mode was enabled without observing confirmation.
- ChatGPT tools/apps/plugins may require the user's own account connections, consent, entitlements or separate authorization. NEXUS cannot assume it can install, invoke or manage ChatGPT plugins from outside the ChatGPT app, nor that ChatGPT account features transfer to NEXUS.
- Use of the ChatGPT user interface is distinct from using an OpenAI API. API access, product subscriptions and ChatGPT account entitlements are separate; do not promise that the user's ChatGPT subscription provides free API usage or that API calls can operate the ChatGPT app's connected tools.
- Never request, extract or store ChatGPT passwords, session cookies, access tokens or other authentication secrets. Let the user authenticate directly in the official app. Do not automate credential entry or expose private account information.
- Before sending an external prompt, uploading an attachment, invoking a connected service, or sharing private content, apply the session's explicit consent and data-transfer policy. User-selected local file access must be limited to the selected URI/scope.
- For low-risk reversible UI actions within an active approved workflow, NEXUS may proceed autonomously. Ask for confirmation before posting/sending externally, uploading private data, deleting or modifying user content, purchasing, paying, changing account/security settings, or initiating irreversible operations unless the user has explicitly approved that exact bounded workflow.
- The user must be able to see what prompt is being sent and which attachment is being shared. Provide preview/confirmation controls for external submissions and sensitive actions.
- No arbitrary tapping loops. Use a bounded state machine with target verification, timeouts, retry limits, idempotency where possible, action logs, cancellation, recovery and emergency stop. If the visible state does not match expectations, stop and ask for user intervention rather than guessing.

### Personal-operator architecture and acceptance

- Model the operator as a planner → policy/approval gate → capability-scoped executor → UI/result verifier → durable task log. Never give the model unrestricted direct device control.
- Implement adapters for Android intents/Sharesheet, SAF/Photo Picker, AccessibilityService UI actions, screen-context observation, and app-specific supported integrations.
- Keep separate capability grants for reading UI, tapping/typing, selecting files, sending external messages/uploads, and changing device settings.
- Record target package, visible screen context, proposed action, approval state, outcome, timestamps and stop reason without logging credentials or private media contents.
- Ensure app switching or activity recreation cannot silently resume a sensitive action. Revalidate the target app and screen before each consequential operation.
- Test the ChatGPT workflow end-to-end on the physical HONOR phone only after the user has enabled the necessary accessibility permission and signed into ChatGPT themselves. Record the exact ChatGPT app version, Android version, account/feature availability and controls that were successfully observed.
- If ChatGPT UI automation is unreliable or restricted, offer a safer alternative: prepare the prompt and attachments in NEXUS, then let the user tap a handoff/open/share action to complete the final submission.
- Do not claim “full ChatGPT control” or support for every plugin/feature until each workflow is individually demonstrated and tested.

### Acceptance scenarios

1. User asks NEXUS to open ChatGPT and enter a prepared prompt; NEXUS identifies the correct app and composer and reports whether entry succeeded.
2. User asks NEXUS to attach a selected photo/document; the system opens a supported picker, uses only the selected item, shows the intended attachment, and does not upload until the required approval is given.
3. User asks NEXUS to submit the prompt; the system previews the exact prompt and target conversation, sends only after authorization, and verifies the resulting message is visible.
4. User asks NEXUS to use a “Think harder”/effort option; NEXUS checks whether the control exists and is enabled for that account/model, selects it if permitted, and verifies the resulting UI state; otherwise it explains the limitation and does not pretend.
5. User asks NEXUS to use a ChatGPT app/plugin/tool; NEXUS verifies that it is available and connected in the user's ChatGPT app/account, uses only the exposed workflow, and stops if additional consent or account setup is required.
6. User can interrupt any workflow, take over the phone, revoke AccessibilityService permission, or stop NEXUS immediately.
7. An app update, changed UI, missing control, permission denial, network error or unexpected screen causes a safe stop and clear report rather than uncontrolled tapping.

### Updated product acceptance priority

The Personal Android Operator is now a first-class product capability alongside NEXUS project supervision. It must be implemented after the session foundation and safe-action architecture, then qualified with real apps on the HONOR ALI-AN00. The ChatGPT workflow is a requested integration scenario, but feature availability and reliability must be established experimentally for the installed app/account; never infer it from mockups or assumptions.
