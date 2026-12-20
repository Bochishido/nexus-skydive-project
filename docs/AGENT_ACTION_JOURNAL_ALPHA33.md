# Alpha.33 — approval and action journal

## Purpose

Persist the status of user-approved local tool requests without storing private prompt or screen content. The journal is a small reliability primitive, not a full task execution engine.

## Stored schema

Each event contains only:
- action UUID;
- allowlisted tool name;
- optional validated Android package identifier;
- state;
- wall-clock timestamp.

No conversation prompt, tool reason, screen text, model output, credential, photo, audio or video is persisted.

## State transitions

`PROPOSED → APPROVED → ACTION_STARTED → COMPLETED | FAILED`

A rejected proposal transitions to `DENIED`. On Activity/process recreation, an unresolved proposal or approval without dispatch is `CANCELLED_AFTER_RESTART`; an `ACTION_STARTED` record without a terminal result becomes `OUTCOME_UNKNOWN`. Unknown outcomes are never automatically replayed.

A still-visible approval held by the retained ViewModel is preserved during ordinary Activity recreation. The journal uses a bounded 100-event history, a 64 KiB file ceiling, schema validation, file sync and atomic replacement.

## UI

The Activity destination displays recent journal events and their state. It is local-only and read-only. The journal does not yet contain task plans, per-step checkpoints, idempotency keys for multi-step workflows, target-screen verification or autonomous recovery.

## Tests

Six JVM tests cover persistence/reload, dispatch interruption, pre-dispatch cancellation, retained approval, invalid state transitions/package rebinding, and the 100-entry cap.
