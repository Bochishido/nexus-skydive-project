# NEXUS Core 0.8 — Task Runtime Design

## Scope

The Core 0.8 Task Lab is a deterministic, browser-local work-package generator. It deliberately does not execute arbitrary model-generated actions or perform external side effects.

## Fixed workflow

| Step ID | Action ID | Operation |
|---|---|---|
| `prepare-brief` | `prepare_brief` | Create a normalized objective/task brief |
| `build-checklist` | `build_checklist` | Produce five checklist items for the selected profile |
| `quality-check` | `quality_check` | Check required fields and acceptance criteria |
| `prepare-export` | `prepare_export` | Prepare a portable export manifest |

Supported profiles: `general`, `research`, `engineering`, `science`, `learning`.

## Approval and execution invariants

1. Only four fixed action IDs are registered.
2. Every step must be explicitly approved through `beginTaskStep`.
3. Steps run in a fixed dependency order; a later step cannot bypass an earlier incomplete step.
4. `executeLocalTaskAction` checks the current task structure/checksum and requires the matching step to be in `running` state.
5. A completed step stores a bounded result and updates the checkpoint.
6. A failed step can be retried only after another explicit approval.
7. A paused run cannot start another step.
8. A running step found after reload is converted to `interrupted`; no retry runs automatically.
9. Verification checks the generated package schema and required artifacts only.
10. Human review records that the user inspected the package; it does not assert that the real-world objective is complete.

## Checkpoint model

- Schema: `nexus-task-run-0.8`.
- Local storage key: `nexus_core_08_task_runs`.
- Maximum retained runs: 12.
- Maximum events per run: 100.
- Each state transition increments `revision`, updates `checkpointAt`, appends a bounded event and recalculates the checksum.
- Interrupted tasks are recovered into a reviewable state. No retry is performed automatically; the user must approve a retry manually.

Core 0.30.0 writes browser-local task checkpoints and exports with a canonical JSON SHA-256 integrity envelope using Web Crypto. Pre-0.30 records may pass a one-time legacy FNV-1a migration check before they are rewritten with SHA-256; new records do not use FNV. Browser-local SHA-256 detects payload changes but is not an authenticity signature because someone able to rewrite browser storage can also recompute an unkeyed digest. Server-backed durable checkpoints, immutable history and memory audit events use HMAC-SHA-256 with the owner Worker secret `NEXUS_CHECKPOINT_HMAC_SECRET`.

## Data flow

```text
User objective + profile + finish line
                 │
                 ▼
          Create task run
                 │
                 ▼
       User approves next step
                 │
                 ▼
     Fixed local action registry
                 │
                 ▼
        Bounded step output
                 │
                 ▼
        Save checkpoint/event
                 │
                 ▼
       Next approval or pause
                 │
                 ▼
       Package structure check
                 │
                 ▼
       Human review + JSON export
```

## Security boundary

The runtime module has no network fetch, shell, filesystem, phone-control or arbitrary DOM/localStorage operations. Persistence is in the UI adapter, separate from the pure runtime. The runtime does not expose an action-execution endpoint to the model provider. The Cloudflare Worker API is unchanged and Task Lab makes no Worker request.

## Known limitations

- Operations are synchronous local preparation functions, not a background job scheduler.
- The runtime does not yet execute a simulation environment or external tool calls.
- The checksum is non-cryptographic.
- Browser `localStorage` may be unavailable, cleared or quota-limited; `file://` persistence varies.
- Task exports may include user-entered text and should be reviewed before sharing.
- No cloud sync, user identity, server-side authorization or native Android APK is provided.
- Actual Android device testing remains a separate release gate.

## Next research questions

- Does a declarative simulation environment improve verified task success without adding external side effects?
- What idempotency and rollback model is needed before an action can affect files or services?
- How should task budgets, deadlines, cancellation and recovery be represented?
- How can verification remain independent of the model that proposed the work?
