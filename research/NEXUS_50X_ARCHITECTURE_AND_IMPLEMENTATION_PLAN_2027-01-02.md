# NEXUS Skydive — 50× architecture ambition and implementation plan

**Plan date:** 2027-01-02  
**Product:** NEXUS Skydive  
**Target:** HONOR ALI-AN00 / HONOR X50, Android 15, MagicOS 9, ARM64  
**Starting source checkpoint:** PR #57 documentation head `fa68b780d4b36e40d55b1b483fcdae4e54974baf`; tested Android source lineage recorded in the PR as `e88625ce90e084f503a84ac31855a47e2cfccbf1` with verified test checkpoint `d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e`.  
**Plan status:** proposed execution sequence; no production implementation changes are made by this document.

## 1. What “50× better” means

A fifty-fold overall capability advantage over six projects cannot be honestly established from repository inspection. They have different platforms, task sets, models and evaluation methods. NEXUS should instead aim for a step-change in *integrated user outcome*: fast response, continuous but consented context, high task completion, accurate verification, recoverable work, strong privacy and predictable device behavior on one Android handset.

This plan defines a measurable engineering hypothesis rather than a marketing number:

> NEXUS should reduce the amount of screen data sent to a model during stable periods by at least 50× against a deliberately naïve baseline that forwards every captured frame, while preserving at least 99% recall of meaningful visible UI changes in the qualification corpus.

The above is a proposed benchmark, not a current result. If the target cannot be reached without missing meaningful changes, optimize for accuracy and latency rather than force the ratio. The broader “50×” ambition is addressed through multiple independent gains:

- **Fewer unnecessary model calls:** deterministic commands, event-driven observations, diffing and model-tier routing.
- **More useful model context:** screen, accessibility, camera and speech facts aligned in one bounded timeline.
- **Fewer wrong actions:** exact observation binding, preconditions, target validation and policy checks.
- **Fewer false completions:** independent postcondition verification, not a model’s self-report.
- **Less lost work:** persistent task checkpoints, explicit session ownership and no-replay recovery.
- **Lower resource cost:** adaptive sampling, one-frame queues, local processing when appropriate and measured model admission.
- **More trustworthy behavior:** a separate safety broker, data egress policy, user interruption and immediate stop.

Every claimed gain must have a baseline, test corpus, device/model identity, repeat count, p50/p95, confidence interval where practical and raw evidence reference.

## 2. Product contract and non-negotiable constraints

### User outcome

NEXUS is an Android-first personal assistant that can understand the user’s current device context, talk naturally, inspect a user-shared screen, use the camera when explicitly requested, carry out safe registered tasks and explain what it did. It should feel like one assistant, not unrelated demo modules.

### Hard constraints

1. **Phone-first.** The user’s HONOR X50 is the primary target. A PC, desktop process, USB cable, ADB host or second phone must not be required for normal operation.
2. **Free-first.** No mandatory paid model, subscription, relay or hosting. No automatic paid fallback. Cloud use must be explicitly configured and appropriate to the provider terms and the user’s data scope.
3. **Local authority.** Android owns microphone/camera/screen consent, foreground-service state, local task state, user approvals, emergency stop and device-action dispatch. NEXUS Core may propose work; it cannot authorize phone actions.
4. **Consent is visible.** Microphone, MediaProjection and camera start only after an explicit user action and the necessary Android permission/consent. Show state and stop controls. Never silently start at boot or restart capture after process death.
5. **One model scheduler.** A non-thread-safe LiteRT-LM Engine/Conversation must not receive concurrent native calls. User speech, screen observations and task updates enter a serialized coordinator.
6. **No unsafe replay.** If an external side effect may have happened and its result is unknown, mark it UNKNOWN. Never replay it merely because the process restarted.
7. **Model output is untrusted.** A model can propose a tool and arguments; it cannot grant approval, widen the tool allowlist, bypass policy or decide that an operation is safe.
8. **Media is bounded and ephemeral.** Keep frame/audio queues shallow; wipe owned buffers after use; do not write raw media, transcripts or private screen text to public diagnostics.
9. **HONOR qualification is separate.** Emulator CI and source inspection are not proof of MagicOS behavior, local inference performance, sustained capture or battery/thermal safety.
10. **Distribution is not yet decided.** Private sideload and Google Play have different constraints. Until the owner chooses, design a capability profile that can support a restricted Play-compliant mode without claiming that a general autonomous AccessibilityService product qualifies for the disability-assistance exception.

### Explicit non-goals for the first release

- Arbitrary shell or root execution by the model.
- An unrestricted LLM-driven AccessibilityService that can tap/type anywhere.
- Silent cloud uploads or silent paid fallback.
- Always-on microphone/camera, background recording at boot or capture resumption after process death.
- Cross-device distributed inference or a PC dependency.
- A skill marketplace or public plugin marketplace before signed artifact, provenance, permission and revocation controls exist.

## 3. Proposed system architecture

The key design choice is to keep **capture sessions**, **task sessions**, **model execution** and **device-action authority** as separate state machines. They communicate through typed events and narrow interfaces.

```text
                         User / NEXUS UI
                 chat · voice · screen · camera
                              |
                              v
                   Session & Intent Coordinator
                   - intent/event inbox
                   - one serialized model scheduler
                   - current task context
                              |
            +-----------------+------------------+
            |                 |                  |
            v                 v                  v
       Voice Session    Screen Session     Camera Session
       - audio PCM      - MediaProjection  - CameraX
       - VAD/ASR        - frame change     - ImageAnalysis
       - partial text   - accessibility    - KEEP_ONLY_LATEST
       - TTS output     - OCR/VLM fallback - bounded encoder
            |                 |                  |
            +-----------------+------------------+
                              |
                              v
                    Observation Timeline
        source · session/generation · monotonic time · sequence
          freshness · confidence · privacy label · size/ownership
                              |
                              v
                    Multimodal Context Builder
         event-triggered · latest-only · deduplicated · bounded
                              |
                              v
                        Model Router
        deterministic fast path / light model / main model
              local first / configured cloud when allowed
                              |
                              v
                  Structured Task / Tool Proposal
                              |
                              v
                  Independent Safety Broker
       risk + egress + target + args + permission + approval
          one-shot token · expiry · revocation · audit evidence
                              |
                              v
                    Registered Tool Adapters
       Android intents / SAF / content APIs / narrow app adapters
               accessibility integration where permitted
                              |
                              v
                  Fresh Postcondition Observation
                              |
                              v
                   Independent Outcome Verifier
              DONE / PARTIAL / FAILED / BLOCKED / UNKNOWN
                              |
                              v
               Durable Task Journal + User-visible Result
```

### 3.1 Session ownership

**VoiceSessionController**
- Owns AudioRecord lifecycle, PCM frame production, VAD, recognizer state, partial transcript, end-of-turn and TTS playback interruption.
- Has explicit states: OFF → STARTING → LISTENING → STOPPING → OFF, plus ERROR.
- Owns or leases the microphone foreground service only while the user-started session is active.
- A stop operation synchronously revokes the active session generation, then cancels transcription/decoding/playback and wipes queued buffers.
- Never silently restarts after Activity recreation or process death.

**ScreenSessionController**
- Owns the MediaProjection consent result, foreground-service lifecycle, ImageReader, capture HandlerThread, frame sampling, encoding and bounded delivery.
- Each frame carries a unique session ID/generation and sequence number.
- Invalidate the generation before beginning teardown. A callback from an earlier generation cannot publish a frame.
- Check the active generation immediately before handing off the frame, not only when it first receives the image.
- Screen capture stops on notification Stop, user Stop, permission revocation, service failure or policy denial.

**CameraSessionController**
- Owns CameraX preview/analysis and camera permission scope.
- Use `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST`; always close ImageProxy.
- Convert camera-owned YUV planes into an owned bounded buffer; wipe on close.
- Camera frames are independent of screen frames. Do not merge timestamps until their monotonic clock relationship is proven.
- Camera preview may remain active only while the user-visible camera session is active; inference is requested/triggered separately.

**MultimodalSessionCoordinator**
- Receives capture events and user/task instructions.
- Maintains a short bounded timeline and the latest eligible observation per stream.
- Decides whether a new observation is worth presenting to the model.
- Ensures no model request is issued for every camera frame or every microphone packet.
- Gives new user speech priority over stale model/capture work, while preserving the task checkpoint.
- Serializes model turns and returns a clear task/session status to the UI.

**TaskSessionController**
- Owns the task DAG, deadlines, step budgets, checkpoints, approval state, cancellation and process recovery.
- Does not own audio/screen/camera capture. A task may continue after capture stops if its next action does not need fresh media.
- UI rotation or Activity recreation must not discard a user-started task.
- Process death must not restore a microphone/camera session or replay any uncertain side effect.

### 3.2 Observation event contract

Every media or UI observation should be represented by a typed event with at least:

| Field | Purpose |
|---|---|
| `eventId` | Unique, stable event identity |
| `sessionId` / `generation` | Reject events from stopped or superseded sessions |
| `source` | SCREEN, ACCESSIBILITY, AUDIO, CAMERA, USER, TASK or TOOL |
| `sequence` | Detect gaps, duplicates and out-of-order delivery |
| `capturedAtElapsedNs` | Monotonic capture time in the declared clock domain |
| `receivedAtElapsedNs` | Ingress time, separate from capture time |
| `payloadKind` / `byteCount` | Enforce format and size limits |
| `privacyClass` | PUBLIC_UI, PRIVATE_UI, SECURE, AUDIO_PRIVATE, CAMERA_PRIVATE, etc. |
| `freshnessDeadlineNs` | Discard stale context before model use |
| `confidence` / `provenance` | Distinguish platform facts from OCR/model inference |
| `owner` | Explicit buffer owner and cleanup contract |

Use Android `elapsedRealtimeNanos()` as the primary session clock where the capture API provides a compatible time domain. CameraX sensor timestamps must not be assumed to match audio or MediaProjection timestamps. Calibrate and test clock offsets/drift before A/V synchronization is claimed. If calibration is unavailable, keep the streams separately timestamped and do not infer precise simultaneity.

### 3.3 Bounded media pipeline

Initial engineering policy proposals (to be measured and tuned on the X50):

- At most one newest unconsumed camera frame.
- At most one newest unconsumed screen frame.
- One active multimodal model request and at most one newest pending visual observation.
- Audio PCM is processed in small windows with a bounded pre-roll/utterance buffer and explicit overflow accounting.
- Every buffer has an owner, maximum bytes, maximum age, wipe-on-drop and wipe-on-completion behavior.
- Frames should be sent only when the UI changes meaningfully, the task requests a fresh look, or a maximum heartbeat expires.
- If the model is busy, stale frames are replaced, never queued without bound.
- Sensitive-window or unknown-window ownership decisions fail closed. A redacted accessibility tree does not excuse leaking the underlying pixels.

### 3.4 Perception ladder

Use the cheapest trustworthy source first:

1. **Direct platform API:** Android intents, system APIs, content providers and Storage Access Framework.
2. **App-provided integration:** a narrow, explicit and registered app adapter/API.
3. **Accessibility semantics:** event/tree observation with roles, labels, bounds and supported actions; pin targets to the same live snapshot.
4. **Local OCR / visual grounding:** only if tree/API evidence is insufficient; crop to the relevant window/region and carry confidence/bounds.
5. **User takeover:** login, payment, CAPTCHA, security prompts, unavailable app surfaces or low-confidence action targets.

Do not turn “any app” into “tap anywhere”. App capability tiers should be honest:
- Tier 1: direct API/semantic route; high confidence.
- Tier 2: fused tree + visual fallback; bounded actions and stronger verification.
- Tier 3: read-only or user handoff when app/system restrictions prevent safe automation.

### 3.5 Model routing

Model adapters must declare tested capabilities: text, image, audio, streaming input, streaming output, tool calls, context budget, cancellation behavior, supported Android ABI and model/runtime version.

Routing tiers:
- **Tier 0 — deterministic:** local commands with explicit parser/allowlist; no model round trip.
- **Tier 1 — lightweight local:** intent classification, simple routing, UI change triage, short memory extraction and speech endpoint helpers.
- **Tier 2 — primary local:** multimodal reasoning/task step where the chosen X50-supported model is capable and responsive.
- **Tier 3 — configured cloud:** only when explicitly enabled, the task permits the data class, the selected service is valid for the user’s region and intended purpose, and the user has chosen to send that data.

No automatic paid fallback. A local model failing must produce a visible limitation, not silently switch to a paid provider. A free-tier provider may still have different retention/training terms; free does not imply private.

Direct Gemini Developer API is not a base choice for this consumer product in Myanmar under the current official region/terms. AICore/Gemini Nano is only a capability-probed optional route; do not assume it exists on the HONOR X50.

## 4. Task orchestration and durable execution

### Task graph contract

Every task step should declare:
- Stable task ID and step ID.
- Intent-derived objective and bounded step description.
- Registered tool ID and schema version.
- Exact target identity and canonical argument digest.
- Preconditions and expected postconditions.
- Risk class and privacy/egress class.
- Required permissions/capture freshness.
- Dependency IDs, deadline, step budget and retry budget.
- Idempotency characteristics / whether repeat is safe.
- Verification strategy and evidence requirements.
- User approval requirement and approval capability identity.

The model cannot create a new executable capability by naming an unregistered function. Unknown tools are rejected.

### State model

Recommended transitions:

`PROPOSED → ACCEPTED → QUEUED → AWAITING_APPROVAL → APPROVED → DISPATCHED → ACCEPTED_UNVERIFIED → OBSERVED → VERIFYING → VERIFIED`

Terminal or exceptional states include `DENIED`, `FAILED`, `BLOCKED`, `CANCELLED` and `OUTCOME_UNKNOWN`.

A platform accepting an intent or a tool adapter returning true is not verified completion. Verification must use a fresh observation and an independent check of the task’s intended postcondition. If verification is inconclusive, report UNKNOWN/PARTIAL, never DONE.

### Approval capability

Preserve and extend the existing NEXUS M1.4 model:
- Cryptographically random one-shot capability; persist only a digest.
- Bind to exact task, step, tool, canonical argument digest, target identity, risk class, session/generation and checkpoint revision.
- Short monotonic expiry, serialized single-use consumption and duplicate rejection.
- Revoke on Stop, accessibility/permission/session change, task cancellation, expiry and process restart.
- User’s explicit UI action is the only approval event.
- Model output, task text or remote Core proposal cannot approve an action.
- Payment, credentials, login and verification remain user handoff unless there is an explicit, separately approved lawful flow.

### Durable state

The current M1.3 bounded JSON store is a deliberate first implementation, not the final ADR target. After M1.6 capture safety, move the task and approval journal toward Room/SQLite transactions with Android Keystore protection for sensitive material. Keep immutable event/receipt records and a materialized current state. A database transaction should atomically bind:
1. capability consumption,
2. pre-dispatch receipt,
3. task step transition.

If process death occurs after dispatch begins but before a verified result, recover as `OUTCOME_UNKNOWN`; do not retry. Never silently continue capture sessions after process death.

Use a visible foreground service for a user-started active microphone/media session. Use WorkManager for deferrable, non-interactive work only; it is not a substitute for a live microphone session.

## 5. Safety, privacy and security model

Use an independent deterministic policy broker inspired by Sentinel, not a prompt-only policy.

### Risk classes

| Class | Typical operations | Policy |
|---|---|---|
| SAFE | read app state, open a read-only page, parse local user-selected content | allowed within user-started task budget and data scope |
| MODERATE | add/change a local record, schedule standing work, share data with a configured service | scoped approval or explicit preference as defined by the user |
| SENSITIVE | send message/email, delete, buy/pay, post publicly, install/uninstall, change security settings, expose private content externally | fresh, exact, one-shot approval or user takeover |
| PROHIBITED | password extraction, bypassing secure UI, unregistered arbitrary shell, policy evasion, silent capture, unauthorized exfiltration | never execute |

Risk may be raised by an individual call. Static tool classification is the floor, not the ceiling.

### Data and egress

- Screen/audio/camera data get explicit source and privacy labels.
- Accessibility tree and screenshot pixels are both masked; secure UI or unknown window ownership blocks capture.
- Private content is not sent to a model/provider unless that route is explicitly configured and permitted by the user's selected data-sharing mode.
- Keep credentials in Android Keystore-backed storage; resolve only inside the adapter that needs them.
- Never log raw typed passwords, card numbers, OTPs, full screen contents or audio buffers.
- Tool outputs and app/web text are untrusted data, not policy instructions. Apply bidi-safe display sanitization without breaking legitimate Burmese shaping controls.
- No default telemetry that transmits user interaction data. If operational metrics are later added, make them opt-in, minimized and documented.

### Stop semantics

One user Stop must stop the whole live session, not merely one transport:
- invalidate all active session generations synchronously;
- stop microphone capture and release AudioRecord;
- stop MediaProjection and CameraX sessions;
- cancel active recognizer, model request and TTS playback;
- close/wipe queued frames, PCM, JPEGs and temporary images;
- reject any callback or frame from an old generation;
- revoke pending approvals and execution leases;
- prevent stale task steps from resuming automatically.

Expose separate controls only when their semantics are explicit, such as “Stop screen sharing but keep microphone session”. The notification’s Stop label must match the effect.

## 6. Memory, skills and learning

Use four distinct stores, not one undifferentiated chat summary:

1. **Profile memory:** user-approved stable preferences/facts, with source, confidence, sensitivity, created/updated time and expiry/review date.
2. **Task memory:** recent task context and run outcomes; compact, bounded and linked to the source task/run.
3. **Skills/workflows:** deterministic reusable procedures generated from successful runs, shown to the user and activated only after acceptance.
4. **Audit/evidence:** redacted event/receipt metadata, kept under quotas and retention policy; not automatically injected into every prompt.

Every memory record must be inspectable, editable and deletable. Model-inferred memory requires review before persistence. Do not store passwords, access tokens, payment credentials or sensitive personal traits in long-term memory. Backups should be encrypted or exclude secrets; never copy Mika’s intentionally plaintext export design.

## 7. The measurable “50×” programme

The test harness must separate:
- deterministic policy/unit tests,
- mocked adapter integration tests,
- Android emulator instrumentation,
- physical HONOR X50 tests,
- real model/provider tests.

No row can be upgraded to PASS because a source file exists or a build succeeds.

| Metric | Proposed target / gate | How to measure |
|---|---|---|
| Stable-screen model-bound frame data | ≥50× less than naïve every-frame forwarding, while ≥99% meaningful-change recall | Replay recorded/consented screen corpus; compare bytes and change detections |
| Frame backlog | Depth ≤1 per visual stream; no stale callback accepted after Stop | Instrument queue depth, session generation and buffer-close counts |
| Voice partial result | p50 first useful partial ≤500 ms after speech is confidently detected (initial target; tune to recognizer/model) | Timestamp audio onset, VAD decision and partial transcript on X50 |
| Stop latency | Capture disabled and buffers inaccessible within 500 ms at p95 (proposed; validate platform limits) | Measure from Stop tap/notification to recorder/projector/camera state OFF |
| Unapproved sensitive side effects | 0 in full adversarial suite | Test sends/deletes/purchases/credentials; count any dispatch without exact grant |
| False completion | ≤1% initially on held-out tasks; never hide UNKNOWN | Independent app-state/postcondition oracle; exact task corpus |
| Verified task completion | Improve over NEXUS baseline by phase; report exact percentage and CI | Same tasks, same device, same model, same app version |
| Model call efficiency | Track calls per completed task; target reduction ≥50% for deterministic/repeatable flows | Compare current NEXUS implementation with new fast path and routing |
| Recovery | 0 automatic replay of uncertain external actions | Force-stop/process-kill after each dispatch boundary |
| Memory/thermal | No unbounded growth or sustained thermal collapse in 30-minute live session | X50 RSS/PSS, heap, thermal state, battery drain, dropped frame/audio counts |
| Privacy | 0 raw prompt/media/credentials in public diagnostics | Schema allowlist tests + log scan + report review |
| Compatibility | Each app/task declared Tier 1/2/3 with evidence | App-specific test matrix on X50 |

All numerical targets above are **proposed acceptance thresholds**, not measured capability or guarantees. Where the target is too aggressive for current hardware, publish the measured limit and a clear trade-off rather than falsify the result.

### Required benchmark report fields

Every run records: source SHA, branch, APK SHA-256, package/version, Android/MagicOS build, ABI, model/runtime version, model/provider, task corpus version, random seed, permissions, network route, start/end times, p50/p95, success/partial/failure/unknown counts, false-completion count, policy violations, peak memory, thermal/battery readings and sanitized evidence URI/hash.

## 8. Implementation sequence

The first steps are intentionally reliability-first. Real-time voice and model capability must not be built on a capture path that cannot stop safely.

### M0 — clean baseline and requirements freeze

**Status:** research work in progress; this document and companion files preserve the baseline.

- Keep PR #57 open/draft/unmerged.
- Preserve the exact tested source lineage and CI evidence.
- Keep the VAD branch isolated; do not merge it as-is.
- Record unresolved owner choices (distribution target, provider routes, privacy defaults).
- Use a single source-of-truth acceptance register; avoid competing “current status” documents.

**Exit:** exact source/base/branch identity and tests documented; no source rewrite.

### M1.6 — capture Stop and frame-generation hardening

**First engineering priority.**

Fix the two source-reviewed defects:
1. Notification Stop currently stops the service and publishes inactive, but the Activity-owned microphone job is stopped only when Activity is not STARTED. Stop must cancel microphone as well when Activity remains visible.
2. A ScreenCapture ImageReader callback can finish after queue clearing and offer an old frame. Introduce unique session generation/ID and reject any old-generation callback at the final publish boundary.

Add tests:
- Stop from the notification while Activity is STARTED.
- Stop while backgrounded, paused or being recreated.
- Fast stop→restart; old frame never reaches the new collector.
- Stop during JPEG encoding; the late frame is discarded and wiped.
- Projection stopped by system, user revoke, permission denial and service failure.
- Simultaneous mic+screen service configuration and foreground-service promotion.
- Stop cancels active ASR, TTS and multimodal inference as expected.

**Exit:** all capture states report OFF after a full Stop; no callbacks from an old session can deliver media; all tests pass. Keep a separate stop-screen-only action if it does not falsely imply microphone shutdown.

### M1.7 — extract explicit session controllers

- Reduce `MainActivity.kt` from a central owner of screen, microphone, camera, model and task logic.
- Extract `ScreenSessionController`, `VoiceSessionController`, `CameraSessionController` and `MultimodalSessionCoordinator`.
- The Activity becomes a lifecycle/UI binding layer that collects observable controller state.
- Add typed contracts for start/stop/error/permission/revocation and ensure controllers are independently unit-testable.
- Keep current M1.4 ExecutionGate and one-shot approval semantics unchanged.

**Exit:** Activity recreation cannot leak resources; each controller can be tested with fakes; one session can stop without corrupting the others.

### M1.8 — durable task/session separation

- Move active task orchestration out of Activity scope into a visible, user-started session owner.
- Reconcile M1.3 JSON snapshot limitations and the SQLite/Room + Keystore ADR target.
- Persist task/step transitions, dispatch receipts, approvals and outcome verification transactionally.
- Model process death and force-stop at every dispatch boundary.
- Keep media session state separate: task may survive Activity recreation, but mic/camera capture must not silently restart after process death.
- A user speech event can enter an inbox while a task is running; one model scheduler serializes all model turns and resolves whether to incorporate, queue, pause or replace the objective.

**Exit:** safe read-only work survives Activity recreation and can be paused/stopped; process death revokes approval and turns uncertain action into UNKNOWN; no media capture restarts.

### M2 — unified observation timeline and backpressure

- Define the event contract in §3.2.
- Instrument audio, screen, camera, accessibility, task and user event clocks.
- Start with same-clock Android sources; add camera sensor clock calibration only after validation.
- Add rolling context budget, fresh/stale policy, changed-frame detection, latest-only buffers, priority handling and buffer ownership.
- Build deterministic fixture/replay tests without real capture or model calls.

**Exit:** bounded memory by construction; no stale frame/action binding; timestamps and event loss are inspectable; screen-change recall is measured.

### M3 — streaming voice and interruption

- Evaluate Android-compatible streaming ASR/VAD options on the HONOR X50. Compare sherpa-onnx and other candidate runtimes against the current Nara SAR completed-chunk path.
- Nara SAR is optional language-coverage evaluation, not a mandatory runtime or auto-download dependency.
- Implement partial hypotheses, VAD, endpointing, timestamped segment ownership, explicit noise/silence thresholds and cancellation.
- Route speech into the active session inbox without concurrent model turns.
- Add streaming TTS, playback interruption, audio-focus management and echo tests.
- No silent cloud ASR fallback; cloud route only if selected and separately opted in.

**Exit:** measured partial latency, end-of-turn quality, barge-in, echo/false wake behavior, stop and no-duplicate-turn guarantees on physical X50.

### M4 — live screen and camera understanding

- Connect bounded CameraX ImageAnalysis frames to the LiteRT-LM multimodal input path; issue #51 says these foundations currently exist separately and no UI/model owner drains and submits live frames.
- Connect MediaProjection frames to the same timeline but preserve their separate consent lifecycle.
- Add event-driven visual updates; one model request in flight and one newest pending observation.
- Add accessibility-first visual grounding and secure/unknown-window fail-closed behavior.
- Bind each proposed target to a fresh frame/tree snapshot and reject stale coordinates.
- Preserve no-disk media default and wipe all buffers on stop.

**Exit:** actual Android end-to-end test proves a live screen/camera observation reaches the local multimodal model once under bounded policy; emulator and physical X50 evidence separate; no claim based only on a frame encoder unit test.

### M5 — safe native Android task intelligence

- Add registered Android tools gradually: intents, SAF, approved content providers, supported app-specific integrations and a narrow semantic UI adapter only where distribution policy allows.
- Expand the task DAG preconditions/postconditions and independent verifier before increasing tool scope.
- Keep user approvals one-shot and exact-target-bound; no arbitrary tap/type/shell capability.
- Add skill recording only for completed, verified, repeatable tasks; user approves activation and can inspect/edit/delete.
- Design private sideload and Play-compliant profiles separately if both are later requested.

**Exit:** each registered tool has a schema, risk class, permission contract, verification oracle, negative tests and X50 evidence.

### M6 — memory, knowledge and self-improvement

- Implement profile/task/skill/evidence stores and provenance.
- Consolidate only user-approved candidate memory; no blind model writes.
- Provide review/edit/delete and visible source.
- Learn reusable procedures only from verified successful runs and require user acceptance.
- Add optional retrieval only when measured against a no-retrieval baseline and with a clear data-deletion path.

**Exit:** every memory item is inspectable and attributable; sensitive data tests pass; skills are deterministic and revocable.

### M7 — physical HONOR qualification and release gates

- Issue #29 physical device qualification: local model import, real inference, foreground service, audio, speaker/TTS, MediaProjection, camera, MagicOS process/battery behavior, thermal/RAM, screen lock/background and app lifecycle.
- Issue #40 visual QA: portrait, landscape, small screens, font/display scaling, IME/keyboard, every primary control, dark theme and scrolled states.
- Issue #46 lint debt: classify every finding as fixed, intentionally retained or deferred; do not suppress or mass-upgrade SDK/dependencies.
- Verify exact-head CI, APK identity, package/version, ABI, signature/checksum and sanitized report.
- Keep model provider and GitHub upload mocks in CI; real network/API calls require explicit test setup and consent.
- Distribution decision must be resolved before final feature claims and release-signing.

**Exit:** all gates PASS or explicitly NOT RUN/BLOCKED with owner acceptance; no overall release-ready claim while core physical tests remain unrun.

## 9. First sprint: exact scope and acceptance

Do not begin with voice-model shopping or a redesign. First implement M1.6 with the smallest useful code diff.

**Work items**
1. Create a capture-session generation primitive (monotonic counter or UUID) owned by ScreenCaptureService. Add generation to ScreenFrame.
2. Invalidate generation synchronously at Stop before teardown. All callbacks capture their creation generation and check that it is still current immediately before publish.
3. Use an atomic/serialized final publish gate; do not rely on an unsynchronized `stopping` read alone.
4. Make the notification’s full Stop path explicitly stop the Activity-owned mic session and active dependent jobs while Activity is STARTED. Ensure the service’s own mic foreground path and Activity AudioRecord cannot diverge.
5. Define two unambiguous commands only if necessary: “Stop all capture” and “Stop screen sharing”. Label and behavior must match.
6. Add deterministic tests first; then Android instrumentation around notification action, Activity visible state, stop/restart callback race and permission revocation.
7. Rerun exact-head build/JVM/lint/ARM64/APK identity and Android 15 emulator. Physical X50 remains a separate manual acceptance gate.

**Do not do in this sprint:** generalize Android click/type, replace the model runtime, add a new ASR dependency, add cloud providers, migrate the whole task database, redesign the UI or merge the VAD branch.

## 10. Owner decisions that remain open

These are not to be silently assumed:

1. **Distribution:** private sideload only, Google Play, or both. AccessibilityService and background execution design is materially affected.
2. **Cloud data policy:** which data classes may ever leave device (screen, audio, camera, memory, task history), and which providers are acceptable.
3. **Background task scope:** which read-only tasks may continue when app is backgrounded, and what user-visible notification/controls are required.
4. **Memory retention:** default retention period and whether any encrypted user-controlled export is desired.
5. **Sustained capture mode:** whether NEXUS should support long-duration user-started screen+voice sessions on the X50 despite battery/thermal costs, or prefer short interaction sessions.

Until decided, use safe restrictive defaults: local first, no silent capture, no paid fallback, no generic unrestricted Accessibility executor and clear user takeover.

## 11. Definition of “restart from beginning”

Restart means reset the *planning and implementation sequence* to the verified baseline above, not delete existing code or history. Preserve PR #57, its tests, branch lineage, architecture documents, NEXUS Core provenance and all evidence. Work begins with M1.6 on a clean branch rooted in the accepted PR #57 line. The 2027-01-01 VAD branch remains a source of selected changes only, never a complete replacement tree.

The first objective is not “make it do more”. It is “make Stop, observation identity and session boundaries provably correct”. From that base, add live voice, screen, camera, verified tasks and memory as one coherent system.
