# Changelog

## 0.1.0-alpha.12 — 2026-12-16

### Added

- Recovered the exact NEXUS Core 0.33.2 qualification ZIP into the local workspace through a checksum-gated GitHub Actions artifact transfer; original archive size 3,493,622 bytes and SHA-256 `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`.
- Reproduced the pristine Core 642-test baseline, then integrated Skydive through Core's actual controlled-tool registry, task bootstrap/cancellation Worker routes, `NexusControlPlane`, HMAC-signed durable task state, approval consumption, idempotency, audit/event-chain and checkpoint commit paths.
- Added task-bound authorization checks: signed task scope and signature, session-open proof, fresh observation sequence, target-ID binding, exact browser origin/app allowlists, action budgets and revalidation at proposal, approval, dispatch start and commit.
- Added adversarial Core integration tests for HMAC scope tampering, stale approval TOCTOU, origin/surface/budget restrictions, authenticated task creation/cancel, and one live X11 end-to-end action through Core approval and checkpoint commit.
- Added Linux unprivileged user/network-namespace isolation with loopback-only network visibility, a CONNECT-only local bridge, a private mode-0600 host proxy Unix socket, and a per-session Playwright Chromium launcher factory.
- Added kernel-level egress regression tests for direct IPv4/IPv6 TCP, UDP/DNS, approved proxy tunnelling, denied origins, disallowed proxy methods, namespace inode proof and process lifecycle cleanup.

### Verification

- Post-integration Core: 360/360 root Worker JavaScript tests, 160/160 Agent Workflow tests, 79/79 native-model tests and 46/46 native-v0.19 tests. Original 642-test baseline remains intact; three new tests were added (645 total after integration).
- Skydive: 115/115 normal, 115/115 strict, 32/32 durable, 4/4 live X11, 1/1 durable X11, 5/5 Core integration and 2/2 network-namespace egress tests.
- Final clean-worktree package dry run: 49 files, 547.8 kB unpacked. Added per-file test process isolation to normal, strict and Core-integration test commands; all suites pass in aggregate.

### Limitations

- M1 remains unearned until a private canonical GitHub repository and durable source history are established. The existing public repository is an archive holder and was not used to publish source.
- Browser functional E2E against Playwright 1.66.0 remains blocked by missing dependency and the managed Chromium `URLBlocklist: ["*"]` policy. No managed policy was bypassed.
- Android APK, physical device, multimodal, independent penetration test, private repo/CI, production signing/deployment/rollback remain incomplete.

## 0.1.0-alpha.11 — 2026-12-16

- Added an opt-in remote RPC server mode. Non-loopback binding now requires explicit `allowRemote: true` and a matching TLS certificate/key pair; remote plaintext binding remains rejected. HTTPS servers enforce TLS 1.3. Existing loopback HTTP behavior remains the default.
- Added an HTTPS RPC client using Node's TLS stack with normal CA trust and hostname/IP SAN validation plus an exact leaf-certificate SHA-256 pin. Redirects are not followed, response sizes are bounded, and abort/timeout behavior is preserved.
- Added `DeviceIdentityVault`: versioned scrypt-derived AES-256-GCM encryption for Ed25519 device identities; minimum passphrase length, strict POSIX 0700/0600 permissions, owner/type/link checks, no-symlink open, atomic exclusive create, authenticated decryption and tamper detection. It refuses overwriting an existing device identity.
- Added `DeviceRpcClient.fromIdentityVault()` so a paired identity can be restored after process restart without storing plaintext private-key material in the vault. The vault is not an OS/hardware keystore and does not satisfy Android Keystore acceptance.
- Added 7 real tests covering separate-process vault restoration, wrong-passphrase/tamper rejection, permissions/symlink/overwrite refusal, TLS 1.3 pairing and session RPC, certificate pin mismatch and fail-closed non-loopback server configuration.
- Added 111-test normal/strict suites; separated the four live Linux X11 process/display tests and the durable-coordinator desktop acceptance into dedicated commands after a combined clean-extraction run stalled during X11 teardown. No weighted milestone points were added: M7 still requires an actual AccessibilityService/APK and emulator plus physical HONOR acceptance. M11 still requires a private canonical repository/CI, independent security review and release/rollback acceptance.

## 0.1.0-alpha.10 — 2026-12-15

- Added a crash-safe SQLite/WAL execution store with versioned schema, strict single-writer process lock, mode-0600 database, bounded checkpoint JSON, compare-and-swap checkpoint sequencing, SHA-256 integrity checks, retention, and fallback to the newest intact checkpoint.
- Added persistent idempotency transitions (`reserved`, `dispatch_started`, `completed`, `failed`, `recovery_required`, `cancelled_before_dispatch`). Process restart reconciles uncertain dispatches without automatic retry; actual child processes killed with `SIGKILL` prove transaction rollback and recovery.
- Added one-time device pairing and loopback-only HTTP RPC authenticated with Ed25519 signatures, timestamp windows, persistent nonce replay protection, ownership checks, revocation, request-size bounds, timeouts and cancellation. Remote binding/TLS are intentionally not enabled.
- Added `DurableComputerUseCoordinator`, which commits the dispatch barrier before driver invocation and completion only after a fresh post-action observation. It records screenshot metadata but never stores screenshot bytes.
- Added a Linux X11 desktop driver for dedicated authenticated X servers: allowlisted WM_CLASS discovery, XID/class revalidation, bounded PNG screenshots, restricted click/key/scroll/Back, user takeover/abort and fail-closed display permission checks. Arbitrary text injection is disabled.
- Routed screenshot capture through the shared gateway: active consent/session and foreground scope are checked before and after capture; dimensions, PNG signature and 32 MiB limit are validated; concurrent capture/action is blocked; each session is limited to 20 screenshots; only non-sensitive metadata is audited.
- Added live Xvfb/Openbox/Tk integration, screenshot gateway tests and an end-to-end durable X11 action/checkpoint-reopen test. Desktop actions are single-use approval-gated.
- Latest verification: 108/108 default tests pass in normal mode and 108/108 in strict mode; 25/25 durable tests, 4/4 Linux X11 tests and the separate 1/1 live X11 durable-coordinator integration pass. `npm pack --dry-run` includes 35 files. See `QA_REPORT.md` for run separation and environment limits.
- Verified milestones M8 (Linux/X11 desktop) and M9 (durable transport/state) are now 6/6 and 8/8. Combined completion moves from 18/100 to 32/100; no score is awarded for Core integration, browser E2E, OS network isolation, Android or multimodal work.

# Changelog

## 0.1.0-alpha.8 — 2026-12-15

- Added dual-stack DNS validation in the origin egress proxy: A and AAAA answers are both queried, all returned addresses are family-checked and validated, and mixed public/non-public address sets fail closed.
- Added IPv6 address parsing and a conservative globally-reachable predicate based on the IANA IPv6 Special-Purpose Address Registry (last updated 2025-10-09). IPv4-mapped, transition, documentation, local, link-local, multicast, reserved and default non-global IANA special-purpose ranges are rejected.
- The proxy now pins one validated IPv6 or IPv4 address for the upstream connection; no second DNS lookup occurs during connect. Each CONNECT gets a dedicated resolver, a bounded DNS deadline (4 seconds by default), sibling-family cancellation when either A/AAAA lookup fails, and cancellation on client end/close or session teardown; DNS timeout returns 504.
- Added IPv6 range, IANA exception, AAAA-only, malformed-family, mixed-family, IPv6-literal rejection, DNS timeout/cancellation, sibling-resolver cancellation and real loopback-tunnel regression tests. The suite is now 77 tests (22 proxy regression tests).
- Reverified the real Chromium 144 binary using the available Node Playwright 1.57.0-beta runtime with an in-memory page. This is only a browser-runtime smoke check; adapter E2E remains blocked by the managed URLBlocklist policy and the required Playwright 1.66.0 package is not installed.

## 0.1.0-alpha.7 — 2026-12-15


- Added boundary regression coverage for the current IANA IPv4 special-purpose ranges, including conservative handling of the entire `192.0.0.0/24` block and globally reachable special-purpose ranges outside that block.
- Re-ran normal and strict suites: 69/69 passed in both modes.
- Updated browser-environment evidence: Chromium 144 can launch, but the managed `URLBlocklist: ["*"]` policy blocks navigation; OS network namespaces are unavailable in this container. No live driver E2E or OS egress-isolation claim is made.
- Added a weighted completion register and durable project continuation checkpoint; no source was pushed to a public or unrelated repository.

## 0.1.0-alpha.6

- Closed an approval race: session state, observation freshness, action target/scope and current NEXUS policy are rechecked after external approval authentication and before ticket creation.
- Bounded external approval authentication to a configurable 15-second default; an `AbortSignal` is delivered to the verifier, and cancellation or timeout cannot issue a ticket.
- Tightened proxy authentication to require exactly one canonical `Basic` header; malformed Base64, missing scheme and duplicate authorization headers fail with 407.
- Fixed proxy teardown during pending DNS: client CONNECT sockets are tracked before awaiting DNS, and close now interrupts in-flight resolution sockets.
- Corrected IPv4 classification so the proxy does not reject the entire 192.0.0.0/16 block; special-purpose/documentation ranges remain blocked, while globally reachable 192.x allocations are no longer rejected solely due to their first two octets.
- Added regression coverage for cancelled/stale approvals, policy changes during approval, hung approval verifiers, duplicate/malformed proxy credentials and IPv4 range boundaries.
- Expanded the deterministic suite to 68 tests; normal and strict-prototype runs pass.
- Real Chromium and physical Android behavior remain unverified.

## 0.1.0-alpha.5

- Fixed upstream socket teardown: a connection error or pre-tunnel close now returns a single 502 response instead of leaving the browser's CONNECT request hanging.
- Added a regression for upstream connection failure and confirmed the 407 response includes a Basic proxy-authentication challenge.
- Added a source-pinned Android reference audit for OpenPhoneUse at commit `c0a2072922adab16e24323a1fd0fb759bee9392a`.
- Corrected the Android capture direction: use `AccessibilityService.takeScreenshot()` (API 30+) as the first capture path when enabled and supported; do not require MediaProjection by default.
- Defined the thin Android bridge contract and the physical HONOR Android 15 test gates. No OpenPhoneUse source code was copied.
- Expanded the deterministic suite to 61 tests; normal and strict runs both pass.
- Real Chromium and physical Android behavior remain unverified.

## 0.1.0-alpha.4

- Added a per-session authenticated CONNECT egress proxy; no general HTTP forwarding is allowed.
- Enforced exact HTTPS-origin policy at each CONNECT, including redirect follow-up connections.
- Added proxy-side IPv4 DNS resolution, connection to the resolved IP, and rejection of private/reserved/mixed DNS answers to reduce DNS-rebinding and SSRF exposure.
- Configured Playwright browser contexts to use the session proxy and remove the implicit loopback bypass.
- Required a fail-closed NEXUS runner callback to verify OS-level Chromium egress isolation before browser startup; the host must block direct TCP/DNS/UDP/WebRTC.
- Fixed target descriptor revalidation so form-action URLs are included consistently before click dispatch.
- Made proxy credentials and active tunnels session-scoped and cleared on teardown.
- Added 9 proxy socket/security tests; the combined suite now has 60 passing tests.
- Real Chromium/Playwright remains not verified in this container.

## 0.1.0-alpha.3

- Classified browser form-submit/reset controls as consequential even when their visible labels are innocuous.
- Classified Enter, Delete and Space keyboard activation as approval-gated because the focused target is not independently bound to the action.
- Revalidated form action URLs against the exact allowed-origin set immediately before click dispatch.
- Added regression tests for harmless-label form submissions, off-origin form actions and WebSocket closure.
- Expanded the deterministic regression suite to 50 tests; all pass under normal Node test execution and `--disable-proto=throw`.

## 0.1.0-alpha.2

- Added a dependency-injected Playwright browser driver for isolated non-persistent contexts.
- Added exact-origin request routing, service-worker/download restrictions and fail-closed WebSocket routing.
- Added bounded visible-target observation and pre-action identity revalidation.
- Added user-only handling for detected password, one-time-code and payment credential fields.
- Added explicit NEXUS consent-verifier and approval-actor authorization callbacks; both default to deny.
- Tightened per-action field schemas and added session-expiry teardown.
- Expanded deterministic regression suite to 46 tests across the shared gateway and Playwright driver contract.
- No real browser, model provider, Android device or desktop OS driver was exercised.

## 0.1.0-alpha.1

- Initial isolated computer-use gateway prototype.
- Added surface session contracts, consent/scope checks, bounded action schemas, observation freshness checks, target binding, approval tickets, idempotency, cancellation, takeover and recovery-required outcomes.
- Added deterministic fake-driver regression tests.
