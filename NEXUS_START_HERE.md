# NEXUS SKYDIVE — START HERE / CANONICAL HANDOFF

**Snapshot date:** 2026-12-17  
**Repository:** Bochishido/nexus-skydive-project  
**Platform:** Android only · HONOR ALI-AN00 · Android 15 / MagicOS 9 · ARM64  
**App ID:** com.bochishido.nexus.skydive  
**Policy:** Free-first; no mandatory paid services and no automatic paid fallback.

## READ THIS FIRST — NEW CHAT INSTRUCTIONS

This file is the compact, canonical project handoff. It records the durable user decisions, real implementation state, current branch/PR/CI checkpoint, known gaps and next actions.

For every new NEXUS chat:
1. Read this file first. Treat it as the persistent project context; do not ask the user to repeat decisions recorded here.
2. Refresh only mutable GitHub facts: the current head of feature/m2-burmese-english-tts, the latest Android and Node CI for that exact SHA, and the state of PRs #13 and #14. A newer commit supersedes the snapshot below.
3. Continue from the newest verified implementation branch, currently feature/m2-burmese-english-tts. Do not start from main.
4. Do not reread the full product charter, operator specification, historical acceptance register or every old PR on every chat. Open those only when the task needs their detailed evidence or a specific technical section.
5. Do not stop at planning. Implement, test, fix, commit, build APKs and continue through the unfinished milestones. Clearly separate CI evidence from physical-device acceptance.

This file is intended to avoid repeated re-onboarding, not to freeze the repository. GitHub code and exact-head CI remain authoritative for mutable implementation status.

## 1. THE PRODUCT WE ARE BUILDING

NEXUS Skydive is intended to become a capable, free-first Android AI companion inspired by modern live voice assistants, with two connected responsibilities:

**Project supervisor/operator:** manage NEXUS development proactively: research, plan, inspect source, implement, debug, test, optimize, manage feature branches and draft PRs, diagnose CI, and prepare verified APKs.

**Personal Android operator:** discover and use any Android app or capability she can legitimately access, rather than being restricted to a fixed app whitelist. Plan and carry out bounded workflows, navigate apps, enter text, select user-approved files, verify outcomes, recover safely and report what happened.

The highest product priority is **natural live Burmese-English conversation**. NEXUS should understand Burmese, English and mixed/code-switched speech, reply in the appropriate language with natural spoken output, support low-latency turn-taking, partial recognition, interruption/barge-in and conversational context.

NEXUS should also:
- Listen while the user explicitly shares the camera or phone screen.
- Understand the current visual context and explain what is happening.
- Help or perform permitted actions in supported apps.
- Use on-screen arrows, highlights, labels, drawings or emoji to explain things where Android permits.
- Maintain context as it moves between chat, live voice, camera, screen sharing, files and other apps.
- Work locally where possible, with optional genuinely free cloud capability where verified.

Do not claim parity with ChatGPT Live or Gemini Live until equivalent behavior has actually been demonstrated.

## 2. USER-CONFIRMED CHARACTER AND INTERFACE

The assistant is one persistent, anime-inspired digital companion with a cute Japanese waifu-like identity, but also elegant, intelligent, curious, confident, slightly mischievous, analytical and professionally capable.

**Top-centre Dynamic Capsule / portal**
- Use the HONOR Magic Capsule area as the design reference.
- The capsule edge is a portal, not a box or permanent circular container. The character pops/emerges through the edge and interacts with the user.
- She stays visibly awake/present even while idle; do not automatically hide or retreat.
- Full form: expressive face, upper body, hands and gestures that make interactions feel alive.
- Minimal mode: the same character in a recognizable chibi form. The circle may be used only as an efficient compact indicator, not as her required permanent shape.
- She proposes several names she likes; the user chooses and can rename her.
- Expressions should reflect listening, thinking, speaking, working, resting, curiosity, happiness and other appropriate emotions.
- Use lightweight 2D/rigged animation and carefully budgeted particles; adaptive quality should protect battery, memory and responsiveness.

**Visual quality**
- The user rejected generic templates, generic orbs, crowded effects and the earlier UI styles.
- Design must be original, clean, aligned, polished and productive.
- A real chat interface is essential: conversation history, readable bubbles, text composer, attachments, voice controls and tool access. Live mode complements chat; it does not replace chat.
- The companion should not obstruct content or controls. Her persistent presence is a visual requirement, not permission for hidden microphone or screen capture.

**Personality**
- Cute, affectionate, playful and sometimes teasing in ordinary interaction.
- Elegant, clever, calm and analytical when thinking.
- A serious senior project supervisor and operator while working.
- She may proactively investigate and execute permitted work, then report evidence.

## 3. USER-CONFIRMED OPERATING POLICY

- Android-only; target is HONOR ALI-AN00, Android 15, ARM64. No PC, ADB host, root, Shizuku or desktop companion should be required for normal operation.
- Free-first. No mandatory subscriptions, paid API, paid automation provider, paid hosting, payment method, or hidden/automatic paid fallback.
- Prefer on-device models. Optional cloud must have a verified genuinely free tier, explicit consent, clear quotas and a hard usage stop. If free status or billing is uncertain, stop cloud inference.
- The user chose Cloudflare as an optional route alongside local operation and needs a beginner-friendly guided setup. The guide and onboarding are not yet implemented.
- The user chose autonomous operation level C: independently research, plan, execute low-risk permitted tasks, test and report. Ask before destructive, irreversible, financial, external publishing/upload, security-sensitive, paid or high-impact actions.
- The character/operator should discover compatible apps and capabilities dynamically. Prefer documented APIs, Android intents/deep links, Sharesheet, Photo Picker and Storage Access Framework; use AccessibilityService only after transparent user enablement and only for bounded supported UI actions.
- Never bypass Android permissions, app authentication, secure screens, CAPTCHA/security controls or account entitlements. Never extract credentials, cookies, tokens or payment secrets. If an app is not automatable, use a guided handoff and explain why.
- User can pause, cancel, take over or emergency-stop every device workflow.

**ChatGPT app is one desired workflow, not the full scope:** when requested, NEXUS should open ChatGPT, enter an approved prompt, use the available plus/attachment flow, select user-approved files/photos, submit and verify the visible result. It may use tools/plugins or effort controls such as “Think harder” only if they are truly exposed and enabled in the installed app/account. Never pretend an unavailable feature was activated. ChatGPT app entitlements, ChatGPT subscriptions and OpenAI API access are separate.

## 4. DEVICE AND USER-REPORTED TEST FEEDBACK

The user reports that a test APK installs/works and local model input produces output, but model initialization/loading is **very, very slow**. Treat this as important physical-device feedback, but obtain exact model name, version, cold/warm times, memory and logs during the next device qualification.

The user previously reported approximately 7.83 GB total RAM and about 1.54 GB available in one memory snapshot, and a practical model size ceiling around 2.8 GB (higher limits uncertain). These are observations, not permanent hardware guarantees. Measure live memory before loading models.

The user dislikes the current UI and visual style. The chat route and initial companion artwork exist in code, but the design is not accepted as final.

Do not tell the user that the model initialization issue is fixed merely because Alpha.25 improved model import/copy throughput. These are different operations and require separate profiling.

## 5. VERIFIED IMPLEMENTATION STATE

The newest active implementation line is **feature/m2-burmese-english-tts**. It is currently at Alpha.26 and contains the Alpha.25 M1 chat/portal foundation plus offline Nara Mini TTS work.

### M1 / Alpha.23–25 — implemented in source

- A real Chat destination in the Compose app.
- Local chat backed by the existing LiteRT-LM streaming Conversation API, with send/stop handling, partial response updates and bounded app-private bilingual transcript/history.
- Streaming transcript auto-follow that respects the user's scroll position when reading older messages.
- A top-centre portal capsule and persistent lightweight companion illustration with state expressions, selectable name and compact/portrait sizing.
- Character artwork includes a simple upper-body/arm/hand silhouette and breathing/blink animation. This is a first implementation, not the final requested portal character with polished expressive gestures and full/chibi identity.
- Front/back CameraX lens selection and safe switching while a camera session is active, blocked during still capture/image analysis.
- Alpha.25 local model import optimization: 512 KiB copy buffer, less frequent storage rechecks, preserving size/headroom checks, SHA-256 integrity, cancellation, temporary-file cleanup and atomic active-model replacement.

### M2 / Alpha.26 — offline bilingual speech output implemented in source

- Nara Mini v1 offline TTS integration using the Nara Android engine and ONNX Runtime Android dependency.
- Four selectable voice packs: Shoon, Thazin, Ko Banyar and Htet Myat.
- One selected voice pack is downloaded to app-private storage on user action; files are pinned to a Hugging Face revision and SHA-256 verified. The voice pack is approximately 181 MiB according to the source catalog. It is not bundled in the APK.
- Chat messages have manual Speak/Stop playback controls. Speech synthesis is local; chat text/audio is not sent to a speech provider by this playback path.
- Runtime uses bounded phoneme/chunk playback to AudioTrack; it is **not token-level streaming TTS**, and automatic live-response speaking has not yet been qualified.
- The source has a conservative 768 MiB currently-available-RAM preflight before initializing offline TTS.
- TTS tests include policy and voice-store fail-closed/path-safety tests.
- Latest M2 commit 88e9d240ccb39c75ef6c30c9dee4bc5f6b32b37a closes ONNX tensors on success, cancellation and inference failure.

### Existing older foundations still present

- Explicit foreground microphone capture using AudioRecord at 16 kHz mono PCM16.
- A bounded, consented Cloudflare Core Worker Whisper transcription route using short audio chunks and a single in-flight request. This is request/response transcription, **not streaming ASR or a live conversation**.
- CameraX preview and one-shot still capture/local image-analysis path. It is **not continuous video or screen understanding**.
- Alpha.22 Core/Worker Free-model admission guard and safe policy-error handling.
- LiteRT-LM local text-model importer/runtime with cancellation and serialized inference. The user reports local model input works but initializes very slowly.

## 6. WHAT IS NOT DONE — DO NOT CLAIM IT WORKS

- True streaming Burmese-English ASR with partial transcripts and code-switching quality qualification.
- Reliable VAD/end-of-turn detection and natural always-ready live turn-taking.
- Integrated low-latency live voice conversation that automatically speaks replies.
- Barge-in, echo handling and interruption while the assistant is speaking.
- Physical-device-qualified Burmese TTS voice quality and latency; current TTS is a source implementation with manual Speak/Stop.
- Android MediaProjection phone-screen sharing.
- Continuous camera/video understanding and synchronized voice + visual context.
- System-level explanatory annotations over other apps.
- General AccessibilityService UI observation and action execution. The current service is only a lifecycle bootstrap; there is no universal device operator.
- A final, user-approved UI redesign or polished persistent portal character animation.
- A guided Cloudflare account/deployment/setup flow.
- Verified fix/benchmark for the user's slow local model initialization.
- Physical HONOR ALI-AN00 acceptance of the latest source branch.

## 7. LIVE GITHUB CHECKPOINT AT SNAPSHOT TIME

Repository default branch main is still the older commit 0d582c814bba57f349be75fd292d41519203a76d. **Do not use main as the current development base.**

**Active implementation branch**
- Branch: feature/m2-burmese-english-tts
- Alpha: 0.1.0-alpha.26
- Snapshot head: 88e9d240ccb39c75ef6c30c9dee4bc5f6b32b37a
- Latest exact-head Node CI run: [50051009660](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50051009660) — passed.
- Latest exact-head Android build/verify run: [50051009801](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50051009801) — in progress at snapshot time. Refresh it before relying on the status.
- Earlier Android run [50050803211](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50050803211) on predecessor Alpha.26 head ba6693 was cancelled during the Gradle test/lint/APK step after newer commits arrived. It is not evidence of a source test failure and produced no installable APK.
- M2 branch did not yet have its own PR at snapshot time.

**M1 source branch**
- Branch: feature/m1-chat-portal-foundation
- Head: bfeab0f3f5c7839565b792980044c3eae242cc9a
- [PR #14 — Alpha.25 chat stream UX and faster local model import](https://github.com/Bochishido/nexus-skydive-project/pull/14) — open, draft, base feature/alpha22-global-free-plan-ai-guard.
- Exact-head Android CI [50050552580](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50050552580) — passed test/lint/APK assembly, APK identity/permission/signature/checksum verification and artifact upload.
- Exact-head Node CI [50050563837](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50050563837) — passed.
- Android artifact ID 17116377278: nexus-skydive-android-alpha-25-debug. Test/lint report artifact ID 17115836522. These are CI artifacts; physical HONOR acceptance remains separate.
- PR #14's earlier exact Alpha.25 source qualification also records 85 unit tests passed, zero failures/errors/skips, 9 non-blocking lint warnings, and APK SHA-256 ee65d29e4c97cca2a8476883f004ed1c8c666d380c60e1b76f555d2761e7493d for artifact ID 17115186109 on commit a223bf941a5a7a6476b2e09e223eb1b5b81dc655. Do not confuse this earlier artifact with the later exact-head artifact ID 17116377278.

**Documentation branch**
- Branch: docs/live-bilingual-android-product-charter
- Current handoff commit at snapshot creation: 8a1f9113bba5d0f72e4e034b9f9ac5d709277cac (this file is committed on the documentation branch; PR #13 contains it).
- [PR #13 — product charter and milestones](https://github.com/Bochishido/nexus-skydive-project/pull/13) — open draft, based on feature/alpha22-global-free-plan-ai-guard.
- PR #13 contains the long product charter and universal Android operator requirements. This Start Here file is the preferred bootstrap so new chats do not need to load those long documents every time.

**Other relevant PRs**
- [PR #11 — Alpha.21 CameraX still capture](https://github.com/Bochishido/nexus-skydive-project/pull/11), open draft.
- [PR #12 — Alpha.22 free-model policy guard](https://github.com/Bochishido/nexus-skydive-project/pull/12), open draft. Its exact push and PR Node CI runs 50025634776 and 50025732887 passed.
- Do not merge any PR into main without explicit user approval.

## 8. IMMEDIATE NEXT ENGINEERING ACTIONS

1. Refresh the feature/m2 branch SHA and the exact-head Android/Node CI runs. First finish qualification of Alpha.26 commit 88e9d240 or its newer branch head. Read build logs if anything fails; do not infer success from a previous commit.
2. Once an exact-head APK artifact is produced, verify package/version, signature and SHA-256; provide the installable artifact. Preserve local model/chat data when changing debug signing keys; Android may reject in-place upgrades when debug certificates differ.
3. Qualify Nara TTS on the actual HONOR phone: download one selected voice, check available memory/storage, initialize, speak Burmese and English samples, measure cold/warm latency, confirm audio, interrupt playback, and record crashes/thermal behavior. Do not claim voice quality based on compilation alone.
4. Profile the user's slow local model initialization separately from model import. Capture cold and warm timings, memory, model file identity and logs; identify whether cost is file copy, runtime/session creation, model loading, prompt prefill or token generation.
5. Continue live voice: evaluate a real Burmese-English streaming ASR model/runtime, VAD, partial hypotheses, code-switching, turn management and automatic TTS responses. Nara SAR is a candidate completed-audio ASR workflow, not a proven live streaming engine.
6. Build MediaProjection screen sharing with explicit permission, visible ongoing state, pause/stop, bounded frame sampling and safe cleanup. Combine the active shared screen/camera with voice context.
7. Implement safe app-capability discovery and the Android operator planner → policy gate → executor → verifier → task journal. Qualify multiple installed apps and the requested ChatGPT workflow on device.
8. Redesign chat and the persistent portal companion around the user's final direction; prioritize clean composition, alignment, usability and efficient animation.
9. Add guided free Cloudflare onboarding only after verifying the actual current Cloudflare free-plan/model limits and deployment requirements. Never imply free quota is unlimited.
10. Maintain milestone evidence and deliver APKs from exact verified commits until the requested features are physically working.

## 9. ACCEPTANCE AND REPORTING RULES

For each feature, distinguish:
- Implemented in source.
- Automated unit/integration tests passed.
- Android APK built and cryptographically verified.
- Emulator installed and exercised.
- Physical HONOR ALI-AN00 installed and accepted.

CI success does not prove live voice, Burmese quality, camera/screen behavior, real model response, app automation, thermal safety or physical-device UX. Use actual measurements and logs. Define quality/latency thresholds from collected baselines rather than inventing them.

Always record exact commit SHA, workflow run, test counts, APK artifact ID and checksum, device conditions, observed limitations and next actions. Continue through the backlog rather than stopping after one milestone.
