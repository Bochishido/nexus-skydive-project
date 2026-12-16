# Recovery and backup register — 2026-12-16

This file records the current, verified NEXUS Skydive project checkpoint and its transfer limitations. It deliberately distinguishes local backup artifacts from files confirmed on remote storage.

## Canonical project

- Public repository: https://github.com/Bochishido/nexus-skydive-project
- Primary project: **NEXUS Skydive Project**.
- Integrated component: **NEXUS Core**, recovered from the Project Singularity archive source.
- Legacy archive repository: https://github.com/Bochishido/NEXUS-project-singularity- (retain as read-only historical provenance; canonical development belongs here).

## Alpha.12 verified local artifacts

The following files were generated and SHA-256 verified in the active workspace. The standalone Skydive source ZIP has been uploaded to Dropbox; the full backup and remaining delivery/history files are still local:

| Artifact | Bytes | SHA-256 |
| --- | ---: | --- |
| Complete backup ZIP (2026-12-16) | 65,269,557 | `3e35829f4761fd913673e42dc62d0c39b452e32e49936c156a375be5378f6ad3` |
| Full project source ZIP | 7,668,531 | `a188fb835f4af27b7077893fc056b017eaf7e832ad8470e18c0c951e4a56fa85` |
| Reconstructed project Git history bundle | 7,058,175 | `7d72be14c69817df6ee3955e792f8eab8339a6f5e1c3259332a58fbe81b26b77` |
| npm package tarball | 142,562 | `25480c9a4fd42efcdbf86e8e54cfcc38fee799e76027e1b962e7cf1bb4efc7e4` |
| Standalone Skydive alpha.12 source ZIP | 179,205 | `2bdcb8213d175f41ef39e6adbf4e8e015c14d5d9cb4b01b9bfa1d1acafb68d50` |
| Standalone Skydive alpha.12 source tar.xz | 114,336 | `5ead1be29336b9a5cecc21ff8fe38a16b4e850e9b39691621230e1df9fcf2161` |

The complete backup ZIP passed `unzip -t`. It contains 614 entries: 351 current source/project files; delivery artifacts and history; 139 distinct materialized Library records; and 34 separately preserved records whose Library paths had colliding filenames.

## Engineering evidence in alpha.12

- Skydive normal suite: 115/115 passed.
- Skydive strict suite: 115/115 passed.
- Durable state/RPC suite: 32/32 passed.
- Live X11 suite: 4/4 passed.
- Durable X11 suite: 1/1 passed.
- Core–Skydive local integration: 5/5 passed.
- Linux network namespace tests: 2/2 passed.
- Core post-integration component suites: 645/645 passed.
- Weighted milestone completion: 54/100.

This is an alpha checkpoint, not production approval. Browser navigation E2E, Android APK/AccessibilityService and physical-device acceptance, multimodal pipeline, independent security review, deployment and production release are incomplete. Some repeated clean-extraction test runs stalled without assertion failures and remain inconclusive.

## Verified remote state after final check (2026-12-16)

- Repository visibility: public; default branch: `main`.
- The recovery register and Node CI trigger filter are maintained on the canonical `main` branch.
- `core/` is present (279 tracked paths under the Core tree).
- `skydive/` contains 12 documentation paths only. The runtime package, source, scripts and tests are still absent from remote `main`.
- Latest completed CI run: [Node CI #49723152936](https://github.com/Bochishido/nexus-skydive-project/actions/runs/49723152936) — failed because npm could not open `skydive/package.json`; subsequent suite steps were skipped. The workflow now ignores documentation, provenance, QA-report and release-document-only changes. Source, test, manifest and workflow changes still trigger CI. No remote CI pass is claimed.
- The incomplete staging data was discarded and the temporary transfer branch was reset to the `main` checkpoint. No source-import workflow is currently active.
- The alpha.12 runtime source remains absent from GitHub `main`; its complete binary archive is stored in Dropbox. Complete source synchronization remains open.

## Verified Dropbox state after upload

- Folder: `/NEXUS Project Transfers`.
- Standalone Skydive alpha.12 source ZIP: `/NEXUS Project Transfers/NEXUS_SKYDIVE_ALPHA12_SOURCE_TRANSFER.zip`, 179,205 bytes, Dropbox file ID `id:kwxb-aAMmXoAAAAAAAAACA`. Metadata confirms the saved file.
- Paper register: [NEXUS Skydive Project — Backup and Continuation Register](https://www.dropbox.com/scl/fi/90xpxku15ouuysby7ymag/NEXUS-Skydive-Project-Backup-and-Continuation-Register-2026-12-16.paper?rlkey=asawlwcn5x6cqyip5nqgdp423&dl=0).
- The complete backup ZIP, full project ZIP, Git history bundle, npm tarball and recovered Library archive have **not** been uploaded to Dropbox. They remain available as local delivery artifacts.

## Restore layout

The complete backup contains:

- `current-project/core/`: integrated Core source.
- `current-project/skydive/`: alpha.12 runtime, tests, scripts and docs.
- `current-project/qa/evidence/`: test evidence.
- `current-project/provenance/`: upstream archive and checksums.
- `delivery-artifacts/`: source ZIP, Git history bundle, npm tarball and release manifest.
- `library-history/`: earlier Library assets, prior Skydive releases and Core historical bundles.
- `library-duplicate-preservation/`: duplicate-name Library records preserved by original-location-specific names.

Verify the complete backup with `sha256sum` and `unzip -t` before restore. Restore the source tree from `current-project/` and the local commit history from `delivery-artifacts/NEXUS_SKYDIVE_PROJECT_HISTORY.bundle`. This bundle is the reconstructed monorepo history; it does not claim restoration of the original upstream Project Singularity commit graph.
