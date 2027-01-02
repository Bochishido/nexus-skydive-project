# Repository Cleanup and Organization Audit — 2027-01-02

## Scope and source snapshot

- Repository: `Bochishido/nexus-skydive-project`
- Cleanup branch base: PR #57 head `e0a18f5487dd8744628c0642a4b126b29850aa7b`
- PR #57: open, draft, unmerged; base `feature/live-camera-local-model-inspection` at `854590a78b82b22641bf12e4f73a1b0b1c85e4d9`.
- Verified Android code/test checkpoint: `d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e`.
- The six commits from `d5b46c2` to `e0a18f5` change five documentation files and add the private-sideload distribution decision. The GitHub compare reports zero deletions in that range.
- The PR #57 head has successful Android, Node/Core, Security and repository-guardrail workflow runs (runs 53197972452, 53197972464, 53197972477 and 53197972481).
- Recursive tree inspection at the cleanup base returned 564 files and 150 directories. The active PR tree has no timestamped screenshots loose in the repository root.

This is a cleanup of the current PR #57 line only. It does not modify the default `main` branch, PR #57, other open pull requests, release artifacts or device state.

## What was checked

Reviewed the repository tree and root structure; repository/Android agent instructions; root, Android, Core and Skydive READMEs; repository-layout guide; VAI/Karen guide and current distribution decision; root and package manifests; ignore rules; Core generation scripts and relevant PWA tests; provenance/release descriptions; and current open PR metadata.

## Findings and decisions

| Finding | Evidence-based disposition |
|---|---|
| The repository-layout guide claimed that the native Android application did not exist. | Updated it to map the current `android/`, `core/`, `skydive/`, documentation, QA, release, provenance and CI areas. |
| The `skydive/README.md` banner also claimed Android was not implemented and used an obsolete relative scope link. | Corrected the banner. It now identifies this folder as the retained Node.js Alpha.12 gateway, links the actual Android app and explains why its package/tests remain. |
| The VAI guide still said the distribution decision was pending, the latest PR #57 emulator failure remained open and VAI-M1+ had not started. | Reconciled it with the 2027-01-02 private sideload decision and the current draft workstreams #64 and #67–#71. |
| The root README described an older PR #57 source head and omitted the current draft branches. | Updated its verified code checkpoint, documentation head, navigation and active-workstream summary. |
| Root ignore rules did not cover Android/Gradle local state. | Added ignores for Gradle caches, Android build directories, local SDK paths and native build output. Existing tracked evidence/artifacts are unaffected by ignore rules. |
| Several filenames and Core assets appear more than once. | Kept them. File-name repetition alone is not proof of redundancy; the Core build scripts deliberately generate and copy some of these files for standalone deployment. |
| Large archives/logs are present. | Kept them. The Core ZIP plus checksum is provenance, the Git bundle is a history backup, and QA logs/evidence preserve prior verification. |
| `skydive/` looks unrelated to the current Android product. | Kept it. The root Node CI still executes its tests, and it preserves the Alpha.12 gateway/Core bridge. It is clearly labelled as a legacy package, not the Android application. |
| The default `main` tree contains timestamped screenshots at the repository root, while the active PR #57 tree does not. | No action on `main`. Its status as a historical archive-migration baseline means the old baseline should not be rewritten as part of this PR-scoped cleanup. |

## Changes in this cleanup

1. Add `docs/README.md` as a navigation index for product, architecture, status, module guides, QA, provenance and release material.
2. Correct `docs/REPOSITORY_LAYOUT.md` to describe the actual current monorepo and safe maintenance boundaries.
3. Correct the stale product/status statements in `README.md`, `skydive/README.md` and `docs/voice-access-intelligence/README.md`.
4. Add Android/Gradle local output patterns to the root `.gitignore`.
5. Preserve a dated explanation of what was inspected and why apparently redundant assets were retained.

## Deletion and movement decision

**No tracked files were deleted or moved.** The audit did not identify a file whose purpose, provenance, CI usage, import/build references and release/evidence role could all be ruled out. In particular, generated Core deployment files, upstream archives, release bundles, QA evidence and the legacy Skydive package are intentional. Removing these based only on size or repeated names would reduce reproducibility or break a supported build/test path.

No branch was deleted, no pull request was merged or retargeted, no production code or build logic was changed, and no Android device was accessed.

## Maintenance rule going forward

Before deleting or moving an item, establish its role from source references, package scripts, tests, workflows, documentation links, active PR diffs and provenance/checksum records. Prefer updating its navigation or labeling when the problem is discoverability rather than proven redundancy.
