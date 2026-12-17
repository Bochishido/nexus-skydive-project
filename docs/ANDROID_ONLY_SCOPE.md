# NEXUS Skydive — Android-only, free-first product scope

**Effective checkpoint:** 2026-12-16  
**Canonical repository:** https://github.com/Bochishido/nexus-skydive-project  
**Product:** NEXUS Skydive  
**Integrated foundation:** NEXUS Core 0.33.2  
**Primary target:** HONOR ALI-AN00, Android 15  
**Release track:** Native Android application and installable APK

## 1. Decision

NEXUS Skydive is now developed as an **Android-phone-first product**. The user's Android phone is the only required operator device. The app must be installable and usable directly on the phone without pairing to, connecting to, or depending on a PC.

The project is **free-first and cloud-first**: the default connected intelligence path is NEXUS Core on a user-configured Cloudflare Workers Free account. LiteRT-LM remains an optional on-device fallback for supported models and offline use. No paid API, paid Cloudflare plan, subscription, TinyFish or commercial runner may be required. Free-tier services have independent quotas and availability; never promise indefinite free capacity and never silently fall back to paid usage.

This amendment supersedes the cross-platform expansion goals in older planning documents. It does not rewrite the alpha.12 history or erase work already present in the repository.

## 2. Approaches considered

1. **Native Android app (selected).** Kotlin, Android platform APIs, Jetpack Compose, a user-enabled AccessibilityService, Android Keystore, and on-device durable storage. This is the only approach that can provide the requested installable APK and direct device interaction without requiring a PC at runtime.
2. **Mobile web/PWA.** Lower initial packaging effort, but a web app cannot itself provide the required Android AccessibilityService capabilities or dependable device-level lifecycle integration. Not suitable as the primary application.
3. **PC-hosted agent with Android companion.** Would retain desktop drivers and require a PC or remote computer. This directly conflicts with the user's device constraint and is excluded from the required product.

## 3. Product goals

- A genuine native APK that installs and launches on Android 15.
- A dashboard showing device-access status, session state, approvals, activity, and recovery status.
- Explicit, user-controlled AccessibilityService enablement. The app must never enable it silently.
- Bounded on-device UI observation, with screenshots captured only when requested by an authorized workflow.
- A fail-closed action gate: no action unless the service is connected, the user has explicitly armed a session, the action is in scope, and all required approvals are current.
- A conspicuous emergency stop / user takeover that prevents new dispatches and disarms the session.
- Durable task/checkpoint state and audit history stored on the phone.
- Android Keystore-backed protection for device identity and secrets.
- A cloud-first, replaceable AI-provider interface using the NEXUS Core Worker when configured, with optional local LiteRT-LM inference. The app must remain launchable without a Worker connection and must never silently use a paid provider.
- Reproducible APK builds and automated Android checks using free/open-source tooling where available.
- Evidence from Android emulators and, when physically available, the HONOR ALI-AN00.

## 3.1 Required multimodal AI experience — free-only

The Android product must provide genuine built-in audio and video understanding, not merely file pickers or empty feature screens.

Required user-facing modes:
- Analyze selected local audio and video files.
- Live microphone understanding with streaming speech transcription and sound-event updates.
- Live camera understanding with scene/object updates.
- Combined audio/video understanding with timestamped context, followed by streamed natural-language responses.
- Text, image, audio and video observations must be available in the same assistant conversation/session.
- Live sessions have visible recording/camera indicators and a single emergency stop. No passive always-listening or hidden camera capture.

Free-only runtime policy:
- No paid inference APIs, paid plans, subscriptions or paid hosting.
- Cloud inference is the preferred path through NEXUS Core on Workers Free when the user has configured a Worker and bearer token.
- Local LiteRT-LM is an optional on-device fallback; it must be explicitly selected/available and must continue to work without network access once model assets are installed.
- Model downloads are optional one-time downloads, separate from the APK. Show exact size, source, license/terms, SHA-256, free-space check, pause/resume and delete controls before download.
- The app must remain usable without a local model installed. When Core is unconfigured or unavailable, report that state honestly; use local inference only when it is installed and ready. Never silently switch to any paid provider.
- Do not claim a model is open-source when it is only open-weight or distributed under a custom model license. Disclose each model's exact license/terms.
- Network access is required only for explicit Core requests and user-initiated model downloads. A task description is sent to Core only after the user submits a proposal request. No camera, microphone, video, screen capture or local transcript is uploaded by the current Alpha.17 client.

The initial model/runtime candidate is LiteRT-LM for Android plus Gemma 3n E2B instruction-tuned weights for fused local audio/image reasoning. This is a candidate, not yet a device-qualified choice. Gemma weights use Google's Gemma terms and the model repository is gated behind acceptance; it is not an OSI-approved open-source model license. The current published int4 LiteRT-LM artifact is approximately 3.66 GB, so the APK must not bundle it. The user must be told about this one-time download and the terms before installation.

The audio fast path should use an offline streaming speech recognizer such as sherpa-onnx (Apache-2.0) with voice-activity detection and partial transcript events. Optional lightweight audio-event classification may use MediaPipe Audio Classifier in AUDIO_STREAM mode. These fast paths complement, rather than replace, multimodal reasoning.

Video must be decoded locally. For local video files, use Android media decoding/Media3 frame extraction and audio-track extraction; produce timestamped frame samples and audio windows. For live video, use CameraX ImageAnalysis with a latest-frame backpressure policy and adaptive frame sampling. Do not run a multi-billion-parameter model at camera frame rate. Fuse the sampled visual frames and timestamp-aligned audio/transcript windows into bounded multimodal context.

"Real-time updates" means incremental partial transcripts, sound/scene changes, live session status, timestamped observations, and streaming assistant tokens. It does not mean a network polling loop or guaranteed 30-FPS generative reasoning. The update cadence must adapt to measured inference latency, thermal state, memory pressure and battery budget.

Initial device target: HONOR ALI-AN00 / Android 15. Public device records associate ALI-AN00 with HONOR X50 / Qualcomm SM6450 (Snapdragon 6 Gen 1) and Adreno 710, but the actual device RAM/storage variant and available accelerators must be queried on-device. Do not assume NPU support. CPU/GPU fallback is mandatory, and model quality/latency must be measured on the actual handset before selecting the default model.

Camera and microphone use requires explicit runtime permission and visible user action. For the first live milestone, capture begins only while the app is foregrounded. Background capture is not a requirement until a separately reviewed Android foreground-service design, notification UX, permission behavior, lifecycle tests and OEM restrictions pass. No auto-start after reboot.

## 4. Non-goals and excluded release requirements

The following are not required for the Android release and must not consume primary roadmap capacity:

- Linux/X11, Windows, macOS, or other desktop automation.
- Remote PC control, PC pairing, desktop bridges, or PC-based user workflows.
- Playwright/Chromium desktop automation and its host-side network namespace/proxy stack.
- A paid hosted AI service, paid Cloudflare plan or paid inference fallback. The optional local path remains available without Core deployment.
- Root, ADB, Shizuku, or a computer connection as a prerequisite for normal app use.
- Silent or hidden device control, background surveillance, credential collection, or bypassing Android consent and security controls.

Existing Node, browser, proxy, and X11 code remains in the repository as historical/optional engineering work. It is not deleted in this scope amendment, and it is not counted as Android acceptance.

## 5. Android architecture

### Application layer
Native Kotlin application with Compose UI. Screens are organized around Dashboard, Tasks, Approvals, Activity, and Settings. All controls expose current permission and execution state rather than implying a capability that has not been implemented.

### Device capability layer
A dedicated AccessibilityService is declared with only the capabilities required by an explicit user-approved feature. The user must enable it in Android Settings. The first implementation must fail closed and must not dispatch actions simply because the service is enabled.

Android documents `AccessibilityService.takeScreenshot()` as available from API 30 and requires the service metadata capability `canTakeScreenshot`. Screenshots remain on-device by default. Secure windows, protected content, OEM restrictions, and custom-rendered surfaces may not be capturable. See the official [AccessibilityService API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService).

### Safety and task layer
The Android app maintains a local execution gate. Session state starts disarmed after process start/restart. Service disconnect, permission removal, explicit stop, stale observations, or failed validation all disarm execution. Every consequential action must require an approval bound to the exact action and fresh observation.

NEXUS Core remains the policy and task authority where the connected Core endpoint is available. Android must not silently replace it with a weaker parallel authorization system. The Android/Core transport design must be validated before claiming full Core integration on-device.

### Persistence and secrets
Use Android-native durable storage and Android Keystore-backed keys for the Android implementation. The existing Node encrypted-file vault is useful reference code but is not Android Keystore acceptance. Never persist raw screenshots or sensitive UI contents by default.

### AI and connectivity
The app must start and display its controls without a Worker credential. The primary connected provider is the user-configured NEXUS Core Worker on Cloudflare Workers Free; local LiteRT-LM is optional. Before a Core request, the app must disclose the task content being transmitted, require an explicit user submission, and display connectivity, quota and availability errors. The server enforces a conservative provider-attempt cap and concurrency limit. Token usage is not a Neuron meter, and Cloudflare account billing-plan status cannot be proven by the Android client. No provider secret may be committed to GitHub.

## 6. Ordered implementation sequence

1. Native project and CI: reproducible Android build, dashboard, navigation, unit tests, debug APK artifact.
2. Permission and service lifecycle: accessibility settings handoff, true enabled/connected status, process restart behavior, and fail-closed session gate.
3. Observation: bounded accessibility-tree collection and API-30+ screenshot capture; redact password, OTP, payment and other sensitive values before storage or export.
4. Safe actions: fresh target binding, explicit per-action approval, strict allowlists, cancellation, stop/takeover, and uncertain-dispatch recovery.
5. Durable local state: task journal, checkpoints, idempotency, Android Keystore, backup/restore and crash recovery.
6. Free-first intelligence: provider interface and measured local model/runtime feasibility on the actual target hardware. No placeholder counts as model-backed capability.
7. Validation and release: Android unit/instrumentation tests, API 35/36 emulator runs, APK signature/install/launch checks, Android 15 target-device validation, logs, screenshots, checksums, and reproducible release process.

## 7. Verification levels

Every report labels evidence as one of:
- **Static/source:** code and manifest inspected.
- **Unit:** local logic tests.
- **Build:** APK assembled by Gradle/CI.
- **Emulator:** installed and exercised on a named Android emulator/API level.
- **Physical device:** installed and exercised on HONOR ALI-AN00 / Android 15.
- **Inconclusive/blocked:** the check could not be run or required evidence is absent.

A passing Node/X11/desktop test does not prove Android behavior. A successful APK build does not prove AccessibilityService behavior. Emulator evidence does not prove HONOR firmware compatibility.

## 8. Scope and score control

The alpha.12 **68/100** score belongs to the previous wider Skydive/Core engineering register. It remains historical and is not re-labelled as Android completion. The new Android-only acceptance register is separate, starts at **0/100**, and awards points only when Android-specific criteria pass. The score cannot be increased by renaming old desktop tests or treating source placeholders as completed functionality.

## 9. Current baseline

Repository inspection on 2026-12-16 found no Android module, Kotlin/Java Android source, Gradle build, APK, or Android test project on `main`. The container has Java 21 and Kotlin CLI 1.9.0, but no Android SDK, Gradle executable, `adb`, or `android.jar`. Therefore, local APK compilation and physical-device testing are blocked in this container. Android compilation is delegated to a pinned, free/open-source GitHub Actions build workflow; its result must be inspected before an APK is claimed.


## 12. Alpha.17 cloud-first amendment

The later product decision changes the earlier local-first preference: **Cloudflare Workers Free via NEXUS Core is the default connected path, with on-device LiteRT-LM as an optional offline path.** This amendment does not authorize paid hosting, paid Workers plans, automatic BYOK or paid model fallback.

Alpha.17 source adds:
- HTTPS-only Core Worker endpoint validation; no arbitrary URL paths, query strings, userinfo or nonstandard ports.
- Bearer-token authentication and redirect blocking.
- AES-GCM encrypted Core endpoint/token storage using a non-exportable Android Keystore key.
- Authenticated /api/connection diagnostics, which do not run inference.
- User-submitted /api/plan requests, with local structure checks and a proposal-only result. Android has no plan-step executor.

The existing Durable Object admission gate is separate from Cloudflare's neuron quota: default 8 provider attempts per UTC day (hard max 10), at most 2 concurrent calls. It counts attempts, not Neurons. Once a provider call is dispatched, the attempt is consumed even if the provider later errors. A task may make multiple calls, each with its own reservation. Cloudflare's account-level 10,000-Neuron/day Free allocation is authoritative; no conversion from token counts is claimed. The pricing page says limits reset at 00:00 UTC, but an open Cloudflare documentation issue reports resets not restoring service on two accounts. Do not promise an exact provider reset time.

Deployment must be verified in Cloudflare itself: Workers Free plan, Workers AI binding enabled, no paid model, no Paid plan, no BYOK/prepaid fallback. NEXUS cannot remotely prove an account's billing plan or prevent an account owner from upgrading the Cloudflare account. No Worker is deployed to the user's account by the Alpha.17 source change.

Alpha.17 Android CI and account/device runtime acceptance are tracked separately; this amendment does not award any physical-device acceptance points.
