# Repository engineering instructions

## Identity and source-of-truth rules
- This repository is the canonical NEXUS Skydive monorepo. NEXUS Core source is embedded under `core/`; it is not a separate repository in the current account inventory.
- Do not confuse this project with `karen-source`, the separate Karen Intelligence AI project.
- Before changing code, inspect the current default branch, all relevant open PRs, their base/head branches and exact SHAs, recent commits, workflows, issues, and exact-head CI. The default branch may lag active Android development.
- Select one authoritative implementation line. Do not stack a new branch on an unrelated or superseded PR merely because it is recent.
- Preserve imported Core provenance, source archive checksums, and the canonical history. Do not overwrite `core/` from an unverified upstream source.

## Product constraints
- Android phone-first, free-first and privacy-bounded. No PC, USB/ADB host, desktop agent, paid service or paid model may become a required dependency.
- Local/on-device inference is the default. Optional network providers must be user-selected, visibly disclosed, bounded, and never an automatic paid fallback.
- Phone actions must remain inside the NEXUS allowlisted tool registry and explicit, session-bound user approval. A model/provider response is not authority to execute a device action.
- Preserve the separation between chat, observation, task proposals, approval, execution, and verified outcomes. An accepted intent is not proof that an action succeeded.
- Diagnostic reports must exclude prompts, model output, raw media, clipboard, contacts, notifications, location, credentials, and unique device identifiers unless a separately reviewed requirement explicitly permits a field.


## Real-time multimodal behavior
- Treat real-time video + audio as a first-class product capability, not screenshot polling or separate image and audio upload buttons.
- Inspect the actual Android capture, ASR, camera, model-adapter and session code before claiming capability. The current M1.5 source inspection found 16 kHz mono PCM AudioRecord frames with monotonic timestamps, completed-chunk Nara SAR transcription, CameraX preview + single still capture, and bounded live-session policy helpers. These are foundations, not a complete continuous AV pipeline.
- Real camera video analysis must use a real CameraX analysis stream (not repeated still captures), bounded frame sampling, an explicit backpressure policy, monotonic timestamps and guaranteed ImageProxy close/release. Never queue stale frames.
- Real audio understanding must provide incremental/partial ASR or measured bounded-chunk updates, VAD/end-of-turn handling, cancellation and immediate interrupt. Do not call completed 1–10 second WAV transcription "streaming ASR."
- Fuse timestamped audio segments, partial transcripts, sampled video frames and event summaries in a session timeline. Use a bounded ring/replace-latest policy; do not maintain an unbounded frame/audio queue or run every camera frame through a large model. Never assume CameraX `ImageProxy.imageInfo.timestamp` is in the `elapsedRealtimeNanos()` timebase: inspect `CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE`; when it is `UNKNOWN`, calibrate and validate a per-session clock mapping before AV alignment.
- Keep audio capture, video capture, inference scheduling, task execution and UI lifecycle separate. A visible foreground service owns an explicitly started live capture session; Activity recreation must not silently stop a valid user session or start a new one. WorkManager is only for deferrable/recoverable non-interactive work, not a live microphone/camera session.
- Android microphone/camera foreground service start must originate from a user-visible allowed state with permissions, correct foreground-service types and a persistent notification. Never auto-start on boot or silently restart capture after process death. Camera/microphone access must stop on explicit Stop, permission revocation, service failure or policy denial.
- Maintain one authoritative local inference scheduler with bounded priority, cancellation and no concurrent mutation of one model session. User speech and Stop/interrupt must not wait behind a stale video request. A busy model keeps only the newest useful visual frame and bounded audio context.
- Never assume that the installed LiteRT-LM version, a model file, or a broad framework feature list proves the Android Kotlin API supports the exact audio/video input modality. Qualify the exact runtime API + exact model + target ARM64 phone combination with compile/runtime tests and memory/thermal/latency measurements before making a capability claim.
- Use transient local buffers by default. Do not record or persist a continuous media stream unless the user explicitly requests a recording. No cloud upload, external provider, public report or diagnostic artifact may include raw media, transcripts or frame contents by default.
- Acceptance evidence must include first partial transcript latency, first useful visual update latency, audio/video timestamp alignment, dropped/stale-frame behavior, queue depth, inference cancellation, barge-in/echo behavior, RAM/storage/thermal/battery, offline behavior and stop/permission-revocation behavior. Hosted emulator and physical HONOR ALI-AN00 evidence must remain separate.

## Implementation and verification
- Add the smallest change that satisfies a defined acceptance criterion. Inspect existing abstractions before introducing new dependencies or parallel implementations.
- Keep Core and Skydive tests distinct. Run the narrow regression suite first, then the relevant full Node/Core/Agent Workflow/integration suites, then Android unit/lint/build/emulator checks for Android changes.
- Bind every result to the exact source SHA and workflow run. Report PASS, FAIL, BLOCKED, or NOT RUN; never turn a source check into a device-pass claim.
- Record emulator and physical HONOR ALI-AN00 / Android 15 / MagicOS 9 results separately. Physical-device tests are NOT RUN until there is direct device evidence.
- Verify APK package identity, version, ABI, permissions, signer, checksum, and producing workflow/commit before calling an APK a candidate. Do not ask for installation while required CI/emulator checks or APK integrity checks remain incomplete.
- Keep logs and screenshots sanitized. Never upload private prompts, raw screen/media, credentials, personal files, or persistent identifiers to public branches.

## GitHub and change safety
- Use isolated, descriptive branches and evidence-rich draft PRs. Do not merge, release, delete, force-push, change secrets, or modify account/repository settings without explicit approval.
- Pin third-party Actions to full commit SHAs; keep workflow permissions minimal; disable checkout credential persistence unless a reviewed workflow genuinely needs it.
- Treat dependency/security scanner output as findings requiring triage, not proof of exploitability or absence of risk.
- Do not claim completion from a passing subset when a required emulator, model, physical-device, privacy, or release gate is still blocked.
