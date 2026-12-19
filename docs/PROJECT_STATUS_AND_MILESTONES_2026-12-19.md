# NEXUS Skydive — authoritative project status and upgrade milestones

**Status date:** 2026-12-19  
**Product:** NEXUS Skydive, native Android  
**Current app source:** `feature/nocturne-observatory-ui`  
**Verified source checkpoint:** `ab948c736da18c45a0ab9b69ffd88e7f23701c46`  
**Current UI integration PR:** [#15 — Nocturne Observatory](https://github.com/Bochishido/nexus-skydive-project/pull/15)  
**Development version at checkpoint:** `0.1.0-alpha.28`

This file supersedes older project-status statements in the historical README and Alpha QA notes where their version, branch, test count or capability claims conflict with this dated checkpoint. Historical QA documents remain historical evidence; they are not current release claims.

## 1. Current repository truth

- Repository: [Bochishido/nexus-skydive-project](https://github.com/Bochishido/nexus-skydive-project)
- Default branch: `main`. It is not the current Android application integration branch.
- Android source is developed on feature branches. The Nocturne UI branch is based directly on `feature/m2-burmese-english-tts` and is 21 commits ahead of that base.
- PR #15 is open, draft, unmerged, and targets `feature/m2-burmese-english-tts`; it does not update `main`.
- Do not merge historical Alpha PRs as a batch. Reconcile the older M1 branch separately; it has diverged from the Nocturne line.
- No production GitHub Release is established by this checkpoint.

## 2. Exact-head automated verification

The Nocturne checkpoint `ab948c736da18c45a0ab9b69ffd88e7f23701c46` has successful exact-head CI:

| Verification | Result |
|---|---|
| Android workflow [50250410990](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410990) | SUCCESS |
| Node workflow [50250410933](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410933) | SUCCESS |
| Node PR workflow [50250419220](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250419220) | SUCCESS |
| Android JVM tests | 113 passed, 0 failed, 0 errors, 0 skipped, across 23 suites |
| Android lint | Completed; non-blocking findings remain and require triage |
| Debug APK | Built, package/version/permission/ARM64/signature/checksum checks passed |
| APK identity | `com.bochishido.nexus.skydive`, `0.1.0-alpha.28`, versionCode 28 |
| APK signing | Workflow-generated debug certificate; not a production signing key |
| ABI | arm64-v8a only |

The exact-head APK artifact is workflow artifact `17205573542` (artifact name `nexus-skydive-android-alpha-28-debug`). The test/lint report artifact is `17205468809`. These artifacts expire; they are not permanent releases.

The verified APK is 103,068,645 bytes. SHA-256:
`ca0cf9c979502997cd0adca8438a24d891f8a1f74fd2e9ceb3a16c4b4201ad96`.

A passing build proves compilation and the automated checks above. It does **not** prove successful installation, model inference, audio quality, camera behavior, UI quality or sustained performance on the HONOR handset.

## 3. What exists in source today

| Area | Current source capability | Acceptance boundary |
|---|---|---|
| Android shell | Native Kotlin / Jetpack Compose app, ARM64 target | HONOR install and complete route walkthrough still required |
| Nocturne UI | Redesigned Chat, Overview, Tasks, Approvals, Activity and Settings; labelled navigation; persistent in-app companion | Current branch has no post-fix HONOR visual acceptance evidence |
| Local model | SAF import, bounded private storage, SHA-256, atomic activation, LiteRT-LM 0.20.1 text/multimodal adapter, cancellation and serialized runtime ownership | No compatible model has been proven to produce a real answer on the target handset |
| Memory admission | 3,000,000,000-byte import ceiling and 1 GiB free-RAM preflight reserve | Conservative guard only; not a model-fit guarantee; measure peak PSS and native allocations |
| Chat | Bounded bilingual transcript, streaming response display, cancellation, process-restart context reconstruction, local photo attachment | Burmese/English quality, long-session stability and image reasoning need real-model tests |
| Nara SAR | On-device ASR engine/policy and bounded WAV/chunking code | Not yet a verified continuous low-latency live ASR conversation |
| Nara TTS | Local voice runtime and voice-store implementation | Real voice quality, latency, language coverage and interruption behavior need device tests |
| Cloud | Explicitly configured Core HTTPS client and bounded, consent-gated Whisper request/response path | No deployed user Worker/account inference is proven by repository CI |
| Camera | CameraX still capture and local image-input path | Not continuous video understanding; physical camera path still needs validation |
| Device operator | AccessibilityService lifecycle bootstrap and process-local fail-closed execution gate | No screen-tree observer, action dispatcher or universal Android control is implemented |
| Activity / tasks | UI proposal surfaces and in-memory/runtime state | Do not claim durable journal, checkpointed task execution or crash-safe autonomous recovery |
| HONOR integration | Android 15 / MagicOS target | Native Magic Capsule integration is not implemented or claimed |

### Hard product truth

Skydive is currently a substantial Android assistant foundation and a redesigned alpha, not yet a completed live multimodal autonomous assistant. The AccessibilityService deliberately reads no screen content and dispatches no gestures. The execution gate is not a complete authorization policy. The UI must continue to label unimplemented capabilities as unavailable.

## 4. Definition of “30× better”

“30×” is a quality ambition, not a measured performance claim. We will translate it into observable acceptance criteria and report actual measurements rather than inventing a multiplier.

1. **Reliability:** repeatable install/start/stop; no uncaught crash during the defined soak test; every failed or cancelled operation reaches a recoverable state.
2. **Conversation:** streaming text, true incremental speech recognition, responsive TTS, interruption/barge-in, and correct Burmese/English/mixed-language behavior.
3. **Multimodal:** explicit image, audio-file, video-file and (only after safe implementation) live camera/screen inputs with bounded queues and timestamps.
4. **Intelligence:** verified local model response, context management, tool planning, source/evidence tracking and honest uncertainty.
5. **Safety:** no device action without fresh observation, exact user approval, scope validation and a functioning emergency stop.
6. **Performance:** report cold/warm model load, first-token latency, speech latency, peak memory/PSS, thermal throttling, battery drain and frame pacing on the actual device.
7. **UX:** no clipped/overlapped layouts, accessible touch targets, Burmese/English font correctness, clear state feedback and a coherent visual system.
8. **Privacy and cost:** local by default where supported; every network path disclosed and consent-gated; no paid fallback; bounded retention and explicit deletion.
9. **Maintainability:** separate UI, domain state, runtime adapters, persistence, safety policy and platform services; tests for boundaries and failure paths.
10. **Release quality:** reproducible build, versioned changelog, signed release process, checksum, license/provenance register and device acceptance evidence.

No target-device performance number is accepted until measured on HONOR ALI-AN00 / Android 15.

## 5. Milestone sequence and gates

Milestones are sequential where they depend on earlier safety or runtime work. A milestone is complete only when source, automated tests, CI evidence and its required runtime evidence are recorded.

### M0 — Baseline integrity and project truth
**Checkpoint:** in progress; source and exact-head CI audited on 2026-12-19.

- Preserve the current Nocturne/M2 line and its green exact-head build.
- Establish one authoritative status document and correct stale project entry points.
- Record exact commit, PR base/head, test counts, APK identity and artifact checksums.
- Keep `main` and historical PRs untouched until integration is deliberate.

**Exit:** docs identify the true active branch, build and capability boundary; no false release or device-acceptance claim.

### M1 — Runtime reliability and architecture boundaries
- Split the 2,000-line Activity orchestration into lifecycle-safe coordinators for model, chat, audio, TTS, camera and Core networking.
- Move UI state into explicit immutable state/events; keep native LiteRT resources owned by one serialized runtime.
- Add deterministic recovery tests for cancellation, Activity recreation, process death, concurrent actions and resource cleanup.
- Add structured, privacy-safe diagnostics with redaction and bounded retention.
- Preserve behavior during refactoring; each extraction must pass exact-head CI before the next.

**Exit:** no regression in existing flows; testable ownership and shutdown; no leaked native runtime or stuck loading/sending state.

### M2 — Real local model qualification
- Verify official model source, license, exact file size, checksum, LiteRT-LM compatibility and architecture.
- Do not raise the 3 GB limit or lower RAM reserve just to admit a larger model.
- Measure cold/warm load, peak PSS, first-token latency, throughput, sustained thermal behavior and OOM recovery on HONOR.
- Provide clear model compatibility diagnostics and a safe retry/remove path.

**Exit:** at least one compatible model completes repeated text and image turns on the actual device within measured memory/thermal limits.

### M3 — Live bilingual voice
- Implement bounded streaming ASR with partial hypotheses, VAD/end-of-turn policy and cancellation.
- Integrate Nara SAR and Nara TTS into one conversation state machine.
- Add barge-in, echo-aware turn handling, playback interruption and explicit microphone/privacy indicators.
- Benchmark Burmese, English and mixed utterances; preserve natural script and language choice.

**Exit:** real-device voice conversation passes repeatable latency, accuracy, interruption and long-session tests.

### M4 — Multimodal media
- Add bounded audio/video file import with format validation, duration/size limits and progress/cancel.
- Implement timestamped frame sampling and audio-track processing before any live A/V fusion.
- Only then implement live camera observation with explicit user control, frame-rate limits and visible capture state.
- Add tests for queue pressure, timestamp ordering, orientation, corrupt files, cancellation and cache cleanup.

**Exit:** verified local media understanding; live camera/video remains explicitly unavailable until separately accepted.

### M5 — Safe Android operator
- Define observation schema, redaction, freshness TTL, app/package scope and target identity.
- Build a typed action schema and dry-run preview.
- Require exact-action approval bound to the observed target and a short expiry.
- Enforce gate + approval + freshness + scope at the final dispatcher boundary, not only in UI.
- Add user takeover, cancellation and emergency-stop propagation to every running action.
- Never implement hidden or background actions that bypass Android permission/consent surfaces.

**Exit:** adversarial tests prove fail-closed behavior; user-approved actions execute only within declared scope and can be stopped.

### M6 — Durable tasks and recovery
- Introduce durable task records, checkpoints, idempotency keys and append-only event history.
- Recover safely after process death, app update, network loss and native runtime failure.
- Never replay a side effect automatically unless its idempotency and approval state are still valid.
- Add export/delete controls and bounded storage policies.

**Exit:** crash/restart tests show accurate task status and no duplicate or unauthorized action.

### M7 — UX, accessibility and performance qualification
- Validate every route at compact/large font scales, Burmese/English content, keyboard open, landscape and low available height.
- Add accessibility semantics, keyboard/focus behavior, contrast checks and 48dp touch targets.
- Profile Compose recomposition, animation, frame pacing, startup and memory.
- Retain Nocturne identity; refine based on real screenshots, not mockups.

**Exit:** screenshot set and interaction checklist accepted on emulator and HONOR; measured performance meets published budgets.

### M8 — Release qualification
- Update default-branch integration only after branch reconciliation and PR review.
- Produce release-signed artifact with documented signing custody; never use debug key as production key.
- Generate changelog, SBOM/dependency/license register, provenance, checksum and rollback plan.
- Complete physical-device acceptance and security/privacy review.

**Exit:** reproducible release, full evidence bundle and honest public capability statement.

## 6. Device-specific guardrails

- Primary target: HONOR ALI-AN00, Android 15 / MagicOS 9, ARM64.
- Keep the app usable without a PC, ADB, root or Shizuku.
- Treat available RAM as dynamic; do not assume advertised total RAM is allocatable to the model.
- Current importer maximum: 3,000,000,000 bytes. Current inference preflight requires model file size plus 1 GiB available RAM. Neither is proof of peak runtime fit.
- No model is bundled into the APK or repository. The user must obtain it from an official source and accept its license.
- Free-first: no paid API, paid hosting, subscription or automatic paid fallback. Any optional cloud request must be explicit, consent-gated, bounded and clearly labelled.

## 7. Engineering rules

1. Inspect the live branch and latest commit before each implementation batch.
2. Work on a feature branch; never force-push or modify `main` as a shortcut.
3. Make the smallest coherent change; do not combine unrelated milestones.
4. Add tests before or with behavior changes, including negative and cancellation paths.
5. Run exact-head Android and Node CI; inspect reports, not just green badges.
6. Never call CI success physical-device acceptance.
7. Never claim a capability because a UI control exists.
8. Never widen model limits, remove safety gates or add network fallback to make a demo appear successful.
9. Record any failed attempt and its exact commit; do not replace it with an older passing artifact.
10. Stop and report when a required real-device or account test cannot be performed; do not fabricate the result.

## 8. Current next work

The first implementation batch on `feature/alpha29-reliability-and-acceptance` is the M0 documentation and baseline-integrity correction. The next code milestone is M1: extract one lifecycle-safe subsystem at a time from `MainActivity`, starting with a well-bounded component whose dependencies and cleanup behavior can be tested independently. No broad rewrite and no device-action executor will be introduced as a shortcut.
