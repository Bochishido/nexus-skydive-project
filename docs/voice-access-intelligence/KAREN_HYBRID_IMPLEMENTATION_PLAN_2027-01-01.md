# Karen — Hybrid Android Implementation Plan

**Updated:** 2027-01-02 (Asia/Yangon)  
**Repository:** `Bochishido/nexus-skydive-project`  
**Active implementation line:** PR [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), draft  
**Target device:** HONOR X50 / ALI-AN00, Android 15, MagicOS 9, ARM64  
**Status:** P0 exact-head CI/emulator stabilization PASS on 2027-01-01; private-sideload distribution decision accepted on 2027-01-02; first VAI-M1 semantic-click implementation slice is on a separate branch awaiting exact-head CI; physical HONOR qualification remains open.

## Owner decision and VAI-M1 update — 2027-01-02

The owner confirmed that Karen/NEXUS is **for personal use on the owner's own phone**, installed privately by sideloading. The current product is not intended for Google Play or public distribution. This resolves the distribution choice recorded as pending in the 2027-01-01 VAI-M0 audit. The decision is recorded in [ADR-0002](ADR-0002-PRIVATE-SIDELOAD-DISTRIBUTION.md).

Implementation begins on isolated branch `android/personal-sideload-action-foundation-2027-01-02`, based on the verified PR #57 documentation head. PR #57 remains unchanged, open and draft.

The first bounded action slice is tracked by [Issue #63](https://github.com/Bochishido/nexus-skydive-project/issues/63). It introduces one model-proposed, user-approved semantic AccessibilityNodeInfo click against a fresh user-requested observation. The selection is bound to observation ID, package, target-tree path, exact label, class and bounds; the service resolves the same target again immediately before dispatch, checks the armed ExecutionGate/epoch, rejects stale or risky controls, and returns ACCEPTED_UNVERIFIED rather than task completion. The first slice does not provide coordinates, ancestor fallback, arbitrary gestures, text entry, or high-impact action execution.

Current source implementation and unit regressions are committed on the new branch, but **CI has not yet qualified the branch**. No physical HONOR test, real app-control test, app install, merge, production signing or release has occurred. Treat the action feature as implementation-in-progress until exact-head Android, Node, security/guardrail and screenshot evidence are inspected.

The private distribution choice does not remove Android runtime permissions, user-enabled accessibility settings, foreground-service restrictions, MediaProjection consent, protected-window handling, privacy requirements or emergency stop. Reopen the distribution review before any public-store/commercial release.
 
This document records the current owner-approved direction. It supersedes the older cloud-first routing choice in ADR-0001 where that choice conflicts with the newer hybrid decision. It does not erase or rewrite the historical ADR.

## 1. Product direction

Karen is an Android-first personal agent, not merely a chat screen with voice input.

The launch language is **English**. Burmese speech recognition is out of scope for this phase.

The system is **local-first hybrid**:

- Use local processing for routine commands, private context, quick responses, and essential offline operation.
- Use stronger online AI when a task genuinely needs deeper reasoning, broad research, or a capability unavailable locally.
- Cloud use must be configured and visible. No silent upload of screen, microphone, files, or personal context; no automatic paid fallback.
- Keep one assistant identity, task history, memory, and tool-policy system across local and online models. Provider output is a proposal, never device authorization.

The screen-sharing experience is a core feature. Karen should be able to see a user-shared Android screen, understand the current app and what changes over time, discuss what she sees, plan multi-step work, act through permitted Android capabilities, and verify results. The user must always be able to take over or stop the session.

“50× better” is an ambition, not a measured performance claim. Improvements must be demonstrated with task-completion, latency, reliability, memory, battery, and user-supervision measurements.

## 2. Design principle: separate fast action from deep reasoning

Do not make one large language model responsible for every part of the system. Coordinate four bounded loops:

1. **Fast local loop:** voice input, simple intent recognition, deterministic allowlisted commands, immediate Stop, and short replies.
2. **Perception loop:** user-authorized screen observations and microphone segments with timestamps, source labels, freshness checks, and bounded memory.
3. **Deliberation loop:** local model first where practical; online reasoning for difficult plans or research when configured and appropriate.
4. **Policy and verification loop:** independently checks permissions, target identity, approval, action limits, current screen state, and post-action evidence.

This separation is important on an 8 GB phone: a slow model must not block Stop, a large frame queue must not accumulate, and a model must never approve its own action.

The intended flow is:

**Observe → understand → plan → policy check → approve when required → act → observe again → verify → report honestly.**

## 3. What already exists

The current Android source is real and should be extended rather than replaced.

| Area | Verified source state | Remaining gap |
|---|---|---|
| Android app | Native Kotlin/Compose app; API 30 minimum, target SDK 35, compile SDK 36; ARM64 | Exact-head CI and physical HONOR qualification |
| Screen sharing | User-consented MediaProjection foreground service; bounded JPEG frames; latest-frame buffer; capture cleanup and Stop | Current UI/model path is explicit frame analysis, not continuous temporal reasoning |
| Accessibility | User-enabled AccessibilityService reads a bounded screen/window observation | Current service is observation-only; it does not provide a general safe UI action executor |
| Microphone | User-started 16 kHz mono PCM capture; visible state; foreground/lifecycle controls | Capture belongs to Activity lifecycle; no durable live session |
| Offline speech recognition | Nara SAR runtime handles completed 1–10 second WAV chunks | Its language model uses Burmese-specific syllable constraints. Do not use it as Karen’s English recognizer |
| Speech output | Nara Mini local TTS engine, voice-pack verification, English grapheme-to-phoneme code | English voice quality, latency, accent, and HONOR performance are not yet qualified |
| Local AI | Optional user-imported LiteRT-LM model; streamed text; serialized native execution and cancellation | No measured best model or end-to-end HONOR benchmark |
| Online AI | Configurable HTTPS NEXUS Core client; bounded transcription route and task-planning proposal path | Real provider/model round trip and routing policy are not yet qualified |
| Task safety | Allowlisted local tools, task graph, one-shot approval capabilities, ExecutionGate, emergency stop, and conservative recovery | Only a very small tool set; durable background execution and independent verification remain incomplete |

### Important implementation details

- MediaProjection is already a useful foundation. Its current policy caps frame dimensions at 1,600 pixels, JPEG payloads at 2 MiB, and sampling at no more than two frames per second. Keep a capacity-one/latest-frame design rather than building an unbounded queue.
- The microphone currently stops when the Activity leaves the foreground. This is not a bug to hide; it is the current lifecycle boundary. A future live session needs a user-started foreground service, a persistent notification, and explicit Pause/Stop controls.
- The microphone must be started before screen sharing when both are needed with the current foreground-service setup. A late microphone start is deliberately rejected.
- The current task snapshot store is JSON-based, not the SQLite/Room plus Keystore design described by the older ADR. Do not describe it as fully durable or production-secure.
- Never resume microphone or camera capture silently after process death. Never replay an uncertain external side effect.

## 4. Repository and test baseline

The active implementation line is PR [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), branch `audit/engineering-companion-2026-12-28`, based on `feature/live-camera-local-model-inspection`.

At this audit:

- PR #57 was open and draft. Its branch was 44 commits ahead of its base and 0 commits behind it.
- The branch head was `0ffe45596f9116995726f1caa8e4688316357d03`; the code-bearing base under the current documentation/test work is `fda898befa6e0857bf266a11f6b206dfbf7fbc19`.
- On the exact PR head, the Android unit-test/lint/ARM64 build job passed, but the Android 15 emulator job failed in `EmergencyStopInstrumentedTest`: the test could not observe the “created as PROPOSED” status after submitting a local task. See [workflow 53025816875](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53025816875).
- Security analysis, Node CI, and repository guardrails passed on that PR head. These results do not cancel the emulator failure.
- Earlier, code source `fda898b` had 331 JVM tests pass and 12/12 Android 15 emulator instrumentation tests pass. That is historical evidence for that exact source, not proof that the newer PR head passes.
- A separate branch named `android/live-voice-vad-foundation-2027-01-01` was found with a root commit that has no parent and no open PR. Recent workflows on that branch also showed emulator failures. Do not use it as the project base, merge it, or copy its changes without a source and test review.

**Immediate quality gate:** investigate and repair the exact-head emulator failure before layering more features onto PR #57. Determine whether the issue is the UI, the test interaction, or the task operation; do not weaken the assertion just to make CI green.

## 5. English voice decision

### English streaming ASR: benchmark a model ladder, do not guess

Use sherpa-onnx as the first runtime candidate. Its Kotlin API exposes a streaming recognizer, audio-frame input, partial results, endpoint detection, and stream reset. The current official Android sample uses the JitPack artifact `com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v2.0.4`. Pin the version; do not use a floating branch. Before adding it to NEXUS, inspect the AAR's ARM64 native libraries and verify that they coexist with NEXUS's existing ONNX Runtime Android dependency. A successful dependency resolution is not enough; the final APK must pass native-library packaging and device smoke tests.

Benchmark these English INT8 model candidates:

| Candidate | Approximate INT8 encoder size | Training material stated by the model docs | Role |
|---|---:|---|---|
| `sherpa-onnx-streaming-zipformer-en-20M-2023-02-17` | 41 MB | LibriSpeech | Small-footprint baseline |
| `sherpa-onnx-streaming-zipformer-en-2023-06-26` | 68 MB | LibriSpeech | Intermediate accuracy/resource comparison |
| `sherpa-onnx-streaming-zipformer-en-2023-06-21` | 179 MB | LibriSpeech + GigaSpeech | Larger, broader-data comparison |

All three are streaming English models and their listed Hugging Face model cards declare Apache-2.0. The quoted file sizes are the INT8 encoder only, not the total model folder or runtime memory. The 20M model also needs its decoder, joiner, and tokens; the others need their corresponding decoder/joiner/token files. Model data source and license metadata must be rechecked against the exact pinned revision before distribution.

The 20M model is the first load/performance smoke test, not the predetermined winner. Compare all three on the HONOR X50 using the same recordings and measure word error rate, partial-result latency, endpoint delay, peak memory, CPU use, heat, and battery. Include ordinary conversational English, varied speaking rates, background noise, proper names, and the user's actual accent. The small candidate is trained on LibriSpeech; do not assume read-speech performance transfers to casual conversation. The 68M and 179M candidates are there to establish whether more model capacity or broader training material improves actual results enough to justify the resource cost.

A much larger English streaming FastConformer-CTC model is documented at roughly 459 MB for one model file. Keep it outside the first phone benchmark unless the Zipformer ladder misses the quality target and a later resource test shows that a larger model is practical.

Keep all model weights separate from the APK, pin the exact model revision, verify every file checksum, and let the user download/delete models deliberately.

Do not silently use Android's generic `SpeechRecognizer` as a “local” fallback. Android documents that the implementation is likely to stream audio to remote servers and says it is not intended for continuous recognition. An on-device system recognizer may be an optional fallback only after the handset reports that it is available and the app has verified its privacy behavior.

### Speech interaction requirements

- Partial English transcript appears while the user is speaking.
- The recognizer detects when a phrase is complete without forcing 1–10 second waiting chunks.
- The user can interrupt Karen while she is speaking or reasoning.
- Use a bounded audio buffer, endpoint detection, timestamped segments, and clear drop/error reporting.
- Local ASR is the default. Cloud transcription is separate, opt-in, visible, and quota-bounded.
- Keep the existing English TTS phonemizer as a candidate, but benchmark actual voice quality and latency. Provide an Android offline TTS fallback only when an offline English voice is actually installed.

## 6. Implementation sequence

### P0 — Stabilize the source of truth

- Resolve the current PR #57 emulator test failure without weakening the safety assertion.
- Recheck branch ancestry and exact CI results after every source change.
- Keep the orphaned VAD branch out of the release path until its history and changes are reconciled.
- Preserve package identity, user data, approval state, Keystore boundaries, and current safety controls.

**Exit:** exact-head JVM, lint, APK, security, Node, guardrail, and Android 15 emulator checks pass. No physical-device claim is made yet.

### VAI-M1 — Safe Android perception and control

- Keep accessibility observation and MediaProjection as separate, permission-governed sources.
- Add semantic screen reading and app capability tiers before expanding action support.
- Add only narrow, registered action adapters. No unrestricted tap/type/swipe executor.
- Every action must recheck fresh screen state and exact target identity.

### VAI-M2 — English live voice

- Add the sherpa-onnx streaming English adapter behind a small interface.
- Build the English model store with pinned revision, checksum, storage check, cancellation, and clean removal.
- Add partial transcripts, endpoint detection, barge-in, and echo/audio-focus handling.
- Make the active voice session independent of Activity recreation, using the correct user-visible foreground service.
- Preserve an immediate Stop path that does not wait behind model inference.

### VAI-M3 — Live screen and temporal understanding

- Introduce one session coordinator for screen frames, microphone segments, transcripts, and assistant turns.
- Use a verified monotonic clock for every item. Do not assume camera, screen, and microphone timestamps share the same clock without measuring their relationship.
- Keep a bounded rolling context; drop stale frames rather than queueing them.
- Run event-driven analysis when the screen or task materially changes. Do not continuously run expensive inference at maximum frame rate.
- Give the model enough recent context to answer “what changed?” and “what happened after I tapped that?” without retaining raw media by default.

### VAI-M4 — Hybrid planner and tool router

- Route easy, safe tasks to local deterministic tools first.
- Use the local model for private or offline reasoning when it meets the task's needs.
- Use online reasoning for complex plans, research, or missing capabilities only when configured and useful.
- Treat every model response as untrusted. A cloud plan is not an executable task.
- Show the user what context leaves the phone and which provider receives it.

### VAI-M5 — Task continuity

- Move long-running task coordination out of Activity-owned coroutines.
- Persist the task, current step, observations, deadlines, approval state, and recovery state through a single native task authority.
- Use WorkManager for deferrable recovery work and a foreground service only for active user-visible sessions.
- Do not auto-resume microphone/camera capture or replay actions with uncertain outcomes after process death.

### VAI-M6 — Independent verification and safety

- Verify actual post-action state rather than trusting an LLM or the Android dispatch result.
- Preserve one-time approvals, exact action/target binding, expiry, emergency-stop invalidation, and at-most-once handling of uncertain side effects.
- Add takeover controls and explicit reporting when an action cannot be verified.

### VAI-M7 — HONOR qualification and product acceptance

Run all tests on the actual HONOR X50, separately from emulator evidence:

- English recognition quality across quiet/noisy conditions and different speaking speeds.
- Time to first partial transcript, final transcript delay, and speech interruption latency.
- Screen-understanding usefulness and stale-frame rejection.
- Task success and independent verification across a privacy-safe test set.
- Peak RAM, battery drain, heat/thermal throttling, background restrictions, notification behavior, and repeated screen-share sessions.
- Offline behavior with network disabled; cloud behavior with an explicit provider and clear disclosure.

## 7. Acceptance principles

The following are hard requirements, not aspirational metrics:

- Zero device actions without valid local authorization.
- No replay of uncertain external side effects.
- User Stop and takeover always outrank the model.
- No hidden or automatic microphone/camera/screen capture.
- No silent cloud upload or paid fallback.
- No claim that an action succeeded until independent evidence supports it.
- Essential local functions remain usable without a network connection.

Measure performance rather than claiming “50×” in advance. Track task completion, unnecessary user interventions, incorrect actions, recovery rate, first-response latency, transcript latency, verification time, memory, battery, and thermal behavior. Set numerical pass thresholds after the HONOR baseline is measured.

## 8. References

- [sherpa-onnx project and Apache-2.0 licence](https://github.com/k2-fsa/sherpa-onnx)
- [sherpa-onnx Android/Kotlin API](https://k2-fsa.github.io/sherpa/onnx/java-api/android.html)
- [English 20M streaming Zipformer model card and licence](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17)
- [English Zipformer model sizes and runtime instructions](https://k2-fsa.github.io/sherpa/onnx/pretrained_models/online-transducer/zipformer-transducer-models.html)
- [Android SpeechRecognizer limitations](https://developer.android.com/reference/android/speech/SpeechRecognizer)
- [Android MediaProjection guide](https://developer.android.com/media/grow/media-projection)

---

**Current disposition:** the product direction and source map are recorded. P0 is the first implementation task. English streaming ASR is the first new capability after the baseline is stable. The physical HONOR X50 remains the acceptance device; emulator passes alone are not sufficient.


## 9. 2027-01-01 milestone checkpoint

### P0 — source and CI stabilization

**Disposition: PASS for the current PR #57 baseline.** PR #57 remains open/draft at e88625ce90e084f503a84ac31855a47e2cfccbf1, 47 ahead / 0 behind feature/live-camera-local-model-inspection. Android workflow 53164770428 passed its build/JVM/lint/ARM64 candidate and Android 15 emulator jobs. JVM tests were 331/331 across 46 suites; Android instrumentation was 12/12. Node CI 53164770442, security 53164770496 and guardrails 53164770517 passed. Lint passed with 25 warnings and 2 hints. The exact-head ARM64 debug candidate is artifact 18412335946 with SHA-256 dc8630eda1ea10c65f0f82d74cc5b0bb593ef844388c43b7fbf0c3a7ab7bb630. It is debug-signed and side-by-side only.

The emergency-stop test repair changes UI test scrolling/visibility only. It still requires the task to exist before continuing. Production approval, expiry, emergency-stop and no-replay rules were not weakened.

### M1.5 — existing Android milestone

**Disposition: CI + Android 15 emulator qualification PASS; overall milestone NOT COMPLETE.** Report generation/restoration, permission denial, task approval, emergency stop and process-recovery UI paths passed. The diagnostic reported 7 PASS / 0 FAIL / 7 BLOCKED / 3 NOT_RUN. Those blocked/not-run checks reflect an unconfigured emulator with no Core endpoint, imported local model or granted mic/camera permissions. No local model inference or real provider request occurred.

Physical HONOR qualification, a real owner-authorized diagnostic upload to the public repository, broad visual QA and lint-warning triage remain open.

### VAI workstream separation

P0 stabilization is complete. VAI-M0 is **PARTIAL**, not complete: this checkpoint inspected the active PR/branch, media capture, Accessibility observation, microphone chunking, ASR/TTS runtimes, model runtime, task approval/safety code, manifest, build settings, selected tests and CI. Remaining M0 work includes the complete dependency/licence/version audit, unresolved architecture questions, a privacy-safe visual/action test corpus, and an explicit compatibility matrix.

VAI-M1+ implementation has not started. No sherpa-onnx runtime dependency, English ASR model weights, VAD engine or background live-session service has been added. The English streaming Zipformer candidates remain research/benchmark candidates. Keep VAI phases separate from existing M1.0–M1.5.

### Current next gates

1. Finish VAI-M0 and record dependency, licence, Android lifecycle and model/device capability evidence.
2. Complete owner-controlled physical HONOR testing; separately decide whether a public diagnostic upload is acceptable.
3. After M0 review, benchmark English streaming ASR on HONOR before selecting a model.
4. Keep screen capture, microphone recognition, model inference and speech output as separate states until a unified timestamped session coordinator is implemented and tested.


## 11. VAI-M0 audit outcome — 2027-01-01

The detailed source and policy audit is recorded in [VAI-M0 repository and architecture audit](VAI_M0_REPOSITORY_AUDIT_2027-01-01.md). The active Android source map is now clear: current AccessibilityService use is read-only and one-shot; only two native tools are registered; screen capture is explicit/one-frame analysis; microphone transcription is completed-chunk rather than partial streaming; local TTS exists but is chunked; LiteRT-LM is optional; Core is configurable but no live round trip is proven; Gemini PRs remain disconnected drafts.

A blocking distribution decision has surfaced. Google Play does not permit a general-purpose assistant to use AccessibilityService to autonomously plan and execute actions. The exception is for a verified accessibility tool whose primary purpose is disability assistance. Do not mislabel NEXUS to claim that exception. Before any VAI-M1 cross-app action executor, the owner must decide whether the product is a general-purpose assistant targeting Play (in which case AccessibilityService remains read-only or narrowly scripted and other APIs/hand-off are preferred) or a genuinely disability-assistance product with a different primary purpose. A separate distribution route may be evaluated, but Android permission, FGS, consent and privacy limits remain.

**VAI-M0 disposition:** technical source audit COMPLETE; overall M0 PARTIAL / OWNER DECISION REQUIRED. VAI-M1+ implementation NOT STARTED. No sherpa-onnx dependency, English ASR weights, VAD service or background live-session service has been added. Physical HONOR qualification NOT RUN. Model selection remains a benchmark decision, not an implementation commitment.

Next gates: owner distribution decision; Play disclosure/declaration design if relevant; exact voice asset licence check; HONOR resource baseline; privacy-safe synthetic app/UI corpus and app compatibility matrix. Do not silently resolve these gates in code.
