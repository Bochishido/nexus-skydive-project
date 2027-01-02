# NEXUS Skydive Project Command Center
**Snapshot date:** 2027-01-02  
**Purpose:** One short operational source of truth for project priorities, pull-request dependencies, risks and acceptance gates. Refresh the live GitHub state before using this snapshot to merge or release.

## 1. Product boundary

- Private, single-owner Android AI assistant; private ARM64 APK sideload.
- Only physical target device: HONOR X50 / HONOR ALI-AN00, Android 15, MagicOS 9, ARM64, 8 GB RAM.
- `main` is the historical archive-migration baseline, not the active Android integration branch.
- Emulator success is not proof of HONOR compatibility.
- A CI debug APK is a test artifact, not a production release.
- No physical-device installation, production signing, public diagnostic upload or merge is authorized by this roadmap.

## 2. Repository health snapshot

| Signal | Verified snapshot |
|---|---:|
| Open pull requests | 48 |
| Draft pull requests | 47 |
| Non-draft open pull requests | 1 (#25) |
| Remote branches | 77 |
| Repository rulesets returned by the connected GitHub read | 0 |
| Branch-protection details | Not readable through the current connection; do not assume protection is configured |

The 48 open PRs are not 48 independent tasks. Most are stacked branches. Closing, retargeting, rebasing or deleting a parent can break children. The first cleanup action is classification, not deletion.

### Repository-maintenance PRs

| PR | Role | Current state |
|---|---|---|
| [#72](https://github.com/Bochishido/nexus-skydive-project/pull/72) | Repository navigation and documentation cleanup | Draft; base #57; head `7443931682ce3d7356278a8fbeeccf1930dc0cc2`; guardrails passed |
| [#74](https://github.com/Bochishido/nexus-skydive-project/pull/74) | This project command center and milestone map | Draft; child of #73; this page is its main deliverable. Check the live PR for its current head and exact-head checks. |
| [#73](https://github.com/Bochishido/nexus-skydive-project/pull/73) | CI routing, issue forms, PR template, contributor guide, docs-link checks and language-scoped CodeQL | Draft; base #72; current head `01c77db6a8954c22661f181353167c184d099773`; all five exact-head workflows PASS, including Android 15 emulator tests (12 tests, zero failures) |

PR #73's earlier head `7333d82` had one failed permission-dialog instrumentation test, but that was superseded. Its latest exact head `01c77db` passes all five required workflows, including the Android 15 emulator suite (12 tests, zero failures), ARM64 APK checks, Node CI, docs-link checks, guardrails and Security Analysis. Its 7-case CodeQL scope detector selected Actions and JavaScript/TypeScript for the changed files and skipped Java/Kotlin because no Android/JVM source changed. Do not carry the older failure forward as a current blocker.

## 3. Workstreams and dependencies

### Current product path

`#18 → #19 → #20 → #21 → #22 → #23 → #26 → #27 → #36 → #38 → #39 → #52 → #57`

The current repository-maintenance work then stacks on top:

`#57 → #72 → #73`

This is a dependency map, not an instruction to merge every PR. Several older branches need review and possible consolidation before any integration decision. The M0–M7 gates below are project milestones documented here, not configured GitHub Milestone objects or calendar deadlines.

| PR group | What it contains | Decision / next action |
|---|---|---|
| [PR #18](https://github.com/Bochishido/nexus-skydive-project/pull/18) through [PR #23](https://github.com/Bochishido/nexus-skydive-project/pull/23) | Alpha 31–34 and native task-engine foundation through safe execution | Treat as an older parent stack. Audit unique changes and tests before choosing a consolidation route. |
| [#26](https://github.com/Bochishido/nexus-skydive-project/pull/26) → [#27](https://github.com/Bochishido/nexus-skydive-project/pull/27) → [#36](https://github.com/Bochishido/nexus-skydive-project/pull/36) → [#38](https://github.com/Bochishido/nexus-skydive-project/pull/38) → [#39](https://github.com/Bochishido/nexus-skydive-project/pull/39) → [#52](https://github.com/Bochishido/nexus-skydive-project/pull/52) → [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57) | Android self-test, CameraX/live AV, bounded image bridge and screen-sharing integration | This is the long dependency chain underneath the current #57 baseline. Validate each parent relationship and identify which legacy slices are still required. |
| [#37](https://github.com/Bochishido/nexus-skydive-project/pull/37) | CameraX Android 15 emulator test | Sibling of #38 on the #36 base; assess together with the camera stack. |
| [#53](https://github.com/Bochishido/nexus-skydive-project/pull/53), [#54](https://github.com/Bochishido/nexus-skydive-project/pull/54) and [#55](https://github.com/Bochishido/nexus-skydive-project/pull/55) | Engineering loop and research-run evidence manifest/verifier | Separate work on the #39 base; review usefulness and integration cost before reviving. |
| [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57) | Current shared Android stabilization / audit base | Parent of the newer independent workstreams and PRs #72/#73. Preserve until children are reviewed. |
| [#64](https://github.com/Bochishido/nexus-skydive-project/pull/64) → [#70](https://github.com/Bochishido/nexus-skydive-project/pull/70) | Approval-bound semantic click; encrypted Memory Vault branch built on it | #64 head `d6af284` and #70 head `2cc6a69` now prefer the enclosing enabled Compose button; when no clickable parent is exposed, tests tap only the visible, enabled label center. This addresses the last observed `Open one installed app` stop where the label was visible/enabled but had no accessible parent. Fresh Android, Node and Security runs are active; Node and guardrails pass where complete. Emulator evidence is pending. #70's recorded base remains older than live #64; preserve the mismatch until deliberately refreshed and revalidated. |
| [#67](https://github.com/Bochishido/nexus-skydive-project/pull/67) → [#68](https://github.com/Bochishido/nexus-skydive-project/pull/68) | MediaProjection session isolation, microphone-stop handshake and fresh screen observations | #67 head `4a08647` and #68 head `357f544` both pass all required exact-head workflows. Each Android 15 emulator suite passed; #68 also passes Java/Kotlin, Actions and JS/TS CodeQL, dependency review, secret scan, Node and guardrails. #68 includes the Android workflow trigger fix for stacked children targeting `android/**`. |
| [#62](https://github.com/Bochishido/nexus-skydive-project/pull/62) | Earlier, separate MediaProjection session-isolation implementation on the #52 lineage | Diff comparison: all 6 changed paths also appear in #67; 4 shared-file patches are byte-identical and 2 differ, while #67 adds 8 more paths (reader fence, tests, emergency-stop coverage, docs and CI). Treat #67 as the integration candidate on #57; reconcile the two before deciding whether #62 is superseded. Do not merge both blindly. |
| [#69](https://github.com/Bochishido/nexus-skydive-project/pull/69) vs [#70](https://github.com/Bochishido/nexus-skydive-project/pull/70) | Two different persistent-memory designs with overlapping MainActivity/runtime/dashboard integration points | **Preferred candidate: #70, pending gates.** Code inspection confirms encrypted record payloads, per-record Android Keystore AES-GCM keys, record ID as authenticated data, fail-closed missing-key reads, edit supersession history, and user-confirmed-only recall. #69 is simpler platform SQLite with richer core/episodic/procedural taxonomy and provenance, but record fields are stored as ordinary SQLite text and edits replace a record in place. #70 costs more Keystore/crypto work: its current read/search path decrypts the bounded record set. Benchmark cold/warm list/search and 300-record behavior on HONOR X50 before selection is final. Do not merge both. |
| [#71](https://github.com/Bochishido/nexus-skydive-project/pull/71) | State-based Android task-evaluation protocol | Node CI validates 18 catalog cases across memory, accessibility, screen capture, task execution and live AV. This is a structure/schema check only; cases marked `partial` or `not_started` are not execution evidence. Use it as the QA acceptance plan, not as proof of completed tasks. |
| [#75](https://github.com/Bochishido/nexus-skydive-project/pull/75) | M2.1: anchor microphone PCM timestamps to Android BOOTTIME and retain timestamp-source provenance | Current head `1ae7cb5` remains based on live #68 head `357f544`. Timestamp mapping/provenance and PCM wiping on completion, error, cancellation and discard paths remain; the idempotent wipe regression test remains. The previous exact-head run passed 11/12 tests, then the emergency-stop test stopped at `Open one installed app` because no clickable parent was exposed for the visible label. The current helper now taps only that label's center as a bounded fallback. Fresh Android, Security and guardrail checks are active; no result is claimed yet. HONOR X50 timestamp accuracy remains unqualified. |
| [#61](https://github.com/Bochishido/nexus-skydive-project/pull/61) | Private sideload / Shizuku architecture note | Its recorded base SHA differs from the live audit branch; refresh the diff before integrating. |

### Older or blocked work

- PRs #3–#17 are older Alpha, product-charter, UI-design and reliability branches. Keep their history; review which unique changes are already present in later work before closing or reusing them.
- PR #25 is the only non-draft open PR in this snapshot. It is an older repository/milestone audit, not proof of current status. Compare it with this command center before deciding its disposition.
- PR #35 is an older engineering-system proposal on a historical `main` base; GitHub reports it non-mergeable and its recorded base SHA differs from live `main`. Do not merge it as-is.
- PRs #33 and #34 are overlapping Gemini-provider drafts. The repository records a compliance hold in [issue #45](https://github.com/Bochishido/nexus-skydive-project/issues/45). Keep both disabled and unmerged; do not submit real user data, API keys, live requests or enable billing as part of this work. Recheck official policy and availability before any future reconsideration.
- PRs #33, #34, #36 and #61 have recorded base SHAs that differ from their live target branch heads in this snapshot. PRs #33, #34, #35 and #36 are also reported non-mergeable by GitHub. Reconcile base movement and conflicts explicitly; do not force-update or retarget them automatically.
- The latest direct GitHub PR records still show base/head movement mismatches for #70 (recorded base `07d1637`, current #64 branch `d6af284`) and #74 (recorded base `60b2d5b`, current #73 branch `01c77db`). PR #75 remains based on live #68 head `357f544`. Do not refresh #70 or #74 automatically; revalidate their child branches after an explicitly approved refresh.
- PR #69's base branch is an alias branch whose current SHA points at the #57 source snapshot; verify this branch reference before any integration.

## 4. Ordered milestones and exit gates

### M0 — Make GitHub dependable
**Scope:** PR #72 and PR #73.

Exit only when:
- The documentation map and contributor guide have valid local links.
- Pull-request path filters work on stacked bases.
- Security Analysis includes `skydive/**` on pull requests as well as pushes.
- The Android workflow runs only for Android source, its own workflow, Android acceptance documents and its three Android-specific helper scripts.
- The latest exact-head Docs, guardrail, Node/Core, Security and Android workflows have known results; no failed check is hidden or waived.

### M1 — Reduce the open-PR maze safely
**Scope:** all 48 open PRs and their base/head refs.

Exit only when:
- Every PR is marked as active, parent dependency, alternative, blocked, historical or ready for closure.
- Competing PRs are compared by changed files and actual code, not title alone.
- Each active PR's live base branch and intended parent are recorded.
- No child branch is orphaned by a cleanup decision.
- A merge/consolidation order is agreed before any PR is merged.

### M2 — Stabilize screen and audio observations
**Scope:** #67 → #68, compared with #62.

Exit only when:
- Old MediaProjection callbacks cannot publish into a new session.
- Reader replacement and display resize invalidate stale callbacks.
- Frames are tied to the current session at every handoff.
- Stop/restart and microphone stop are verified by state, not just UI text.
- Android 15 emulator tests pass on the exact head; HONOR X50 testing remains a separate gate.

### M2.1 — Qualify microphone timestamp provenance
**Scope:** #75 stacked on #68.

Exit only when:
- AudioRecord hardware timestamps are mapped to the BOOTTIME clock without accepting stale, regressing or implausible anchors.
- The read-completion fallback is clearly labelled and remains stable for the AudioRecord session; it is not described as equivalent to hardware timestamp accuracy.
- WAV chunks preserve timestamp provenance, including mixed-source chunks.
- Transport and completed WAV PCM buffers are wiped on all completion, failure, cancellation and discard paths; the explicit chunk wipe is idempotently tested.
- Exact-head Android, CodeQL/security and guardrail checks pass.
- HONOR X50 measurements establish actual timestamp availability, alignment distribution, route-change behavior and stop latency. Until measured, synchronization remains best-effort, not a guarantee.

### M3 — Enforce safe Android actions
**Scope:** #64 and its dependent work.

Current evidence: the previous emulator run exposed task-creation, approval-navigation and Settings-observation UI failures. The diagnostic compile error was fixed; the next run exposed that `Open one installed app` is a visible enabled TextView but its clickable parent is not exposed. Current #64 head `d6af284` adds a bounded visible-label center-tap fallback. Fresh Android, Node and Security runs are active; Node/guardrails pass where complete. M3 is NOT passed until exact-head Android 15 tests are green.

Exit only when:
- A proposed action is bound to a fresh, current screen observation.
- The user explicitly approves the exact action.
- Approval is short-lived, single-use and revoked on emergency stop, stale state or process restart.
- The action result is independently verified; a successful tap or app launch is not treated as task success.
- No general-purpose arbitrary taps, swipes or typing are silently introduced.

### M4 — Select and qualify one persistent-memory design
**Scope:** compare #69 and #70.

Current evidence: #69 exact head `90723da` passes Android 15 emulator tests (12 tests, 0 failures), unit tests, lint, ARM64 APK, Node, CodeQL/security and guardrails. #70 head `2cc6a69` has the current bounded label-center click helper; Android, Node and Security checks are running, while Node and guardrails pass where complete. Its exact-head emulator result is not available yet. #70 remains the stronger privacy candidate on design grounds, but is not selected until it passes CI and its stale base relationship is resolved.

Exit only when:
- At-rest protection, provenance, user approval, edit/archive/forget and recovery behavior are reviewed.
- Deleted records cannot be recovered by normal recall; undo boundaries are clear.
- No automatic model extraction, hidden cloud sync or unreviewed recall is introduced.
- Storage, latency and memory overhead are measured on the HONOR X50; for #70, benchmark cold/warm list and search across small and near-capacity record sets, including Keystore latency.
- Preferred candidate is #70 because it encrypts content at rest, fails closed when a record key is missing, and preserves edit history. This remains provisional until exact-head Android tests and HONOR measurements pass.
- Exactly one chosen implementation is integrated and covered by tests; #69 remains preserved until the owner confirms the selected path.

### M5 — Measure task success
**Scope:** #71 plus the current app acceptance register.

Current evidence: PR #71's exact-head Node workflow executed `npm run check:android-task-catalog` and validated 18 cases across 5 capability areas. The command explicitly reports that this checks catalog structure only; it does not execute device tasks. The case statuses remain implementation evidence, not benchmark results.

Exit only when:
- Tasks have initial state, requested end state, allowed actions and clear failure conditions.
- Evidence records the exact source SHA and test environment.
- Action dispatch, observed state change and verified task completion are separate results.
- Evaluation includes safety failures, false success and recovery, not just happy-path completion.

### M6 — Qualify the actual HONOR X50
**Scope:** owner-approved physical-device test plan.

Exit only when the owner authorizes a test APK and the device evidence covers permissions, screen capture, microphone stop, camera, task recovery, model loading/inference, latency, RAM, heat, battery and OEM background behavior. No automatic install or settings change is allowed.

### M7 — Private release and rollback
**Scope:** release engineering only after M0–M6 gates are satisfied.

Exit only when:
- Release signing identity and key custody are explicitly chosen.
- APK package/version/ABI and SHA-256 are recorded.
- The build is reproducible from a named source commit.
- Upgrade, backup and rollback instructions are tested.
- Debug/test APKs are clearly separated from release APKs.

## 5. Workflow rules

1. Inspect live PR metadata and exact SHAs before editing.
2. Make one focused change on one branch.
3. Run the smallest relevant test suite first, then the broader required checks.
4. Fix failures on the same branch and preserve the evidence.
5. Review the diff and its direct parent before opening/updating a PR.
6. Merge only after the owner reviews the full dependency stack and exact-head evidence.
7. Never treat emulator success as physical-device acceptance.
8. Never delete, rebase, retarget or close a branch merely because it is old or duplicated by title.
9. Keep auto-merge and automatic branch deletion disabled while parent/child PRs are stacked.
10. Keep public repository artifacts free of personal phone data, credentials, raw media and private logs.

## 6. Metrics — measure, do not promise “15×”

Record these before claiming an efficiency improvement:

| Metric | Baseline to collect | Success direction |
|---|---|---|
| Time from PR push to required CI completion | Median from recent workflow runs | Lower without reducing coverage |
| Unnecessary workflow runs | Runs triggered by irrelevant paths | Fewer |
| PR queue size | 48 open / 47 draft at the latest verified snapshot | Fewer active duplicates and clearer states |
| First-pass check success | Exact-head checks by workflow | Higher |
| Rework caused by wrong PR base | Base mismatch/conflict incidents | Near zero |
| Android task completion | State-based test result on emulator and HONOR | Higher, with no false-success claims |
| Safety regressions | Approval, stale observation, emergency-stop and recovery tests | Zero known regressions |

Do not report a 15× or 50× improvement unless the measured baseline and result support it.

## 7. Snapshot limitations

This is a dated operational map, not a replacement for live GitHub state. The open-PR inventory and branch refs were initially read on 2027-01-02 and refreshed during this continuation. CI statuses can change; fetch the exact current PR head and its workflow runs before relying on any prior result. The current GitHub connection could not read classic branch-protection settings, so those settings must be reviewed directly in GitHub before the repository treats checks as enforced merge gates.
