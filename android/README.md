
# NEXUS Skydive Android

Native Android application module for the NEXUS Skydive Project.

## Alpha.13 foundation scope

This is the first native Android application checkpoint. It provides a phone-first Overview, Device and Activity interface; user-controlled navigation to Android Accessibility Settings; live detection of whether the accessibility service is enabled and connected; user-initiated Android AccessibilityService screenshot capture on API 30+; a memory-only screenshot preview downscaled to a maximum 640-pixel long edge; and a small sanitized in-memory activity log.

The accessibility service is intentionally read-only in this checkpoint. Its service metadata does not request gesture dispatch or window-content retrieval. The app does not request the INTERNET permission. It does not tap, type, launch other apps, connect to NEXUS Core, create tasks, or claim that remote work is running.

## Build

The CI toolchain is pinned to Android Gradle Plugin 9.4.1, Gradle 9.6.0, JDK 17 and compile SDK 36.

From an environment with Android SDK 36 and Gradle 9.6.0 installed, run:

    gradle -p android testDebugUnitTest lintDebug assembleDebug

The debug APK is produced at:

    android/app/build/outputs/apk/debug/app-debug.apk

The CI workflow verifies the APK signature, package identity and absence of an INTERNET permission, then publishes a test APK and SHA-256 sidecar as a GitHub Actions artifact and on the dedicated public android-apk-artifacts branch. The debug APK is a test build, not a Play Store release.

## Device compatibility

Minimum Android is 11 / API 30. The target SDK is API 35. The primary validation target is Android 15 / API 35. Screen capture can fail for secure windows, DRM content, restricted surfaces or OEM-specific behavior. Physical HONOR ALI-AN00 validation is separate from emulator validation.

## Next gates

Core pairing and authenticated RPC, approval-bound task execution, durable local task state, Android Keystore-backed identity, richer diagnostic persistence, controlled browser integration, multimodal processing and physical-device performance testing remain unimplemented. Do not use this alpha for real accounts or consequential actions.
