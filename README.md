# NEXUS Skydive Project

**NEXUS Skydive Project** is the canonical NEXUS repository. The active product direction is **Android-only, phone-first, and free-first**. NEXUS Core remains the integrated policy, task, approval, audit, and persistence foundation.

**Primary device:** HONOR ALI-AN00 · Android 15  
**Android app track:** native Kotlin / Jetpack Compose · installable APK  
**Current Android acceptance:** **0/100** until Android-specific implementation and runtime evidence pass.

> The existing Skydive **0.1.0-alpha.12** and NEXUS Core **0.33.2** checkpoint is preserved. Its previously reported 68/100 score belongs to the earlier cross-platform engineering register; it is historical and is not Android completion or production readiness.

## Current product direction

- The Android phone is the only required operator device. Normal operation must not need PC pairing, remote desktop, ADB, root, or Shizuku.
- Native Android UI, user-enabled AccessibilityService, local task and approval controls, explicit emergency stop, durable phone-side state, and Android Keystore are the primary implementation path.
- Free/open-source tools and local/on-device processing are preferred. No paid API, paid cloud, TinyFish, or subscription is a mandatory dependency.
- The first Android slice is deliberately low-privilege: it reports the AccessibilityService connection and exercises a fail-closed safety gate. It does not yet read screen contents, capture screenshots, dispatch gestures, run AI inference, or execute tasks.
- Existing Node, browser, proxy, network-namespace, and Linux/X11 code is retained as historical/optional engineering. Those PC/desktop paths are not Android release requirements.

See [Android-only product scope](docs/ANDROID_ONLY_SCOPE.md), [Android acceptance register](docs/ANDROID_ONLY_ACCEPTANCE_REGISTER.md), and the current [Android app README](android/README.md).

## Repository composition

- `android/` — Primary native Android application and Gradle build.
- `core/` — Recovered NEXUS Core 0.33.2 source and selected Skydive integration.
- `skydive/` — Existing alpha.12 Node computer-use runtime, drivers, RPC, tests and historical documentation. Retained; not the phone UI.
- `docs/` — Product scope, acceptance criteria, architecture and operator guidance.
- `qa/evidence/` — Historical alpha.12 Core/Skydive test logs and reports.
- `provenance/` — Upstream archive integrity and Project Singularity migration provenance.
- `release/0.1.0-alpha.12/` — Immutable historical source package, QA report, release manifest and Git-history snapshot.
- `.github/workflows/` — Existing Node/Core CI plus Android build/test workflow.

The former [NEXUS Project Singularity archive repository](https://github.com/Bochishido/NEXUS-project-singularity-) remains a legacy source/provenance location. The canonical development repository is this **NEXUS Skydive Project** repository.

## Android build and verification

The Android workflow uses GitHub-hosted runners, a pinned Gradle distribution, Android SDK 36, and open-source/basic Gradle caching. On a local machine with Android SDK 36 and Gradle 8.13:

```sh
gradle -p android testDebugUnitTest lintDebug assembleDebug
```

The debug APK output path is:

```
android/app/build/outputs/apk/debug/app-debug.apk
```

The current editing container has Java 21 and Kotlin CLI 1.9.0, but no Android SDK, Gradle executable, `adb`, or `android.jar`. Therefore, the APK must be built and verified by the Android GitHub Actions workflow; physical HONOR testing remains a separate check.

## Historical Core/Skydive checks

The previous alpha.12 source includes independently verified Node/Core test suites and Linux/X11 and network-isolation evidence. These checks remain useful for regression and provenance, but none substitutes for Android unit, emulator, APK-install, AccessibilityService, or physical-device acceptance.

Useful historical repository checks from the root include:

```sh
npm run check:skydive
npm run check:strict
npm run check:durable
npm run check:integration
npm run check:core
npm run check:agent-workflow
npm run check:native-model
npm run check:native-v019
```

The original Core 0.33.2 ZIP was 3,493,622 bytes and its recorded SHA-256 is `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`. The pristine Core baseline passed 642/642 and post-integration suites passed 645/645, as recorded in the alpha.12 QA evidence.

## Safety and release boundaries

Core remains the authority for task policy, approvals, audit, idempotency, and checkpoints where Core integration is active. Android must not create a weaker parallel authorization authority. A local Android control gate is only one layer: every future action must also validate task scope, exact approval, observation freshness, target identity, and recovery state.

The app is not production-ready. Android screen observation, safe actions, durable Android storage/Keystore, local or free-first model inference, emulator/device validation, independent security review, and signed release acceptance remain open until the evidence register says otherwise.
