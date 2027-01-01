# NEXUS Skydive — clean restart handoff

**Handoff date:** 2027-01-02 (Asia/Yangon)  
**Canonical repository:** `Bochishido/nexus-skydive-project`  
**Accepted product checkpoint:** PR #57 head `fa68b780d4b36e40d55b1b483fcdae4e54974baf`  
**Research branch:** `research/50x-repository-audit-2027-01-02`  
**Target handset:** HONOR ALI-AN00 / HONOR X50, Android 15, MagicOS 9, ARM64

This file is the handoff for the next engineering phase. “Restart from beginning” means start a clean, evidence-based implementation sequence from the accepted repository baseline. It does **not** mean delete code/history, restart the whole product, merge stale branches, reinstall or replace the user’s existing apps, or discard prior decisions.

## 1. The first page to read

Read these files in this order before touching source:

1. `NEXUS_START_HERE.md` — current repository handoff and latest CI record.
2. `docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md` — canonical milestone and evidence status.
3. `docs/ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md` and `docs/REALTIME_MULTIMODAL_ARCHITECTURE.md` — live capture and voice requirements.
4. `docs/M1_2_NATIVE_TASK_GRAPH.md`, `docs/M1_3_DURABLE_TASK_STORE.md`, `docs/M1_4_SAFE_EXECUTION.md`, `docs/M1_5_ANDROID_SELF_TEST_BRIDGE.md` — task, persistence, safety and diagnostic contracts.
5. `docs/voice-access-intelligence/ARCHITECTURE_SPEC.md` — Android intelligence and product scope.
6. The four files in this research directory — comparative audit, architecture/roadmap, source register and this handoff.

Do not read the six upstream projects as six implementation instructions. Use the adoption register in the comparative audit.

## 2. What is actually verified

### Repository/PR state

- Repository: [Bochishido/nexus-skydive-project](https://github.com/Bochishido/nexus-skydive-project)
- PR #57: [Stabilize Android screen-share, approval checks and dark UI](https://github.com/Bochishido/nexus-skydive-project/pull/57)
- State: OPEN / DRAFT / UNMERGED.
- Head branch: `audit/engineering-companion-2026-12-28`
- Head SHA: `fa68b780d4b36e40d55b1b483fcdae4e54974baf`
- Base branch/SHA: `feature/live-camera-local-model-inspection` / `854590a78b82b22641bf12e4f73a1b0b1c85e4d9`
- PR metadata: 56 commits, 24 changed files, 2,754 additions, 262 deletions.
- Keep PR #57 draft. No merge or retarget is part of this handoff.

### Exact-head CI

The following exact-head workflow runs all completed successfully on `fa68b780d4b36e40d55b1b483fcdae4e54974baf`:

| Gate | Run | Result |
|---|---:|---|
| Android build/JVM/lint/ARM64 APK and Android 15 emulator | 53176866417 | SUCCESS |
| Node/Core CI | 53176866440 | SUCCESS |
| Security Analysis | 53176866477 | SUCCESS |
| Repository engineering guardrails | 53176866422 | SUCCESS |

The Android workflow has successful unit/lint/ARM64 and Android 15 emulator jobs. The last recorded count is **331 JVM tests + 12 Android instrumentation tests = 343**. The Android 15 emulator is not the physical HONOR X50. Lint still has 25 warnings and 2 hints; a successful lint task does not mean a clean-lint report.

Artifacts:
- Emulator evidence: [18417760546](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866417/artifacts/18417760546)
- ARM64 debug candidate: [18417231177](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866417/artifacts/18417231177)
- Emulator install bundle: [18416708307](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866417/artifacts/18416708307)
- JVM and lint reports: [18416668356](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53176866417/artifacts/18416668356)

### Exact qualification boundary

Passed:
- Android build, JVM test task, lint task and ARM64 debug candidate identity checks.
- Android 15 emulator instrumentation suite.
- Node/Core CI, Security Analysis and repository guardrails.
- Bounded diagnostic report schema/digest/field allowlist/privacy validation on the emulator.

Still NOT RUN, PARTIAL or NOT COMPLETE:
- Physical HONOR X50 / MagicOS 9 capture, foreground service, background, thermal, model, voice and battery qualification.
- Real local-model inference on the HONOR handset.
- Real configured Core/provider round trip on the physical handset.
- Real diagnostic upload to GitHub or any relay.
- Full MediaProjection consent/grant/deny/revoke/repeat-session and simultaneous mic/screen lifecycle qualification on the physical phone.
- Live streaming ASR, VAD, partial transcription, end-of-turn, barge-in, live duplex voice and timestamp-aligned A/V reasoning.
- CameraX-to-local-model live frame consumption.
- Full visual audit across landscape, small screens, font/display scaling, keyboard/IME and every primary control.
- Final distribution decision: private sideload, Google Play, or both.

## 3. Current architecture facts that must not be lost

### Local model and media foundations

- The Android app has a LiteRT-LM runtime with local model import, bounded image input and streaming text output.
- Current CPU-first local inference uses a serialized native dispatcher and operation policy. Preserve its single-request ownership; do not call a non-thread-safe Conversation concurrently.
- Audio capture provides 16 kHz mono PCM16 frames, but the verified M1.5 line uses completed 1–10 second Nara SAR WAV chunks rather than streaming partial ASR/VAD.
- Nara SAR must remain optional. Do not require it, automatically download it or silently fall back to cloud ASR.
- CameraX still capture/local image analysis exists; separate CameraX ImageAnalysis frame sampling/encoding work exists on feature branches.
- Issue #51 confirms that bounded CameraX frame capture/encoding and bounded multimodal byte-input APIs are separate foundations. Current verified dashboard/model owner does not drain the live frame buffer and submit live camera frames to the model.
- Screen share uses Android MediaProjection and a bounded frame transport, but the user’s full live screen/voice experience is not complete.

### Task, safety and memory foundations

- M1.2 has a bounded task graph policy.
- M1.3 stores bounded app-private JSON snapshots with SHA-256 corruption checks and atomic replacement; it is not yet the Room/SQLite + Keystore ADR target.
- M1.4 has one-shot, task-scoped approval capability, exact target/argument binding, expiry, duplicate consumption rejection, emergency-stop revocation and fail-closed dispatch.
- M1.4 source tool scope remains narrow; no generic unrestricted tap/type/swipe action execution.
- Accepted-but-unverified is distinct from verified. Uncertain side effects are not replayed after process death.
- M1.5 self-test is usable for diagnostics, report preview and consented sharing; a real GitHub upload is not yet proven.
- Do not conflate NEXUS Core cloud task proposals with Android-native authoritative device tasks.

## 4. Confirmed code-review findings requiring immediate attention

These are source-level findings from the PR #57 head. Neither has been reproduced on the physical HONOR X50.

### A. Notification Stop can leave Activity-owned microphone capture running

`ScreenCaptureService` owns the foreground service and receives `ACTION_STOP`, but the microphone AudioRecord frame collector is owned by an Activity-scope coroutine. On the inactive status broadcast, MainActivity cancels microphone capture only when lifecycle state is below STARTED. If the Activity remains STARTED, the notification’s Stop may remove the capture service while the independent audio job remains active.

**Fix:** full Stop must explicitly and idempotently stop both the service and Activity-owned microphone session, cancel ASR/transcription/TTS/inference as applicable, clear audio queues and verify the underlying recorder is released. If “Stop screen share only” exists, it needs a different label/action.

### B. An in-flight screen callback may publish after Stop

`ScreenCaptureService.onImageAvailable` can be encoding a frame while Stop clears the capacity-one `ScreenFrameDelivery` queue. The callback does not perform a final session-generation check immediately before `offer`. An already-running callback can therefore publish after queue clearing, potentially contaminating a rapid restart.

**Fix:** attach a session ID/generation to callback and frame; synchronously invalidate the generation at Stop; use a serialized final publish gate; reject and wipe any old-generation frame. A volatile boolean alone is not a complete session identity.

### C. MainActivity is too centralized

The file is approximately 3,595 lines and coordinates many independent lifecycles. Do not add more capture/task/model logic there. Extract explicit controllers and contracts after the M1.6 regression tests establish the safe behavior.

## 5. Branch discipline: the VAD branch is not a product base

The branch `android/live-voice-vad-foundation-2027-01-01` at `7f802e047db04920e29f02fc8f6a87761e192cb0` has only four files in its current tree. Its parent tree had 577 files. GitHub compare against PR #57 head shows:

- status DIVERGED;
- 34 commits ahead / 12 behind;
- 300 changed paths;
- 296 removed, 2 added, 2 modified.

**Do not merge or base the product on this branch as-is.** Inspect its individual changes and cherry-pick only validated files/commits onto a clean branch from the current accepted product line, with regression tests.

## 6. The new research branch

Research branch: `research/50x-repository-audit-2027-01-02`  
Base SHA: `fa68b780d4b36e40d55b1b483fcdae4e54974baf`

Expected contents:
- `research/README.md`
- `research/REPOSITORY_COMPARATIVE_AUDIT_2027-01-02.md`
- `research/NEXUS_50X_ARCHITECTURE_AND_IMPLEMENTATION_PLAN_2027-01-02.md`
- `research/SOURCE_REGISTER_2027-01-02.md`
- `research/RESTART_FROM_ZERO_HANDOFF_2027-01-02.md`

This branch is documentation-only. It must not be merged automatically. It is a research record for review and future implementation planning.

## 7. Restart sequence

### Start with M1.6, not new model shopping

Create a focused implementation branch rooted in the accepted PR #57 line after checking current PR head and CI again. The first code change should address Stop and stale-frame generation. Add regression tests before broad refactoring.

M1.6 acceptance:
- notification Stop while Activity is STARTED stops AudioRecord;
- full Stop stops MediaProjection and any optional microphone capture;
- Stop cancels dependent capture consumers and wipes pending media;
- rapid Stop/restart rejects late callbacks from the prior generation;
- permission revocation and service death stop all dependent state;
- test evidence is tied to exact source SHA and workflow run.

Then follow M1.7 session-controller extraction, M1.8 durable session/task separation, M2 observation timeline/backpressure, M3 streaming voice, M4 live camera/screen integration, M5 registered safe tools, M6 memory/skills and M7 physical X50 release qualification as defined in the architecture plan.

### Rules for each engineering change

1. Inspect exact base/head SHAs, related branches, PRs, issues, CI and source before editing.
2. Use test-driven development: add deterministic failure reproduction, implement the minimal fix, add instrumentation where the Android lifecycle/notification is involved.
3. Preserve M1.4 approval and emergency-stop properties. No broad executor while fixing capture.
4. Run exact-head Node/Core, Android JVM, lint, ARM64 APK identity and Android 15 emulator checks. Inspect screenshots and artifacts; don’t infer them.
5. Record physical X50 work separately. Never mark a physical gate PASS based on emulator evidence.
6. Keep raw private content/media out of public reports. Use bounded, allowlisted, redacted evidence only.
7. No merge, release signing, app installation/replacement, public upload or paid service call without the required owner approval.

## 8. Research-derived product decisions

- Use Mika as the end-to-end agent-loop reference, nanoMuse as the Sentinel/egress reference, DeftHand for Android accessibility/macro concepts, Mobilerun for snapshot-to-native-target binding, OpenUltron for deterministic commands/model architecture, and Freefall for live streams/interruption/benchmark discipline.
- Do not copy GPL-3.0 code from DeftHand or nanoMuse into NEXUS without a deliberate licensing decision.
- Do not make PC-linked mode a product requirement.
- Keep local inference as a first-class path; cloud is explicit and policy-gated.
- Do not select Gemini Developer API as default consumer model for a Myanmar-based personal assistant based on current official region/terms. AICore support must be probed on the X50.
- Treat Google Play Accessibility constraints as a product architecture gate. A future Play profile may need fewer capabilities than a private-sideload profile.
- Treat “50×” as a measurable ambition. Use the metrics in the architecture plan; do not claim a 50× product performance result until a same-device controlled benchmark supports it.

## 9. Current unresolved owner choices

Do not silently decide:
- Private sideload only, Google Play, or both.
- Which categories of screen/audio/camera/memory data may be sent to configured cloud providers.
- How long run evidence and task memory should be retained by default.
- Which long-duration background session modes should be supported on X50 under battery/thermal constraints.

Use conservative defaults until these are decided: local-first, no paid fallback, no automatic capture, visible controls, narrow registered tools and explicit takeover for irreversible or private actions.


## 10. 2027-01-02 — M1.6/M2 implementation contract added

- Detailed specification: [IMPLEMENTATION_SPEC_M1_6_TO_M2_2027-01-02.md](IMPLEMENTATION_SPEC_M1_6_TO_M2_2027-01-02.md).
- The microphone-only notification Stop mismatch is source-confirmed. It must be distinct from “Stop sharing” and must stop the Activity-owned recorder regardless of Activity STARTED state.
- The in-flight ImageReader publish race remains source-inferred until a deterministic regression reproduces it. The required fix is a session-generation fence at the final channel-offer boundary, serialized with Stop.
- The screen-observation freshness gap is source-confirmed: 5-second model-context freshness exists in policy but current MainActivity read paths use a 120-second display-retention accessor, and the observer does not subscribe to content/scroll/text changes.
- The distribution decision remains open. No generic AccessibilityService action executor may be added until the owner selects an eligible product/distribution route.
- The code repair is isolated on `android/capture-stop-session-fence-2027-01-02`, based on PR #57's current documentation head. The test-only RED commit is `8e83a6d2be26f4922b7c98110707a08d9123cec3`; its Android workflow run is in progress. No production implementation is claimed yet.
