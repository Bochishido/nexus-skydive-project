# NEXUS SKYDIVE — CANONICAL CONTINUATION HANDOFF

**Snapshot date:** 2026-12-20  
**Repository:** `Bochishido/nexus-skydive-project`  
**Product:** NEXUS Skydive Android  
**Package:** `com.bochishido.nexus.skydive`  
**Target:** HONOR ALI-AN00 / Android 15 / ARM64  
**App version:** `0.1.0-alpha.33` (development/debug; no production release)  
**Active branch:** `feature/m1-3-durable-task-store`  
**Draft PR:** [#22 — M1.3 durable Android task snapshots](https://github.com/Bochishido/nexus-skydive-project/pull/22)  
**PR base:** `feature/m1-2-native-task-graph`  
**Current code-bearing M1.3 checkpoint:** `b3a22ba6042efd0c293d7abb6ad45d25cfa00cbc`  
**Original PR head at start of this stabilization:** `daa8324b8aa8e89faf94b6b7931f0ea1118d3442`

## Authority and cost boundaries

- NEXUS Core remains authoritative for cloud Agent Runs and is the default connected intelligence route when the user explicitly configures a Workers Free Core endpoint.
- Android owns local device permissions, task persistence, Activity/process lifecycle, local approval UI, the Android `ExecutionGate`, emergency stop and any device execution.
- Core plans are proposals. They never become executable Android tasks automatically, and Android local task recovery does not depend on cloud availability.
- LiteRT-LM 0.20.1 remains the on-device/offline model runtime when a compatible model is installed. Cloud connection is optional for app launch and local operations.
- No paid API, paid plan, mandatory cloud account or paid fallback is allowed. A source-side or Worker-side Free-plan flag is not independent proof of the account's billing plan; the account owner must verify billing and usage.

## Implemented source checkpoints

- **Alpha.29:** bounded one-item offline Nara SAR completed-chunk backlog; rejects overflow and scrubs PCM buffers.
- **Alpha.30:** local model startup and first-token performance summaries; CPU-first LiteRT-LM lifecycle.
- **Alpha.31:** explicit one-shot external-app text observation, bounded traversal and omission of password/editable field values.
- **Alpha.32:** bounded LiteRT-LM tool proposals with automatic execution disabled; proposal handling requires user decisions, while app launch also requires the armed gate and exact installed-package validation.
- **Alpha.33:** bounded app-private action journal; interrupted dispatches become unknown and are never replayed.
- **M1.2:** bounded native task graph policy; policy-derived lifecycle transitions, dependencies, deadlines, tool budgets, per-step approval requirement and verification metadata. It does not dispatch.
- **M1.3 source implementation:** bounded app-private task snapshots, strict versioned JSON parsing, corruption checksum, atomic replacement (fail closed if unsupported), compare-and-set checkpoint revisions, pristine proposal admission, single-process path synchronization, session-aware read/write gating, and conservative restart reconciliation. The Tasks UI remains read-only.

## M1.3 stabilization changes relative to the original PR head

The original Android report on run `50583396264` contained 211 tests across 33 suites: 209 passed and two failed. Root causes were test-contract defects, not a reason to weaken store admission:
1. The restart test submitted an already-transitioned graph to a store that only accepts a pristine revision-1 proposal. It now creates a proposal through `create()`, advances through public store transitions, then tests restart reconciliation.
2. The admission test mixed a non-initial checkpoint revision with an invalid lifecycle state. Revision validation correctly returned `NEW_TASK_REVISION_INVALID`; the regression cases now isolate the lifecycle, revision, cancellation flag, tool-call count, step state, attempt count and verification-evidence invariants separately.

Additional source fixes:
- `get()` and `list()` now fail closed before process-restart reconciliation, as do writes.
- Atomic snapshot replacement no longer silently degrades to non-atomic replacement.
- Same-process Activity recreation tests preserve pending-approval and dispatched snapshots; a different process session cancels an unconsumed approval and marks an uncertain dispatched outcome unknown without replay.

The store test class currently contains 21 tests. Overall Android test totals must be taken from the current exact-head XML report, not inferred from earlier runs.

## Qualification status at this snapshot

- Node push CI: [run 50586705953](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50586705953) — **passed**.
- Node PR CI: [run 50586709433](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50586709433) — **passed**.
- Android push CI: [run 50586705952](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50586705952) — was still in `testDebugUnitTest lintDebug assembleDebug` at snapshot time.
- Android PR CI: [run 50586709434](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50586709434) — was still in `testDebugUnitTest lintDebug assembleDebug` at snapshot time.
- APK package/version/ABI/manifest/signature/checksum and report archive inspection: **pending**. Do not use an older Alpha.33 artifact as proof for this head.
- Emulator installation and physical HONOR ALI-AN00 testing: **NOT TESTED**.
- Device model inference, camera/audio behavior, performance, thermal and battery acceptance: **NOT TESTED**.
- Android-only product runtime acceptance score: **0/100** until device-level release gates pass. CI-only work does not earn physical runtime points.
- No published GitHub Release exists; a successful debug artifact is a test build, not a production release.

## M1.3 implementation boundary and limitations

- Store file: `filesDir/agent/tasks.v1.json`; max 20 tasks; 1 MiB payload; 1.5 MiB envelope.
- Strict schemas, process-local same-path lock, expected-revision checkpoint writes and SHA-256 corruption detection.
- SHA-256 is not encryption or a keyed authenticity guarantee. This initial JSON snapshot is not SQLite/Room and is not separately encrypted with Android Keystore.
- The store assumes a single Android process; it does not claim parent-directory fsync or cross-process locking.
- The store persists task metadata only. It does not persist screenshots, raw screen text, microphone buffers, credentials or raw model output.
- Process restart invalidates pending approvals and reconciles uncertain side effects without replay.
- M1.3 does not provide an executor, background task scheduler, automatic retries or task-driven device dispatch.

## Next gates

1. Finish Android push and PR CI on the exact current branch head; inspect the XML report, lint outputs, APK manifest/identity/ABI/signature/checksum and uploaded artifacts.
2. Repair any genuine failure and repeat full exact-head Android plus Node push/PR checks.
3. Keep PR #22 draft and stacked on PR #21. Do not merge or force-push.
4. Only after M1.3 Android qualification passes, create M1.4 as a separate branch from the qualified M1.3 head and a separate draft PR targeting this branch.
5. M1.4 must reuse the existing `ExecutionGate`, the native task graph store and only the registered tools `get_skydive_status` and `open_installed_app`. It must not add a parallel authorization service or generic gesture/shell automation.
6. M1.5 remains responsible for fresh target-bound platform observations and independent verification. Android accepting a launch request is not proof that the requested outcome occurred.
7. Obtain Android 15 emulator and physical HONOR evidence separately. Measure actual model output, memory, first-token latency, thermal behavior, battery and long-run stability before any hardware performance claim.

## Core references

- [Android engineering guide](android/README.md)
- [Android-only product scope and latest cloud-first amendment](docs/ANDROID_ONLY_SCOPE.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [M1.2 native task graph](docs/M1_2_NATIVE_TASK_GRAPH.md)
- [M1.3 durable task store](docs/M1_3_DURABLE_TASK_STORE.md)
- [ADR-0001 Android runtime architecture](docs/ADR-0001-ANDROID-LOCAL-RUNTIME.md)
- [Alpha.33 action journal record](docs/AGENT_ACTION_JOURNAL_ALPHA33.md)
