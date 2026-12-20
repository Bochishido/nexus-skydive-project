# M1 — Explicit Action Outcome Classification

**Status:** implemented as a first M1 reliability slice; the multi-step task graph is not yet implemented.

## Defect

The Alpha.34 Android dispatcher previously mapped LAUNCH_ACCEPTED to the generic COMPLETED journal state and mapped every unrecognized result string to COMPLETED. That made an accepted Android intent and an unknown tool result indistinguishable from a confirmed action outcome.

## Change

- Added ACCEPTED_UNVERIFIED for an Android launch intent accepted by the platform. The app screen is explicitly not verified.
- Added ACCEPTED_PENDING_OBSERVATION for a one-shot screen-observation request that has been armed but has not yet produced an observation.
- Added a pure AgentActionOutcomePolicy that recognizes only explicit, allowlisted result markers.
- Classified explicit read/clear confirmations as COMPLETED; known no-execution outcomes as FAILED; and all missing, malformed or unknown result markers as OUTCOME_UNKNOWN.
- User denial is journaled as DENIED by the explicit Android approval UI path. The result-string classifier does not infer a denial from model or tool text.
- The COMPLETED journal label states that a result was explicitly confirmed; Android accepting an intent remains ACCEPTED_UNVERIFIED.
- Tagged successful local status and observation reads so they can be distinguished from arbitrary model-generated text.
- Extended persistent journal transition rules without changing the schema version or previously serialized enum values.

## Safety properties

- Android accepting startActivity is not represented as a verified screen transition.
- An armed observation request is not represented as an observation having been captured.
- Unknown result strings fail closed and cannot silently upgrade a journal record to COMPLETED.
- Existing recovery behavior remains unchanged: an interrupted dispatch becomes OUTCOME_UNKNOWN and is never replayed.
- No new permissions, dependencies, or device actions are introduced.

## Tests

AgentActionOutcomePolicyTest covers accepted-but-unverified, accepted-pending, explicit success, known failure, user denial and malformed/unknown results. AgentActionJournalTest covers persistence and terminal behavior for the two new states.

## Remaining M1 work

This change does not complete autonomous multi-step execution. Remaining work includes a bounded task DAG, dependency validation, per-step approvals, durable task checkpoints, cancellation/timeout handling, failed-step isolation, observation-bound verification, process-death reconciliation and end-to-end integration tests.
