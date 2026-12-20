# M1.2 — Bounded Android-native task graph policy

**Status:** implementation candidate. This slice adds a validated native graph contract and deterministic approval-candidate selection. It does not dispatch tools, persist task records, or claim task completion.

## Architecture boundary

NEXUS Core remains the authority for cloud Agent Runs. Its existing `core/src/runtime/agent-runtime.mjs` (schema `nexus-agent-run-0.15`) already implements bounded plans, registered-tool and argument validation, dependency and cycle checks, budget gates, exact-step approval binding, scheduling, pause/resume, interruption recovery, and completion review. The browser-local `core/src/storage/agent-run-store.mjs` uses IndexedDB and is not a native Android persistence adapter. The durable Cloudflare Agent Workflow under `core/integrations/agent-workflow-0.16.1/` handles cloud plan/research lifecycle; its current approval accepts or rejects a plan and explicitly does not execute the proposed plan.

`AgentTaskGraphPolicy.kt` is therefore a narrow Android policy boundary for the existing native Android tool catalog. It does not duplicate Core's cloud orchestration, create a cloud task record, or use Core's Project Vault tool registry as a surrogate for Android permissions. Android remains responsible for local device permissions and execution gating. Local task continuity remains available when Core is offline; no cloud dependency is introduced by this contract.

## Contract and limits

The graph carries a stable task ID, objective, success criteria, creation/update timestamps, deadline, explicit state, bounded execution budget, cancellation flag, checkpoint revision, verification-evidence metadata, known limitations, and ordered step records.

Each step carries a stable ID, description, acceptance criteria, a registered Android tool ID, validated and normalized arguments, dependencies, derived risk, per-step approval requirement, device-session requirement, exact target identity, timeout, single-attempt policy, stable idempotency key, approval-binding SHA-256, and lifecycle state.

Hard limits are 12 steps, 20 tool calls (12 by default), 24 hours per task, 120 seconds per step, 2,000 objective characters, bounded arguments and result/evidence metadata. Invalid budgets, task/step IDs, tool arguments, duplicate or missing dependencies, self-dependencies, and dependency cycles are rejected. Deadline arithmetic is overflow-checked.

The first native allowlist is intentionally limited to `get_skydive_status` and `open_installed_app`. Screen-observation, read-observation, and clear-observation tools are excluded from task plans until a later verification slice can bind the approval to a fresh immutable observation/target reference. Unknown tools and model-proposed arbitrary capabilities are rejected. Risk and target identity are derived from `AgentToolPolicy`, not trusted from model output.

Every step is individually approval-required, including local read-only status. `open_installed_app` additionally requires the existing armed device-action session gate. The policy computes a SHA-256 binding over task ID, step ID, registered tool, target, and exact normalized arguments. It is a binding fingerprint, not an approval token: expiry, single-use approval identity, durable approval journaling, and dispatch belong to M1.4 and must be enforced by the Android execution gate.

The scheduler returns at most one next approval candidate and only after the task has entered `PLANNED`. A downstream step is eligible only after every declared dependency is `VERIFIED`, not merely queued, approved, accepted by Android, or observed without verification. Any unresolved in-flight step blocks another candidate. Pause, cancellation, interruption, failure, unknown outcome, task expiry, or exhausted tool budget fail closed. No automatic retry is allowed in this native contract.

The policy exposes explicit task/step transition allowlists and applies transitions with an expected checkpoint revision and monotonic timestamps. Dispatch-state transitions consume the bounded tool-call budget before the host can dispatch. A dispatched or Android-accepted-but-unverified step cannot be relabeled as cancelled; its uncertain result must reconcile to `OUTCOME_UNKNOWN`. `READY_FOR_REVIEW` and `COMPLETED` require every step to be verified, and `COMPLETED` additionally requires an explicit user-acceptance flag. A step cannot enter `VERIFIED` without an evidence record whose step ID, target and timestamp match the graph. These are structural policy checks only: later execution and verification work must ensure evidence is produced by trusted platform observations, not model text.

## Verification and privacy

Evidence records contain only a stable step ID, source label, target identity, observation timestamp, and SHA-256 digest. They do not store screenshots, screen text, microphone data, credentials, or raw app content. Evidence must reference a known step, use a unique ID, have a bounded timestamp/target/source, and contain a correctly shaped digest. This contract does not itself assert that evidence is trustworthy; M1.5 must connect evidence production to real Android observations and independent verifiers.

The policy has no tool-dispatch method, no approval mutation method, no storage adapter, and no background worker. It cannot bypass `ExecutionGate` or the user-facing approval surface.

## Tests and qualification scope

`AgentTaskGraphPolicyTest.kt` currently contains 26 deterministic test methods covering bounded graph creation; unregistered/unsafe tools; budget and timeout limits; duplicate, missing, self, and circular dependencies; verification-gated scheduling; direct-dispatch dependency bypass; single-in-flight enforcement; task/step transition allowlists; optimistic revision and monotonic-time checks; explicit denial; exact task/step/tool/target/argument binding; device-session requirements; bidi-control normalization; no automatic retries; deadline overflow; explicit completion review; and fresh, target-bound evidence metadata.

## Exact-source CI evidence

The code-bearing implementation commit `54d46daf1f601390164eb8b6e25bc2546a1f9368` passed Android push CI [50581626409](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50581626409): all workflow steps completed successfully, including `testDebugUnitTest`, `lintDebug`, `assembleDebug`, package/version/permission checks, APK signature verification and artifact upload. The archived Android report contains 182 tests in 31 suites with 0 failures, 0 errors and 0 skipped; `AgentTaskGraphPolicyTest` contains 26 passing cases. Node push CI [50581626372](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50581626372) and Node PR CI [50581630573](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50581630573) also passed all workflow steps. The Skydive normal/strict suites each report 116/118 passed and 2 explicitly skipped; the Core Agent Workflow suite reports 173/173; the Core–Skydive API integration suite reports 4/4.

The verified APK artifact is a debug/test-only build with package `com.bochishido.nexus.skydive`, version `0.1.0-alpha.33`, `arm64-v8a` only, and a Gradle-generated debug certificate. Its SHA-256 is `8523667f13dc9af43ad8d72ceccc04b0eee93ab3935bcfc0e1493fb193200795`, matching the downloaded artifact's `SHA256SUMS.txt`. This is not a production-signed release. The current PR branch head `358bfe3f4314a174e14b37c5f7593ffaee9a4e91` adds only this qualification note after the code-bearing CI-tested commit. Android PR-triggered run [50581630551](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50581630551) was cancelled; it is not counted as qualification evidence. The successful push-triggered Android run above qualifies the code-bearing source commit. Emulator and physical HONOR ALI-AN00 acceptance remain NOT TESTED.

## Remaining milestones

- **M1.3:** app-private durable task storage, atomic revisions/checkpoints, process-death reconciliation, and explicit `OUTCOME_UNKNOWN` handling.
- **M1.4:** one-shot per-step approval identity/expiry binding and a native execution coordinator integrated with the existing `ExecutionGate`; no unrestricted AccessibilityService automation.
- **M1.5:** fresh target-bound observations, timestamped evidence, independent acceptance checks, and completion review.
- **M1.6:** only necessary Android adapters to the existing Core workflow APIs; cloud remains optional and does not take ownership of local Android actions.
