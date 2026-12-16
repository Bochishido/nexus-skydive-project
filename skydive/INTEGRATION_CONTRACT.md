# NEXUS Computer Use — Integration Contract

**Target source baseline:** NEXUS Core 0.33.2 Phase 6.2 qualification candidate  
**Prototype package:** 0.1.0-alpha.12  
**Integration status:** implemented and verified locally against Core 0.33.2; canonical private repository and browser 1.66.0 E2E remain open

## 1. Authority boundaries

The NEXUS Core policy and durable execution engine remain authoritative. The computer-use gateway is a constrained dispatch boundary, not a second planner or permission service.

Required host callbacks:

| Callback | Required behavior |
|---|---|
| `verifyConsent(record)` | Confirm an authenticated user explicitly granted the exact surface, origin/app scope and session duration. Return `true` only for a valid NEXUS-issued consent record. |
| `policy(actionContext)` | Re-evaluate owner, session scope, action type, target risk, budgets and project/account policy. Return `allow`, `deny` or `require_approval`. |
| `authorizeApproval(approvalContext)` | Confirm the authenticated approver is authorized to approve the exact action fingerprint and current observation sequence. Return `true` only after a real user review event. The context includes an `AbortSignal`; the gateway enforces a configurable timeout (15 seconds by default) and revalidates session, observation, scope and policy after authentication. |

The prototype supplies deny-by-default behavior when any callback is missing. `ownerId`, `approverId`, `consent.granted` and session IDs are ordinary input fields—not proofs of identity.

## 2. Required durable NEXUS records

Before live actions are enabled, persist the following through the current NEXUS task/operation store:

- session ID, owner, device/runner identity, surface, exact allowlist, consent record and expiry;
- observation sequence and hash plus a bounded metadata record (not raw screenshot content);
- canonical action payload HMAC, idempotency key, action budget and task/checkpoint ID;
- policy decision and the exact approval identity/action hash/observation sequence;
- dispatch-start event before OS/browser invocation;
- driver acknowledgement, post-action observation and deterministic verification result;
- `recovery_required` outcome where dispatch may have happened but confirmation did not.

The alpha.11 Skydive package provides a local SQLite/WAL transaction boundary for checkpoint sequencing and persistent idempotency/action transitions, plus a `DurableComputerUseCoordinator` that brackets actual gateway driver dispatch. Device RPC uses Ed25519 request authentication and persisted replay protection. Plain HTTP is loopback-only; explicit remote binding is supported only with `allowRemote: true` and TLS 1.3, and the HTTPS client requires CA trust plus an exact leaf-certificate SHA-256 pin. A passphrase-encrypted POSIX identity vault supports process-restorable device keys but is not an OS/hardware keystore. This is Skydive-local persistence, not yet the NEXUS Core task/checkpoint store; Core integration must replace or bridge it through the actual Core transaction APIs after the Core 0.33.2 archive is materialized, extracted and its baseline is reproduced. Gateway approval tickets and in-memory session/observation state still are not durable Core records.

## 3. Execution state contract

`planned → policy_checked → awaiting_approval? → dispatch_started → verifying → completed | failed | recovery_required`

- A policy denial is terminal for that proposal.
- Approval is separate from dispatch and applies only to one exact action, one session and one observation sequence.
- A new observation invalidates all action proposals based on the previous observation.
- An action timeout or lost driver acknowledgement after dispatch starts must not trigger an automatic retry.
- `recovery_required` is not success or failure. The runner must reconcile the actual browser/device state; NEXUS requires explicit reviewed recovery before a retry.
- A user takeover/stop event aborts the runner, prevents new actions and is recorded in the NEXUS task journal.

## 4. Runner topology

NEXUS Core is a Cloudflare Worker/Durable Object control plane. The Playwright browser driver is a Node.js process and must not be bundled into the Cloudflare Worker runtime.

Target topology:

```text
NEXUS Core API / Durable Objects
  identity + policy + budgets + approval + task checkpoint
                |
     authenticated runner channel
                |
      local computer-use supervisor
        /           |             \
 Playwright     Android bridge    Desktop bridge
 isolated       Accessibility     OS-native UI
 BrowserContext + MediaProjection  control
```

Each runner needs device identity, authenticated pairing, short-lived task-scoped authorization, heartbeat/lease expiry, user-visible operation state, cancellation and a locally enforced emergency stop. Network calls should use a mutually authenticated or signed, replay-protected local/remote transport. The model must never receive a raw runner credential.

## 5. Platform constraints

### Browser

The Playwright prototype creates a new non-persistent context. It deliberately does not operate the user's existing personal browser profile. BrowserContext isolation separates cookies, local storage and session storage. This means a user must sign in manually inside the isolated context where required; the model cannot type passwords or one-time codes.

The HTTP(S) allowlist includes top-level and resource requests. Extra asset/API origins must be approved explicitly. WebSockets are closed in the prototype. Playwright's HTTP request routing is not an OS-level network boundary and does not contain WebRTC/UDP; a production runner needs OS/container egress restrictions.

### Android

- The Android bridge should be a separately consented local companion service/app, not an extension of the Worker process.
- `AccessibilityService` is user-enabled in Android Settings, visible, minimally scoped and interruptible. Re-resolve the UI target immediately before each gesture.
- Use `MediaProjection` only after the user chooses what to share and grants permission. Android 14+ requires consent for each capture session and one-use projection tokens. Use the correctly declared foreground service type and show ongoing capture state/stop controls.
- Android 15 disallows launching a MediaProjection foreground service from `BOOT_COMPLETED`; do not implement silent/boot-started screen capture.
- Never collect passwords, OTPs or payment credentials for model-directed typing.
- Validate on the actual Android 15 device, including battery optimization and vendor-specific foreground-service behavior.

### Desktop

Linux X11 is now implemented as a limited alpha adapter for a dedicated authenticated display. It uses an owner-bound `displayAccessCheck`, private Xauthority file, allowlisted WM_CLASS discovery, target XID/class revalidation, gateway-routed screenshot capture and approval-gated opaque click/key/scroll/Back actions. Arbitrary text entry is disabled. Do not point it at a shared personal `:0` display: Xauthority authenticates a display client but does not isolate other clients already attached to the same X server. The live integration uses Xvfb/Openbox/Tk and does not claim physical workstation acceptance.

Keep Wayland, macOS and Windows drivers separate. Request each OS's explicit screen-recording and accessibility/input permissions, render visible status, support immediate user takeover and do not reuse persistent desktop credentials without a separately designed scope and approval flow.

## 6. Model and perception boundary

The browser observation remains a bounded accessibility/DOM target list. Linux X11 can capture an ephemeral PNG through the consented gateway; the durable coordinator persists only capture metadata and never pixels. There is no image-to-model adapter, continuous video, audio stream or voice transcription/inference. A later perception interface must keep media ephemeral, interruptible, consented and budgeted, separate from durable task state and audit persistence.

Skydive's public description says its macOS product streams live desktop video and audio rather than repeatedly requesting screenshots. This prototype does not claim to reproduce that inference stack. The first safe iteration is target-aware DOM/accessibility snapshots, followed by opt-in screenshots, then synchronized audio/video only after privacy and retention controls are implemented.

## 7. Release gates

Do not merge into Core or expose live tools until all of these are completed:

1. Exact 0.33.2 source archive is recovered, hashed and unpacked; integration point is reviewed against current source.
2. The NEXUS consent, policy and approval callbacks are wired to actual authenticated identities and the existing permission model.
3. Durable transaction-backed action journal, approval and idempotency records are implemented.
4. A real Playwright build/browser runs in an isolated runner and passes navigation, redirect, subresource, popup, WebSocket, WebRTC-egress, download and file-access adversarial tests.
5. A signed and scoped runner protocol passes authentication, replay, lease-expiry and local takeover tests.
6. Android companion source builds reproducibly; permission, capture, stop, lock screen, app switching and Android 15 behavior are physically tested on the target device.
7. Desktop platform adapters are isolated and independently validated.
8. Restart/recovery and rollback rehearsals pass; unknown dispatch outcomes are reconciled without duplicate actions.

Only after the gates pass should a release candidate be considered. Passing prototype tests is not production approval.

## 2. Browser network boundary (alpha.4)

The browser adapter now requires all of the following before a session can start:

1. An independently verified `networkIsolationCheck` result from the NEXUS runner/sandbox supervisor. The check must establish that the Chromium process has no direct TCP, DNS, UDP or WebRTC egress and can reach only the loopback egress-proxy endpoint.
2. A new per-session `OriginEgressProxy` listener bound to `127.0.0.1` with random Basic credentials. The browser cannot use the proxy without the ephemeral credentials.
3. Exact-origin HTTPS CONNECT authorization, DNS resolution in the proxy process, private/reserved IPv4 rejection and connection to the exact resolved address.
4. Playwright context proxy configuration with `bypass: '<-loopback>'`, preventing Chromium's implicit loopback bypass from skipping the proxy.
5. Playwright request routing as a second policy layer, WebSocket closure, downloads disabled, service workers blocked and non-persistent context creation.

The proxy supports public IPv4 and IPv6 destinations after resolving and validating both A and AAAA answer sets. Any non-public or malformed record in either family rejects the complete result; the proxy then pins one validated address and family. Each CONNECT uses a dedicated resolver, a bounded DNS deadline, and cancellation on client end/close or proxy shutdown; a DNS deadline returns HTTP 504. Private/loopback/local services remain unsupported in this alpha. A production runner may add a separately reviewed private-origin mode, but it must use a different, explicit capability grant and private address ranges rather than silently weakening this policy.

Playwright's route callback is not called for every redirect hop. Therefore route interception alone is not an acceptable origin boundary. Every redirect follow-up must traverse the CONNECT proxy; direct network egress is separately blocked by the runner firewall.



## 8. Implemented Core–Skydive integration (alpha.12)

The integration is no longer a proposed callback arrangement. `src/integration/nexus-core-client.mjs` authenticates to the Core Worker API; `src/integration/core-skydive-bridge.mjs` adapts the Skydive gateway and durable coordinator to Core-owned tasks and operations. Core registers the computer-use tools in `src/gateway/controlled-tool-gateway.mjs` and routes authenticated task bootstrap/cancellation through the Agent Workflow Worker.

Core is authoritative for task identity, signed scope, session binding, action budgets, policy decisions, single-use approval, dispatch start, idempotency reservation, audit/event-chain and durable checkpoint. Before proposal/approval/start/commit, Core verifies the signed task payload and scope digest, the open session, current observation sequence, target IDs, surface-specific allowlist and action budget. A new committed observation invalidates an approval issued against an older sequence. The durable commit path binds the tool result to the approved action and advances the observation/checkpoint sequence.

The integration tests instantiate the real Worker route code and `NexusControlPlane` with its SQLite-backed Durable Object test harness. They exercise authenticated task creation/cancellation, action approval, stale-observation TOCTOU rejection, signed-payload tampering, origin/surface/action-budget enforcement, and a live Xvfb/Openbox/Tk click through the Skydive X11 driver. The live test also covers duplicate idempotency replay without redispatch and interrupted-action recovery without automatic replay. These are local Worker/SQLite and local X11 integration tests, not Cloudflare production deployment or a remote runner/network test.

## 9. OS-enforced browser egress boundary (alpha.12)

The Linux launcher creates an unprivileged user + network namespace for each browser process tree. Only loopback is visible and no IPv4 or IPv6 route exists. A loopback-only CONNECT front end forwards requests over a mode-0600 Unix socket located in a private per-session directory to the host-side `OriginEgressProxy`. The host proxy remains the sole egress-capable broker: exact HTTPS-origin allowlist, A+AAAA validation, non-global address rejection, pinned-address connect, tunnel bounds and teardown remain in force. The bridge rejects ordinary HTTP forwarding and reconstructs a minimal CONNECT request rather than forwarding client-provided headers.

Adversarial tests run a real child process under the browser wrapper and prove that direct IPv4/IPv6 TCP and UDP/DNS do not route, while approved CONNECT traffic reaches a deterministic loopback-only test upstream. Disallowed origins return 403 and non-CONNECT requests return 405. The test does not contact a public destination. Chromium functional E2E remains a separate M6 gate; managed `URLBlocklist: ["*"]` was not bypassed.
