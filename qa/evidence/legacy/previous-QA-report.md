# NEXUS Skydive — alpha.11 QA report

**Build:** `0.1.0-alpha.11`  
**Date:** 16 December 2026 (Asia/Yangon)  
**Disposition:** PASS for the isolated local prototype scope recorded below. NOT production-approved and NOT integrated into NEXUS Core.

## Implemented in this phase

### TLS-secured device RPC

- Added an opt-in TLS 1.3 HTTP server transport. Non-loopback binding requires explicit `allowRemote: true` and a valid key/certificate pair; remote plaintext binding is rejected. Existing plaintext HTTP remains loopback-only by default.
- Added HTTPS client support with CA trust, standard hostname/IP SAN validation and exact leaf-certificate SHA-256 pinning. Redirect following is disabled, response size is bounded to 4 MiB, and cancellation/timeouts remain supported.
- Verified actual pairing, signed authenticated RPC, session creation, checkpoint write/read and identity reattachment over a real local TLS socket. Certificate-pin mismatch is rejected before pairing. This is not a second-device, LAN, Internet or hostile-network test.

### Encrypted device identity vault

- Added versioned scrypt (`N=32768, r=8, p=1`) plus AES-256-GCM encryption for Ed25519 device identity data.
- Enforces a minimum 16-byte passphrase; POSIX private parent directory (`0700`) and file (`0600`); current-user ownership; regular file; single link; no symlink; bounded envelope; authenticated format/version; and exclusive atomic create without overwriting an existing identity.
- Added `DeviceRpcClient.fromIdentityVault()` to restore a previously paired identity after restart.
- A separate Node process successfully loaded the identity after the creating process ended. Wrong passphrases and tampered ciphertext are rejected.
- This is passphrase-derived encrypted file storage, not Android Keystore, macOS Keychain, Windows Credential Manager or hardware-backed key custody.

### Existing functional acceptance rechecked

- SQLite WAL durability, checkpoint integrity/fallback, idempotency and process-death recovery.
- Ed25519 local RPC pairing, ownership, revocation and replay protection.
- Linux/X11 dedicated Xvfb/Openbox/Tk desktop interaction through the shared gateway.
- The separate durable-coordinator X11 test, including live approved click and SQLite checkpoint reopen.

## Verification evidence

| Check | Result | Classification |
|---|---:|---|
| Configured JavaScript syntax checks | 21/21 | Static syntax |
| Main normal suite (`npm run check`) | 111/111 passed | Unit and local integration; live X11 separated |
| Main strict suite (`npm run check:strict`) | 111/111 passed | Same suite with `--disable-proto=throw`; live X11 separated |
| Durable subsystem (`npm run check:durable`) | 32/32 passed | SQLite persistence, real process restart/SIGKILL, loopback HTTP RPC, TLS sockets and identity-vault tests |
| Linux X11 adapter (`npm run check:desktop`) | 4/4 passed | Live Xvfb/Openbox/Tk/XTest integration |
| Durable-coordinator X11 (`npm run check:desktop:durable`) | 1/1 passed separately | Live desktop action and durable checkpoint/reopen integration |
| `npm run pack:check` | Passed; 39 files, 443.2 kB unpacked | Package inclusion/metadata |
| Skydive alpha.10 input archive SHA-256 | Match | Exact archive integrity |

The first clean-extraction combined run stalled after the third live X11 test when that suite was mixed into the main Node test invocation. Running `npm run check:desktop` alone completed all 4/4 tests. To make the default runner deterministic and isolate the OS process lifecycle boundary, the four live X11 tests are now run separately from the main normal/strict suites. The dedicated durable X11 acceptance is also run in its own process. Node emits an ExperimentalWarning for its built-in `node:sqlite` implementation on the tested Node 22.16.0 runtime.

### Release input integrity

The alpha.10 ZIP used as the source input for alpha.11 is `133,648` bytes. Its computed SHA-256 is `4a115513a2e5dd56bc12c3de6f1fb37eea566cd070157db67ae220ee68440565`, matching its Library sidecar. ZIP integrity test and clean extraction passed before alpha.11 changes were made.

## Core 0.33.2 source recovery — verified bytes, incomplete local recovery

The public `Bochishido/NEXUS-project-singularity-` GitHub repository contains `NEXUS_Core_0.33.2_Phase6.2_Qualification_Candidate.zip` with a Git tree size of `3,493,622` bytes and Git blob SHA `d4469c1a2f592cfbd56f6c5c66b9f29e2b2945f9`. The GitHub connector returned the complete base64 content. The payload was decoded in-memory, its exact byte length was confirmed, and SHA-256 was independently computed as:

`65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`

This exactly matches the expected digest. This proves the bytes currently stored at that public GitHub path match the recorded archive checksum; a Git blob SHA alone was not treated as the archive digest.

The archive could not be copied into the local execution filesystem or extracted in this session: container DNS resolution for `raw.githubusercontent.com` fails, and the GitHub connector exposes the binary as base64 text rather than a local file artifact. The Library contains the SHA-256 sidecar but not the full Core ZIP. Dropbox and Notion searches returned no Core archive. Therefore the 642-test Core baseline was not run, source/history were not placed in a private canonical repository, and M1 remains unearned. Do not repeat identical searches; next step is to obtain the checksum-verified ZIP as a local attachment or use a network-enabled build environment, then verify/extract and reproduce the baseline.

## Unfinished host and platform gates

- **OS-level network isolation (M5):** host lacks `CAP_SYS_ADMIN` and `CAP_NET_ADMIN`; network namespace/firewall enforcement could not be installed or verified. The browser startup path continues to fail closed without a positive isolation guarantee.
- **Browser E2E (M6):** available Playwright runtime is 1.57.0-beta, not declared 1.66.0. Managed Chromium policy `URLBlocklist: ["*"]` blocks URL navigation. No managed policy was bypassed. Browser adapter contract tests are not real browser E2E.
- **Android (M7):** no Android SDK, Gradle, `adb`, `sdkmanager` or `android.jar` in the workspace. No AccessibilityService/APK was compiled or installed. ApkRunner is an APK installation/test surface, not an APK build tool. No emulator or physical HONOR ALI-AN00 Android 15 test is claimed.
- **Multimodal (M10):** FFmpeg is present, but no integrated model-backed screen/audio/video/voice adapter or suitable local model weights/runtime was available.
- **Release/security (M11):** local package verification exists, but no canonical private GitHub NEXUS repository, CI, independent penetration test, trusted production signer, deployment or rollback rehearsal is established.

## GitHub and backup status

- `Bochishido/NEXUS-project-singularity-` is public and contains Core archives/handoff artifacts; it is not a safe location for private Skydive source. No source changes were made there.
- The connected account has a private `Bochishido/karen-source` repository, but it is a separate Karen application and was not modified or used as a NEXUS destination.
- No dedicated private NEXUS repository is visible, and the available GitHub connector does not expose repository creation or visibility mutation. No Skydive commit, tag, GitHub release or CI run is claimed.
- Dropbox searches for NEXUS/Skydive source and continuation artifacts returned no matches. Notion search returned no matching project pages.

## Weighted completion status

The original 100-point register and all weights remain unchanged. Verified points remain:

- M3 shared computer-use gateway: 12/12.
- M4 authenticated dual-stack CONNECT proxy: 6/6.
- M8 Linux/X11 dedicated virtual-display adapter: 6/6.
- M9 Skydive-local durable state and authenticated RPC: 8/8.

**Total: 32/100.** The new TLS and identity-vault components improve security foundations but do not satisfy Android/APK/device acceptance (M7), the private repository/CI and independent release-security gate (M11), or any additional complete weighted milestone. M1's exact archive bytes are checksum-verified remotely, but its 642-test/private canonical repository acceptance is incomplete and therefore remains 0. The 50-point objective was not reached.

## Operational restrictions

This remains an alpha prototype. Do not connect it to real accounts or consequential live workflows. Remote RPC is off by default; enabling it requires TLS, a firewall allowlist, certificate lifecycle controls and owner-controlled pairing. Local TLS integration does not substitute for device/LAN acceptance. Xauthority authenticates an X11 client but does not isolate clients sharing the same X server. SQLite digests detect accidental corruption, not malicious rewriting of both payload and digest. Core integration, host isolation, Android platform key custody/device acceptance and independent security review remain hard release gates.