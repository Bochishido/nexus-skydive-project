# NEXUS Project Continuation Checkpoint

**Current product direction:** Android-only, phone-first, free-first.  
**Primary target:** HONOR ALI-AN00 / Android 15.  
**Canonical project:** NEXUS Skydive Project.  
**Previous verified source checkpoint:** Skydive 0.1.0-alpha.12 + NEXUS Core 0.33.2.  
**Historical cross-platform register:** 68/100 (alpha.12; not comparable to Android acceptance).  
**Current Android acceptance register:** 0/100; see `docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md`.  
**Active implementation branch:** `android/android-only-free-first`.

The new native application is under `android/`. The first Android slice adds a Compose dashboard, a lifecycle-only user-enabled AccessibilityService, and a fail-closed session gate. No screen reading, screenshots, gestures, task execution, or AI inference is implemented yet. The Android build and unit-test workflow must pass before any APK is claimed. PC connectivity, browser automation, and Linux/X11 are preserved as optional historical code, not required product milestones.

The continuation records below preserve earlier alpha.11/alpha.12 engineering history. Older cross-platform scores and PC/Desktop milestones must not be treated as current Android release evidence.


**Latest checkpoint:** 2026-12-16 (Asia/Yangon)  
**Active Skydive package:** `0.1.0-alpha.12`  
**Integrated Core source:** `0.33.2 Phase 6.2 qualification candidate`  
**Weighted completion:** `54 / 100` (original register and all weights preserved)  
**Current state:** Core source recovered and baseline reproduced; M2 Core integration and M5 OS egress isolation verified.

> The material below the “Historical alpha.11 checkpoint” heading preserves the previous session's state and must not be treated as current. The current Phase 10 state is appended at the end of this file.

## Historical alpha.11 checkpoint (superseded)

## Active source workspace

`/mnt/data/nexus-work/fresh-alpha11/NEXUS_SKYDIVE_0.1.0-alpha.11/`

This workspace is a clean extraction of the alpha.10 source archive, updated to alpha.11 and re-extracted once more from the final release ZIP for verification. It is not a Git checkout and has no configured remote. Do not claim it was committed or pushed to GitHub.

### Source archive integrity

- Alpha.10 input file: `/mnt/data/nexus-recovery/NEXUS_SKYDIVE_Phase8_Prototype_0.1.0-alpha.10.zip`
- Size: `133648` bytes.
- SHA-256: `4a115513a2e5dd56bc12c3de6f1fb37eea566cd070157db67ae220ee68440565`.
- Its SHA-256 sidecar matches exactly; `unzip -t` and clean extraction passed.

## Alpha.11 implementation

### New secure device transport

- `src/durable/device-rpc-server.mjs`: HTTP is loopback-only by default. Remote binding requires explicit `allowRemote: true` and a matching TLS certificate/key pair. HTTPS uses TLS 1.3; plaintext remote binding is rejected.
- `src/durable/device-rpc-client.mjs`: HTTPS requires an explicit CA PEM, hostname/IP SAN validation and exact leaf-certificate SHA-256 pin. Redirects are not followed; responses are capped at 4 MiB; timeout/cancellation remain supported.
- Actual end-to-end local TLS test completes device pairing, Ed25519-authenticated requests, session creation, checkpoint write and resumed pairing. Certificate-pin mismatch is rejected. This is a real local socket test, not a remote device/LAN test.

### Encrypted identity storage

- `src/durable/device-identity-vault.mjs`: versioned scrypt + AES-256-GCM encryption for Ed25519 device credentials and metadata; strict POSIX directory/file permissions, ownership/type/link checks, no-follow open, authenticated envelope/version, tamper checks, no-overwrite exclusive creation and restart recovery.
- `DeviceRpcClient.fromIdentityVault()` restores the identity from the encrypted file.
- A separate Node process loaded the persisted identity successfully.
- This is not Android Keystore, macOS Keychain, Windows Credential Manager or hardware-backed custody.

### Release documentation

Updated `README.md`, `CHANGELOG.md`, `RELEASE_MANIFEST.md`, `QA_REPORT.md`, `THREAT_MODEL.md`, `INTEGRATION_CONTRACT.md`, `docs/DURABLE_EXECUTION_PROTOCOL.md`, `docs/COMPLETION_REGISTER.md` and this continuation file.

## Verification performed on alpha.11

- `npm run check`: 111/111 passed after isolating X11 lifecycle tests from the default suite.
- `npm run check:strict`: 111/111 passed using `--disable-proto=throw`.
- `npm run check:durable`: 32/32 passed.
- `npm run check:desktop`: 4/4 passed using live Xvfb/Openbox/Tk/XTest.
- `npm run check:desktop:durable`: 1/1 passed in a separate process using a live desktop action and SQLite reopen.
- `npm run pack:check`: passed; npm reports 39 files and 443.2 kB unpacked; final `npm pack` output is 116,183 bytes with SHA-1 `6fcbd0162443d54701a270ac25bca663ae6bc684`..
- Configured syntax checks: 21.

The default normal/strict suite has 111 cases. The four live X11 desktop tests and the X11 durable integration run separately. A clean-extraction combined test attempt hung after three X11 tests; the standalone X11 suite passed 4/4, so its process-lifecycle tests are now isolated from deterministic/default checks.

## Verified Core archive discovery

The public GitHub repository `Bochishido/NEXUS-project-singularity-` contains:

- `NEXUS_Core_0.33.2_Phase6.2_Qualification_Candidate.zip`
- GitHub tree size: `3,493,622` bytes.
- Git blob SHA-1: `d4469c1a2f592cfbd56f6c5c66b9f29e2b2945f9`.
- Independently computed SHA-256 of the fully returned/decoded ZIP bytes: `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`.
- Result: exact match to the recorded archive digest.

The byte payload has been checksum-verified remotely but could not be materialized into the local container or extracted. The container cannot resolve `raw.githubusercontent.com`; the GitHub connector returns base64 text rather than a filesystem artifact. The Library contains the sidecar, not the ZIP. Dropbox and Notion searches found no copy. Do not repeat identical searches; continue only when a local archive attachment or network-enabled runtime is available.

**M1 remains 0/14:** although the exact archive bytes are verified, the 642-test baseline has not been reproduced and immutable source/history is not established in a private canonical repository.  
**M2 remains 0/14:** Core tree not locally extracted; no real registry/policy/approval/task/audit/idempotency/checkpoint integration or adversarial suite has run.

## Weighted completion

Unchanged original credits:

- M3 shared computer-use gateway: 12/12.
- M4 authenticated dual-stack CONNECT proxy: 6/6.
- M8 Linux/X11 dedicated virtual-display adapter: 6/6.
- M9 durable state/authenticated RPC at Skydive-local level: 8/8.

**Total 32/100.** TLS and encrypted identity are substantial implementation progress but do not satisfy a new full weighted milestone. M7 and M11 remain unearned. Do not alter the original weights or award partial points.

## Remaining blockers and exact environment state

1. **Core source/integration:** remote archive checksum verified; binary needs to be materialized locally, extracted, and its 642-test baseline reproduced; private canonical repository/history and actual Core integration still absent.
2. **OS egress isolation:** container lacks `CAP_SYS_ADMIN` and `CAP_NET_ADMIN`; no namespace/firewall fence has been proven.
3. **Browser E2E:** managed Chromium `URLBlocklist: ["*"]` blocks URL navigation; available Playwright is 1.57.0-beta, not 1.66.0. Do not bypass the managed policy.
4. **Android:** no SDK, Gradle, `adb`, `sdkmanager` or `android.jar`; no AccessibilityService/APK built; no emulator or physical HONOR ALI-AN00 Android 15 acceptance. ApkRunner cannot compile APKs.
5. **Multimodal:** no integrated model-backed screen/audio/video/voice path or suitable local weights/runtime.
6. **Release hard gate:** no canonical private NEXUS repository/CI, independent penetration test, production signer, deployment or rollback rehearsal.
7. **Platform key custody:** alpha.11 has encrypted passphrase-based identity storage only. Android Keystore/macOS Keychain/Windows Credential Manager remain unimplemented.

## GitHub safety and backup status

- `Bochishido/NEXUS-project-singularity-` is public and contains Core archives/handoff. Do not upload private Skydive source there.
- Private `Bochishido/karen-source` is a distinct Karen application; untouched.
- No dedicated private NEXUS repository is visible. The current GitHub connector does not expose repository creation or visibility changes. No source commit, tag or release has been made.
- Dropbox and Notion searches returned no alternate Core/Skydive source copy.

## Next executable tasks

1. Obtain the SHA-verified Core 0.33.2 ZIP as a local attachment or make it available in a network-enabled build host. Verify SHA-256 again, extract, reproduce 642 tests, and establish a private canonical repository before M2 integration.
2. Implement an Android 15 companion using user-enabled AccessibilityService and Android Keystore; compile and test on an Android emulator, then validate on HONOR ALI-AN00.
3. Configure a policy-compliant host runner with actual process-level network isolation and Playwright 1.66.0; complete browser E2E and adversarial network tests.
4. Run independent application security review and release/rollback qualification; establish private canonical repository and CI.

Do not restart completed work. Do not claim 50%, 95% or production readiness until each corresponding acceptance gate passes.


## Phase 10 verified continuation checkpoint — 2026-12-16

Latest local Skydive package: **0.1.0-alpha.12**. Exact NEXUS Core 0.33.2 archive recovered locally (3,493,622 bytes; SHA-256 `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`) and pristine Core baseline reproduced at 642/642. Actual Core–Skydive integration passes 5/5 local integration tests; Core post-integration regression totals 645/645. OS process-level network isolation and CONNECT-only per-session bridge pass 2/2 adversarial tests; Skydive suite counts are in `QA_REPORT.md`. The unchanged weighted register is 54/100.

Outstanding gates remain: M1 private canonical repository/history (0/14), M6 managed browser navigation E2E (0/10), M7 Android/APK/physical device (0/14), M10 multimodal pipeline (0/4), M11 private CI/independent security review/signed release/deployment and rollback (0/4). Do not publish Core/Skydive source in the public archive-holder repository; no private repository-creation action is exposed. Do not touch `karen-source`. The network launcher fails closed on Linux hosts that cannot create unprivileged user/network namespaces. Do not bypass managed Chromium URLBlocklist policy.
