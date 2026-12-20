# NEXUS Skydive — M1.4 Safe Local Task Execution

**Status:** source-level automated qualification passed on code head `637cb3f7b44992efdc2f00104b6e914fb639a239`; physical HONOR ALI-AN00 / Android 15 and on-device UI interaction testing remain unverified  
**Branch:** `feature/m1-4-safe-execution`  
**Stacked PR:** #23 targeting `feature/m1-3-durable-task-store`  
**Prerequisite:** M1.3 code-bearing checkpoint `b3a22ba6042efd0c293d7abb6ad45d25cfa00cbc` passed Android push/PR qualification. Its later documentation-only descendant is the base for this branch; its Android documentation reruns were still pending when M1.4 work began.

## Authority and product boundary

M1.4 extends the existing Android native task graph. It does not create a new agent scheduler, a second device-action gate, or a cloud task runner.

- NEXUS Core remains authoritative for cloud Agent Runs.
- Android owns local task persistence, local user decisions, permissions, process lifecycle, device-action arming, emergency stop and device dispatch.
- Core-generated plans remain proposals. They are not automatically copied into the native Android task store.
- The UI separates the Core plan composer from the native local task composer.
- Free-first behavior is preserved. The local execution coordinator does not silently introduce a paid model or provider.

## Approval capability

`AgentApprovalCapabilityStore` writes to `filesDir/agent/approvals.v1.json`. It currently implements:

- 256-bit random nonce material from `SecureRandom`.
- Only the SHA-256 digest of the nonce is persisted. The raw nonce is retained only in process memory and is never rendered into Compose state or model context.
- Binding to task ID, step ID, registered tool, canonical argument digest, target identity, checkpoint revision, Android process-session UUID and risk classification.
- A monotonic expiry; default 30 seconds, maximum 60 seconds.
- Strict JSON key/schema validation, bounded record count/file size and atomic file replacement. Unsupported atomic replacement fails closed.
- Pending, consumed, revoked and expired states. Consumption is serialized and persisted before dispatch. Reuse and concurrent second consumption are rejected.
- Process restart revokes unconsumed approval metadata. The process-local capability is not reconstructed from disk.

The approval UI shows the objective, exact step, operation, target, normalized arguments, risk, consequence, revision and expiry. An explicit button press is the only approval event. Model text cannot approve an action.

## Execution coordinator and gate

`AgentTaskExecutionCoordinator` uses the existing `ExecutionGate` as the final device-action authority.

Initial tool scope is exactly:

- `get_skydive_status`
- `open_installed_app`

The installed-app adapter revalidates the registered tool and normalized arguments, checks the exact installed package and launch intent, rejects Skydive's own package, and rechecks `ExecutionGate` immediately before dispatch. The read-only status tool still requires a per-step user approval, but does not require the device-action arm.

Before adapter invocation, the coordinator rechecks task/step status, dependencies, checkpoint revision, target/tool binding, expiry, risk, current gate state, global unresolved-action guard and task deadline. Device-control approvals are bound to a monotonically advancing dispatch epoch. Emergency stop, accessibility revocation, and service disconnect/reconnect invalidate approvals and callbacks from earlier epochs; re-arming never revives them. It consumes the capability and persists the task step as `DISPATCHED` before the registered adapter can produce a side effect.

The task graph distinguishes dispatch acceptance from verification. An accepted Android launch request is `ACCEPTED_UNVERIFIED`, not `VERIFIED`. Exceptions and late adapter results become `OUTCOME_UNKNOWN`; no automatic retry occurs. A process restart after dispatch start is reconciled conservatively and never replays the action.

## Durable execution receipts

`AgentTaskExecutionJournal` writes to `filesDir/agent/task-execution-receipts.v1.json`.

- A `DISPATCH_STARTED` receipt is durably written before invoking the adapter.
- The exact bounded adapter result and final receipt state are persisted after the adapter returns.
- Receipt text is capped at 2,048 characters; the journal is capped at 32 receipts / 96 KiB.
- The file is strict-schema, app-private and atomically replaced. Unsupported atomic replacement fails closed.
- The journal stores tool/target/task metadata and adapter results only. It does not store screenshots, raw Accessibility text, credentials, microphone buffers or raw model output.
- A receipt that remains `DISPATCH_STARTED` after process death means the side effect may have happened and no reliable result was durably recorded.

The Tasks UI displays recent durable receipts and explicitly identifies them as adapter results, not independent verification of the resulting app state.

## Cancellation, pause and stop

- Denial revokes the one-shot capability and cancels the task.
- Cancellation during approval revokes the capability and cancels before dispatch.
- Pausing before dispatch re-queues the unconsumed step; resuming requires a fresh approval.
- Planned and paused tasks expose cancellation controls.
- A dispatched or accepted-unverified task cannot be represented as safely cancelled; stopping it moves the outcome to `OUTCOME_UNKNOWN`.
- The dashboard emergency-stop action disarms the existing `ExecutionGate` synchronously, then asks the coordinator to revoke pending in-process approval on the process-level IO cleanup scope. This survives Activity teardown; UI refresh is skipped after destruction. Cleanup never delays the gate disarm or blocks the UI.
- No background retry, generic shell access, arbitrary tapping, swiping, typing, file access or unrestricted Accessibility execution is introduced.

## Tests added

The M1.4 test classes cover approval nonce secrecy, expiry boundaries, single consumption, concurrent duplicate consumption, binding mutation (task, step, tool, arguments, target, revision, process session and risk), corrupt metadata preservation, process restart revocation, Activity recreation, explicit acceptance/denial, stale UI and stale denial isolation, armed-session loss, dependency bypass, deadlines, task pause/cancel, dispatch exceptions, timeout uncertainty, accepted-but-unverified results, unresolved-action exclusion, dispatch receipt persistence, no-replay recovery, emergency-stop gate disarming while an adapter call is blocked, revocation/cancellation of a still-pending approval before dispatch, and consistency for late explicit no-side-effect adapter results, and stop/re-arm epoch invalidation of an already-approved launch callback.

Test totals and pass/fail counts must be taken from the exact-head CI report. Source test count is not qualification evidence.

## Test APK installation identity

The debug build uses the application ID `com.bochishido.nexus.skydive.m14test` and launcher label **NEXUS Skydive M1.4 Test**. The release application ID remains `com.bochishido.nexus.skydive`. This is intentional: CI debug signing keys are ephemeral and differ between workflow runs, so a test APK must not replace an existing app installation or risk deleting its app-private data. The M1.4 test APK can be installed alongside the existing Skydive package. It has a separate app data area and must be configured/tested independently.

## Automated qualification evidence — 2026-12-20

**Qualified source head:** `6f4edd931e84ce5e512d6e9231d697ccd996090d` (parent `72812dd7768af3a62835f5a55aa84606fbc613fa`). All four required push/PR workflows below ran against this exact source head and passed.

| Check | Push workflow | Pull-request workflow |
|---|---|---|
| Android build, tests, lint, APK verification | [50673193779 — success](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50673193779) | [50673199523 — success](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50673199523) |
| Node CI | [50673194697 — success](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50673194697) | [50673199520 — success](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50673199520) |

Android test reports from both Android runs each contain 268 tests, 0 failures, 0 errors and 0 skipped. The push report artifact is ID `17385430963`; the PR report artifact is ID `17385038287`. Android CI completed `testDebugUnitTest`, `lintDebug`, `assembleDebug`, APK identity/permission/ABI/signature/checksum verification and artifact uploads.

Node CI on both paths reports:
- Skydive normal and strict: 116/118 passed, 0 failed, 2 skipped in each mode.
- Durable task suite: 32/32.
- Core root suite: 360/360.
- Sequential integration suite: 173/173.
- Core–Skydive API integration: 4/4.

The push-side installable artifact is ID `17385092366` (`nexus-skydive-m14-test-alpha-33-debug`); artifact ZIP SHA-256 `6cb5159bd921a0499dac177a415d06d2ba137c04a9d5b9ea7e4c776c48e1eff6`. The APK's independently re-computed SHA-256 is `62ba6291700326a3a054af195be888dca494025e296829ec3021251795489f1a`.

APK identity: version `0.1.0-alpha.33`, package `com.bochishido.nexus.skydive.m14test`, debug/test-only, min SDK 30, target SDK 35, compile SDK 36, ARM64 `arm64-v8a` only. The Android v2 APK signature verifies. Push-run signer certificate SHA-256: `71ca62fc10ca5693d39133dfe3c32ea2f56c77f098cbe7fbec67e3a5e5f10d2a`. CI debug certificates are ephemeral and differ between runs. The `.m14test` ID and debug-only launcher/accessibility labels let the test app coexist with the existing `com.bochishido.nexus.skydive` app without uninstalling or replacing it. The release application ID is unchanged.

`lintDebug` passed. The SARIF report contains 19 advisory findings (including UseKtx, UsableSpace, GradleDependency, NewerVersionAvailable, OldTargetApi, ChromeOsAbiSupport and AutoboxingStateCreation); they are recorded rather than hidden.

**Device qualification is not claimed.** No emulator or physical HONOR ALI-AN00 / Android 15 runtime test has been performed by CI or recorded here. PR #23 remains open/draft and PR #22 remains an unmerged prerequisite. This is a debug device-test candidate, not a production release.

## Known limitations and non-claims

1. Automated CI qualification passed on code head `6f4edd9`; M1.4 remains in device-validation status until a physical HONOR ALI-AN00 / Android 15 test is recorded.
2. No emulator installation or physical HONOR ALI-AN00 runtime test is recorded here.
3. The approval store and execution journal use bounded app-private JSON, not SQLite/Room or Android Keystore encryption. SHA-256 digests are not keyed authenticity guarantees.
4. The stores rely on the existing single-process app assumption. No multi-process file lock is claimed.
5. Local task operations and receipt-store I/O run off the Activity thread. The installed-app adapter resolves the exact package off-main, posts the final launch to Android's main thread, and waits only up to the step timeout. If the handoff expires before the callback starts, the callback is marked cancelled; if the platform call has already begun, it cannot be forcibly pre-empted and the result remains `OUTCOME_UNKNOWN`. The coordinator never retries. The read-only status adapter is bounded local work and is classified after it returns.
6. A crash between dispatch and recording the final receipt leaves the durable `DISPATCH_STARTED` entry and an unknown task outcome. The system does not infer success from a model response or from an Android launch request.
7. M1.5 fresh observation, immutable evidence references, stale-observation rejection and independent acceptance verification are not implemented here.
8. No production-readiness, universal compatibility, full autonomy or real-time multimodal performance claim is made.

## Qualification rule

Keep PR #23 as a draft until the complete adversarial test suite, Android `testDebugUnitTest`, `lintDebug`, `assembleDebug`, APK identity/ABI/manifest/signature/checksum inspection and Node CI all pass on the same exact head. Inspect the XML test report and uploaded artifacts; a green workflow summary alone is insufficient. Keep PR #22 unmerged as the M1.3 prerequisite. Do not create a release from a debug APK.


## UI routing correction and follow-up qualification — 2026-12-20

Commit `637cb3f7b44992efdc2f00104b6e914fb639a239` fixes two concrete M1.4 presentation/routing defects: native one-shot task approval is now available on the dedicated Approvals destination with a live monotonic expiry countdown, and Activity now renders durable M1.4 task execution receipts in addition to the legacy action journal. Tasks routes pending approvals to the canonical Approvals destination.

All four exact-code-head workflows passed: Android push `50675704112`, Node push `50675704084`, Android PR `50675710554`, and Node PR `50675710542`. Android reports contain 268 tests, 0 failures, 0 errors and 0 skipped; lint and APK checks passed. Node totals and the two environment-dependent network-namespace skips are recorded in `docs/ENGINEERING_EVIDENCE_LEDGER.md`.

The installable push artifact is a debug-only, ARM64 `0.1.0-alpha.33` APK with package `com.bochishido.nexus.skydive.m14test`, distinct from the existing release package. Its SHA-256 is `f0f225af1a64a254906006ca139ddaada17ca7d93b791928a672ec2651df9826`. The ephemeral CI signing identity is not a production signing key.

No runtime-device qualification is claimed. A cloud Android 15 device started, but the runner upload endpoint could not be resolved from the execution environment; no APK installation, tap test, or HONOR-device run was completed. The user reported additional bugs, but they have not yet been independently reproduced. Continue with physical-device diagnostics and Compose UI instrumentation. Keep PR #23 draft and unmerged.
