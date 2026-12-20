# NEXUS SKYDIVE — CANONICAL CONTINUATION HANDOFF

**Snapshot date:** 2026-12-20  
**Repository:** Bochishido/nexus-skydive-project  
**Product:** NEXUS Skydive Android  
**Package:** `com.bochishido.nexus.skydive`  
**Target:** HONOR ALI-AN00 / Android 15 / ARM64  
**Current development version:** `0.1.0-alpha.33` (integration / CI qualification)  
**Current integration branch:** `feature/gotcha-observation-adoption`  
**Latest implementation commit:** `fe2e693483a83ba3689d7938962890333ef55987`  
**Draft integration PR:** [#18](https://github.com/Bochishido/nexus-skydive-project/pull/18)

## Operating constraints

1. Continue from the live integration branch and PR #18, not the legacy `main` tree.
2. Refresh branch head, PR base and exact-head Android/Node CI before every edit.
3. Preserve LiteRT-LM 0.20.1, Nara SAR/TTS, Core client, CameraX and Nocturne Observatory UI.
4. Keep Android-first, free-first and local-first. No mandatory paid APIs or automatic paid fallback.
5. Do not upload model weights, user recordings, personal photos, tokens or secrets to GitHub.
6. Do not infer HONOR runtime success from source code, JVM tests or APK assembly.
7. Any device action must remain user-approved, allowlisted, fail-closed and independently reconciled after process death.

## Implemented checkpoints

- **Alpha.29:** bounded one-item offline Nara SAR audio backlog; rejects overflow and scrubs PCM buffers.
- **Alpha.30:** model startup and first-token performance summaries; CPU-first LiteRT-LM lifecycle.
- **Alpha.31:** Gotcha-referenced, independently implemented one-shot external-app text observation. Traversal is bounded; password/editable values are omitted; content is held in memory temporarily.
- **Alpha.32:** Box/LiteRT-inspired local tool calling using the existing LiteRT-LM runtime. Five bounded tool descriptors; automatic tool calling is disabled; proposals require individual approval. Only app launch is a device action, and it also requires the armed execution gate.
- **Alpha.33:** bounded, atomic, app-private action journal. Records proposal/approval/dispatch/outcome metadata only. Unfinished actions after process death become cancelled or outcome-unknown; none are replayed. Activity now displays recent journal events.

## Current capability boundaries

- Local LiteRT-LM text chat streams responses; image input is one-shot/local.
- Burmese/English Nara SAR remains chunked 1–10 second ASR, not streaming ASR.
- Nara TTS reads completed responses; token-streaming speech output is not implemented.
- CameraX supports foreground preview and one-shot still capture, not continuous video.
- Accessibility observation is user-triggered and one-shot. It is not a general screen-reading service.
- Local tool broker can request/read/clear an observation, read bounded Skydive status, and request an installed-app launch. Device launch requires exact approval and the separate armed gate.
- The action journal is not a full multi-step task engine. No generic taps, swipes, typing, screenshots, MediaProjection, target re-verification, multi-step idempotency or task checkpoint/replay is implemented.
- Core planning remains proposal-only on Android.

## Verified CI baseline before Alpha.33

Alpha.32 exact-head commit `c86b4ca031b57f9da2aba4ad6895b62e7aba9935`:
- Android CI passed: [run 50571391588](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50571391588).
- Node CI passed: [run 50571391609](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50571391609).
- Inspected Android XML reports: 136 tests, 28 suites, zero failures, zero errors and zero skipped.
- Debug APK artifact: `17343697851`.
- APK SHA-256: `49f9edd0fcf6c8d8db4ff4225a3bc20a58572f709543419b552907d1ae30c4fa`.
- Alpha.32 package was `0.1.0-alpha.32`, package `com.bochishido.nexus.skydive`, ARM64 only, debug-signed. CI Build Info was found to contain a stale Alpha.30 version string; Alpha.33 corrects that metadata.

Alpha.33 exact-head CI is pending at the time of this handoff. Do not call Alpha.33 CI-qualified until Android and Node checks complete on the current PR head, APK metadata/checksum are inspected, and test reports are reviewed.

## Device and model constraints

- Model import ceiling: 3,000,000,000 bytes.
- LiteRT-LM memory admission requires available RAM >= model file size + 1 GiB. This is a conservative heuristic, not measured fit.
- LiteRT-LM remains CPU-first on a dedicated native dispatcher. Do not change GPU/NPU policy or raise admission bounds without HONOR measurements.
- The exact model artifact, download size, SHA-256, license, peak RAM and cold/warm startup must be verified before recommending it.
- Device runtime acceptance is **0/100** until physical HONOR installation, actual local-model output, camera/audio behavior, performance, thermal and long-run stability are evidenced.

## Next milestones

1. Complete and inspect Alpha.33 exact-head Android/Node CI, including the 142-test expected JVM report after the six journal tests are included.
2. Qualify the one-shot observation and action-journal recovery on Android 15 emulator and HONOR.
3. Implement screenshot capture and redaction under explicit MediaProjection/consent rules.
4. Add a task planner with immutable per-step requests, exact action approvals, target freshness checks, cancellation, and post-action verification.
5. Implement only a narrowly allowlisted action subset after tests and physical-device qualification; keep typing/payment/security settings out of the first operator milestone.
6. Profile local model cold/warm initialization, first token, peak memory, battery and thermals on HONOR. Do not optimize for an unsupported paper benchmark.
7. Add streaming Burmese/English ASR only after evaluating a model/runtime that demonstrates Burmese/code-switch quality.
8. Add MediaProjection, local video sampling and timestamped A/V fusion as separate acceptance milestones.
9. Complete emulator + HONOR UI, accessibility, font scaling, memory, thermal, battery, stability, signing and release checks.

## Project references

- [Android engineering guide](android/README.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Open-source operator adoption review](docs/GOTCHA_OPERATOR_ADOPTION_ALPHA31.md)
- [Alpha.33 action journal record](docs/AGENT_ACTION_JOURNAL_ALPHA33.md)
- [Nocturne Observatory design research](docs/NOCTURNE_OBSERVATORY_DESIGN_RESEARCH.md)
