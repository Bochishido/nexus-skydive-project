# Repository Layout and Maintenance

**Current product:** private, personal-use Android assistant for the HONOR X50 / ALI-AN00.  
**Current source of truth:** the native app lives in `android/`; `core/` is the separately versioned NEXUS Core component; `skydive/` is the retained Node.js Alpha.12 computer-use package, not the Android application.

## Repository map

| Path | Responsibility | Keep / change guidance |
|---|---|---|
| `android/` | Native Kotlin/Jetpack Compose app, Android services, device policy, local memory and app tests | Current Android product implementation. Follow `android/AGENTS.md`; preserve package identity, signing/data boundaries and approval rules. |
| `core/` | NEXUS Core 0.33.2 Phase 6.2 candidate, Worker/control-plane source, native-model research, integration package and its operator docs | Separately versioned component. Preserve upstream provenance and Core-owned policy. Do not assume similarly named files are duplicates. |
| `skydive/` | Node.js Alpha.12 computer-use gateway, Core bridge, durable RPC and historical desktop/browser adapters | Legacy package retained for source continuity and CI regression coverage. It is not the Android app. Do not delete it without changing and validating its tests/workflows deliberately. |
| `docs/` | Product requirements, architecture decisions, implementation notes, acceptance/status records and current VAI/Karen work | Use `docs/README.md` as the navigation index. Keep dated evidence tied to a source SHA. |
| `qa/` | QA reports, test logs, emulator evidence and historical acceptance records | Evidence archive. Never replace a previous run's evidence with a newer run. A timeout is inconclusive, not a pass. |
| `provenance/` | Original upstream archives, source registers and checksum sidecars | Immutable source-provenance material. Preserve files and verify checksums before moving or replacing them. |
| `release/` | Versioned source packages, manifests, checksums and a Git history bundle | Historical release/backup material. Do not remove because a newer development branch exists. |
| `scripts/ci/` | Android emulator and CI report/helper scripts | Part of the verification pipeline. Changes require matching workflow/test validation. |
| `.github/workflows/` | Android, Node/Core, security and repository-guardrail workflows | Keep actions pinned and preserve least-privilege permissions. |
| Root `AGENTS.md` | Repository-wide agent/contributor operating rules | Read before any code, branch or evidence change. |
| Root `NEXUS_START_HERE.md` | Detailed chronological continuation handoff | Use for continuity; use the shorter README and docs index for navigation. |
| Root `package.json` | Umbrella commands for Node/Core checks | Its scripts do not replace the Android Gradle workflow or physical HONOR qualification. |

## Important generated and archived files

Some apparently duplicated files are deliberate build outputs:

- `core/index.template.html` is the editable source used by `core/scripts/build-index.mjs` to produce `core/index.html`.
- `core/pwa-site/` is rebuilt by `core/scripts/build-pwa-site.mjs` as a static upload directory. It copies the app shell, manifest, service worker, icons, assets and selected downloads. The directory is a deployable package, not an accidental duplicate.
- `core/worker/dashboard-worker.js` is generated from the source modules under `core/src/` and `core/worker/index.js` by `core/scripts/build-dashboard-worker.mjs`.
- `provenance/upstream/` retains the original Core qualification archive and digest sidecar. `release/0.1.0-alpha.12/history/` retains the repository Git bundle and its verification instructions.
- `qa/evidence/` and the dated QA records preserve test evidence. They are not disposable build caches.

Repeated filenames such as `README.md`, `QA_REPORT.md`, `index.html` or `package.json` are not proof of duplication. Compare their role, content, import references, build scripts and workflow usage before considering a removal.

## Current branch and pull-request discipline

The default `main` branch is the historical archive-migration baseline; the current Android implementation has not been merged there. PR #57 is an open draft on `audit/engineering-companion-2026-12-28`, based on the live camera/local-model inspection branch. Several 2027-01-02 draft workstreams are stacked on PR #57 or on one another. Always check the live PR base/head SHA and exact-head CI before selecting a base or editing a branch.

Repository cleanup should use a separate branch. Do not delete remote branches, rewrite stacked PR bases, merge drafts, change release identity or modify device state as part of a documentation cleanup.

## Change discipline

1. Preserve Core source version, import provenance, checksums, package identity and release history.
2. Keep Android as the device-permission, approval, emergency-stop and local-execution authority. Model/provider output is untrusted proposal data.
3. Preserve one-shot approvals, target/argument binding, stale-observation rejection, cancellation and no automatic replay of uncertain side effects.
4. Keep raw media, transcripts, credentials, private app data and production signing material out of Git and public QA reports.
5. Retain QA logs and reports by run/source SHA; do not overwrite history.
6. Before deleting or moving a file, inspect imports, scripts, manifests, CI workflows, documentation links, release/provenance references and active PR diffs.
7. Distinguish emulator results from physical HONOR X50 results. Do not claim handset compatibility from emulator success.
8. Prefer small, reviewable commits and a separate draft PR. Never merge or release without explicit approval.

## Local verification

From the repository root:

```bash
# Android build, JVM tests and lint
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon

# Node/Core umbrella suites
npm run check:all-node

# Core's broader JavaScript + native-model checks (Python/model dependencies required)
npm --prefix core run check:full
```

Use the Android GitHub Actions workflow for ARM64 APK verification and Android 15 emulator instrumentation. Physical HONOR testing is a separate, owner-run acceptance gate. See the [Android-only acceptance register](ANDROID_ONLY_ACCEPTANCE_REGISTER.md) and [engineering evidence ledger](ENGINEERING_EVIDENCE_LEDGER.md) before interpreting results.
