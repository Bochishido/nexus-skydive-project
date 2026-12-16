# NEXUS Core 0.27.0 — Source provenance

- The user supplied `NEXUS_Core_0.23.0_One_Pack.zip` in this conversation after showing the downloaded folder on Android.
- The uploaded archive was inspected as the base for the 0.23.1 and 0.24.0 lines. Later releases extended that same recovered application source and retained its native-model and Worker components.
- Core 0.27.0 is built from the recovered application/source lineage carried through the Core 0.26.0 integration, plus the checked-in Project Vault, retrieval, Agent Runtime, local tool executor and Agent Run repository source in this working tree.
- The separate prior 0.16.x recovery bundle is not the base of this release. Missing intermediate source snapshots have not been fabricated or represented as exact commits.
- The current source archive includes the app template, source modules, build scripts, Worker source, tests, assets, icons, downloads, native-model research source and documentation needed to rebuild the generated app and Worker.

The source archive does not prove that every historical Core 0.17–0.22 feature or source commit was recovered exactly. The current release claims only the features present in the included files and covered by the current QA evidence.


## Core 0.33.2 Phase 10 recovery and integration

- The exact public GitHub archive `NEXUS_Core_0.33.2_Phase6.2_Qualification_Candidate.zip` was recovered through a temporary checksum-gated GitHub Actions artifact transfer. The original inner ZIP was extracted and verified at 3,493,622 bytes with SHA-256 `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`; Git blob SHA-1 `d4469c1a2f592cfbd56f6c5c66b9f29e2b2945f9`.
- The pristine source reports package version 0.33.2. Its original baseline reproduced as 642/642 across Core root, Agent Workflow, native model and native-v0.19 suites.
- Phase 10 added the Core computer-use registry and Worker/ControlPlane boundaries described in `PHASE10_CORE_SKYDIVE_INTEGRATION.md`. The four post-integration suites pass 645/645.
- The public GitHub repository is an archive holder with five tracked files and two commits, not a canonical private source-history repository. No private Core/Skydive source was pushed there. The original archive did not contain the full historical Core commit graph; any local Git history built for this handoff is labeled as reconstructed source snapshots and does not claim original commit recovery.