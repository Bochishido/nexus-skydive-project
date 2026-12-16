
# NEXUS Skydive — Android application

This folder contains the native Android application track and is the primary user-facing product target.

## Product constraints

- Target device: HONOR ALI-AN00, Android 15.
- Minimum Android API: 30.
- No PC connection, desktop agent, ADB, root, or Shizuku is required for normal phone use.
- Free-first: no paid AI service or cloud endpoint is required for app startup or the initial local control shell.
- AccessibilityService is explicitly user-enabled. It does not silently enable itself.
- The current vertical slice reports accessibility permission and service lifecycle state and provides a process-local fail-closed session gate.
- The current service does not inspect on-screen text, collect screenshots, dispatch gestures, tap, type, or launch other apps.
- The session gate is not a complete authorization policy; no action dispatcher is exposed in this build.

## Build

The CI toolchain uses Android Gradle Plugin 9.4.1, Gradle 9.6.0, JDK 17, compile SDK 36 and target SDK 35. Compose is pinned to the 2026.09 stable BOM and AndroidX Activity Compose 1.12.4 so the selected dependency graph remains compatible with the available API 36 SDK package.

From an environment with Android SDK 36 and Gradle 9.6.0 installed, run:

    gradle -p android testDebugUnitTest lintDebug assembleDebug

The debug APK is produced at:

    android/app/build/outputs/apk/debug/app-debug.apk

The workflow checks unit tests and lint, builds the APK, verifies package identity and APK signature, checks the manifest permission boundary, computes SHA-256, and uploads a GitHub Actions artifact. On push, it also publishes a test-only APK to the public android-apk-artifacts branch for emulator QA. This is a debug build, not a Play Store release.

## Acceptance status

See the Android-only acceptance register and the workflow evidence. A successful build does not establish emulator installation, physical HONOR compatibility, working screenshot capture, task execution, Core pairing, AI inference, or production security.

The next Android milestone is bounded, explicitly requested screen observation. It must be implemented only after the current build gate passes and must retain fail-closed execution behavior.
