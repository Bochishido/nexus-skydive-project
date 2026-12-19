# Android alpha.14 development checkpoint — policy and build verification

**Date:** 2026-12-16  
**Branch:** `feature/android-live-alpha14`  
**PR:** https://github.com/Bochishido/nexus-skydive-project/pull/3  
**Verified source commit:** `26c20477970f4c854fe4b3af5e2b10c9f094face`  
**Workflow:** https://github.com/Bochishido/nexus-skydive-project/actions/runs/49777550453

## Scope of this checkpoint

This is an Android foundation/policy increment. It adds deterministic guards for:
- Starting a live session only when the local model and both camera/microphone permissions are available.
- Rejecting invalid/non-monotonic camera timestamps and enforcing a minimum frame sampling interval.
- Allowing only one model inference at a time, dropping requests while busy instead of queuing stale media.
- Validating selected local LiteRT-LM model-file metadata and available storage headroom before an import implementation is added.

It does **not** implement camera capture, microphone capture, model import/copy, LiteRT-LM initialization, speech recognition, video decoding, or actual audio/video reasoning. It does not earn multimodal feature acceptance points.

## Automated verification

GitHub Actions run `49777550453` completed successfully.

- `testDebugUnitTest`: passed.
- `lintDebug`: completed; 4 advisory lint findings remain.
- `assembleDebug`: passed.
- APK package identity/version check: passed.
- Manifest no-`INTERNET` permission check: passed.
- APK debug signature verification: passed.
- SHA-256 generation: passed.
- Debug APK and test/lint report artifacts: uploaded.

### Unit-test evidence

The downloaded XML test reports contain exactly 19 tests:
- `ExecutionGateTest`: **9 passed**, 0 failures, 0 errors, 0 skipped.
- `LiveSessionPolicyTest`: **5 passed**, 0 failures, 0 errors, 0 skipped.
- `LocalModelFilePolicyTest`: **5 passed**, 0 failures, 0 errors, 0 skipped.

Total: **19 passed / 19**, with no failures, errors, or skipped tests.

The test-only red run `49777019500` on commit `7fce23248583241d20b7516e3182132432a0f969` failed specifically because `LiveSessionPolicy` and `LocalModelFilePolicy` had not yet been implemented. The final run above passed after those production policy classes were committed. This records the expected red-to-green sequence.

### Lint advisories

The downloaded SARIF report contains four informational/advisory entries:
1. Target SDK 35 is not the latest Android API.
2. Compile SDK 37 is available, while the project remains pinned to compile SDK 36.
3. AndroidX Activity Compose 1.13.0 is available, while the current build uses 1.12.4.
4. `android:dataExtractionRules` applies on Android 12/API 31 and higher; the app has min SDK 30 and should also explicitly provide the legacy `android:fullBackupContent` setting for API 30.

These did not fail the build. The project intentionally retains target SDK 35 and compile SDK 36 for the verified baseline; the API 30 backup-rule advisory should be resolved or explicitly tested in a subsequent small hardening patch.

## Debug APK artifact

- Artifact name: `nexus-skydive-android-alpha-13-debug`
- Artifact ID: `16988571734`
- Artifact ZIP size reported by GitHub: 10,271,793 bytes.
- Artifact ZIP SHA-256 from GitHub and local download: `92693cee2fd69859e145be4c6b5a6bce6d82ab5bd6132761e60ba3840ad5b4b6`.
- APK inside: `NEXUS_Skydive_Android_Alpha13_debug.apk`.
- Package: `com.bochishido.nexus.skydive`.
- App label version: `0.1.0-alpha.13`, versionCode 13.
- Variant: Gradle-generated debug signing, not a production/Play signing key.
- APK bytes: 29,297,474.
- APK SHA-256 verified locally against the embedded `SHA256SUMS.txt`: `5d6d355d1b0db6cc47f7598715b8551b918f557a137e05024a1d1174ddfe4f7f`.

The branch is called alpha.14 as a development line, but this build still identifies as alpha.13 in the APK manifest. Do not distribute or describe it as a new alpha.14 app release.

## Runtime and visual QA boundary

- GitHub-hosted Gradle build and JVM unit tests: **passed**.
- Android emulator installation, launch, screenshot capture and UI inspection: **not verified**. The available ApkRunner local-path upload returned an internal error in this session; no emulator screenshot is claimed.
- Physical HONOR ALI-AN00 / Android 15: **not tested**.
- Local model import, model initialization and real multimodal inference: **not implemented**.
- CameraX, AudioRecord, live streaming ASR, video-file decoding and timestamped A/V fusion: **not implemented**.
- Phone screen observation/action dispatch: remains at the prior low-privilege accessibility lifecycle-only stage.

The successful APK is still a local-first starter application, not a live multimodal AI assistant. The PR remains draft, and no Android feature score is raised by this build alone.
