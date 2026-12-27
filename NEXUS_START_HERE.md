# NEXUS SKYDIVE — CANONICAL CONTINUATION HANDOFF

**Snapshot:** 28 December 2026  
**Repository:** `Bochishido/nexus-skydive-project`  
**Product:** NEXUS Skydive Android  
**Package:** `com.bochishido.nexus.skydive` (CI qualification package uses side-by-side suffix `.m14test`)  
**App version:** `0.1.0-alpha.33`  
**Target:** HONOR ALI-AN00 / Android 15 / MagicOS 9 / ARM64  
**Active M1.5 branch:** `feature/m1-5-device-self-test`  
**Latest M1.5 branch head:** `ee5ac7637005d634299100b7834a88e88bde1532` (test-harness-only corrections; exact-head CI not yet observed)  
**M1.5 UI report-preview fix:** `5326d216472254de991c8a6cc360ff29126c0977`  
**M1.5 report-preview regression test:** `7d8e08c2d338ac58c0d6c095191205366a7e7fd9`  
**M1.5 page-layout fix:** `20d97995185abd86acea2701de6ac28ae2bf207e`  
**M1.5 header-overlap assertion:** `d4b3ccc8697fa6f2fef96487cb2e9400e6058987`  
**Draft PR:** [#27 — M1.5 self-test and diagnostic report](https://github.com/Bochishido/nexus-skydive-project/pull/27)  
**Base PR:** [#26 — Android 15 emulator/evidence pipeline](https://github.com/Bochishido/nexus-skydive-project/pull/26)  
**Live-AV review stack:** [#36](https://github.com/Bochishido/nexus-skydive-project/pull/36) · [#37](https://github.com/Bochishido/nexus-skydive-project/pull/37) · [#38](https://github.com/Bochishido/nexus-skydive-project/pull/38) · [#39](https://github.com/Bochishido/nexus-skydive-project/pull/39)

## Authority and boundaries

- Android owns local permissions, task state, device-action authorization, emergency stop and local execution.
- NEXUS Core remains optional for connected intelligence. A Core plan remains a proposal, not a device command.
- LiteRT-LM remains the local/offline model runtime when a compatible model is installed.
- Free-first only. No automatic paid model, paid retry or paid fallback.
- No merges, releases, branch deletion, force pushes or destructive actions were performed during this continuation.
- The active Android implementation lives in stacked feature branches. Default `main` remains at archive-migration commit `cb2129b51e9f6caab85eb1863753ce156f3e01c4`; active Android PRs have not been merged.

## Implemented source

- Alpha.29 bounded offline Nara SAR completed-chunk queue and PCM cleanup.
- Alpha.30 local model runtime lifecycle/performance summaries.
- Alpha.31 one-shot, user-requested external-app text observation.
- Alpha.32 bounded local tool proposals; automatic execution disabled.
- Alpha.33 private action journal and no-replay recovery for uncertain actions.
- M1/M1.2 policy-derived task execution state, bounded local task graphs and registered tool allowlist.
- M1.3 app-private durable task snapshots, checksum validation, revision control and process restart reconciliation.
- M1.4 one-shot approval coordinator, armed ExecutionGate, emergency stop and restricted tools. No generic tap/type/swipe executor.
- M1.5 in-app device self-test, `nexus-device-self-test/v1` JSON report, strict typed validation, payload SHA-256, app-private persistence, visible preview, explicit Android Sharesheet and optional explicit GitHub upload.

The direct GitHub upload path stores a user-provided fine-grained token with Android Keystore AES-256-GCM, verifies the repository identity, uploads only the bounded diagnostic JSON to the dedicated `nexus-device-reports` branch, and checks existing file bytes before idempotent success. The repository is public; uploaded reports are publicly readable. No real token or live upload is used in CI.

## Current qualification and known failures — 22 December 2026

### M1.5 software and visual QA

- Previous complete M1.5 exact-head software pass: source SHA `92699d224a13f87a3dd0d02db2ecc9ade133ead2`, Android run [51017368593](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51017368593). Android build/lint/ARM64 debug APK passed; Android 15 emulator instrumentation **10/10**, with report schema, payload digest and privacy field validation PASS. Evidence artifact ID `17530691665`.
- That evidence artifact and app-scoped logs were inspected. The report preview was raw JSON; it is now implemented as a validated structured summary (app/build, device, capabilities, checks, limitations) in commit [5326d21](https://github.com/Bochishido/nexus-skydive-project/commit/5326d216472254de991c8a6cc360ff29126c0977). Share/upload still use the original exact serialized report bytes.
- Instrumentation now requires the structured preview sections and fails if raw `schemaVersion` JSON is visible: commit [7d8e08c](https://github.com/Bochishido/nexus-skydive-project/commit/7d8e08c2d338ac58c0d6c095191205366a7e7fd9).
- Screenshot review also identified fixed-header/page-content overlap. Destination pages are constrained below fixed app chrome in [commit 20d9799](https://github.com/Bochishido/nexus-skydive-project/commit/20d97995185abd86acea2701de6ac28ae2bf207e). A UiAutomator geometry assertion now checks the Tasks heading begins below the header in commit [d4b3ccc](https://github.com/Bochishido/nexus-skydive-project/commit/d4b3ccc8697fa6f2fef96487cb2e9400e6058987).
- Latest M1.5 exact-head Android/Node/security runs for head `d4b3ccc8697fa6f2fef96487cb2e9400e6058987`: Android [51126018642](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018642) pending, Node [51126018647](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018647) pending/in progress, Security [51126018665](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018665) queued/pending at this snapshot. Subsequent documentation-only commits may supersede these runs; always inspect the latest head and its matching run.
- Visual-QA definition: [docs/ANDROID_VISUAL_QA_WORKFLOW.md](docs/ANDROID_VISUAL_QA_WORKFLOW.md). Rollout issues: [#40](https://github.com/Bochishido/nexus-skydive-project/issues/40), preview usability [#41](https://github.com/Bochishido/nexus-skydive-project/issues/41), viewport-independent instrumentation [#42](https://github.com/Bochishido/nexus-skydive-project/issues/42).

### Live audiovisual branches

- PR #39 branch `feature/live-av-media-encoding` latest head `f2edce3253b2`; Android run [51126025816](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025816) queued, Node run [51126025988](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025988) queued/in progress, Security run [51126025751](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025751) in progress. Previous Android stage passed unit tests/lint/ARM64 APK before emulator UI failures; the JPEG encoder instrumentation and YUV conversion tests passed.
- PR #37 branch `test/live-av-camera-emulator` latest head `04878495d453`; Android run [51126032340](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032340) pending, Node run [51126032289](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032289) in progress, Security run [51126032317](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032317) queued/in progress. The earlier run confirmed actual CameraX ImageAnalysis frame delivery but had a Settings viewport test failure.
- The earlier UI failures are recorded as test-harness defects in [issue #42](https://github.com/Bochishido/nexus-skydive-project/issues/42). Viewport resets, permission-sheet ordering and semantic click handling are committed; the latest exact-head emulator reruns must prove them.
- Both child branches inherit the structured report-preview UI fix and add a geometry assertion for the fixed header. Exact-head emulator screenshots must be inspected before marking the visual-QA defect fixed.

### Security

- Gitleaks and CodeQL Actions / JavaScript / Java-Kotlin passed on earlier live-AV heads. Latest CodeQL runs are pending for the current heads.
- Dependency Review still fails before scanning because GitHub Dependency Graph is disabled. Issue [#31](https://github.com/Bochishido/nexus-skydive-project/issues/31) remains OPEN/BLOCKED. This is not a vulnerability finding and is not a clean dependency audit.
- The default `main` README now explicitly distinguishes the archive-migration baseline from the active draft Android PR stack. No Android code was merged to `main`.

## Milestone state

| Milestone | Source | Evidence / exit state |
|---|---|---|
| M1 | Action outcome distinction | Implemented on stacked branch; not release-qualified |
| M1.2 | Bounded task graph policy | Implemented; policy tests exist; Android qualification partial |
| M1.3 | Durable task snapshots/restart reconciliation | Implemented with bounded JSON store; not an encrypted Room/SQLite store; qualification incomplete |
| M1.4 | One-shot approvals, ExecutionGate, restricted tools and emergency stop | Implemented in source; UI/emulator and HONOR qualification incomplete |
| M1.5 | Self-test/report and evidence bridge | Implemented in source; exact-head Android requalification pending |

M1.5 gate-level PASS/FAIL/BLOCKED/NOT RUN labels and the evidence IDs live in `docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md` and `docs/ENGINEERING_EVIDENCE_LEDGER.md`. Do not award a percentage until the exact acceptance criteria have been independently verified.

## Outstanding blockers and separate work

- [Issue #28](https://github.com/Bochishido/nexus-skydive-project/issues/28): live interruptible voice session and durable background task execution are not implemented.
- [Issue #29](https://github.com/Bochishido/nexus-skydive-project/issues/29): physical HONOR ALI-AN00 / MagicOS 9 qualification is NOT RUN.
- [Issue #30](https://github.com/Bochishido/nexus-skydive-project/issues/30): duplicate push/PR Android builds still consume extra GitHub Actions minutes.
- [Issue #31](https://github.com/Bochishido/nexus-skydive-project/issues/31): enable GitHub Dependency Graph to unblock Dependency Review.
- [Issue #32](https://github.com/Bochishido/nexus-skydive-project/issues/32): optional Gemini provider scope; separate from M1.5.
- [Issue #40](https://github.com/Bochishido/nexus-skydive-project/issues/40): mandatory visual QA rollout.
- [Issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41): structured diagnostic report preview.
- [Issue #42](https://github.com/Bochishido/nexus-skydive-project/issues/42): viewport-independent Android instrumentation.
- PR #33 is an earlier Gemini implementation draft; PR #34 is the clean candidate but is based on an older M1.5 base SHA and GitHub reports it non-mergeable. Neither is included in this branch.

## Next gates

1. Complete Android build/JVM/lint/ARM64 packaging and Android 15 emulator runs on the latest exact heads of #27, #37 and #39.
2. Download and inspect each latest emulator screenshot/log artifact. Verify every primary destination, scroll boundary, permission state, report preview, task approval and camera frame; file exact-SHA defects and rerun fixes.
3. Requalify the structured diagnostic preview and header-layout assertion from the current M1.5 branch, not the older 92699 source.
4. Complete the current Gitleaks/CodeQL runs. Enable Dependency Graph in repository settings and rerun Dependency Review before claiming a clean dependency audit.
5. Verify APK package/version/ABI/signature/checksum and tie all evidence to its exact source SHA.
6. Physical HONOR qualification remains NOT RUN and cannot be replaced by emulator evidence. The owner must install the final candidate once CI gates pass; verify real model, camera/mic, performance, thermal and MagicOS background behavior separately.
7. Keep PRs #26/#27/#36–#39 as drafts until their own exit gates pass. Do not start M1.6, merge or publish a release without explicit approval.

## Key records

- [Android engineering guide](android/README.md)
- [Android-only acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Engineering evidence ledger](docs/ENGINEERING_EVIDENCE_LEDGER.md)
- [M1.5 self-test bridge](docs/M1_5_ANDROID_SELF_TEST_BRIDGE.md)
- [Android architecture decision](docs/ADR-0001-ANDROID-LOCAL-RUNTIME.md)


## Mandatory Android visual QA gate — 2026-12-22

Every Android PR must now follow [docs/ANDROID_VISUAL_QA_WORKFLOW.md](docs/ANDROID_VISUAL_QA_WORKFLOW.md): install the exact build on Android 15, inspect every primary destination and Safety/Approvals, exercise safe controls and lifecycle/permission states, capture and visually review screenshots, inspect sanitized app logs/ANR/crashes, file defects with exact SHA and evidence, add regressions, and rerun the same exact-head scenarios.

- Workflow rollout and complete route/control coverage: [issue #40](https://github.com/Bochishido/nexus-skydive-project/issues/40).
- M1.5 report-preview usability defect found during screenshot inspection: [issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41).
- A successful build, JUnit count or APK artifact is not a substitute for screenshot review. Emulator and HONOR ALI-AN00/MagicOS 9 evidence stay separate.


## 2026-12-22 visual QA findings and current verification checkpoint

The prior Android 15 screenshots were manually inspected and revealed two real UI defects:

1. **Diagnostic report preview readability** — the review dialog rendered the full serialized JSON as a dense text block. The UI now parses only after `DeviceSelfTestReportSerializer.isValidSerialized` succeeds and renders grouped App & Build, Device, Capabilities, Check Results and Limitations sections. The original serialized report remains the exact payload used by Share/GitHub upload; the display model is never reserialized for export. Implementation: [`5326d216`](https://github.com/Bochishido/nexus-skydive-project/commit/5326d216472254de991c8a6cc360ff29126c0977). The M1.5 navigation test now asserts these sections and rejects raw `schemaVersion` rendering: [`d4b3ccc8`](https://github.com/Bochishido/nexus-skydive-project/commit/d4b3ccc8697fa6f2fef96487cb2e9400e6058987). Tracked in [issue #41](https://github.com/Bochishido/nexus-skydive-project/issues/41).
2. **Fixed chrome overlapping scroll pages** — screenshots from PR #37/#39 showed Tasks and Overview content clipped behind the persistent AppHeader and bottom navigation. The selected destination is now hosted in a `Box(Modifier.weight(1f).fillMaxWidth())`, constraining each page to the remaining viewport. Regression assertions compare the Tasks heading's screen coordinate with the persistent header anchor. Tracked in [issue #43](https://github.com/Bochishido/nexus-skydive-project/issues/43).

The visual-QA workflow is mandatory and documented in [`docs/ANDROID_VISUAL_QA_WORKFLOW.md`](ANDROID_VISUAL_QA_WORKFLOW.md); rollout tracking is [issue #40](https://github.com/Bochishido/nexus-skydive-project/issues/40).

### Exact source commits and current workflow results

As of 22 December 2026, the latest commits with the report/viewport UI fixes and geometry/report preview regression checks are:

| PR | Exact source head | Node CI | Android build/emulator | Security |
|---|---|---|---|---|
| #27 M1.5 | `d4b3ccc8697fa6f2fef96487cb2e9400e6058987` | PASS — [51126018647](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018647) | PENDING — [51126018642](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018642) | CodeQL / Gitleaks running; Dependency Review blocked — [51126018665](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126018665) |
| #36 CameraX foundation | `e27f0285d5ea83ffa76d46df2430d9e4ddd88bef` | PASS — [51125819227](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125819227) | PENDING — [51125819216](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125819216) | Partial — [51125819195](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125819195) |
| #37 CameraX emulator test | `04878495d453084f953a1314f9e9af10b4008d78` | PASS — [51126032289](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032289) | PENDING — [51126032340](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032340) | CodeQL / Gitleaks running; Dependency Review blocked — [51126032317](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126032317) |
| #38 Bounded multimodal bytes | `66ba52f035f78af000cf2702bbc24f9e606943b2` | PASS — [51125836906](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125836906) | PENDING — [51125837057](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125837057) | In progress — [51125836974](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51125836974) |
| #39 YUV/JPEG bridge | `f2edce3253b24da1e8bd544f46c0dc561531c1ef` | PASS — [51126025988](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025988) | PENDING — [51126025816](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025816) | CodeQL / Gitleaks running; Dependency Review blocked — [51126025751](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51126025751) |

Repository engineering guardrails completed PASS on current #27/#37/#39 update paths. Dependency Review continues to fail at repository configuration because Dependency Graph is disabled; this is not a vulnerability finding and does not establish dependency cleanliness ([issue #31](https://github.com/Bochishido/nexus-skydive-project/issues/31)). Do not classify any latest Android run as PASS until the exact source-head build and emulator jobs complete.

The earlier M1.5 source `92699d224a13f87a3dd0d02db2ecc9ade133ead2` remains a separately verified baseline: 10/10 Android 15 instrumentation tests passed and the diagnostic report integrity/privacy checks passed. It is not evidence for the newer report-preview or viewport fixes.

### Interactive inspection boundary

The PR evidence artifacts were extracted and screenshots/logs were inspected. The Android 15 instrumentation harness launched and exercised the installed app in CI. A separate interactive cloud-device APK transfer was attempted, but the runner provided a local `curl` upload handoff and the execution environment could not resolve the runner upload host. Therefore no separate hand-driven ApkRunner install is claimed. The exact-head CI emulator run and screenshot artifact remain the acceptance path for these changes. Physical HONOR qualification stays NOT RUN.


## 2026-12-23 compliance gate — direct Gemini API NOT SHIPPABLE

Fresh review of Google’s official documents found two blockers for the intended private personal-assistant use:

1. The official [Gemini API / AI Studio available-region list](https://ai.google.dev/gemini-api/docs/available-regions) was checked on 23 December 2026. Myanmar is not listed. Direct Gemini API requests must not be made from Myanmar. No VPN, proxy, alternate egress, spoofed location or other regional workaround is allowed.
2. The [Gemini API Additional Terms](https://ai.google.dev/gemini-api/terms), effective 23 March 2026, say the API is for developers building with Google AI models for professional/business purposes, not consumer use. The compatibility of a personal AI companion with that restriction is not established. BYOK does not eliminate the API Client's obligations. Obtain authoritative written clarification and compliance review before enabling or distributing this client.

Unpaid Services may use submitted content/responses to improve Google products and human reviewers may read, annotate and process API input/output. The terms say not to submit sensitive, confidential or personal information to unpaid services. `store=false` does not override these terms. This is incompatible with treating unpaid Gemini API use as a private personal assistant channel.

**Disposition:** PR #33/#34 remain unmerged drafts. On-device LiteRT-LM stays the only user-facing provider. No live Gemini request, user API key, billing change, paid fallback or regional workaround is permitted. Track in [issue #45](https://github.com/Bochishido/nexus-skydive-project/issues/45). This is a compliance/product-suitability blocker, not a security-vulnerability finding.

Do not recommend or enable direct Gemini API for this personal-assistant use from Myanmar. See issue #45.
## 2026-12-23 exact-head continuation checkpoint

- M1.5 head: 5831f39469b7ad13556116a13a3878d4f0f59c0e; Node [51129188790](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129188790), Android [51129194754](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129194754), Security [51129189024](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51129189024) active / partial at latest check.
- PR #37 head eb761911ca4c7f4ecf54f3b2fcdcbf3c8d8d6b12: Node, repository guardrails and Android build/JVM/lint/ARM64 passed; emulator UI/screenshot run [51127857177](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857177) remains in progress. Gitleaks and all three CodeQL analyzers passed; Dependency Review blocked by issue #31.
- PR #39 head 74aeb94ece285a588ce405f8bbd7ccbdfd91dbc7: Node, repository guardrails and Android build/JVM/lint/ARM64 passed; emulator UI/screenshot run [51127854972](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127854972) remains in progress. Gitleaks and all three CodeQL analyzers passed; Dependency Review blocked by issue #31.
- The prior 10/10 M1.5 emulator result at 92699d224a13f87a3dd0d02db2ecc9ade133ead2 is historical baseline only, not verification of current screenshot-driven UI fixes.
- Gemini direct API stays blocked / unshippable by issue #45. Myanmar is not a supported region in the official list, intended personal-consumer use is not cleared by Google's terms, and unpaid-tier prompts can be reviewed/used for product improvement. LiteRT-LM remains the only user-facing provider.
- Physical HONOR ALI-AN00/MagicOS 9 remains NOT RUN; live interruptible background voice/task continuity remains incomplete (#28); Dependency Graph setting remains blocked (#31); full visual coverage remains in progress (#40).
- The connected GitHub action set does not expose milestone object editing. The acceptance register and this canonical handoff contain current milestone evidence; no milestone completion or release is claimed.

## 2026-12-23 exact-head status snapshot

This status snapshot supersedes earlier run references where a newer commit cancelled the older job. All current PRs remain **DRAFT / OPEN**. No merge, release or physical-device qualification was performed.

| Workstream | Exact source head | Node CI | Android build / emulator | Guardrails | Security |
|---|---|---|---|---|---|
| M1.5 / PR #27 | `d2c72a8c2d2cf47347b546f37c68d8f8682f722d` | PASS [51132013463](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132013463) | IN PROGRESS [51132013451](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132013451) | Pending | QUEUED [51132013448](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132013448) |
| CameraX foundation / PR #36 | `662f9b0a93675a0aa7a3c40aa0958b64845fea50` | PASS [51131969142](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131969142) | IN PROGRESS [51131969280](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131969280) | PASS [51131969163](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131969163) | QUEUED [51131969279](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131969279) |
| CameraX emulator test / PR #37 | `e049163b9c69549b3b0535d2deac9e7ee5256a40` | PASS [51131985536](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131985536) | IN PROGRESS [51131985507](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131985507) | PASS [51131985498](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131985498) | IN PROGRESS [51131985495](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131985495) |
| Bounded multimodal input / PR #38 | `f3162aa26107e21e3a23d8a35467136bb934b842` | PASS [51131994720](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131994720) | IN PROGRESS [51131994887](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131994887) | PASS [51131994508](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131994508) | IN PROGRESS [51131994753](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51131994753) |
| YUV/JPEG bridge / PR #39 | `3420f09f0163ef6deeb786a583e0d7e9e99df1f2` | IN PROGRESS [51132004797](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132004797) | IN PROGRESS [51132004658](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132004658) | PASS [51132004596](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132004596) | IN PROGRESS [51132004578](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51132004578) |

Older runs on heads `5e628ff`, `5f05c1b`, `d492f94`, `3b8ce84`, and `8cb5757` were superseded/cancelled. Cancellation is not a pass or failure. Exact-head Android emulator proof for the diagnostic preview and fixed-header layout remains pending.

### Current blocker register

- [#40 visual QA gate](https://github.com/Bochishido/nexus-skydive-project/issues/40): workflow is on default `main` and the M1.5 feature line; full screen/control coverage and exact-head screenshot review remain in progress.
- [#41 diagnostic preview](https://github.com/Bochishido/nexus-skydive-project/issues/41): structured validated preview and assertions are present on active branches; final screenshots and Android results pending.
- [#42 instrumentation reliability](https://github.com/Bochishido/nexus-skydive-project/issues/42): viewport normalization, semantic taps and async status waits are committed; exact-head emulator retests pending.
- [#43 fixed-chrome viewport](https://github.com/Bochishido/nexus-skydive-project/issues/43): weighted page viewport plus initial/scrolled bounds assertions are present on active UI-validation branches; screenshots pending. Duplicate [#44](https://github.com/Bochishido/nexus-skydive-project/issues/44) was closed as a duplicate of #43.
- [#31 Dependency Review](https://github.com/Bochishido/nexus-skydive-project/issues/31): repository Dependency Graph remains disabled. CodeQL/Gitleaks do not replace Dependency Review.
- [#45 Gemini compliance](https://github.com/Bochishido/nexus-skydive-project/issues/45): direct Gemini API remains blocked for the intended personal NEXUS use in Myanmar; no live request, user key or paid fallback is used.
- [#46 lint triage](https://github.com/Bochishido/nexus-skydive-project/issues/46): 19 warnings / 2 hints need deliberate triage; none is suppressed or declared fixed here.
- [#28 live interruptible background voice/task session](https://github.com/Bochishido/nexus-skydive-project/issues/28): incomplete.
- [#29 physical HONOR ALI-AN00 / MagicOS 9 qualification](https://github.com/Bochishido/nexus-skydive-project/issues/29): NOT RUN. Emulator success is not HONOR qualification.

### GitHub milestone-object boundary

The connected GitHub action set does not expose GitHub milestone-object create/update operations. The acceptance register, evidence ledger and this handoff are the canonical milestone-status record for this session. No GitHub milestone object is claimed updated. M1.5 remains draft/pending exact-head Android evidence; no milestone completion or release is claimed.


## 2026-12-28 continuation checkpoint — exact-head failures and repairs

**Observed branch head:** `ee5ac7637005d634299100b7834a88e88bde1532` on `feature/m1-5-device-self-test`, PR #27. The three commits below change Android instrumentation tests only; production app/runtime behavior was not changed.

### Exact failure diagnosis from retained CI logs

- M1.5 PR #27 emulator run [51139980775](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139980775): Android unit tests/lint/ARM64 APK stage PASS; emulator UI suite FAIL. Process-recovery verification could not find the `DEVICE` section because the structured report preview is vertically scrollable and the test waited without scrolling. The report digest, field allowlist and privacy validation still PASS.
- Live camera emulator run [51127857177](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127857177): CameraX frame-delivery instrumentation PASS; shared navigation/permission/emergency-stop/process-recovery UI scenarios failed. The captured logs show stale assumptions about visible text, scroll geometry and task creation. This is not evidence that the camera frame pipeline itself failed.
- Live image-bridge emulator run [51127854972](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51127854972): Android unit/build stage PASS; YUV/JPEG instrumentation passed in prior runs, but the shared UI suite failed. Latest exact-head Android run [51139359779](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139359779) also failed on the shared emergency-stop/process-recovery UI paths.
- Security runs [51139980742](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51139980742) and related AV runs: CodeQL Actions, Java/Kotlin, JavaScript/TypeScript and Gitleaks PASS; Dependency Review FAIL/BLOCKED because GitHub Dependency Graph is disabled (issue #31). This is a repository setting blocker, not a vulnerability finding.

### Test-harness corrections committed

- `9696270a0f6b310d1e09ebc9d3b91338dfaf91c2`: scroll the structured report preview to the DEVICE card before asserting it.
- `143d8743b514e6b1173d94baa486bf401902d3f7`: scroll the expanded self-test settings card to the action before attempting the safe self-test.
- `6a78bc6a9194804ebcb27f3dc0e8dab9fe19a273`: stop requiring the task heading to align within a narrow 44 px band; assert visible geometry below the fixed header instead.
- `90751246bad5b3190deac9b93947683798fec287`: assert the actual visible task form title rather than an inaccessible decorative section label.
- `4d06235f0c2b1ec679d3c40d14a295969dedb3b0` and `ee5ac7637005d634299100b7834a88e88bde1532`: require the task-creation control to be enabled and use its semantic accessibility click in emergency-stop and process-recovery preparation tests.

**Verification status after these commits:** NOT RUN / NOT VERIFIED. The GitHub connector exposed no new workflow runs or commit checks for the new head when inspected. Do not claim these repairs passed until the exact new head completes Android 15 instrumentation and its screenshots are inspected. The last verified build-only stages belong to older SHAs.

### Three major upgrade gates (the intended delivery sequence)

1. **Reliable diagnostics and safe task foundation (M1.5 + M1.4 qualification):** exact-head Android 15 suite, structured report preview, report privacy/integrity, task approval/revocation, process-restart recovery, complete screenshot review and APK integrity.
2. **Live camera-to-local-model pipeline:** integrate the bounded CameraX frame queue, stride/crop/rotation-safe YUV/JPEG bridge and LiteRT-LM byte-input API into a foreground session with bounded inference scheduling, cancellation, buffer wiping and visible user controls. Prove actual model image input, not just frame capture or JPEG conversion.
3. **Interruptible bilingual live A/V and task continuity:** streaming/partial ASR, VAD/end-of-turn, barge-in, aligned timestamped audio/video, speech output and durable background-task handoff, all with explicit permissions, foreground visibility, Stop/takeover and free/local defaults. Current chunk-based ASR/TTS does not satisfy this gate.

### Hard boundaries and remaining blockers

- Physical HONOR ALI-AN00 / Android 15 / MagicOS 9 qualification remains NOT RUN (issue #29).
- No compatible model's real image/audio inference has been demonstrated on the HONOR handset.
- No live interruptible voice/background-task session is implemented (issue #28).
- The optional Gemini API path remains blocked by the previously recorded region/terms assessment; do not add regional workarounds or paid fallback.
- Keep PRs draft. Do not merge, release, expose reports publicly without user consent, or ask for an intermediate phone installation.
