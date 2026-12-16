
# Android toolchain repair — 2026-12-16

## Verified failures

The latest Android build attempt on the development branch failed at Gradle task checkDebugAarMetadata. It used Android Gradle Plugin 8.13.2, Gradle 8.13 and compile SDK 36. The resolved Compose Material3 ripple 1.5.0 and AndroidX Core 1.19.0 artifacts require compile SDK 37; AndroidX Core 1.19.0 also declares Android Gradle Plugin 9.1.0 or newer. No Kotlin compilation or APK packaging result was produced.

The next repair raised AGP to 9.4.1 and Gradle to 9.6.0, but the GitHub SDK Manager then failed because the requested platforms;android-37 package was not present in its published package index. That run stopped before Gradle started.

## Current repair attempt

- Use Android Gradle Plugin 9.4.1 with Gradle 9.6.0 and JDK 17.
- Keep compile SDK 36 and target SDK 35 for the Android 15 reference device.
- Keep SDK Build Tools 36.0.0, the default supported by AGP 9.4.
- Use a known earlier stable Compose BOM (2026.09.00) and AndroidX Activity Compose 1.12.4 rather than resolving the newer Material3 1.5.0 / Core 1.19.0 dependency set that triggered the API-37 metadata requirement.
- Use AGP built-in Kotlin. Remove the separate org.jetbrains.kotlin.android plugin; AGP 9.0+ already provides Kotlin support. Keep the Compose compiler plugin at Kotlin Gradle Plugin 2.3.0.
- Implement ExecutionGate.observe, which was called by a committed observer regression test but was absent from ExecutionGate.kt.
- Wire the Activity to the gate state observer and close its subscription on destruction.
- Disarm the gate when Android unbinds or destroys the AccessibilityService.

## Acceptance boundary

This repair attempt is not accepted until the next GitHub Actions run completes unit tests, lint, APK assembly, package and permission checks, signature verification and checksum generation. Emulator and physical-device installation remain separate gates.
