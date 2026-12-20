# M1.3 — Durable local task snapshots and process-death reconciliation

**Status:** source implementation on `feature/m1-3-durable-task-store`; exact-head Android qualification pending. Current code-bearing checkpoint: `b3a22ba6042efd0c293d7abb6ad45d25cfa00cbc`. This slice persists native task graphs and conservatively reconciles process death. It does not implement task dispatch or claim autonomous execution.

## Architecture boundary

NEXUS Core remains authoritative for cloud Agent Runs. Its existing \`core/src/runtime/agent-runtime.mjs\` provides the cloud-side bounded plan/runtime lifecycle and its existing workflow integration provides durable cloud orchestration. The browser \`core/src/storage/agent-run-store.mjs\` is an IndexedDB repository, not a native Android persistence backend.

Android owns the local task snapshot, device permission state, Activity/process lifecycle, app-private storage, and any future device-action execution. \`AgentTaskGraphStore\` is one local authoritative snapshot store for native task graphs. It does not create or mirror Cloudflare tasks, and cloud connectivity is not required to read or recover local task records.

## Local snapshot contract

\`AgentTaskGraphStore\` stores a bounded list of task-graph records in the app-private \`filesDir/agent/tasks.v1.json\` file.

- Maximum 20 task graphs, with a 1 MiB serialized payload limit and 1.5 MiB envelope limit.
- Exact JSON keys and schema versions are checked on load; unknown fields and unsupported versions fail closed.
- SHA-256 covers the serialized payload inside a Base64 envelope. This detects accidental corruption and truncation. It is **not** a keyed authenticity guarantee against compromised application code or an attacker already able to write app-private files.
- Writes use a temporary file, `FileDescriptor.sync()`, and `ATOMIC_MOVE` replacement. If atomic replacement is unsupported, the store fails closed with `TASK_STORE_ATOMIC_REPLACE_UNSUPPORTED`; it does not silently fall back to a non-atomic overwrite. The temporary file is cleaned up.
- Each persisted transition uses an expected checkpoint revision (compare-and-set); stale revisions fail with \`CHECKPOINT_CONFLICT\`.
- Task creation accepts only a fresh \`PROPOSED\` graph: revision 1, no consumed tool calls, no evidence, no cancellation, timestamps unchanged from creation, and every step \`QUEUED\` with zero attempts.
- Callers do not submit replacement graphs to the store. The public transition API accepts task/step identifiers and desired next states; the store derives the new graph through \`AgentTaskGraphPolicy\`, validates the resulting revision and immutable plan, then persists it.
- A shared per-path process lock serializes read-modify-write operations across separate store instances created during Activity recreation. `get()` and `list()` are also gated on the current process-session ID; a new process cannot read old task records until reconciliation completes. The current implementation assumes the app runs in one Android process; it does not claim multi-process file-lock coordination.

The snapshot contains only task metadata, bounded tool arguments, statuses, target identities, checkpoint counters, and verification metadata. It does not store screenshots, accessibility node text, microphone data, credentials, or raw model output.

## Activity recreation versus process death

\`AgentTaskProcessSession\` provides a process-local UUID. Activity recreation in the same process reads the existing snapshot without changing task state. A real application process restart produces a new UUID and invokes \`AgentTaskGraphRecoveryPolicy\` before the Tasks page is populated.

Recovery is conservative and never dispatches or retries an action:

| Last durable step state | Recovery result |
|---|---|
| \`QUEUED\` | Cancel on ordinary interrupted work; preserve if an explicit user pause remains resumable |
| \`AWAITING_APPROVAL\` / \`APPROVED\` | Cancel; approvals do not survive process death as replayable capabilities |
| \`DISPATCHED\` | \`OUTCOME_UNKNOWN\` |
| \`ACCEPTED_UNVERIFIED\` | \`OUTCOME_UNKNOWN\` |
| \`OBSERVATION_PENDING\` | Cancel; an accepted observation request is not an acquired observation |
| \`OBSERVED\` / \`VERIFYING\` without durable verification | \`OUTCOME_UNKNOWN\` |
| \`INTERRUPTED\` | \`OUTCOME_UNKNOWN\` |
| \`VERIFIED\` | Preserve verified state and its bound evidence metadata |

A user-paused task with queued work remains paused and can be resumed explicitly. A paused task whose only remaining actionable state was an approval/observation request invalidated by process death is cancelled rather than being left in a misleading paused state. An uncertain action outcome takes precedence and leaves the task \`OUTCOME_UNKNOWN\`.

A corrupt or unrecognized snapshot is not silently replaced with an empty store. Startup reports the storage error and does not load task records from that snapshot.

## UI integration

The existing Jetpack Compose Tasks page now displays read-only local task records from the startup snapshot: objective, lifecycle state, step count, consumed/max tool-call budget, checkpoint revision, and the first known limitation. Cloud Worker proposals remain explicitly separate from local task records.

The UI continues to label execution \`NOT ENABLED\`. No inactive approve/dispatch/pause/resume controls were added. No task is created simply because a Core proposal was returned.

## Implementation deviation and known limitations

The accepted architecture ADR describes SQLite/Room-backed atomic persistence and Android Keystore protection as the target. M1.3 currently uses a deliberately bounded app-private JSON snapshot file to establish schema validation, revision control and no-replay recovery. It is **not** SQLite/Room, and its SHA-256 checksum is not an HMAC, encryption or authenticity mechanism. The store has a single-process lock and does not claim parent-directory fsync or multi-process support. These are explicit gaps, not completed acceptance items.

## Security and known limitations

- This slice contains no task executor, no Android device-action dispatch path, and no new permission or AccessibilityService automation.
- Existing Android device actions remain behind the existing \`AgentToolPolicy\` and \`ExecutionGate\`; M1.4 must bind each persisted step approval to a one-shot identity, exact task/step/tool/arguments/target, expiry, and the gate before any dispatch.
- Store transitions are policy-derived and checkpointed, but the explicit user decision for a future task completion review must still be supplied by the authorized UI path. A model cannot supply it.
- Evidence stored here is metadata only. M1.5 must bind evidence to fresh platform observations and independent verifiers; model-generated text is not evidence.
- SHA-256 is a corruption checksum, not HMAC or encryption. Task snapshots are app-private but not separately encrypted in this slice. Sensitive media and credentials are excluded.
- Shared synchronization is process-local. The current Android app is assumed to use a single process.
- There is no guarantee of emulator or physical-device acceptance from CI alone.

## Tests and qualification register

\`AgentTaskGraphRecoveryPolicyTest.kt\` covers:
- pre-dispatch approval cancellation and no replay;
- dispatched and accepted-but-unverified outcomes becoming unknown;
- pending observation cancellation;
- observed-but-unverified and interrupted outcomes becoming unknown;
- same-process/user-pause preservation;
- paused pending approval cancellation, including queued downstream dependencies;
- recovery to completion review only when every step has verified evidence;
- terminal idempotence and timestamp-regression rejection.

\`AgentTaskGraphStoreTest.kt\` covers:
- complete graph round-trip;
- policy-derived transitions and optimistic revision conflict;
- fresh-task admission only, including separate lifecycle, revision, cancellation, tool-call-count, step-status, attempt-count and verification-evidence rejection cases;
- read/list/create blocking before process-restart reconciliation;
- same-process Activity recreation preserving pending approval and dispatched states;
- fail-closed process-restart cancellation of unconsumed approval without action replay;
- immutable plan fields through the transition-only API;
- duplicate IDs, bounded capacity and individual terminal deletion;
- checksum corruption and unsupported schema rejection;
- same-process Activity recreation without reconciliation;
- new-process reconciliation and idempotence;
- pre-dispatch approval invalidation;
- corrupt snapshot preservation;
- four concurrent store instances writing to one path without lost task records.

Exact-head Android unit tests, lint, APK build, package/version/permission checks, signature verification, and artifact inspection remain separate qualification gates. The emulator and physical HONOR ALI-AN00 runtime gates remain **NOT TESTED** until actual device evidence exists.
