# Android alpha.14 local model store — CI and artifact checkpoint

**Date:** 2026-12-16  
**Branch:** `feature/android-live-alpha14`  
**PR:** https://github.com/Bochishido/nexus-skydive-project/pull/3  
**Verified commit:** `2ab8682167a9aa386986514be175ed6b3a7a501d`  
**Android workflow run:** https://github.com/Bochishido/nexus-skydive-project/actions/runs/49779785876

## Implemented in this checkpoint

- A testable `LocalModelStore` for app-private local model storage.
- SAF/content-URI stream provider boundary; the store itself is independent from Android picker UI.
- Fixed 128 KiB copy buffer; model contents are never read into a multi-gigabyte byte array.
- Preflight extension/size/free-space validation plus a storage-headroom recheck during copy.
- Expected-size verification and SHA-256 calculation while streaming.
- Content-addressed model filename and a small `active.properties` metadata pointer.
- Both the model file and the active metadata pointer use same-directory atomic moves. If atomic movement is unsupported, import fails instead of silently switching to a non-atomic update.
- A failed source read, byte-count mismatch, or metadata update leaves the previous active pointer intact.
- `currentModel()` validates the metadata format, SHA-256 string shape, declared size, display name and the referenced file's existence/length.

The model store does not parse or initialize a LiteRT-LM model. A successfully imported file is **integrity-recorded storage**, not an engine-ready AI model. Runtime parser/backend validation is the next separate gate.

## Test-first evidence

The local model store tests were added before the implementation. The pre-implementation test run `49778459667` failed on unresolved `LocalModelStore`, `ModelInputProvider`, and their model-result symbols. The subsequent implementation run initially surfaced a Kotlin type mismatch in the SHA-256 regex declaration; that was fixed in commit `b22c9ea3d910d62c933d0e802a2b482dc7677705`.

The completed verification run is `49779785876`, on commit `2ab8682167a9aa386986514be175ed6b3a7a501d`.

### Unit-test report

Downloaded GitHub Actions JUnit XML contains exactly **25 tests**, all passing:
- `ExecutionGateTest`: 9/9.
- `LiveSessionPolicyTest`: 5/5.
- `LocalModelFilePolicyTest`: 5/5.
- `LocalModelStoreTest`: 6/6.

Total: **25 passed, 0 failures, 0 errors, 0 skipped**.

The six LocalModelStore cases cover:
1. Streaming import and stored SHA-256.
2. Rejection of an invalid name before opening the source URI.
3. Declared-size mismatch without activating a partial model.
4. Failed replacement preserving the previously active model.
5. Insufficient storage rejection before reading the source.
6. Refusing to report an active model when its metadata points to a missing file.

### Android workflow

Run `49779785876` completed successfully through:
- Android SDK and Gradle setup.
- `testDebugUnitTest`.
- `lintDebug`.
- `assembleDebug`.
- Package identity/version verification.
- No-`INTERNET` permission check.
- APK signature verification.
- SHA-256 generation.
- APK and test/lint artifact upload.

The separate Node/Core regression workflow on this PR commit also succeeded; its results remain separate from Android acceptance.

## Downloaded artifact verification

### APK artifact

- GitHub artifact: `nexus-skydive-android-alpha-13-debug`
- Artifact ID: `16989331973`
- Artifact ZIP size: 10,283,212 bytes.
- GitHub artifact digest: `sha256:4deb81a6e93634c69a1c953d98d5ef9662344f3dc11de07e6dbc57a9b9996cb8`.
- Locally downloaded ZIP SHA-256: matched exactly.
- APK inside: `NEXUS_Skydive_Android_Alpha13_debug.apk`.
- Package: `com.bochishido.nexus.skydive`.
- Version: `0.1.0-alpha.13`, versionCode 13.
- Variant: debug (test-only); signing certificate is the Gradle-generated debug certificate.
- Min SDK: 30; target SDK: 35; compile SDK: 36.
- APK size: 29,330,242 bytes.
- APK SHA-256, checked locally against the embedded `SHA256SUMS.txt`:
  `892d8070bbbbe7ba3e212e463683fdd6fd7a1ae1fdf2e84b3cd0ec66f24988d5`.
- The APK archive passed `unzip -t` with no compressed-data errors.

The branch is named alpha.14 for development, but the delivered app binary still identifies as alpha.13. Do not describe this as a published alpha.14 release.

### Test/lint report artifact

- Artifact: `nexus-skydive-android-alpha-13-test-reports`
- Artifact ID: `16989692284`
- GitHub digest: `sha256:dc1d74c3a7e0ec1dd1827897475489cc391f350fd7e57844cb0717cf3adc6aaf`.
- Local downloaded ZIP SHA-256: matched exactly.
- JUnit XML counts are listed above.

## Lint advisories retained

Lint completed successfully but reported six non-fatal advisories:
1. Target SDK 35 is not the newest Android target.
2. Compile SDK 37 is available; this project remains pinned to 36 for its verified toolchain baseline.
3. AndroidX Activity Compose 1.13.0 is available; the project currently pins 1.12.4.
4. Add `android:fullBackupContent` for the API 30 legacy backup-rule path alongside Android 12+ `dataExtractionRules`.
5. Consider `StorageManager.getAllocatableBytes()` for available-space checks instead of only `File.usableSpace`.
6. Consider `StorageManager.allocateBytes()` when an explicit user-approved allocation is appropriate; do not automatically clear other cached app data without a deliberate policy and UX.

These advisories did not fail the CI workflow. They remain hardening tasks, not hidden warnings.

## Runtime QA boundary

- Android Gradle build and unit tests: **passed**.
- APK package/permission/signature/checksum validation by the CI workflow: **passed**.
- Downloaded APK ZIP and embedded APK SHA-256: **independently verified**.
- Emulator installation, launch, screenshot and visual review: **not verified**.
- Physical HONOR ALI-AN00 / Android 15: **not tested**.
- SAF picker wired to the dashboard: **not implemented yet**.
- LiteRT-LM engine initialization and actual Gemma model inference: **not implemented yet**.
- Live camera, microphone, video decode, streaming ASR, sound-event model and timestamped A/V reasoning: **not implemented yet**.

This increment earns evidence for the tested local model-storage component only. It does not prove that the app understands images, audio or video, and it does not make the product 100% complete.
