# NEXUS Skydive Durable Execution and Device RPC (alpha.11)

## Scope and status

This module adds persistent execution state and a paired, authenticated local device RPC transport to the existing Skydive gateway. It is a Node.js supervisor component, not a replacement for NEXUS Core identity, consent, policy, approval, or task ownership. The existing gateway policy callbacks remain authoritative.

The implementation is exercised against real loopback HTTP sockets and SQLite files. The process-death tests terminate child Node processes with `SIGKILL`; they are not mocked restart tests. This is still an alpha implementation: Node's built-in `node:sqlite` API is experimental in the tested Node 22.16 runtime, no Android Keystore/desktop keychain adapter is included, and HTTP is deliberately restricted to loopback. Plain HTTP remains loopback-only. Alpha.11 adds an explicitly opt-in TLS 1.3 server mode for remote binding and HTTPS client certificate/CA verification plus an exact leaf-certificate SHA-256 pin. This transport is tested with real local TLS sockets; it has not been tested from a second physical device or an untrusted network. An encrypted passphrase-based identity vault is now available, but no OS/hardware-backed keychain adapter is claimed.

## Components

- `src/durable/durable-state-store.mjs` — single-writer SQLite/WAL store, process lock, strict schema, bounded versioned checkpoints, digest verification, ownership checks, persistent idempotency, lease handling and crash reconciliation.
- `src/durable/device-rpc-server.mjs` — loopback HTTP by default; explicit remote binding requires `allowRemote: true` plus a TLS certificate/key pair and enforces TLS 1.3. One-time pairing, Ed25519 request verification, persisted nonce replay prevention and authenticated session/action/checkpoint routes remain unchanged.
- `src/durable/device-rpc-client.mjs` — loopback HTTP or explicitly trusted HTTPS client. HTTPS requires a CA certificate, hostname validation, TLS 1.3 and exact leaf-certificate SHA-256 pinning. Requests are Ed25519-signed and support abort and bounded timeout; `fromIdentityVault()` restores a paired key.
- `src/durable/durable-computer-use-coordinator.mjs` — binds durable commits to the existing `ComputerUseGateway` dispatch barrier and verified post-action observation; screenshot capture persists bounded metadata only, never image bytes.
- `src/durable/device-identity-vault.mjs` — versioned encrypted Ed25519 identity envelope using scrypt + AES-256-GCM, strict POSIX file/directory permissions, no-symlink/no-hardlink checks, atomic create without overwrite, authentication-failure handling and process-restart restoration.
- `src/durable/index.mjs` — module exports.

## Storage guarantees

The store uses SQLite WAL mode and `synchronous=FULL`, foreign keys, a strict versioned schema, `quick_check` at open, and an exclusive process lock. Database files are set to mode `0600`. A second live writer is rejected. On a new process open, active sessions become `interrupted`, `dispatch_started` actions become `recovery_required`, and reservations that never crossed dispatch become `cancelled_before_dispatch`.

Checkpoint writes are one SQLite transaction: verify session ownership and active lease, compare-and-swap the next sequence, insert the JSON payload and SHA-256 digest, advance the session sequence, prune versions beyond the configured retention limit, then commit. Reads scan newest to oldest and return the newest payload whose digest and JSON shape validate. If a later checkpoint is damaged, an older intact version is returned with explicit corruption metadata. If no intact version remains, the store fails closed.

A digest detects accidental or partial content corruption. It is not a keyed MAC and does not protect against an attacker who can rewrite both the database and digest. File permissions and OS account isolation remain necessary.

## Action state machine

`reserved -> dispatch_started -> completed | recovery_required`

A pre-dispatch error changes `reserved -> failed`. A process restart changes an uncommitted `reserved` action to `cancelled_before_dispatch` and a committed `dispatch_started` action to `recovery_required`. No API automatically re-dispatches `recovery_required` work. A reviewer must explicitly reconcile it as `executed` or `not_executed`, and the idempotency fingerprint must match the original request. Completed and failed idempotency results are returned on replay; reusing a key with a different fingerprint is rejected.

`DurableComputerUseCoordinator` attaches a transition handler before the gateway opens its first session. It commits `dispatch_started` after policy, approval, freshness and current-context checks and immediately before calling the driver. It commits `completed` only after the gateway's post-action observation has advanced. If a driver call may have occurred but acknowledgement or verification fails, the durable state is `recovery_required`.

Restoring a durable session record does **not** restore a browser context, native application process, screenshot or accessibility tree. `recoverDurableState()` reports `driverSessionRestored: false` and `actionReplayAllowed: false`. A new consented driver session is required. The previous driver process is never silently resurrected.

## Pairing and RPC authentication

1. The server creates a 192-bit random pairing code with a 10–300 second lifetime (default 120 seconds). Only its SHA-256 hash is stored.
2. The client creates or loads an Ed25519 key pair. It sends its public SPKI DER key, device identifier and name with the one-time code.
3. The server atomically consumes the code and records the public key. A pairing code cannot be reused.
4. Each authenticated request signs this canonical byte sequence with Ed25519:

   `UPPERCASE_METHOD + LF + raw_request_url + LF + timestamp_ms + LF + nonce + LF + SHA256(raw_body)`

5. The server enforces the timestamp window, verifies the signature using the registered device public key, and atomically persists a unique nonce before running the operation. Replayed nonces, expired signatures, revoked devices, ownership violations and tampered bodies are rejected.

The client keeps private key material in memory only. Pairing and RPC are exercised through actual loopback HTTP sockets, including reopening the database and restoring recovery state. A combined Linux X11 integration test runs a real approved desktop click through the durable coordinator and verifies the committed checkpoint after SQLite reopen. A production companion must place it in Android Keystore, macOS Keychain, Windows DPAPI/CNG or another OS-backed secure store and pass the restored `KeyObject` to `DeviceRpcClient`. This release does not implement those platform key stores.

## Ephemeral screenshot/checkpoint boundary

`ComputerUseGateway.captureScreenshot()` requires an active consented session, an available driver screenshot implementation and a current in-scope context both before and after capture. It validates PNG signature, declared dimensions and a 32 MiB byte ceiling, serializes concurrent capture/action operations, and limits a session to 20 captures. Audit events contain only dimensions and byte length. `DurableComputerUseCoordinator.captureScreenshot()` writes the capture metadata and an explicit `imageBytesPersisted: false` flag to the next checkpoint; image bytes are returned only to the caller. Because capture may exceed the observation freshness window, callers must request a new UI observation before acting.

## TLS and encrypted identity (alpha.11)

Remote server binding is accepted only when `allowRemote: true` and both `tlsKeyPem` and `tlsCertPem` are provided. The TLS server minimum is TLS 1.3. A plaintext server cannot bind to a non-loopback address. The client accepts HTTPS only when supplied both `tlsCaPem` and the 64-character SHA-256 fingerprint of the exact leaf certificate; hostname/IP SAN validation and CA trust remain enabled. Certificate rotation requires updating the pin through a controlled owner action. The TLS test uses a real local HTTPS server and socket; it does not prove LAN routing, firewall configuration, physical-device interoperability or resistance to an on-path attacker beyond the tested PKI/pin validation.

`DeviceIdentityVault` stores an Ed25519 keypair and device metadata in a versioned envelope. It derives a 256-bit key with scrypt (N=32768, r=8, p=1) and encrypts with AES-256-GCM using authenticated schema/version data. It refuses weak passphrases, permissive directories/files, symlinks, hard links, malformed envelopes and overwrite attempts. The file is mode 0600 in a mode-0700 directory on POSIX hosts. This is passphrase-derived encrypted file storage, not an OS/hardware keystore. Android Keystore, macOS Keychain and Windows Credential Manager integrations remain unimplemented.

## Loopback and transport boundary

Plain HTTP server binding accepts only `127.0.0.1`, `::1` or `localhost` (normalized to IPv4 loopback). Non-loopback binding requires explicit `allowRemote: true` plus a valid TLS key/certificate pair; TLS 1.3 is enforced. HTTPS client use requires an explicit CA certificate and exact SHA-256 pin of the leaf certificate in addition to hostname/IP SAN validation. The RPC layer does not provide CORS, WebSocket or device discovery. Do not expose remote RPC without a firewall allowlist, certificate lifecycle process and owner-controlled pairing flow. This release has not passed physical-device LAN acceptance.

## Minimal use

```js
import { DurableStateStore, DeviceRpcServer, DeviceRpcClient } from './src/durable/index.mjs';

const store = new DurableStateStore({ databasePath: '/secure/app-data/skydive.sqlite' });
const server = new DeviceRpcServer({ store, host: '127.0.0.1', port: 0 });
const address = await server.start();
const oneTimeCode = server.issuePairingCode();

// Display oneTimeCode.code only through a consented local pairing UI.
const client = new DeviceRpcClient({
  baseUrl: `http://${address.host}:${address.port}`,
  deviceId: 'device-identifier-01',
});
await client.pair(oneTimeCode.code);
const session = await client.request('POST', '/v1/sessions', { surface: 'desktop' });
```

Do not log or persist the one-time pairing code. The code snippet omits UI consent and key-store provisioning, so it is an integration example—not a production deployment recipe.

## RPC routes

| Method | Route | Purpose |
|---|---|---|
| POST | `/v1/pair` | One-time Ed25519 device pairing |
| GET | `/v1/devices/self` | Verify a previously paired key after restart |
| POST | `/v1/sessions` | Create a device-owned session |
| GET | `/v1/sessions/{id}` | Read a device-owned session |
| GET | `/v1/sessions/{id}/recovery` | Read checkpoint/action recovery status |
| POST | `/v1/sessions/{id}/checkpoints` | Commit a versioned checkpoint |
| GET | `/v1/sessions/{id}/checkpoints/latest` | Read newest intact checkpoint |
| POST | `/v1/sessions/{id}/recover` | Explicitly reopen an interrupted durable record |
| POST | `/v1/sessions/{id}/actions/{key}` | Reserve an idempotency key and request fingerprint |
| POST | `/v1/sessions/{id}/actions/{key}/dispatch` | Commit the dispatch barrier |
| POST | `/v1/sessions/{id}/actions/{key}/complete` | Commit a verified result |
| POST | `/v1/sessions/{id}/actions/{key}/reconcile` | Record a reviewed recovery decision |
| POST | `/v1/sessions/{id}/close` | Close a session |

Every route except the one-time pairing route requires a signed request. Request JSON is capped at 256 KiB by default (configurable from 1 KiB to 2 MiB).

## Verification

`npm run check:durable` exercises direct store tests, actual child-process `SIGKILL` cases, loopback HTTP authentication/replay tests, TLS 1.3 certificate/pin tests, encrypted identity restoration and the real gateway/coordinator dispatch barrier. `npm run check` and `npm run check:strict` include the same durable suites alongside existing gateway/proxy/Playwright contract tests.

The local test classification does not establish Android or desktop OS-key-store integration, remote TLS, multi-host coordination, or production Cloudflare/Core integration.
