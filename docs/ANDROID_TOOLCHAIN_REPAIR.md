
# Android toolchain repair — 2026-12-16

## Verified failure

The latest run on the Android-only development branch failed at Gradle task checkDebugAarMetadata. It was using Android Gradle Plugin 8.13.2, Gradle 8.13 and compile SDK 36. The resolved AndroidX Compose Material3 ripple and AndroidX Core 1.19.0 artifacts require compile SDK 37; AndroidX Core 1.19.0 also declares Android Gradle Plugin 9.1.0 or newer. No Kotlin compilation or APK packaging result was produced by that run.

## Repair

- Upgrade Android Gradle Plugin to 9.4.1.
- Use the required Gradle 9.6.0 distribution.
- Compile against API 37, which AGP 9.4 supports.
- Keep target SDK 35 for the Android 15 reference device. Compile SDK and target SDK are separate decisions.
- Use AGP built-in Kotlin. Remove the separate org.jetbrains.kotlin.android plugin to avoid the Kotlin plugin conflict introduced by AGP 9.0+. Keep the Compose compiler plugin at Kotlin Gradle Plugin 2.3.0.
- Use SDK Build Tools 36.0.0, the default supported by AGP 9.4.
- Add the missing ExecutionGate.observe implementation required by the committed observer regression test.
- Wire the Activity to the state observer and close its subscription on destruction.
- Disarm the gate when Android unbinds or destroys the AccessibilityService.

## Evidence limits

This repair is not accepted until the next GitHub Actions run completes unit tests, lint, APK assembly, package/permission checks, signature verification and checksum generation. Emulator and physical-device installation remain separate gates.
