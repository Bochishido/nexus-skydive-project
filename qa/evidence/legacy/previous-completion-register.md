# NEXUS Core + Skydive — Evidence-Based Completion Register

**Register version:** 0.1 (provisional scope baseline)  
**Checkpoint:** 2026-12-16, Asia/Yangon  
**Skydive package:** 0.1.0-alpha.11  
**Core candidate referenced by prior handoff:** 0.33.2 Phase 6.2 qualification candidate (remote ZIP located and checksum verified; local extraction/tests pending)

## Scoring rules

This register defines 100 weighted points across the combined NEXUS Core + Skydive deliverable. Points are earned only when the stated acceptance criteria are implemented and independently verified at the relevant level. Unit tests do not earn browser, device, production, or integration points. A partially implemented adapter receives no acceptance points until its milestone exit conditions pass; its status is still recorded for planning. Critical security, data integrity, Core integration, and release gates are hard gates even if a future weighted score reaches 95.

The weights are fixed for this register revision. They may be revised only through an explicit, documented scope change—not to improve the score. Once the exact Core 0.33.2 archive is materialized, extracted and its 642-test baseline reproduced, its architecture and existing feature inventory may justify a versioned scope revision. Until then, this score is provisional and does not imply that all Core features are represented.

## Weighted milestones

| ID | Weight | Milestone / acceptance criteria | Current status | Earned |
|---|---:|---|---|---:|
| M1 | 14 | Recover exact Core 0.33.2 source; verify recorded SHA-256; reproduce its 642-test baseline; establish immutable source and history in a private canonical repository. | **Partially recovered / acceptance gate incomplete** — public GitHub ZIP located; the full returned byte payload is 3,493,622 bytes and independently matches the recorded SHA-256. It is not locally materialized/extracted, the 642-test baseline is not reproduced, and no private canonical repository/history exists. M1 earns 0 until every criterion passes. | 0 |
| M2 | 14 | Integrate Skydive into the actual Core tool registry, policy, approval, task, audit, idempotency and durable checkpoint paths; preserve baseline tests; pass Core+Skydive integration and adversarial suites. | **Blocked** — Core archive hash is verified remotely but its tree is not locally extracted; actual tool registry/policy/approval/task/audit/checkpoint integration and adversarial suites remain unrun. Isolated callbacks are not Core integration. | 0 |
| M3 | 12 | Shared computer-use gateway: strict action schemas; scoped consent; fail-closed policy/approval callbacks; observation freshness and target binding; consequence approval; approval timeout/cancel revalidation; secret-entry refusal; per-session budgets/idempotency; cancellation/takeover; uncertain dispatch recovery state. | **Verified at isolated component-test level** — 44 gateway unit tests and 13 browser-driver contract tests pass; no Core integration claimed. | 12 |
| M4 | 6 | Authenticated CONNECT proxy: one canonical auth header; exact-origin allowlist; public IPv4/IPv6 validation using A+AAAA records; pinned-family IP connect; reject unsafe/mixed DNS; no HTTP forward mode; lifecycle cleanup; adversarial local TCP tests. | **Verified at local socket/protocol-test level** — 22 proxy tests include IPv4 and IPv6 tunnel paths, bounded DNS timeout, sibling-family cancellation, and client-disconnect cancellation using real loopback sockets and deterministic test-only DNS/upstreams; no public destination is contacted. | 6 |
| M5 | 8 | OS/container enforcement that prevents browser direct TCP, DNS, UDP/WebRTC and permits only the controlled proxy; prove denial with adversarial network tests. | **Not implemented / environment blocked** — no namespace/firewall capabilities in current container; callback alone is not enforcement. | 0 |
| M6 | 10 | Real browser driver acceptance using the declared Playwright 1.66.0 and Chromium: isolated context, origin/redirect policy, target capture/revalidation, safe fixture navigation and actions, prompt-injection tests, stop/takeover and browser restart/recovery. | **Implemented, not fully verified** — deterministic adapter tests pass. Chromium 144 was launched and an in-memory DOM interaction passed using the environment-bundled Node Playwright 1.57.0-beta runtime. The adapter was not run end-to-end: managed `URLBlocklist: ["*"]` prevents URL navigation, the required Playwright 1.66.0 package is absent, and no OS egress fence was verified. | 0 |
| M7 | 14 | Android service and app bridge: user-enabled AccessibilityService, bounded tree/screenshot/gestures, authenticated device pairing/RPC, explicit Stop/Take Over, safe lifecycle; build a reproducible APK and pass emulator plus physical HONOR ALI-AN00 Android 15 acceptance. | **Blocked / not implemented** — host has no Android SDK, Gradle, adb or android.jar; no Skydive AccessibilityService/APK or physical-device test. ApkRunner is an APK runner, not a source compiler. | 0 |
| M8 | 6 | Desktop adapter for the explicitly selected OS, with safe observation/action surface, interruption and end-to-end acceptance on that OS. | **Verified for Linux/X11 dedicated virtual-display path** — allowlisted WM_CLASS discovery, bounded screenshot capture through the shared gateway, exact-action approval, click/key/scroll controls, fail-closed display grant, cancellation, live Xvfb/Openbox/Tk dispatch and durable-coordinator integration pass. No physical workstation, Wayland, macOS or Windows claim. | 6 |
| M9 | 8 | Durable transport/state: authenticated RPC, device/session pairing, persistent idempotency/checkpoints, process-death reconciliation, crash injection and rollback/recovery proof. | **Verified at Skydive-local level** — Ed25519-authenticated loopback RPC/pairing, persistent nonce replay protection, SQLite checkpoints/idempotency, real process restart, SIGKILL rollback/reconciliation tests and gateway dispatch integration pass. Not yet Core-backed; an encrypted passphrase-based identity vault and TLS 1.3 transport are now implemented/tested locally; Android Keystore and platform OS-keychain custody remain unimplemented. | 8 |
| M10 | 4 | Audio/video/voice: consented bounded capture, multimodal model adapter, streaming/interruption, privacy retention controls and measured resource budgets. | **Not implemented** — no screenshot-to-model or audio/video pipeline. | 0 |
| M11 | 4 | Release and quality system: reproducible pinned build, independently reviewable security audit, artifact provenance/checksums, private canonical repo with CI, complete documentation and release/rollback acceptance. | **Partially implemented, gate not passed** — package and local test evidence exist; no canonical private GitHub repo, independent penetration test or deployment pipeline. | 0 |

**Current earned completion: 32 / 100 = 32%.**

The 32 points represent isolated gateway logic (12), authenticated CONNECT proxy behavior (6), Linux/X11 desktop acceptance (6), and durable transport/state (8). This intentionally excludes unverified Chromium end-to-end behavior, operating-system network isolation, Core integration, Android, multimodal capabilities and production release/security gates. The figure is not a claim that only 32% of the separate NEXUS Core product exists; the Core 0.33.2 archive bytes are checksum-verified remotely, but its source tree and complete feature inventory have not been extracted and inspected locally, so its full scope cannot yet be scored.

## Hard release gates

The combined product cannot be called 95% complete or production-ready until all of the following pass: exact source recovery and provenance; no-regression Core baseline; real Core policy/approval/checkpoint integration; OS-level browser/network isolation; real browser adversarial E2E; authenticated device transport; Android and relevant desktop acceptance; crash-safe durable recovery; independent security review; verified release artifact, signer/identity compatibility and rollback. A high percentage cannot override a failed hard gate.

## Alpha.11 implementation notes (no score change)

- Added opt-in TLS 1.3 remote RPC support. Non-loopback binding requires explicit `allowRemote: true` and a TLS certificate/key pair; remote plaintext remains impossible. The client requires CA trust, SAN validation and an exact leaf-certificate SHA-256 pin. Tested using real loopback HTTPS sockets only; no second physical device or hostile network has been tested.
- Added encrypted device identity persistence using scrypt + AES-256-GCM with strict POSIX file/directory permissions and tamper/passphrase rejection. It is not an Android Keystore or hardware-backed provider.
- The completion register keeps all original weights, criteria and 32/100 earned points. These security foundations do not satisfy M7 device acceptance or M11 repository/CI/independent review/deployment gates.

## Evidence references in this package

- `QA_REPORT.md` — alpha.11 normal/strict/TLS/vault/desktop evidence, Core archive hash verification and environmental limitations.
- `docs/DURABLE_EXECUTION_PROTOCOL.md` — SQLite persistence, pairing, RPC, action-state/recovery protocol.
- `docs/LINUX_X11_DESKTOP_ADAPTER.md` — Linux X11 permissions, observation, screenshot and real local integration evidence.
- `THREAT_MODEL.md` — current prototype threat boundaries.
- `INTEGRATION_CONTRACT.md` — required NEXUS-host callbacks and adapter boundaries.
- `docs/IMPLEMENTATION_PLAN.md` — dependency-ordered platform roadmap and source-recovery blocker.
- `ANDROID_REFERENCE_AUDIT.md` — source-pinned Android API/architecture research, not an implementation report.

## Change control

Any milestone status change must cite a specific source commit or artifact hash, test command/run, test classification, result, and unresolved limitations. Mark a milestone `Verified` only when all of its acceptance criteria pass. Record failing or unrun tests explicitly; never infer success from a release filename or model-generated report.