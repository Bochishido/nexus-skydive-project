# NEXUS Skydive — Android application

This folder contains the native Android application track. It is the primary user-facing product target from the Android-only scope amendment.

## Product constraints

- Target device: HONOR ALI-AN00, Android 15.
- Minimum Android API: 30 (Android 11) for the first API 30+ screenshot-capable service path.
- No PC connection, desktop agent, ADB, root, or Shizuku is required for normal phone use.
- Free-first: no paid AI service or cloud endpoint is required for app startup or the initial local control shell.
- AccessibilityService is explicitly user-enabled. It does not silently enable itself.
- The first vertical slice is a status/dashboard and fail-closed session gate. It does not yet observe screens or dispatch device actions.

## Build

The CI workflow uses a pinned Gradle distribution with open-source/basic caching and an Android SDK installed on the GitHub-hosted runner. From a machine with Android SDK 36 and Gradle 8.13 installed:

```sh
gradle -p android testDebugUnitTest lintDebug assembleDebug
```

The debug APK is produced at:

```
android/app/build/outputs/apk/debug/app-debug.apk
```

The local editing container currently lacks the Android SDK and Gradle, so a local APK build cannot be claimed. GitHub Actions is the build authority for this track until a local/Android Studio build environment is available.

## Current scope

See [Android-only product scope](../docs/ANDROID_ONLY_SCOPE.md) and [Android-only acceptance register](../docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md).

Do not treat the presence of a service declaration or dashboard control as proof of screen observation, action dispatch, AI inference, or device compatibility.
