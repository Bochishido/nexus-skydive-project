# NEXUS Skydive alpha.12 — Release manifest

**Package:** `0.1.0-alpha.12`  
**Release class:** private source prototype snapshot  
**Runtime:** Node.js >=22.13  
**Tested runtime:** Node.js 22.16.0  
**Scope:** Core 0.33.2-backed computer-use gateway, OS-isolated per-session browser egress, Linux X11, durable SQLite runner state, authenticated device RPC, TLS 1.3 option and encrypted device identity vault.

## Acceptance evidence

- Original Core 0.33.2 archive recovered locally: 3,493,622 bytes; SHA-256 `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`; extracted version confirmed.
- Pristine Core baseline: 642/642; post-integration Core suites: 645/645 (root Worker 360, Agent Workflow 160, native model 79, native-v0.19 46).
- Core–Skydive integration: 5/5 including four adversarial Worker/control-plane cases and one live X11 action with Core approval/checkpoint commit.
- Skydive: normal 115/115; strict 115/115; durable 32/32; X11 4/4; durable X11 1/1; namespace egress 2/2; package dry run 49 files / 547.8 kB unpacked (final clean-worktree run).
- M5 network isolation uses an unprivileged per-session user/network namespace, loopback-only CONNECT bridge, protected UDS and exact-origin host proxy. Adversarial process tests reject IPv4/IPv6 TCP, UDP/DNS, unapproved origins and non-CONNECT methods.
- The network tests use test-only DNS/connect adapters and a loopback upstream; they do not contact public destinations. No real Chromium 1.66.0 navigation is claimed.

## Weighted completion

**54/100 verified.** Existing milestone weights and criteria are unchanged. M2 (14) and M5 (8) are now verified, in addition to M3 (12), M4 (6), M8 (6) and M9 (8). M1 is still unearned pending private canonical GitHub repository/history. M6, M7, M10 and M11 are incomplete. See `docs/COMPLETION_REGISTER.md` and `QA_REPORT.md`.

## Security and deployment status

This is not a production release. Core source history/private canonical repo, Playwright 1.66.0 browser E2E, Android AccessibilityService/APK and physical-device acceptance, multimodal processing, hardware-backed key custody, independent security review, production signing/deployment and rollback remain release gates. Do not connect it to real accounts or consequential live workflows.

The network-namespace launcher fails closed if unprivileged user/network namespaces are unavailable. It is Linux-specific and not evidence for macOS, Windows, Wayland, Android or remote/container orchestration beyond the tested runtime. Managed Chromium `URLBlocklist: ["*"]` was not bypassed.

## Source integrity and repository status

Core's original ZIP digest and source provenance are recorded in `QA_REPORT.md`. A temporary branch/workflow was used solely to transfer the checksum-verified archive through a GitHub Actions artifact; no Core or Skydive source was published to the public archive-holder repository. The local worktrees are not yet committed to a private canonical GitHub repository. The connected GitHub actions do not expose repository creation, and the unrelated private `karen-source` repository was not modified.
