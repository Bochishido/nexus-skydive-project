# Android Reference Audit — NEXUS Skydive Phase 7

**Reviewed:** 15 December 2026 (Asia/Yangon)  
**Reference:** [joungminsung/OpenPhoneUse](https://github.com/joungminsung/OpenPhoneUse)  
**Inspected branch HEAD:** `c0a2072922adab16e24323a1fd0fb759bee9392a` (14 December 2026)  
**License:** MIT, copyright 2026 joungminsung. This document records architecture observations only; no OpenPhoneUse source code has been copied into NEXUS Skydive.

## Decision

For the first Android UI-control adapter, use a narrowly scoped **Android AccessibilityService** as the device capability boundary. Use its API 30+ `takeScreenshot()` method for the initial visual snapshot path when the user has enabled the service and the service metadata declares `canTakeScreenshot`. Do **not** make MediaProjection the default screen-capture implementation for this first phone-control slice.

MediaProjection remains a separate, later capability for use cases that genuinely require a MediaProjection session. It brings a distinct user-consent token and foreground-service lifecycle and must not be introduced merely because it is the familiar screen-recording API.

This decision is based on the current OpenPhoneUse source and the Android API reference, not on an assumption that all Android windows can always be captured. Secure windows, restricted content, OEM behavior and non-accessible custom-rendered surfaces can still limit results.

## Verified source facts

| Surface | Current reference source | Observed design |
|---|---|---|
| Android app build | `app/build.gradle.kts` | Kotlin/Compose application; `minSdk=30`, `targetSdk=36`, `compileSdk=37` at reviewed HEAD. |
| Service declaration | `app/src/main/AndroidManifest.xml` | Declares a user-enabled `AccessibilityService` protected by `BIND_ACCESSIBILITY_SERVICE`; app has no hidden root/ADB dependency. |
| Service configuration | `app/src/main/res/xml/accessibility_config.xml` | Declares interactive-window retrieval, gesture capability, window-content access and screenshot capability. |
| Device action layer | `app/src/main/java/com/phoneuse/service/AccessibilityDeviceController.kt` | Routes actions through the service; re-resolves the node immediately before click; uses `dispatchGesture`; supports scroll, text entry and global actions. |
| Screen capture | `AccessibilityDeviceController.takeScreenshotOnce()` | Calls `AccessibilityService.takeScreenshot(Display.DEFAULT_DISPLAY, executor, callback)`; wraps the returned hardware buffer and creates a bitmap off the main thread. Screenshot timeout is bounded; a too-short interval error receives one delayed retry. |
| UI tree | `app/src/main/java/com/phoneuse/service/AccessibilityTreeReader.kt` | Traverses interactive windows under a node/time budget, excludes the keyboard and its own overlay, and records a window ID + child path. Nodes are re-resolved before actions with a structural/positional fallback. |
| Confirmation boundary | `app/src/main/java/com/phoneuse/agent/ConfirmPolicyGate.kt` and `risk/` | User confirmations are handled separately from raw device operations. Risk policy is implemented in the reference agent runtime and must not be copied as NEXUS authority. |

## Android API facts checked

- `AccessibilityService.takeScreenshot()` was added in API level 30 and requires the accessibility service metadata capability `canTakeScreenshot`. See [Android AccessibilityService API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#takeScreenshot(int,java.util.concurrent.Executor,android.accessibilityservice.AccessibilityService.TakeScreenshotCallback)).
- `dispatchGesture()` requires the service metadata capability `canPerformGestures`. UI-tree inspection requires `canRetrieveWindowContent`; access to all interactive windows additionally requires the relevant interactive-window flag. See [Android AccessibilityService API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService) and [Create an accessibility service](https://developer.android.com/guide/topics/ui/accessibility/service).
- `takeScreenshot()` returns a `ScreenshotResult`; Android documents wrapping its hardware buffer to create a bitmap. It does not guarantee that every app's protected or custom-rendered contents will be available.

## NEXUS implementation boundary

NEXUS must not import the entire OpenPhoneUse application or its agent loop. Its current app/runtime, provider routing, model orchestration, task journal and confirmation rules are separate product decisions. Reuse only narrow Android platform techniques and independently reviewed utility code, with MIT notices preserved if source is later copied.

The planned NEXUS phone adapter should expose a small capability interface:

- `getServiceStatus()` — enabled, connected, capture-capable and gesture-capable states; never infer enabled status from a saved preference alone.
- `observeScreen()` — bounded accessibility tree plus optional ephemeral screenshot bytes, with secure/password/OTP fields redacted before leaving the device.
- `performAction()` — accepts only a validated, approved action bound to a fresh observation sequence and target token; resolves the live node again immediately before use.
- `launchAllowedApp()` — accepts only installed package IDs already in the per-session allowlist.
- `stopAndTakeOver()` — immediately prevents new dispatches and cancels queued work; in-flight system gestures are reported as uncertain until a new observation reconciles them.

The local bridge must be a bound service or another authenticated local IPC mechanism. Do not expose an unauthenticated LAN listener. Device pairing should issue short-lived task-scoped authorization; do not put bearer secrets in an exported intent or model prompt.

## Device-specific validation still required

No code in this audit has been installed on the user's HONOR ALI-AN00. The following remain unverified on Android 15 / HONOR firmware:

1. Accessibility service enable/disable and reconnect after process death.
2. `takeScreenshot()` behavior in Settings, browser, messaging, video, secure/DRM and custom-rendered apps.
3. Screen dimensions, density, display rotation and multi-window transitions.
4. Target re-resolution while lists animate, keyboards appear, dialogs cover targets or the user touches the screen.
5. HONOR background/battery policies, service lifecycle, thermal behavior and sustained resource use.
6. Immediate Stop / Take Over behavior and whether an already-dispatched gesture needs explicit reconciliation.

These tests require the actual target phone. A cloud emulator or a fake service does not establish device compatibility.

## License handling

The inspected `LICENSE` file is MIT. If NEXUS later copies any substantial OpenPhoneUse source, the original copyright and MIT license notice must be included in the relevant source/package distribution. The current prototype contains no copied OpenPhoneUse code.
