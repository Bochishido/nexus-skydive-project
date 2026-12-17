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


## CURRENT STATUS OVERRIDE — 2026-12-17 (supersedes the older Alpha.27 snapshot below)

The user-confirmed product decisions and design constraints remain as recorded in Sections 1–4. This block supersedes the historical mutable implementation status and next-action lists below.

### Current source and CI

- Repository: `Bochishido/nexus-skydive-project`
- Active code branch: `feature/m2-burmese-english-tts` — never restart from `main`.
- Latest verified source head: [`99fb9299b90e93177fb6aa41f963add041fecbc0`](https://github.com/Bochishido/nexus-skydive-project/commit/99fb9299b90e93177fb6aa41f963add041fecbc0), commit `Require stale Nara SAR marker revocation before repair`.
- Exact-head Android CI: [run 50110150442](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50110150442) — SUCCESS.
- Exact-head Node CI: [run 50110150475](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50110150475) — SUCCESS on the same SHA.
- JVM tests: **110 passed, 0 failures, 0 errors, 0 skipped**, across 22 suites.
- Android lint passed; SARIF had 19 note-level findings.
- APK identity/permissions, ARM64-only assertion, APK v2 signature verification, checksum generation and artifact uploads all passed.

### Current installable Alpha.28 test APK

- Version `0.1.0-alpha.28`; package `com.bochishido.nexus.skydive`.
- Debug/test build only, signed with a Gradle-generated debug certificate. It is not a production release.
- Min SDK 30; Target SDK 35; Compile SDK 36; AGP 9.4.1; Gradle 9.6.0.
- Native ABI: `arm64-v8a` only, 9 native library entries.
- Size **102,970,309 bytes**; SHA-256 `7e17ea2f5a618ae583bf1acf4ed03c95fb47475246d078235bc649833372127e`.
- Signer certificate SHA-256 `35a886f0043a5c4169dcb6c9396d0dbccfc470e7cd6d1005278bfd3334793a2c`.
- GitHub APK artifact ID `17144012603`; test/lint artifact ID `17143048022`.
- CI verified INTERNET, RECORD_AUDIO and CAMERA manifest permissions.

### Alpha.26 baseline qualification

- Alpha.26 commit [`88e9d240ccb39c75ef6c30c9dee4bc5f6b32b37a`](https://github.com/Bochishido/nexus-skydive-project/commit/88e9d240ccb39c75ef6c30c9dee4bc5f6b32b37a).
- Android run [50051009801](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50051009801) and Node run [50051009660](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50051009660) passed; 93 tests across 17 suites.
- Alpha.26 APK was 240,181,099 bytes and carried four ABIs. Alpha.27 corrected to ARM64-only; Alpha.28 retains ARM64-only packaging.

### Alpha.28 implementation state

- Nara Mini v1 offline TTS is implemented: user-selected on-demand voice packs, pinned revision/SHA-256 integrity, manual Speak/Stop and explicit opt-in automatic speech for complete local replies. Voice assets are not bundled. Playback is bounded chunk synthesis, not token-level audio streaming.
- Nara SAR offline ASR is implemented in the Alpha.28 source: pinned downloadable acoustic/language assets, SHA-256 checks, ONNX inference, CTC prefix beam decoding, character language-model scoring and Burmese syllable constraints.
- ASR capture is explicitly user-started/stopped. Completed 1–10 second chunks are decoded locally and inserted into the editable chat draft; they are never auto-sent. This is not partial/live streaming ASR, VAD or autonomous turn-taking.
- Current-head hardening:
  1. Failed/cancelled ASR model repair revokes the old ready marker; marker deletion is checked and failed revocation aborts closed.
  2. CTC decoding now initializes the empty prefix with the standard blank-only state, `p(blank)=1`, `p(nonblank)=0`.
  3. Regression tests cover adjacent repeated CTC labels collapsing and repeated labels separated by a blank being retained.
- The regression suite initially caught a real CTC initialization bug at intermediate commit `2bc052b`; it was fixed before the final `99fb929` exact-head CI run. The intermediate failure must remain visible in engineering history, not be represented as the final result.

### Device-acceptance boundary

- CI qualification is not Android runtime acceptance.
- A cloud Android 15 test device started, but APK upload failed because the temporary upload hostname could not be resolved. The device was stopped; no emulator installation/runtime pass is claimed.
- No physical HONOR ALI-AN00 installation, live Nara voice/model download, Burmese-English speech-quality test, real ASR/TTS playback test, model-response verification, RAM/latency/thermal/battery measurement or microphone acceptance was recorded in this session.
- Physical HONOR acceptance remains **0/100** until device evidence is collected. ARM64 packaging and green CI do not prove HONOR compatibility.

### Next engineering priorities

1. Install the exact Alpha.28 APK on HONOR ALI-AN00. Test app launch, chat, local model initialization, microphone capture, Nara SAR download/transcription, voice download and TTS playback; collect crash logs.
2. Measure cold/warm model initialization, peak and steady RAM, ASR chunk latency, Burmese/English/code-switched recognition quality, TTS intelligibility, battery and thermal behavior.
3. Implement genuinely streaming-capable ASR with partial hypotheses, VAD/end-of-turn, cancellation, barge-in and echo handling. Do not relabel the current chunked path as streaming.
4. Implement Android MediaProjection screen sharing with explicit consent, persistent foreground indication, pause/stop, bounded frame sampling and cleanup.
5. Continue the safe Android operator: app-capability discovery, planner, policy gate, accessibility observation, action executor, verifier and durable task journal; qualify multiple apps and the requested ChatGPT workflow on a real device.
6. Continue the original Dynamic Capsule/portal companion and chat redesign using the user's chosen visual direction, not a generic template.
7. Add guided Cloudflare onboarding only after verifying the actual Free-plan/model quota and eligibility; no paid fallback.

**For future chats:** read this override, then refresh only the latest feature-branch SHA, exact-head Android/Node CI and open PR status. Continue from the feature branch; do not ask the user to repeat recorded decisions or start again from `main`.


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
- Physical-device-qualified Burmese TTS voice quality and latency; source now includes manual Speak/Stop and explicit opt-in auto-read for complete local replies, but playback and bilingual pronunciation are not HONOR-qualified.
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
- Branch: feature/m2-burmese-english-tts. Continue from this branch, not main.
- Latest implementation: Alpha.27, Android version 0.1.0-alpha.27.
- Alpha.27 source commit: [0648f20cda36cc81f80c2d7f6b01c833339d1da9](https://github.com/Bochishido/nexus-skydive-project/commit/0648f20cda36cc81f80c2d7f6b01c833339d1da9).
- Latest feature-branch head also includes the Alpha.27 QA record: [4295f021a4a29225d9e032a6b1ea283f5d999224](https://github.com/Bochishido/nexus-skydive-project/commit/4295f021a4a29225d9e032a6b1ea283f5d999224). Refresh exact-head workflows before starting another change.
- Alpha.27 exact-head Android CI: [50052990999](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50052990999) — passed tests, lint, APK build, package/permissions, APK signing, ARM64-only assertion and artifact upload.
- Alpha.27 exact-head Node CI: [50052990915](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50052990915) — passed.
- Alpha.27 JVM report: 94 tests across 17 suites, 0 failures/errors/skips; lint: 14 warnings and 1 hint.
- Alpha.27 APK artifact ID: 17117365189; APK size 102,832,245 bytes; SHA-256 `71bd12bbb10cd47245f53dc63085b6c2e9d062e85d2349d783ab1b74ce3bb29b`. ARM64-only APK; debug-signed test build.
- Alpha.26 source head [88e9d240ccb39c75ef6c30c9dee4bc5f6b32b37a](https://github.com/Bochishido/nexus-skydive-project/commit/88e9d240ccb39c75ef6c30c9dee4bc5f6b32b37a) also passed exact-head Node and Android CI; 93/93 tests passed. Its 240,181,099-byte APK contained four ABIs. Alpha.27 reduces the APK by approximately 57.2% by excluding three non-target ABIs.
- Alpha.27 adds guarded/idempotent ONNX session cleanup and explicit opt-in automatic TTS for complete local chat replies. The option requires a verified installed voice; empty, truncated and interrupted responses are not spoken.
- No physical HONOR ALI-AN00 acceptance, real TTS quality/latency test, local ASR qualification or real inference result is established by these CI runs. See [Alpha.27 QA](https://github.com/Bochishido/nexus-skydive-project/blob/feature/m2-burmese-english-tts/android/ALPHA27_ARM64_BILINGUAL_TTS_QA.md).
- No published GitHub release or open repository issue was present when the checkpoint was refreshed. PRs #13/#14 remain separate open drafts; do not merge without explicit user approval.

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

1. Refresh `feature/m2-burmese-english-tts`, including the documentation-only Alpha.27 QA commit after its Android workflow completes. Continue from the latest branch head; do not restart from main.
2. Preserve Alpha.27's exact-head evidence and installable ARM64 debug artifact. Verify the latest head's package identity, signature, checksum and tests before replacing the current install package.
3. Qualify Nara TTS on HONOR ALI-AN00: download one selected voice pack, check storage/RAM, speak Burmese and English samples, test automatic read-aloud opt-in, interruption and app backgrounding, and record cold/warm latency, memory, audio quality, crashes, thermal and battery behavior.
4. Implement optional offline Burmese-English ASR using the pinned Nara SAR revision and SHA-256 verified acoustic and language-model assets. Port and test upstream normalization, CTC beam search, language-model decoding and Burmese syllable constraints; do not substitute greedy decoding.
5. Keep the first offline ASR milestone bounded to completed 8–10 second chunks. Add explicit start/stop and RAM/storage/CPU admission; place recognized text into the editable chat draft for user review. Do not auto-send it and do not label chunked ASR as live streaming.
6. Implement VAD/end-of-turn, partial hypotheses, barge-in, echo handling and natural low-latency turn-taking only after a real streaming-capable engine is selected and measured. The current Nara SAR chunked path is not that engine.
7. Build MediaProjection screen sharing with explicit permission, visible ongoing state, pause/stop, bounded frame sampling and safe cleanup. Combine the active shared screen/camera with voice context.
8. Implement safe app-capability discovery and the Android operator planner → policy gate → executor → verifier → task journal. Qualify multiple installed apps and the requested ChatGPT workflow on device.
9. Redesign chat and the persistent portal companion around the user's final direction; prioritize clean composition, alignment, usability and efficient animation.
10. Add guided free Cloudflare onboarding only after verifying the actual current Cloudflare free-plan/model limits and deployment requirements. Never imply free quota is unlimited.
11. Maintain milestone evidence and deliver APKs from exact verified commits until the requested features are physically working.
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
