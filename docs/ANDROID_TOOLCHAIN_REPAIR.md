
# Android toolchain repair — 2026-12-16

## Verified failures

The initial Android build attempt failed at Gradle task checkDebugAarMetadata. It used Android Gradle Plugin 8.13.2, Gradle 8.13 and compile SDK 36. The resolved AndroidX Core 1.19.0 dependency requires a newer Android Gradle Plugin; the initially resolved Compose artifacts also require API 37.

The next repair raised AGP to 9.4.1 and Gradle to 9.6.0, but the GitHub SDK Manager did not publish platforms;android-37 in its package index. That run stopped before Gradle started.

The following build used the available Android SDK 36, AGP 9.4.1 and Gradle 9.6.0 but failed AAR metadata because the Compose BOM 2026.09.00 resolved Compose 1.12.1. All 11 reported Compose artifacts require compile SDK 37.

## Current repair attempt

- Use Android Gradle Plugin 9.4.1 with Gradle 9.6.0 and JDK 17.
- Keep compile SDK 36 and target SDK 35.
- Keep SDK Build Tools 36.0.0.
- Pin Compose BOM 2026.06.01, which maps Compose animation/foundation/runtime/UI to 1.11.4. Compose 1.12 began its compile SDK 37 transition at 1.12.0-alpha01.
- Keep AndroidX Activity Compose 1.12.4.
- Use AGP built-in Kotlin. Remove the separate org.jetbrains.kotlin.android plugin; keep the Compose compiler plugin at Kotlin Gradle Plugin 2.3.0.
- Implement ExecutionGate.observe, which was called by a committed observer regression test but was absent from ExecutionGate.kt.
- Wire the Activity to the gate state observer and close its subscription on destruction.
- Disarm the gate when Android unbinds or destroys the AccessibilityService.

## Acceptance boundary

This repair attempt is not accepted until the next GitHub Actions run completes unit tests, lint, APK assembly, package and permission checks, signature verification and checksum generation. Emulator and physical-device installation remain separate gates.
