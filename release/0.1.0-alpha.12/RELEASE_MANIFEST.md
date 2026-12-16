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
- Skydive normal and strict: 115/115 each.
- Durable state/RPC: 32/32.
- Linux/X11: 4/4; durable X11 recovery: 1/1.
- Core–Skydive integration: 5/5.
- Network namespace/proxy bridge tests: 2/2.
- Weighted milestone score: 54/100.

## Limitations

Not production approved. Browser navigation E2E using Playwright 1.66.0, Android AccessibilityService/APK and physical-device acceptance, multimodal pipeline, private canonical GitHub remote and independent production security/release acceptance remain open. Some clean-extraction multi-file invocations stalled without test assertion failures; QA logs classify these as inconclusive and retain separate successful suites.