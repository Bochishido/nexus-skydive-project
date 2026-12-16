# NEXUS Skydive Project — 0.1.0-alpha.12

**Project identity:** NEXUS Skydive Project  
**npm package:** `nexus-skydive-project`  
**Core source:** NEXUS Core 0.33.2 Phase 6.2 qualification candidate  
**Release class:** local alpha / non-production

## Included components

- `core/` — recovered Core 0.33.2 source with explicitly documented Phase 10 integration additions.
- `skydive/` — Skydive computer-use gateway, network-isolation adapter, X11 driver, durable RPC/identity vault and Core integration client/bridge.
- `qa/` — test logs, reports, limitations and evidence classification.
- `provenance/upstream/` — original Core 0.33.2 and Skydive alpha.11 source archives with recorded SHA-256 sidecars.

## Acceptance summary

- Core pristine baseline: 642/642.
- Core post-integration suites: 645/645.
- Skydive normal and strict: 118/118 each (includes three project-layout/release-integrity assertions).
- Durable state/RPC: 32/32.
- Linux/X11: 4/4; durable X11 recovery: 1/1.
- Core–Skydive integration: 5/5.
- Network namespace/proxy bridge tests: 2/2.
- Canonical public GitHub history snapshot: stored and checksum-verified under `release/0.1.0-alpha.12/history/`.
- Weighted milestone score: 68/100.
- Canonical GitHub history snapshot: archived and checksum-manifested under `release/0.1.0-alpha.12/history/`.

## Limitations

Not production approved. Browser navigation E2E using Playwright 1.66.0, Android AccessibilityService/APK and physical-device acceptance, multimodal pipeline, independent production security review, signing, deployment and release acceptance remain open. The public canonical GitHub repository and CI are in place. Some clean-extraction multi-file invocations stalled without test assertion failures; QA logs classify these as inconclusive and retain separate successful suites.