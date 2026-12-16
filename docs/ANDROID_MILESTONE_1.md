
# Android milestone 1 — native device foundation

Target checkpoint: NEXUS Skydive 0.1.0-alpha.13  
Primary runtime: Android 11+; validation target Android 15 / API 35  
Disposition: implementation foundation only; not an integrated computer-use release.

## Architecture boundary

The native Android application is an independent android/ Gradle project. It does not replace the existing Node.js Skydive gateway or NEXUS Core policy/control-plane source. The current gateway remains the canonical policy and durable-execution implementation; a later Android RPC adapter must integrate with those contracts instead of creating a competing approval authority.

## Implemented in this milestone

- Native phone-first Overview, Device and Activity screens.
- User-controlled jump to Android Accessibility Settings.
- Runtime detection of the declared accessibility service.
- Read-only screenshot capture through AccessibilityService.takeScreenshot() when the user has enabled and Android has connected the service.
- A bounded in-memory preview with a 640-pixel maximum long edge.
- Unit tests for the API-level, explicit opt-in and live-connection gates.
- Android CI to run unit tests and lint, build a debug APK, verify its signature and package identity, compute SHA-256, and publish a test artifact.

## Explicit restrictions

The service declares canTakeScreenshot=true, canRetrieveWindowContent=false and canPerformGestures=false. No node text is read, no touch/keyboard/app-launch action is exposed, and there is no network permission in this build. Screenshot pixels are not written to disk or transmitted. The user must enable the accessibility service manually in Android Settings.

Android may refuse screenshots for secure or restricted windows. A successful emulator capture does not prove compatibility with every app or OEM firmware.

## Acceptance criteria

1. testDebugUnitTest, lintDebug and assembleDebug pass in GitHub Actions.
2. apksigner verify accepts the generated APK.
3. APK metadata reports package com.bochishido.nexusskydive and version 0.1.0-alpha.13.
4. The manifest does not declare android.permission.INTERNET.
5. The app installs and launches in an Android 15 emulator; Overview, Device and Activity are visually inspected.
6. Accessibility service setup is user-mediated; screenshot capture is attempted only after the service is enabled and connected.
7. Logcat and crash inspection show no release-blocking app exception during the smoke workflow.

Physical HONOR ALI-AN00 Android 15 acceptance is not claimed unless the actual handset is available and tested. Passing this milestone does not complete the Android milestone in the project completion register.
