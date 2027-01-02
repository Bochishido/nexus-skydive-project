> **Scope clarification (2027-01-02):** This directory is the retained Node.js Alpha.12 computer-use gateway and Core bridge. It is **not** the native Android app. The current Android product lives in [`../android/`](../android/README.md), and its engineering rules are in [`../android/AGENTS.md`](../android/AGENTS.md). This package remains in the repository for historical source continuity and Node/Core regression coverage; the root Node CI still runs its tests. Do not remove it or move its modules without first updating package scripts, CI and the associated tests. The current product/distribution scope is in [`../docs/ANDROID_ONLY_SCOPE.md`](../docs/ANDROID_ONLY_SCOPE.md) and [the private sideload decision](../docs/voice-access-intelligence/DISTRIBUTION_DECISION_2027-01-02.md).

# NEXUS Skydive Project — Computer Use Gateway

**Package version:** `0.1.0-alpha.12`  
**NEXUS Core:** 0.33.2 Phase 6.2 qualification candidate recovered locally and integrated through the real Worker/control-plane path  
**Status:** locally integrated alpha prototype; 54/100 evidence-based weighted completion; not production-approved  
**Runtime:** Node.js 22.13+; SQLite through Node's built-in `node:sqlite`; Playwright 1.66.0 is an optional peer for the browser driver

This package provides the shared computer-use gateway, authenticated dual-stack CONNECT proxy, persistent execution state, authenticated device RPC, encrypted device identity storage, Playwright browser adapter and a Linux X11 desktop adapter. NEXUS Core remains the intended authority for identity, consent, policy, approval, task state and audit. This repository/workspace is not a replacement autonomous agent runtime.

## Implemented capabilities

### Shared computer-use gateway

- Authenticated scoped consent and fail-closed policy/approval callbacks.
- Strict per-surface action schemas, fresh observation binding and exact target identity checks.
- Single-use exact-action approval for consequential actions. Every opaque Linux desktop action also requires a single-use approval because X11 does not provide a consistent cross-toolkit control tree.
- Idempotency, per-session action budgets, expiry, cancellation/takeover, post-action observation and `recovery_required` handling.
- Audit events exclude typed values and screenshot bytes. Consent-bound screenshot capture is routed through the gateway, context-checked before/after, limited to 20 per session and 32 MiB per image; a durable checkpoint records metadata only.

### Browser and origin egress

- Playwright creates a fresh non-persistent context; personal browser profiles, cookies and saved login state are not used.
- Exact HTTPS-origin allowlists, request routing, downloads/service workers disabled, WebSockets closed, and a per-session authenticated CONNECT proxy.
- Proxy resolves both A and AAAA, rejects unsafe/mixed/non-global DNS answers, pins the validated IP family/address and bounds/cancels DNS operations.
- The Linux launcher now installs an unprivileged per-session user/network namespace: browser descendants see loopback only, without direct IPv4/IPv6 TCP, DNS or UDP routes. A CONNECT-only bridge reaches the host exact-origin proxy over a private UDS. The launcher verifies the child network-namespace inode. Chromium functional E2E remains unverified under the host managed browser policy.

#### Core authority and integration

- `NexusCoreClient` connects to Core's authenticated computer-use task API. `CoreSkydiveBridge` maps Skydive sessions/actions to Core-owned task, proposal, single-use approval, start/commit, idempotency, audit and checkpoint operations.
- Core verifies signed task scope, session-open proof, latest observation sequence and target IDs, exact browser origin/app allowlist and action budget at proposal, approval, dispatch start and commit. A newer observation invalidates a stale approval before action dispatch.
- Core remains the authority. Skydive's local SQLite ledger supports runner crash/recovery; it does not duplicate Core's authorization policy.

### Durable execution and paired device RPC

- SQLite WAL store with `synchronous=FULL`, versioned schema, exclusive process lock, mode-0600 database, checkpoint compare-and-swap, content digest checks and bounded retention.
- Persistent idempotency state machine: `reserved → dispatch_started → completed | recovery_required`.
- On process restart, uncommitted reservations are cancelled and in-flight dispatches become `recovery_required`; actions are never automatically retried.
- Explicit review/reconciliation supports `executed` or `not_executed`; checkpoint recovery falls back to the newest intact prior version when a later digest fails.
- One-time high-entropy device pairing, Ed25519-signed RPC, timestamp validation, persisted nonce replay protection, ownership enforcement, revocation and bounded request bodies.
- Remote RPC is opt-in and requires TLS 1.3 on the server. HTTPS clients require an explicit CA certificate and exact leaf-certificate SHA-256 pin; plaintext HTTP remains loopback-only.
- `DeviceIdentityVault` stores Ed25519 device identity material encrypted with scrypt + AES-256-GCM in a private POSIX directory/file (0700/0600); `DeviceRpcClient.fromIdentityVault()` restores the identity after process restart. This is an encrypted-file fallback, not Android Keystore, macOS Keychain or Windows Credential Manager.
- `DurableComputerUseCoordinator` places a durable dispatch barrier immediately before driver invocation and records completion only after a fresh post-action observation. Its screenshot wrapper stores dimensions/byte length/capture time, never pixels.

### Secure device identity and remote RPC transport

Remote binding is disabled unless `allowRemote: true` is explicit and a matching TLS key/certificate pair is supplied. The server enforces TLS 1.3. Keep the server behind a host firewall, use a certificate whose SAN matches the device URL, and issue the one-time pairing code only through an owner-controlled channel.

```js
import { DeviceIdentityVault, DeviceRpcClient } from './src/index.mjs';

const vaultPath = '/home/user/.nexus/device.identity.json';
const passphrase = process.env.NEXUS_DEVICE_PASSPHRASE; // never hard-code or log this
await DeviceIdentityVault.create({
  path: vaultPath,
  deviceId: 'android-device-0001',
  deviceName: 'Skydive Android bridge',
  passphrase,
});

const client = await DeviceRpcClient.fromIdentityVault({
  baseUrl: 'https://192.168.1.10:9443',
  vaultPath,
  passphrase,
  tlsCaPem: process.env.NEXUS_RPC_CA_PEM,
  tlsServerCertificateSha256: process.env.NEXUS_RPC_CERT_SHA256,
});
```

The passphrase must be at least 16 UTF-8 bytes. The vault requires a private POSIX directory (`0700`) and identity file (`0600`). Use a platform keystore provider for hardware-backed or OS-managed custody; this vault is not a substitute for Android Keystore. The TLS integration test uses a local certificate and real TLS sockets; no remote physical device test is claimed.

### Linux X11 desktop adapter

- Requires an authenticated, dedicated X11 display and private Xauthority file. A host access callback must revalidate the dedicated-display grant on observations and dispatches.
- Observes visible allowlisted `WM_CLASS` windows, captures bounded PNG screenshots, revalidates XID/class before click, and supports restricted keypress, scroll and Back actions.
- Arbitrary text entry is disabled because desktop widgets cannot be reliably classified as credential fields.
- Full implementation boundaries, host requirements and integration wiring are in `docs/LINUX_X11_DESKTOP_ADAPTER.md`.

## Verification in this workspace

The alpha.12 default suite contains 115 tests: 44 shared gateway tests (including screenshot privacy/context gates), 22 proxy tests, 13 Playwright adapter-contract tests, 8 device RPC tests, 5 durable-coordinator tests, 7 identity-vault/TLS tests and 12 durable-store tests. The four X11 tests run separately with `npm run check:desktop`; they launch a dedicated authenticated Xvfb server, Openbox and a real Tk fixture, verifying screenshot bytes, XTest click dispatch, single-use gateway approval, user-only text entry and cancellation. This separation prevents live display/process lifecycle tests from destabilizing the deterministic/default runner. A separate `npm run check:desktop:durable` acceptance test verifies the live desktop action through the durable coordinator, idempotent result replay and SQLite checkpoint/reopen recovery. Durable crash tests kill child Node processes with `SIGKILL` and reopen the SQLite database.

Run:

```bash
npm run check
npm run check:strict
npm run check:durable
npm run check:desktop
npm run check:desktop:durable
npm run check:integration
npm run pack:check
```

The X11 integration suite requires Python 3, `python-xlib`, XTest, Xvfb, `xauth`, Openbox, Tkinter and `scrot`; it skips when the required OS utilities are not installed. Screenshot bytes are ephemeral: the gateway validates/returns them, while the durable coordinator stores only dimensions, byte length and capture time (not pixels). A post-screenshot observation is required before actions because capture latency can outlive the normal observation freshness window. Node's built-in SQLite API is experimental in the tested Node 22.16.0 runtime. The package uses no paid APIs or TinyFish.

## Not implemented or not verified

- Private canonical Core repository/history and GitHub CI. Core 0.33.2 archive recovery, 642-test baseline reproduction and local Core integration are complete; see M1 limitation.
- Playwright 1.66.0 Chromium functional E2E. The Linux OS network fence and browser launcher are implemented and pass adversarial process-level tests, but managed Chromium `URLBlocklist: ["*"]` prevents URL navigation; no restriction was bypassed.
- End-to-end Skydive Playwright acceptance using the declared Playwright 1.66.0. The host bundled Chromium version is 144, but its managed URLBlocklist policy prevents navigation; no policy override was used.
- Android AccessibilityService, Android Keystore provisioning, reproducible APK build, emulator validation or physical HONOR ALI-AN00 Android 15 acceptance.
- macOS, Windows, Wayland and physical shared-desktop support. The X11 acceptance is a dedicated Xvfb integration test, not a physical workstation acceptance test.
- Android Keystore/macOS Keychain/Windows Credential Manager integration, independently tested remote multi-device LAN connectivity, multi-host coordination and production Core integration.
- Audio/video/voice perception or a multimodal model adapter.
- Independent penetration test, canonical private GitHub repository with CI, signed release identity, production deployment and rollback rehearsal.

Plain HTTP device RPC is loopback-only and signed for authentication/integrity; it is not encrypted against local observers. TLS 1.3 is available for explicitly enabled remote RPC, but this session tested that transport on real loopback TLS sockets only—not across a second physical device or an untrusted network. The encrypted identity vault is passphrase-derived local storage, not hardware-backed key custody. X11 Xauthority authenticates access to a display but does not isolate clients sharing that display. Do not use the desktop adapter on a shared personal X server. SQLite digests detect accidental corruption, not malicious modification by an attacker who can rewrite both data and digest.

## Core-source integrity and repository status

The exact Core 0.33.2 archive was recovered into the active local workspace through a temporary checksum-gated GitHub Actions artifact transfer. The original ZIP is 3,493,622 bytes, SHA-256 `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`, and extracted package metadata reports 0.33.2. The pristine source passed 642/642 tests before integration changes. The public `Bochishido/NEXUS-project-singularity-` repository is an archive holder (five tracked files, two commits, no releases), not the canonical private source repository; no Core or Skydive source changes were pushed there. No older Core or Karen application source was substituted. A private canonical repository cannot be created through the currently exposed GitHub actions; the unrelated `karen-source` repository was not touched.

This remains an alpha prototype. Do not connect it to real accounts or consequential live workflows until Core integration, host isolation, platform key custody, Android/device acceptance and independent security gates pass.


## Alpha.12 — Core integration and OS isolation status

- Exact Core source: 3,493,622-byte original ZIP, SHA-256 `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`; verified locally, extracted and package version 0.33.2 confirmed.
- Core tests: pristine baseline 642/642; post-integration 645/645 (Core root 360, Agent Workflow 160, native model 79, native-v0.19 46).
- Core–Skydive integration: 5/5 integration tests, including four Core API/security cases and one live X11 action through Core approval, durable commit and recovery.
- OS egress: real process launched through the isolated browser wrapper sees loopback only; direct IPv4/IPv6 TCP and UDP/DNS fail, approved CONNECT reaches the controlled host proxy, denied origin returns 403 and non-CONNECT returns 405. Namespace tests 2/2.
- Weighted completion: **54/100**. M1 remains 0 until a private canonical GitHub repository/history exists. M6 browser E2E, Android, multimodal and M11 release/security gates remain open.
