# NEXUS Skydive Alpha.15 — local inference hardening

**Date:** 2026-12-16  
**Branch:** `feature/android-live-alpha14`  
**Device target:** HONOR ALI-AN00 / Android 15  
**Product:** Android-only, free-only inference path, local-first

## Implemented

- Bounded response accumulator keeps only model-authored `Role.MODEL` text, ignores user/tool messages, preserves UTF-16 surrogate pairs, and distinguishes completed, empty, truncated and interrupted output.
- Unit tests use a pure Kotlin role/text-parts seam. This avoids instantiating LiteRT-LM's Java 25 bytecode `Message` classes in the Java 17 host JVM.
- LiteRT-LM Android 0.20.1 Engine/Conversation calls execute on a dedicated single-thread coroutine dispatcher.
- Diagnostic streaming caps output at 256 tokens.
- Stream cancellation calls native `Conversation.cancelProcess()`; the cancelled Conversation is disposed and replaced before another request.
- The runtime is retained in a ViewModel across Activity configuration changes; final cleanup is asynchronous off the main thread.
- RAM and allocatable private-storage diagnostics, low-memory guard and OOM messaging.
- Android 11 legacy backup exclusions added alongside Android 12+ extraction rules.
- Alpha.15 app versionName `0.1.0-alpha.15`, versionCode 15.

## Verified Android CI on source commit 81d3fac

Android push workflow run [#49821126455](https://github.com/Bochishido/nexus-skydive-project/actions/runs/49821126455) completed successfully on source commit `81d3fac63572116330298ddd35498524ec33a433`.

- Kotlin compilation: passed.
- Unit tests: **42 passed**, 0 failures, 0 errors, 0 skipped.
- Lint: completed with **4 findings**:
  - target SDK 35 is not the latest (OldTargetApi).
  - compile SDK 36 has SDK 37 available (GradleDependency).
  - activity-compose 1.12.4 has 1.13.0 available.
  - kotlinx-coroutines-android 1.10.2 has 1.11.0 available.
- APK assembly and identity checks passed.
- Package: `com.bochishido.nexus.skydive`.
- Version: `0.1.0-alpha.15`; versionCode 15.
- Min SDK 30, target SDK 35, compile SDK 36.
- No `INTERNET` permission.
- APK Signature Scheme v2 verification passed; debug certificate (not production signing).
- APK artifact uploaded as `nexus-skydive-android-alpha-15-debug`.
- Reports uploaded as `nexus-skydive-android-alpha-15-test-reports`.

### APK artifact inspection

Source checkpoint: `81d3fac63572116330298ddd35498524ec33a433`  
APK: `NEXUS_Skydive_Android_Alpha15_debug.apk`  
Size: **89,552,404 bytes** (about 85.4 MiB)  
SHA-256: `3676c3506176ac0654427a5e32700ecbc66a7498026b78bef59253ff6989a5de`  
GitHub artifact ZIP digest: `sha256:61d9171a43e163a5b90bf570358b8fb2f62da1e0ea37fdf9d411976465fc2b20`

The archive was downloaded and inspected. The embedded SHA256SUMS entry matches an independently computed checksum for the extracted APK. BUILD_INFO confirms package/version/SDK/toolchain/signing details.

### Toolchain and lint decisions

Pinned build remains JDK17 / AGP9.4.1 / Gradle9.6.0 / Compose BOM2026.06.01 / compileSdk36 / targetSdk35 / LiteRT-LM0.20.1. The four remaining findings were reviewed and left unchanged because target/compile SDK and major library upgrades require their own compatibility/device validation; they are not build blockers. The CI runner additionally prints SDK Manager and Node/Gradle lifecycle deprecation notices; these are not Android lint findings.

## Final shutdown-race fix

Commit `87c3e3b7419547bc90e98ea645bd058ae72c90e5` changes cancellation handling so the request handler still calls native `cancelProcess()` and disposes the active Conversation even when Activity/runtime shutdown has already begun. Shutdown waits on the same request mutex and then closes the Engine after native generation has been stopped. This final source change is **pending its own Android CI rerun**; the verified APK above predates it.

## Real-model and Android runtime boundary

- The app has not yet been installed/launched successfully on the Android 15 cloud device or HONOR ALI-AN00. A cloud Android15 session could start earlier, but APK upload host DNS failed; a later device session expired before a successful install.
- No actual `.litertlm` model file has been supplied/imported and no real model-authored response has been observed.
- Model compatibility, parser behavior, inference latency, peak memory, thermals, battery and physical HONOR compatibility remain unverified.
- Gemma 3n E2B int4 is still a candidate only; weights are separately gated, multi-gigabyte and governed by Gemma terms. No weights are in Git or APK.
- CameraX, microphone/AudioRecord, ASR, video decoding and timestamped A/V fusion are not implemented in this phase.

## Manual on-device acceptance

1. Install the final APK from the final successful workflow for the latest source commit.
2. Obtain an actual compatible `.litertlm` asset from an official source and accept its own terms.
3. Import and verify SHA-256; initialize LiteRT-LM.
4. Run the text smoke test; require normal completion with model-authored text.
5. Cancel a longer generation; verify native generation stops.
6. Immediately run a second prompt to prove fresh Conversation recovery.
7. Rotate Activity during idle and active inference to verify ViewModel retention and teardown.
8. Capture screenshots and sanitized Logcat; repeat on HONOR ALI-AN00 and measure RAM, storage, thermal state, latency and battery.
