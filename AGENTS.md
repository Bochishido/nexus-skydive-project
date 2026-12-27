# NEXUS Skydive repository instructions

## Source-of-truth and branch discipline
- This is the canonical NEXUS Skydive monorepo. NEXUS Core source is embedded under `core/`; do not confuse it with the separate Karen Intelligence AI repository.
- Before changing code, inspect the active branch, its exact base/head SHAs, related open PRs, recent commits, source, tests, issues, workflows, and exact-head CI. Do not infer that a newer PR is the authoritative implementation line.
- Keep M1.5 self-test qualification separate from live audio/video work. The live AV branch is based on the M1.5 source head; keep its changes reviewable and do not merge or retarget it without approval.
- Preserve Core import provenance, archive checksums, package identity, milestone history and existing test/evidence records.

## Product requirements
- Android phone-first, free-first and privacy-bounded. No PC, USB/ADB host, desktop agent or paid provider may be required.
- Primary target is HONOR ALI-AN00 / Android 15 / MagicOS 9 / ARM64. Hosted emulator evidence and physical HONOR evidence are different gates.
- NEXUS must support a real, user-consented live audiovisual session. Repeated screenshots are for one-off screen questions, not the general video-understanding architecture.
- Live work must be interruptible while an approved background task continues under visible status, durable task checkpoints and safe cancellation. Background task continuity is not permission to silently keep microphone or camera capture running.
- Model/provider output is untrusted data, never an authorization to execute a phone action. Use only the registered local tool allowlist, exact target/argument binding, fresh per-action approval, revocable session authority and emergency stop.

## Agent engineering workflow
- Follow [`docs/AGENT_ENGINEERING_LOOP.md`](docs/AGENT_ENGINEERING_LOOP.md) for non-trivial research, design, implementation, debugging, verification and handoff work.
- Treat it as the proposed operating contract, not evidence that every stage is already automated. Report automation gaps honestly.
- Keep the human in control of intent and consequential approvals; let agents execute reversible, testable work autonomously inside the documented boundaries.
- Use exact-source evidence, bounded repair attempts, real UI/device inspection when applicable, and PASS / FAIL / BLOCKED / NOT RUN statuses.
- Read [the long-term NEXUS roadmap](docs/NEXUS_LONG_TERM_ROADMAP.md) when proposing strategic work, and [Research Engine v0](docs/NEXUS_RESEARCH_ENGINE_V0.md) for source-backed investigation and reproducible digital experiments.
- For matter, materials, food, or manufacturing research, follow [the Matter Engine Research Charter](docs/MATTER_ENGINE_RESEARCH_CHARTER.md): preserve mass/energy accounting, distinguish current capability from frontier research, and do not initiate physical experiments or machine control without separate approval.

## Real-time audio/video
- Capture audio and video as separate bounded streams, align only after validating their clock domains, and fuse through a timestamped rolling session timeline.
- CameraX video uses `ImageAnalysis`, adaptive frame sampling, `STRATEGY_KEEP_ONLY_LATEST`, bounded owned frame copies and guaranteed `ImageProxy.close()`. Do not queue stale frames or retain camera-owned buffers.
- Audio uses short timestamped PCM frames, loss accounting, voice activity/end-of-turn handling, incremental results and immediate cancellation. Completed WAV file transcription is not streaming ASR.
- Keep one authoritative model scheduler. Stop, user speech and high-priority task updates preempt stale frame work. A single non-thread-safe LiteRT conversation must not receive concurrent native requests.
- Audio recognition is provider-neutral. Do not require Nara SAR, a large language-specific ASR package, a cloud recognizer, or a model download to start the general AV feature. Nara is an optional Burmese/English evaluation path only when its footprint and accuracy justify it. No recognizer may be silently installed or selected.
- Verify exact Android runtime API, model signature and ARM64 support before claiming a model can consume audio/video. A feature list or model card alone is not compatibility evidence.
- Use ephemeral local media buffers by default. No recording, cloud upload, raw media, transcript or frame content in public reports without separate explicit consent.

## Android lifecycle and permissions
- A visible foreground UI must explicitly start a live session after camera/microphone permissions are granted. Use correct foreground-service types/permissions and an ongoing notification before introducing background camera/mic continuation.
- Never auto-start capture at boot, silently restart after process death, or hide an active microphone/camera state. Stop on user request, permission revocation, service failure or policy denial.
- Keep live media session state independent from task state, and both independent from Activity recreation. WorkManager is for deferrable work, not for a live microphone/camera session.

## Verification and evidence
- Add deterministic JVM tests for bounds, ordering, backpressure, wiping, cancellation and state transitions. Use emulator instrumentation for permissions/lifecycle/stop; use physical HONOR evidence for vendor behavior.
- Verify Gradle unit tests, lint, ARM64 APK identity/permissions/signer/SHA, Android 15 emulator tests, and physical-device outcomes separately.
- Measure first partial transcript latency, first visual update, AV alignment error, dropped/stale frames, buffer depth, cancellation, RAM, CPU/GPU, temperature, battery and offline behavior. No performance claim without measurements.
- Report each gate as PASS, FAIL, BLOCKED or NOT RUN and bind evidence to exact source SHA and workflow run. Do not claim device or runtime success from source checks alone.
- Diagnostics must omit prompts, model output, raw media, clipboard, contacts, notifications, location, credentials, private files and unique device identifiers.

## GitHub safety
- Pin third-party Actions to full commit SHAs, use least-privilege permissions and avoid checkout credential persistence when write access is unnecessary.
- Use isolated branches and evidence-rich draft PRs. No merge, release, deletion, destructive migration, secret change, production deployment, or account-setting change without approval.
