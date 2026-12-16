# Android alpha.14 local model store — latest hardening CI checkpoint

**Date:** 2026-12-16  
**Branch:** `feature/android-live-alpha14`  
**PR:** https://github.com/Bochishido/nexus-skydive-project/pull/3  
**Verified source commit:** `3d0d5520d68d1cbfac5af5d3ccf771330b8499da`  
**Android workflow run:** https://github.com/Bochishido/nexus-skydive-project/actions/runs/49781141740

## Implemented

- User-selected content URI input boundary, with import files copied to app-private storage.
- Fixed 128 KiB streaming buffer; no full model is accumulated in memory.
- File-name, declared-size and minimum free-space headroom validation.
- Byte-length validation and SHA-256 computation during copy.
- Content-addressed model file path and versioned metadata pointer.
- Same-directory atomic movement for the model and metadata pointer; fail-closed when atomic movement is unavailable.
- Old active model remains active until new file and metadata commit succeed.
- Re-hash active model from disk before engine use via `verifyModelIntegrity()`.
- Detects same-size model tampering.
- Cancellation checks during the copy loop with `CANCELLED` result.
- Optional monotonic copy progress callback; observer exceptions do not interrupt a valid copy.
- Cleans abandoned model/metadata temporary `.part` files before the next import.

The storage component does not initialize LiteRT-LM, validate model architecture, or establish accelerator compatibility. These are distinct future gates. The UI/SAF picker is also not yet connected.

## Test-first evidence and CI result

New tests were committed before the related implementation. Pre-implementation run `49780593149`, on commit `eec9baf9ef1d630a6b9774a422d2cf880ae5d112`, failed at Kotlin test compilation because the following symbols were absent: `verifyModelIntegrity`, `ModelImportError.CANCELLED`, and the `onProgress` parameter. This was the intended red stage.

The implementation was committed separately as `3d0d5520d68d1cbfac5af5d3ccf771330b8499da`.

The final Android workflow `49781141740` completed successfully, including:
- `testDebugUnitTest`
- `lintDebug`
- `assembleDebug`
- APK package identity and version check
- no-`INTERNET` manifest permission check
- debug signature verification
- SHA-256 generation
- APK and test/lint artifact upload

### Downloaded JUnit results

The downloaded XML report contains exactly **29 tests**, all passing:

| Test class | Passed |
|---|---:|
| `ExecutionGateTest` | 9/9 |
| `LiveSessionPolicyTest` | 5/5 |
| `LocalModelFilePolicyTest` | 5/5 |
| `LocalModelStoreTest` | 10/10 |
| **Total** | **29/29** |

Failures: 0. Errors: 0. Skipped: 0.

The 10 local-store tests cover streaming and SHA-256, invalid metadata before opening the URI, declared-length mismatch, interrupted replacement preserving the previous model, insufficient storage, stale/missing metadata, same-length tampering, cancellation, bounded progress and stale temporary-file cleanup.

## Independently inspected build artifacts

### Debug APK

- GitHub artifact name: `nexus-skydive-android-alpha-13-debug`
- Artifact ID: `16992620227`
- Artifact ZIP size: 10,284,071 bytes.
- GitHub artifact digest: `sha256:7865038251198d872be47bd6052205239b0a44caf59f0c7b447dcbeda8818dbd`.
- Downloaded ZIP SHA-256: matched exactly.
- APK file: `NEXUS_Skydive_Android_Alpha13_debug.apk`.
- Package: `com.bochishido.nexus.skydive`.
- Version: `0.1.0-alpha.13`, versionCode 13.
- Variant: debug (test-only); signing uses the Gradle-generated debug certificate.
- Min SDK 30; target SDK 35; compile SDK 36.
- APK size: 29,330,242 bytes.
- APK SHA-256, independently calculated and matched against embedded `SHA256SUMS.txt`:
  `b20e28411ee15ac8aa40c29494ae2676bdd08c3a2973f17606a4f3fea4f0fd5c`.
- APK compressed-data integrity check: passed.

The source branch is an alpha.14 development line, but the APK manifest and build info still identify alpha.13. This is not a published alpha.14 app release.

### Test/lint report

- Artifact name: `nexus-skydive-android-alpha-13-test-reports`
- Artifact ID: `16993310021`
- GitHub artifact digest: `sha256:a29224bfca30e8faff450d29f034c97951aaec5d9054c61ffe6c57491b7c4eb9`.
- Downloaded ZIP SHA-256: matched exactly.
- JUnit XML totals: 29 passed, 0 failures, 0 errors, 0 skipped.

## Lint advisories

Lint completed successfully and reported six non-fatal advisories:
1. Target SDK 35 is not the latest Android API.
2. Compile SDK 37 is available; this project remains pinned to 36 for its current verified baseline.
3. AndroidX Activity Compose 1.13.0 is available; current pin is 1.12.4.
4. The API 30 backup path should also explicitly declare `android:fullBackupContent` alongside Android 12+ `dataExtractionRules`.
5–6. Lint recommends the Android `StorageManager.getAllocatableBytes()` / `allocateBytes()` APIs in place of `File.usableSpace`. The follow-up should use allocatable-space preflight; automatic cache reclamation via `allocateBytes()` must not be triggered without a deliberate user-facing policy.

These findings do not fail the workflow and remain documented rather than suppressed.

## Runtime QA boundary

- GitHub Android build, unit tests and lint: **passed**.
- APK package/permission/signature/checksum CI checks: **passed**.
- Downloaded artifact digests and embedded APK checksum: **independently verified**.
- Android emulator install/launch, UI screenshots and visual inspection: **not verified**.
- Physical HONOR ALI-AN00 / Android 15: **not tested**.
- SAF picker and model-import UI: **not implemented yet**.
- LiteRT-LM Engine/Conversation initialization and actual Gemma inference: **not implemented yet**.
- CameraX, AudioRecord, streaming ASR, video decode, timestamped A/V fusion and live model output: **not implemented yet**.

This checkpoint verifies safe on-device model-file storage and its unit tests. It does not prove the app is a live multimodal AI assistant, and it does not establish 100% completion.
