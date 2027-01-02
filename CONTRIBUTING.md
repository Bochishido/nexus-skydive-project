# Contributing and GitHub Workflow

This repository uses stacked pull requests. The goal is to keep changes small, easy to review and covered by the checks relevant to the files being changed.

## Fast path

1. Read [AGENTS.md](AGENTS.md) and the [repository map](docs/REPOSITORY_LAYOUT.md).
2. Open a Bug report or Feature request issue when the work needs scope, acceptance criteria or a decision. For a small, obvious documentation fix, an issue is optional.
3. Inspect the current open PRs and choose the branch that already contains the required parent work. Do not assume `main` is the active Android integration base.
4. Create one focused branch and one PR. Open it as a draft while implementation or evidence is incomplete.
5. Let path-based CI choose the required checks. Fix failures on the same branch and wait for the latest head SHA's checks before requesting review.
6. Update the README, status register or evidence ledger only when the underlying verified state changes.

## Branch and base selection

The active implementation uses stacked PRs. A child PR must target the branch containing its actual prerequisite code, not whichever base is easiest to select in the GitHub UI.

- Check the PR's live `base.ref`, `base.sha`, `head.ref` and `head.sha` before making a branch.
- Target the direct parent PR branch when your change depends on that parent's unmerged source.
- Use the current integration/audit branch only for work that is intentionally independent of a more specific parent.
- `main` is the historical archive-migration baseline for the current work. Do not use it as the default feature base or retarget a stacked PR to it.
- Never rebase, force-push, retarget or delete a branch that another open PR uses as its base without an explicit decision.

Suggested branch prefixes:

| Prefix | Use |
|---|---|
| `feat/` | New application or Core capability |
| `fix/` | A focused bug fix |
| `android/` | Android-specific implementation or integration |
| `docs/` | Documentation, decisions and handoffs |
| `test/` | Tests, QA protocols and test infrastructure |
| `research/` | Source-backed investigation; no production behavior change |
| `chore/` | CI, repository maintenance and developer experience |

Prefer lowercase kebab-case names with a short scope. Include a date only when it distinguishes a short-lived research or audit branch.

## Pull-request shape

- One PR should have one primary outcome. Split independent work rather than combining unrelated Android, Core, docs and infrastructure changes.
- Keep the PR draft until source, review and required exact-head checks are ready.
- State what changed, what did not change, the direct parent/base branch and any known risk.
- Report tests with the exact source SHA and workflow run. Use `PASS`, `FAIL`, `BLOCKED`, `NOT RUN` or `N/A`; never convert a timeout or missing result into a pass.
- For Android, distinguish JVM/unit tests, Android 15 emulator evidence and physical HONOR X50 evidence. An emulator pass is not physical-device acceptance.
- Do not upload private phone screenshots, raw media, transcripts, secrets, signing material or personal data to this public repository.

## CI routing

Workflows are selected by changed paths, not by the PR's target branch. This is important because stacked PRs can target `audit/*` or another feature branch.

| Workflow | When it runs | What it checks |
|---|---|---|
| Android build and emulator | Android source, one of the three Android-specific CI helper scripts, or the listed Android acceptance/evidence documents change | Gradle unit tests, lint, ARM64 debug APK/manifest/signature checks and Android 15 emulator instrumentation |
| Node/Core CI | `core/**`, `skydive/**`, root Node package metadata or its workflow changes | Skydive, Core, Agent Workflow and Core–Skydive integration suites |
| Security Analysis | Android, Core, Skydive, CI scripts, package metadata, workflow or Gitleaks configuration changes | Change-scoped CodeQL for the affected language(s), plus dependency review and Gitleaks |
| Repository engineering guardrails | Every pull request | actionlint and zizmor on GitHub Actions workflows |
| Documentation links | Markdown, issue/PR templates or the link-checker workflow/script changes | Local relative Markdown links in changed Markdown files |

A documentation-only PR should not rebuild the Android APK or run every Node suite. A stacked Android PR should still receive Android and security checks even when its base is an audit branch.

## Keeping runs fast

- Push commits to the existing PR branch rather than opening duplicate PRs for follow-up fixes.
- New commits cancel older in-progress runs for the same PR where workflow concurrency is enabled.
- Do not add broad path triggers when a workflow only validates one module.
- Do not disable a failed required check to make a PR look green. Fix the trigger, environment or code, then rerun the exact head.
- Use manual workflow dispatch only for an intentional standalone validation; normal PR validation is automatic.

## Merge and branch-retention policy

The repository intentionally keeps automatic head-branch deletion disabled because child PRs can depend on parent branches that are not yet merged into the default branch. Auto-merge also remains disabled so the owner can review the full stack and exact-head evidence. Do not change either setting as a generic cleanup step.

Repository branch-protection details could not be independently read by the current GitHub connection. Do not assume that a green workflow is a required branch-protection check or that `main` is protected. Review branch/ruleset settings directly in GitHub before enabling required checks or changing merge policy.

## Useful commands

Run from the repository root:

```bash
# Android local verification
gradle -p android testDebugUnitTest lintDebug assembleDebug --no-daemon

# Node/Core suites
npm run check:all-node

# Broader Core checks, including native-model Python suites
npm --prefix core run check:full
```

See the [documentation guide](docs/README.md) for architecture, acceptance, QA, provenance and release records.
