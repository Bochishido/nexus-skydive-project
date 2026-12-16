# NEXUS Skydive — alpha.12 QA report

**Build:** `0.1.0-alpha.12`  
**Date:** 16 December 2026 (Asia/Yangon)  
**Disposition:** PASS for the local Core-integrated and OS-isolation alpha scope below. NOT production-approved.

## 1. Core source recovery and provenance

- Original archive: `NEXUS_Core_0.33.2_Phase6.2_Qualification_Candidate.zip` from `Bochishido/NEXUS-project-singularity-`.
- Exact original size: **3,493,622 bytes**.
- Git blob SHA-1: `d4469c1a2f592cfbd56f6c5c66b9f29e2b2945f9`.
- Local SHA-256: `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d` — exact match to the recorded digest.
- Transfer path: a temporary checksum-gated GitHub Actions workflow on a dedicated recovery branch downloaded the original ZIP, checked exact size/SHA-256 and uploaded a short-lived Actions artifact; the artifact was materialized into the active container, inner original ZIP extracted, and source tree inspected.
- `package.json` in the extracted source reports `0.33.2`. The original public repository is retained as an archive/provenance holder (five tracked files, two commits, no release history). The canonical public development repository is `Bochishido/nexus-skydive-project`, with Core under `core/` and Skydive under `skydive/`.

## 2. Core baseline and post-integration regression

The untouched extraction passed the original baseline before integration changes:

| Pristine Core component | Result |
|---|---:|
| Root Worker JavaScript suite | 359/359 |
| Agent Workflow 0.16.1 suite | 158/158 |
| Native model suite | 79/79 |
| Native model v0.19 suite | 46/46 |
| **Original baseline** | **642/642** |

After Core–Skydive integration, all original coverage still passes and three new tests are added:

| Post-integration Core component | Result | Command / classification |
|---|---:|---|
| Root Worker | 360/360 | `npm run check` — build/syntax + Node Worker tests |
| Agent Workflow | 160/160 | package `npm run check` — 11 isolated serial Node test processes |
| Native model | 79/79 | `python -m unittest discover -s native_model/tests -v` |
| Native model v0.19 | 46/46 | `python -m unittest discover -s native_model/tests_v019 -v` |
| **Post-integration total** | **645/645** | All component suites passed separately |

An Agent Workflow `npm run check` attempt exceeded the command time limit after test 122 without a failure report. The Agent Workflow package uses `scripts/run-tests-sequential.mjs` to start each test file in a fresh serial Node test process. Its package `npm run check` passes **160/160** across all 11 test files. The pristine 642/642 baseline and post-integration 645/645 result are distinct evidence snapshots. The Core root `npm run check` passed 360/360 from the final integration worktree; a separate clean-archive rerun stalled after test 186 without an assertion failure, so that re-extracted root run is inconclusive and is not counted as a second pass.

## 3. Core–Skydive integration

The implementation connects Skydive to the real Core source, not an alternative policy engine:

- Core's controlled-tool registry includes computer-use session open/observe/action/close operations.
- Core Worker exposes authenticated, schema-bounded task bootstrap and cancellation routes.
- Core `NexusControlPlane` owns proposal, policy, single-use HMAC approval, dispatch start, commit, idempotency, event-chain audit and durable checkpoint.
- Core rechecks signed task scope/digest, session-open proof, latest committed observation, target IDs, surface/origin/app allowlist and action budget at proposal, approval, dispatch start and commit. It rejects stale approval/observation races and tampered signed task payloads.
- Skydive bridge calls the actual Core API, performs local user consent and driver-specific verification, and commits post-action evidence to Core. Local runner recovery never automatically replays an uncertain action.

Integration results:

| Test group | Result | Classification |
|---|---:|---|
| Core API/integration adversarial suite | 4/4 | Real Worker route code + real Core `NexusControlPlane` SQLite-backed test harness |
| Live X11 + Core end-to-end | 1/1 | Real Xvfb/Openbox/Tk desktop; run separately in the clean export after the combined runner stalled at X11 lifecycle; Core approval/start/commit, Skydive click, idempotency replay and interrupted recovery |
| **Core–Skydive integration** | **5/5** | All five local integration cases passed; no production Cloudflare deployment or remote device claim |

Adversarial cases include authenticated task bootstrap/cancel, exact scope and origin controls, action budget enforcement, signed-payload tampering, observation TOCTOU invalidation after approval, duplicate idempotency replay without second dispatch, and no automatic action replay after interruption. Audit data excludes untrusted target labels/descriptors.

## 4. OS-enforced network isolation and controlled egress

Implemented:

- `unshare --user --map-root-user --net --fork` creates a fresh per-session user/network namespace without modifying host routes or firewall rules.
- The namespace exposes only loopback; it has no external IPv4 or IPv6 route or physical interface.
- A browser executable wrapper starts the bridge and runs the browser executable/child tree inside that namespace. It records the network namespace inode and compares it with the host inode before the Playwright factory reports `networkIsolationVerified=true`.
- A loopback-only CONNECT bridge rejects all ordinary HTTP forwarding and connects only to a host-side Unix socket. The per-session socket is mode 0600 in a mode-0700 private directory.
- The existing host `OriginEgressProxy` remains the only egress-capable network process and continues enforcing exact HTTPS origins, A+AAAA public-address validation, pinned-IP connect, timeouts and tunnel cleanup.

`test/drivers/linux-network-namespace-proxy-bridge.integration.test.mjs` passes **2/2**. Real child processes launched through the wrapper prove direct IPv4/IPv6 TCP and UDP/DNS cannot route, an approved CONNECT can reach a deterministic loopback-only test upstream, a non-allowlisted origin returns 403 and non-CONNECT proxy methods return 405. The test never contacts a public destination. This is OS process-boundary/network integration, not Chromium URL-navigation E2E.

## 5. Skydive verification

| Check | Result | Classification |
|---|---:|---|
| `npm run check` | 118/118 | Normal unit/local integration + two namespace tests |
| `npm run check:strict` | 118/118 | Same suite with `--disable-proto=throw` |
| `npm run check:durable` | 32/32 | SQLite WAL, SIGKILL/process restart, RPC, TLS, encrypted vault and recovery |
| `npm run check:desktop` | 4/4 | Live Xvfb/Openbox/Tk/XTest integration |
| `npm run check:desktop:durable` | 1/1 | Live X11 action and SQLite checkpoint/reopen; first combined run timed out, standalone retry passed |
| `npm run check:integration` | 5/5 | Four Core API/security cases plus one live X11/Core case, each in a separate serial Node process. |
| `npm run pack:check` | Passed | 50 files; 549.9 kB unpacked |

Configured syntax checks also passed. Node 22.16.0 emits the expected experimental warning for built-in `node:sqlite`.

## 6. Weighted completion register

The user explicitly selected a public canonical repository. M1's private-hosting condition was amended to public canonical hosting, with its 14-point weight unchanged. Current earned score: **68/100**.

- M2 Core–Skydive integration: 14/14, accepted by 645/645 Core regressions and 5/5 live/local integration tests.
- M5 OS/container egress enforcement: 8/8, accepted by the real network-namespace wrapper and 2/2 adversarial process-level network tests.
- Existing verified milestones remain M3 12/12, M4 6/6, M8 6/6 and M9 8/8.
- M1 is accepted at 14/14 under the user-approved public-hosting scope: the exact Core source and 642/642 pristine baseline are verified; integrated Core and Skydive source/provenance are on public `main`; a 13,577,700-byte canonical GitHub history bundle was verified and committed under `release/0.1.0-alpha.12/history/` with SHA-256 `8ee20fdbb0b7a84dfc9f4ed4c1bdcdb698969abc2a9e2e4b0c6a649fd70201b3`. The original upstream Project Singularity graph is not claimed as restored.
- M6 remains 0/10: declared Playwright 1.66.0 is not installed and managed Chromium `URLBlocklist: ["*"]` prevents URL navigation. No policy was bypassed. M7 Android, M10 multimodal and M11 independent security review/production release remains incomplete.

The 68/100 score is an engineering acceptance score for the milestones in the unchanged register; it does not imply production readiness. Hard release gates remain open.

## 7. Repository and artifact status

- The canonical public repository is `https://github.com/Bochishido/nexus-skydive-project`; Skydive is the primary project and Core is integrated under `core/`.
- The complete Skydive runtime, package manifest, drivers, integration bridge, scripts and tests are committed under `skydive/`. Core 0.33.2 and its Phase 10 integration are committed under `core/`.
- The alpha.12 standalone Skydive source ZIP is committed under `release/0.1.0-alpha.12/` and its SHA-256 matches `2bdcb8213d175f41ef39e6adbf4e8e015c14d5d9cb4b01b9bfa1d1acafb68d50`.
- The one-time importer downloaded the existing Dropbox ZIP, passed hash/layout checks, committed the source, and was then removed. Its temporary transfer branch was reset to the pre-transfer checkpoint; the short-lived download URL is no longer on a branch.
- A reusable manual GitHub Actions workflow creates, verifies and stores a current canonical Git-history bundle. The committed snapshot is 13,577,700 bytes with SHA-256 `8ee20fdbb0b7a84dfc9f4ed4c1bdcdb698969abc2a9e2e4b0c6a649fd70201b3`.
- GitHub Actions Node CI run [#49724903931](https://github.com/Bochishido/nexus-skydive-project/actions/runs/49724903931) passed on commit `b71fbf6f9a8842b86354e93fce5e08ed8fd399c0`, including Skydive normal/strict, durable, Core root, Agent Workflow and Core–Skydive API integration steps.
- Dropbox independently confirms the standalone ZIP at `/NEXUS Project Transfers/NEXUS_SKYDIVE_ALPHA12_SOURCE_TRANSFER.zip` (179,205 bytes). The 7.9 MB refreshed full monorepo ZIP, 7.1 MB reconstructed local Git bundle, 143 KB npm tarball and 15.3 MB combined transfer ZIP are verified local backup artifacts but have not been copied into Dropbox. The local reconstructed Git bundle is retained in the downloadable backup; the canonical GitHub history snapshot is committed in the release history directory.
- The original Project Singularity repository remains a legacy archive/provenance source; it was not rewritten as the canonical development repository.

## 8. Remaining limitations

- No real Playwright 1.66.0 + Chromium functional E2E, managed Chromium policy not bypassed.
- No Android AccessibilityService/APK, emulator or physical HONOR ALI-AN00 Android 15 acceptance; no Android SDK/Gradle/adb/android.jar in the build environment.
- No multimodal screen/audio/video/voice adapter.
- The canonical public repository, current-history snapshot and Node CI are in place; no independent penetration test, release signer, deployment or rollback rehearsal has passed.
- Network namespace capability is kernel/runtime-dependent; the launcher probes it and fails closed when unavailable. M5 evidence is for the current Linux runtime only.
- This alpha must not be connected to real accounts or consequential live workflows.