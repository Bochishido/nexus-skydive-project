# Legacy NEXUS Project Singularity source register

**Disposition:** merged into the NEXUS Skydive Project monorepo; preserved as an upstream public archive repository for provenance.

- Legacy repository: https://github.com/Bochishido/NEXUS-project-singularity-
- Canonical project: https://github.com/Bochishido/nexus-skydive-project
- Primary product: NEXUS Skydive Project.
- Core component: `core/` in the canonical repository.
- Skydive runtime component: `skydive/` in the canonical repository.

## Legacy repository history

The legacy archive-holder repository had two commits at the time of migration:

| Commit | Message | Timestamp (UTC) |
|---|---|---|
| `d98bd1c7336986151b931df08d74c05572e68cd8` | Initial commit | 2026-12-15 02:58:24 |
| `6fb8be7a75002a9020bfabe33a43707f7d79454a` | Add files via upload | 2026-12-15 09:05:54 |

Those commits are preserved in the original upstream repository. They are not represented as the historical Core source commit graph.

## Original legacy repository files

| File | Size (bytes) | Git blob SHA-1 |
|---|---:|---|
| `NEXUS_Core_0.32.0_Phase5_Consolidated.zip` | 3,420,548 | `87912cc1cf56c4aa7b84192386cca995bcd352f0` |
| `NEXUS_Core_0.33.2_Phase6.2_Qualification_Candidate.zip` | 3,493,622 | `d4469c1a2f592cfbd56f6c5c66b9f29e2b2945f9` |
| `NEXUS_Core_GitHub_Handoff_2026-12-15_v2.zip` | 17,401,659 | `196a589af67ed4aa4655891a06c822cf21f1f502` |
| `NEXUS_SKYDIVE_COMPUTER_USE_IMPLEMENTATION_PLAN_0.34.0 (4).md` | 20,696 | `de4bc549e53ca15f9845df6ae2559d1320acaf74` |
| `README.md` | 33 | `04b710012145bd7b087c49f9b57afa739d95f574` |

The exact Core 0.33.2 ZIP was independently checked after local transfer: 3,493,622 bytes and SHA-256 `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`. Its source tree is included under `core/`; the immutable original ZIP and digest sidecar are under `provenance/upstream/`.

## Migration boundaries

1. NEXUS Skydive Project is the primary repository and project name.
2. Core is a component in this monorepo, not a competing top-level project.
3. Original Project Singularity archive references and commit history remain available from the legacy repository.
4. No missing commits or unavailable historical source have been fabricated.
5. Keep the legacy repository as a read-only provenance archive; make new development changes in NEXUS Skydive Project.
