# Reusable engineering system

Audit snapshot: 22 December 2026. Re-check live GitHub evidence before relying on this snapshot.

## Adopted free/open-source checks

- **actionlint 1.7.12 (MIT):** validates GitHub Actions YAML, expression types, action inputs/outputs, reusable workflow contracts and common workflow mistakes. The workflow downloads the Linux x86_64 release asset and verifies its published SHA-256 before running it.
- **zizmor 1.33.1 (MIT):** audits workflow security patterns. The pinned `zizmor-action` wrapper is commit `1b4550e929643b8b26a62303c6bd64814271a4f1` (v0.9.2), with its 1.33.1 wheel hash-locked by the action release. The current gate annotates findings at HIGH severity or above; it does not upload SARIF to GitHub Advanced Security.

## Existing project-specific checks

- Keep Node/Core suites, Android Gradle/JVM/lint/APK checks, Android 15 emulator instrumentation, CodeQL and Gitleaks in their existing workflows.
- This workflow supplements those tests; it does not prove app behavior, model quality, APK installability on a physical phone, or production readiness.
- Repository Dependency Review currently reports that Dependency Graph is disabled (issue #31). This is a repository setting blocker, not a vulnerability result. Do not label dependencies clean because that job is blocked.
- The M1.5 exact-head run on `c6032475ebbbe87fa1a81518c54ebcf61728739b` had passing Node CI and passing Android build/APK integrity, but the Android 15 emulator job failed. The failing cases in run [51010836249](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51010836249) included navigation, permission-denied and process-recovery preparation. CodeQL Java/Kotlin, JavaScript/TypeScript, Actions, and Gitleaks passed in run [51010836221](https://github.com/Bochishido/nexus-skydive-project/actions/runs/51010836221); Dependency Review was blocked by the disabled graph.
- Treat Gemini provider PR #34 as a separate optional-provider branch, not as M1.5 qualification.

## Engineering protocol

1. Discover: inspect active branch/PR topology, exact base and head SHAs, open issues, source, tests, workflows, and latest exact-head CI.
2. Define: state user-visible acceptance criteria, security/privacy boundaries, compatibility constraints, and explicit non-goals.
3. Implement: make the smallest coherent change on an isolated branch; add a regression test before or with the fix.
4. Verify: run targeted tests, full relevant suites, static analysis, build/package integrity and emulator tests. Save logs/screenshots/reports with source SHA.
5. Report: mark every gate PASS, FAIL, BLOCKED or NOT RUN. Keep emulator and physical HONOR ALI-AN00 evidence separate.
6. Close the loop: update issue/PR/milestone/evidence records only with observed results. Never convert an unrun test into a pass.

## Dependency update automation

- Dependabot is configured for weekly GitHub Actions update PRs and monthly Android Gradle dependency update PRs. Minor/patch updates are grouped to limit noise; major updates remain individual PRs for explicit review.
- The root/Core/Skydive npm manifests currently declare no direct npm dependencies and no package lockfiles were found, so no redundant npm update schedule was added.
- Dependabot creates review PRs only. There is no auto-merge or auto-release.
- The Gradle schedule omits a day selector because Dependabot's `day` option applies to weekly intervals; monthly checks already occur on the first day of the month. See [GitHub's Dependabot schedule reference](https://docs.github.com/en/code-security/reference/supply-chain-security/dependabot-options-reference#schedule).

## Evaluated but not automatically adopted

- **OSV-Scanner:** strong dependency vulnerability scanner and a good later complement to Dependency Review. Add it only after dependency manifests/lockfiles and desired gate semantics are inventoried across `core/`, `skydive/` and Android Gradle. The Skydive Dependency Graph setting remains a separate blocker.
- **Maestro:** useful open-source device UI automation with MCP, but Skydive already has AndroidX UI Automator instrumentation. Do not introduce a second UI harness until the existing M1.5 emulator tests are stable and a small proof demonstrates added coverage.
- **OpenHands / Agent Canvas:** potentially useful for self-hosted agent orchestration, but requires a developer runtime/host and model backend; it is not an Android-only, zero-service prerequisite.
- **GitHub Spec Kit:** MIT spec-driven workflow templates. Its spec/plan/tasks/verification discipline is adopted in this repository's lightweight instructions; installing its full CLI is unnecessary for this monorepo.
- **Pydantic AI / LangGraph:** not adopted in the Android/Kotlin + Node Core path; adding a Python orchestration stack would duplicate existing task and control-plane abstractions without a demonstrated gap.


## Real-time audiovisual capability is a first-class Skydive requirement

NEXUS is expected to understand user-consented live video and audio together. Screenshot polling is retained for one-off screen questions and bounded UI observation, but it is not treated as a continuous video pipeline.

The source inspection of PR #27's M1.5 line found local 16 kHz audio framing, completed-chunk Nara ASR, CameraX preview + one-shot still capture and bounded live-session policy helpers. It did not find a continuous CameraX ImageAnalysis pipeline, streaming partial ASR, a persistent live capture foreground service, or end-to-end timestamp-aligned audiovisual inference. See [REALTIME_MULTIMODAL_ARCHITECTURE.md](REALTIME_MULTIMODAL_ARCHITECTURE.md) and [issue #28](https://github.com/Bochishido/nexus-skydive-project/issues/28).

The design uses CameraX ImageAnalysis with latest-frame backpressure, short timestamped audio, partial ASR/VAD, a monotonic synchronized media timeline, bounded buffers, a single safe model scheduler, explicit visible foreground sessions, task lifecycle separation and no silent capture recovery. Exact Android runtime + model + ARM64 device support must be verified before claims. Do not force every frame through the LLM; adapt sampling/resolution to memory, thermal, latency and battery.

## Workflow safety hardening

- The checksum-verified NEXUS Core import workflow is now manual-only, requires an explicit confirmation string, verifies the pinned archive, and prepares an isolated branch/PR rather than pushing replacement Core source to `main`.
- The one-time Project Singularity migration is manual-only and refuses to replay after the canonical migration record exists.
- The Git-history snapshot workflow is manual-only, requires an explicit confirmation string, and prepares a review branch/PR rather than pushing a backup commit directly to `main`.

## Change safety

No merge, release, deletion, destructive migration, production deployment, account-setting change, or paid service is part of this engineering-system setup.
