# Threat Model — NEXUS Skydive Prototype (0.1.0-alpha.12)

## Protected assets

- User device, active application state and browser context.
- Browser accounts and authenticated state manually created inside the isolated context.
- Typed text, screenshots, frames and audio.
- NEXUS identity, task checkpoints, action journal, policy decisions and approval records.
- Provider credentials and local runner-pairing keys.

## Trust boundaries

1. Model output is untrusted; it proposes actions but never creates permission or consent.
2. Browser/app contents are untrusted observations. They cannot change user scope or policy.
3. NEXUS Core authentication, task scope, policy, approvals, idempotency and checkpoints are authoritative. Skydive does not create a second authorization system.
4. Drivers are privileged dispatch components and must recheck live context and target identity.
5. User approval is a separate control-plane event bound to one action fingerprint and observation sequence.
6. The Playwright context is isolated from the user's normal browser profile. The alpha.12 Linux launcher additionally places the entire browser process tree in a fresh user/network namespace; Playwright route interception alone is not the network boundary.
7. The Core 0.33.2 control plane now owns signed computer-use tasks, policy/approval, idempotency, audit and durable checkpoint commits. Skydive SQLite remains a local runner ledger for device/process recovery, not a replacement for Core state.
8. Linux X11 runs only against a dedicated authenticated display. Xauthority does not isolate clients that already share the same X server.

## Threats and controls

| Threat | Prototype control | Remaining production requirement |
|---|---|---|
| Forged consent object | `verifyConsent` callback defaults to deny | Connect to authenticated NEXUS consent event store and bind to user/device/session/scope |
| Fake approver ID / verifier stall | `authorizeApproval` callback defaults to deny; bounded 15-second default timeout, abort propagation, exact action binding and post-auth state/policy revalidation | Verify authenticated actor + exact approval event transactionally; use durable transactional authorization |
| Model invents risk level | No model-supplied risk field; shared policy calculates consequence | Retain NEXUS policy as final authority and test semantic policy on adversarial targets |
| Page prompt injection | Observed labels are treated as untrusted and excluded from policy inputs | Keep page content in a separate data channel; add adversarial prompt-injection test corpus and taint tracking |
| Wrong/stale target | Observation sequence, freshness window, target allowlist and driver revalidation | Test races against real DOM/OS changes, overlays, nested frames and shadow DOM |
| Unauthorized browser origin | Exact allowlist; Core rechecks signed task origin and surface scope; host CONNECT proxy validates origin and pins public DNS address | Real Playwright 1.66.0 E2E and redirect/resource corpus still required |
| WebSocket exfiltration | Requires Playwright `routeWebSocket`; prototype closes all sockets | Validate exact Playwright version and browser behavior with real network-monitoring tests |
| WebRTC/UDP egress | Per-session Linux user/network namespace has loopback only and no IPv4/IPv6 route; direct UDP, DNS and TCP are blocked by the kernel; only UDS-backed CONNECT bridge reaches the host allowlist proxy | Confirm on each supported host/kernel and in full Chromium 1.66.0 E2E before claiming cross-platform support |
| Browser file/download access | New non-persistent context, downloads disabled, no personal profile | OS sandbox, file chooser/download test corpus, explicit user-selected file broker only |
| Credentials typed by model | Shared gateway rejects detected password/OTP/payment credential fields | Expand field classifier, never treat it as perfect; keep credential entry user-only |
| Approval replay | Core single-use HMAC approval consumption at dispatch start; task scope and observation sequence rechecked at proposal, approval, start and commit | External production actor authentication and distributed/remote runner fencing remain to be deployed |
| Duplicate action | Gateway coalescing plus SQLite durable idempotency reservations/completions in the coordinator path; request-hash mismatch denied | Connect the durable ledger to Core task/action transactions and distributed runner locks |
| User takeover | AbortController and terminal session state | OS-level stop and driver acknowledgement; test hostile/in-flight drivers |
| Crash after dispatch | SQLite records `dispatch_started`; restart converts it to `recovery_required`; no automatic retry; reviewer must reconcile `executed`/`not_executed` | Reconcile against actual Core task state and driver/device evidence before retry |
| Secret/image leakage | Audit excludes typed values and screenshot payloads | Redaction tests on every persistence/export/log path; ephemeral media transport and retention controls |
| Concurrent action race | In-process per-session busy guard | Durable distributed/session lock and single-flight operation record |
| Session expiry | Abort signal + adapter teardown initiation | Confirm close acknowledgement, time-bound teardown and process supervisor |
| Resource exhaustion | Bounded target count, text, actions, session duration, audit count; CONNECT sockets are tracked before DNS awaits and closed on teardown | Model/frame/token/network/storage budgets; task and daily quotas; verify resolver-level timeout behavior in the production runner |

## Known limitations

- Target labels and a regex-style consequence heuristic do not reliably reveal every control's true effect. NEXUS policy and human approval remain mandatory.
- Gateway approval tickets and live UI/session state are still in memory and are lost on process restart. The durable coordinator persists action idempotency/checkpoints, but it does not restore a driver process or approval ticket.
- An `AbortSignal` cannot undo an OS action already dispatched.
- Real Playwright browser-driver E2E and Android UI behavior remain unverified. Linux X11 was tested using an authenticated Xvfb server and a real local Tk process, not a physical workstation. The required Playwright 1.66.0 package is absent.
- The proxy supports public IPv4 and IPv6 targets in this alpha; private/local and non-global special-purpose targets fail closed. Both A and AAAA answer sets are inspected to prevent family-based mixed-answer bypasses.
- The proxy test harness uses actual local TCP sockets but does not contact public Internet destinations or validate external DNS behavior.
- X11 screenshots can be captured ephemerally through the gateway; only metadata is audited/checkpointed. No screenshot-to-model adapter, video/audio/voice pipeline or multimodal model adapter exists.
- The Playwright driver is tested against a fake Browser API harness only; it is not yet verified end-to-end against Chromium, Firefox or WebKit.
- The durable SQLite checksum is a corruption detector, not a keyed MAC; an attacker who can rewrite the DB and digest can forge it. The device private key is held in memory by the caller, not Android Keystore/Keychain/DPAPI.
- Plain HTTP RPC is restricted to loopback. Alpha.11 supports explicit TLS 1.3 remote binding and a certificate-pinned HTTPS client; only a local socket TLS test is complete. Ed25519 remains the application-level device authentication/replay boundary.
- No independent penetration test has been performed. This package must remain prototype-only.


## Alpha.11 device transport and credential storage

- Plain HTTP is still loopback-only. A non-loopback RPC server requires an explicit `allowRemote: true` and a valid TLS key/certificate pair; the server enforces TLS 1.3. The HTTPS client requires a CA certificate, hostname/IP SAN validation and an exact leaf-certificate SHA-256 pin. Redirect following is disabled.
- TLS does not replace the Ed25519 device signature, one-time pairing code, replay nonce ledger or per-device ownership checks. Pairing codes must remain short-lived and be delivered out of band after owner authorization.
- The local identity vault encrypts Ed25519 key material with scrypt-derived AES-256-GCM and authenticates the format/version. POSIX directory/file permissions, ownership, symlink and hard-link checks are enforced. A user with control of the current account and passphrase can still access the identity; this does not provide hardware-backed custody or malware isolation.
- Remote TLS has only been tested over local HTTPS sockets. It is not a LAN/Internet deployment test. Firewall rules, certificate issuance/rotation, device platform storage, multi-host revocation and second-device lifecycle remain deployment gates.


## Alpha.12 Core authority and network isolation

- Core verifies HMAC-signed durable task scope and its digest before accepting any computer-use proposal. Session-open proof, observation sequence, target IDs, surface allowlist, exact origin/app scope and action budget are revalidated at proposal, approval, dispatch start and commit. The local Skydive callback cannot override a Core denial.
- The Linux network namespace is a per-browser-process containment boundary. It does not rely on a host firewall rule that can be silently missing: the namespace has only loopback, no default route and no physical interface. The CONNECT bridge only opens a host-side UDS; the host proxy enforces origin and DNS rules. The socket directory is mode 0700 and socket is mode 0600.
- The namespace test uses deterministic test-only DNS/connect functions and a loopback echo upstream; it never contacts public destinations. It proves kernel routing denial and proxy behavior, not Internet reachability or remote DNS correctness.
- The M5 process-boundary tests are verified. M6 is not: no Playwright 1.66.0 browser functional E2E was completed, and the managed `URLBlocklist: ["*"]` policy remains in force. Do not remove or weaken that policy as a test workaround.
- M1 remains open until a private canonical repository/history is established. The source ZIP was recovered from a public archive holder, but the full historical Git history was not contained in the ZIP.
