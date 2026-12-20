# NEXUS Skydive — Android-Only, Free-First Product Scope

> **Historical scope record.** This revision records the earlier local-first direction and is retained for provenance. The later approved Alpha.17 amendment in [ANDROID_ONLY_SCOPE.md](ANDROID_ONLY_SCOPE.md) supersedes it for connected intelligence: NEXUS Core on a user-configured Workers Free endpoint is the cloud-first connected route, while LiteRT-LM remains the optional on-device/offline route. The Android phone remains authoritative for local permissions, task persistence, device-action approvals, stop and local execution. No paid fallback is permitted.

**Scope revision:** 0.2  
**Approved direction:** 16 December 2026 (Asia/Yangon)  
**Canonical repository:** `Bochishido/nexus-skydive-project`  
**Current source checkpoint:** NEXUS Core 0.33.2 + Skydive 0.1.0-alpha.12  
**Primary runtime target:** Android phone, with HONOR ALI-AN00 / Android 15 as the first physical-device target.

## 1. Product direction

NEXUS Skydive is an **Android-phone-first personal AI assistant with controlled phone-computer-use and built-in multimodal understanding**. The phone is the product runtime, the control surface, and the primary execution environment.

The user does not own or need a PC for normal use. A PC, remote desktop, USB debugging session, ADB host, Shizuku host, Linux/X11 machine, or desktop automation runner must not be required to install, configure, or use the product.

The product must be useful without a paid subscription, paid API key, paid inference endpoint, or paid automation service. Its default path is on-device and local-first. Network access may be used for explicitly requested downloads, updates, or optional user-selected services, but paid cloud inference must never be an implicit fallback.

This scope supersedes the desktop-inclusive Phase 10 completion roadmap as the **current product acceptance target**. It does not delete or invalidate the alpha.12 source, test evidence, or historical 68/100 score. That score measured a different, desktop-inclusive scope and is not comparable to the new Android-only register below.

## 2. Non-negotiable user requirements

1. **Android phone only.** The required control device is the phone itself. Native desktop/X11 control, Windows/macOS/Linux control, PC pairing, remote desktop, and multi-device computer-use are out of scope.
2. **Free by default.** No paid APIs, subscriptions, TinyFish, paid plugins, or mandatory cloud accounts. No hidden metered fallback. Do not incur charges on the user's behalf.
3. **Local-first.** Core UI, settings, task state, approvals, logs, safety controls, and supported model inference must work on-device. The app must remain useful when offline; state clearly which optional feature requires a network.
4. **Built-in multimodal capability.** The target product includes user-consented image/screenshot understanding, audio capture and understanding, video/frame understanding, and incremental/near-real-time updates. These must invoke real model or signal-processing pipelines—not demo buttons or placeholder text.
5. **Phone control with explicit consent.** Android accessibility, screenshot, microphone, camera, and any screen-capture permissions must be requested through the platform's normal consent/settings flows. A visible stop/takeover control must always remain available during a control session.
6. **HONOR-first QA.** Emulator tests are useful but do not prove compatibility with HONOR ALI-AN00 / Android 15. Physical-device validation is a required release gate and must be reported separately.
7. **No workstation dependency.** Building and CI may use a free hosted runner, but the user must be able to download and install the delivered APK directly on the phone without connecting it to a computer.

## 3. Required architecture

The target architecture is a self-contained Android application:

```text
NEXUS Skydive Android app
  ├─ Native UI: dashboard, assistant, tasks, approvals, logs, settings
  ├─ Android capability layer
  │    ├─ AccessibilityService: bounded UI tree, target resolution, gestures
  │    ├─ Screenshot capture: supported Android accessibility API
  │    ├─ Camera / microphone: explicit, visible, session-scoped capture
  │    └─ App lifecycle, notifications, permissions, battery/thermal status
  ├─ Local NEXUS task runtime
  │    ├─ task/session state, policy, approval, audit, idempotency
  │    ├─ checkpoints, cancellation, recovery and emergency stop
  │    └─ encrypted local storage and Android Keystore integration
  ├─ Multimodal pipeline
  │    ├─ image and screenshot understanding
  │    ├─ audio input, transcription and audio-event understanding
  │    ├─ video input, bounded frame sampling and temporal summaries
  │    └─ streaming/incremental status and user-visible progress
  └─ Free-first model adapter
       ├─ on-device supported model APIs
       ├─ optional downloaded open-weight models
       └─ optional user-enabled free service adapters (never paid by default)
```

### Core integration decision — must be resolved before implementation claims

The current Core and Skydive execution code is predominantly Node.js/Python and is not an Android application. The current repository does not contain a Kotlin Android app, Gradle project, Android manifest, or APK. A Node-based Core service running on a PC or another host is **not** an acceptable mandatory runtime under this scope.

The initial runtime audit is complete. The existing `NexusControlPlane` is a Cloudflare Durable Object and depends on Cloudflare-specific storage/transaction/lifecycle APIs; the current Skydive durable store depends on Node built-ins including `node:sqlite`, `node:fs`, and `node:crypto`. Neither can be copied unchanged into an Android app. The accepted direction is a native Kotlin **phone-local Mobile Core Runtime** implementing the bounded task, policy, approval, idempotency, audit, checkpoint, cancellation, and recovery profile required by Skydive. Its behavior must be parity-tested against versioned schemas and golden vectors from the existing Core implementation. See [ADR-0001: Phone-local NEXUS runtime for Android](ADR-0001-ANDROID-LOCAL-RUNTIME.md). This is an architecture decision only; until the mobile runtime is implemented and tested, Android Core integration remains blocked.

### Android control boundary

Use Android's user-enabled `AccessibilityService` for supported UI-tree observation and gestures. Use `AccessibilityService.takeScreenshot()` only when the device/API and service declaration support it. The Android reference audit in `skydive/ANDROID_REFERENCE_AUDIT.md` remains useful, but it is research—not evidence of a NEXUS implementation.

No root, ADB, Shizuku, PC relay, hidden accessibility enablement, or unauthorized capture. Secure windows, DRM-protected content, custom-rendered surfaces, and apps that restrict accessibility may not be readable or controllable. These limitations must be shown honestly in the UI.

Camera and microphone capture must be explicit and session-scoped. Video understanding should use bounded frame sampling and timestamped audio/frame segments rather than attempting unbounded full-rate vision inference on the phone. "Real-time" acceptance means observable incremental updates within a measured latency/resource budget; it does not mean promising 30 FPS model inference.

## 4. Free-first model and inference policy

The default inference route is on-device. The app must detect model/API availability at runtime and display which capability is actually available on the current phone. Never assume Gemini Nano/AICore is supported on every Android device or on the HONOR target.

Potential implementation options to qualify—not pre-approved assumptions—include:

- Android ML Kit GenAI / AICore where the device and requested capability are supported.
- Android on-device speech recognition where offline recognition is actually available and language support has been checked.
- LiteRT, MediaPipe, ONNX Runtime Mobile, or other reviewed mobile runtimes for compatible open-weight models.
- A compact local vision/audio model selected only after measuring APK size, model download size, RAM, thermal load, battery drain, latency, and licence.
- Optional cloud/free-tier adapters only when the provider has a verifiable current free allowance, the user explicitly enables it, the app shows its quota/data terms, and it cannot silently spend money.

A model being open-weight does not automatically mean its hosted inference is free. A free tier is not unlimited and can change. Model licences, redistribution rights, language coverage, offline behavior, and device compatibility must be recorded.

**No automatic paid fallback.** When a local capability is unavailable, the app must say so and offer a supported local alternative or an explicitly user-enabled free service. It must never call a paid endpoint without an explicit, informed user action.

## 5. Features required for the Android product

### Native application
- First-run explanation and setup.
- Dashboard and assistant conversation.
- Task/session list and execution status.
- Action approvals with exact action/target/consequence details.
- Live observations, events, logs, and recovery state.
- Settings for model availability, local model downloads, privacy, permissions, storage, and resource limits.
- Persistent Stop / Take Over control and session status.

### Phone computer-use
- Service status based on actual Android service connection, not a saved preference.
- Bounded accessibility-tree observation and supported screenshot capture.
- Fresh target resolution immediately before each action.
- Strictly typed, allowlisted actions; no arbitrary shell or unrestricted file access.
- User-visible foreground status during active capture/control.
- User touch/input precedence, cancellation, emergency stop, app switching, rotation, process death, and interrupted-action reconciliation.
- Sensitive-field detection and refusal to type passwords, OTPs, recovery phrases, or payment credentials.

### Multimodal assistant
- Image and screenshot upload/capture, actual model-backed description and question answering.
- Audio recording/import, playback where appropriate, transcription, and bounded sound/event understanding.
- Video import and opt-in live camera sessions, timestamped frame sampling, audio/video alignment, summarization, and incremental updates.
- Streaming response and progress state, cancellation, pause/resume where supported, and clear unavailable-capability handling.
- Privacy settings for transient frames, audio buffers, transcripts, retention, and deletion.
- Resource controls for sampling frequency, clip duration, input size, model concurrency, thermal state, memory and battery.

## 6. Out of scope for the required product

The following are retained only as historical/optional source modules and are not completion requirements:

- Linux/X11 or other PC desktop automation.
- Windows/macOS/Linux native desktop control.
- PC pairing, a PC-side Skydive agent, remote desktop, or a desktop browser runner.
- A mandatory Node.js server running on a PC or home server.
- ADB, USB-connected workstation setup, root, or Shizuku as a required setup step.
- Paid cloud inference, paid orchestration, paid browser automation, TinyFish, or mandatory subscriptions.

Existing X11, desktop, Node browser, proxy, and remote-RPC work should be preserved for provenance until a separate cleanup decision is made. It must not delay or be counted as Android product completion.

## 7. Android-only weighted acceptance register (scope v0.2)

This is a new 100-point register for the approved phone-only/free-first product. It is intentionally not compared with the old desktop-inclusive 68/100 score. Points require real implementation and evidence; documentation, a mock screen, or a passing Node unit test cannot earn Android runtime points.

| ID | Weight | Acceptance requirement | Current status | Earned |
|---|---:|---|---|---:|
| A1 | 5 | Canonical source, provenance, history backup and CI baseline are reproducible. | Verified on the current public repository and passing Node CI. | 5 |
| A2 | 8 | Core task/policy/approval/audit/idempotency/checkpoint authority is integrated into the phone-local runtime with parity and negative tests. | Blocked: no Android runtime exists; the existing Node integration is not phone-local. | 0 |
| A3 | 10 | Native Android app: first-run flow, dashboard, assistant, tasks, approvals, logs, settings and persistent stop/takeover UI. | Not implemented. | 0 |
| A4 | 18 | Android device bridge: accessibility status, tree/screenshot observation, safe actions/gestures, fresh target binding, user takeover and lifecycle recovery. | Not implemented. Android reference research only. | 0 |
| A5 | 18 | Real multimodal pipeline for image/screenshot, audio, video/frame sequences and incremental updates, with actual runtime/model evidence. | Not implemented. | 0 |
| A6 | 12 | Free-first model runtime: offline/on-device path, capability detection, model licence and resource evaluation, no hidden paid fallback. | Not implemented. | 0 |
| A7 | 8 | Phone-local durable tasks, secure persistence, Android Keystore, crash recovery, cancellation and no unsafe action replay. | Existing Node durability is reusable research, but Android implementation is absent. | 0 |
| A8 | 8 | Android security/privacy: explicit permissions, foreground visibility, sensitive-data handling, app allowlists, safe stop, and adversarial tests. | Not implemented on Android. | 0 |
| A9 | 5 | Android automated tests, screenshot inspection, performance, battery/thermal/memory and regression evidence. | No Android project or emulator/device evidence. | 0 |
| A10 | 8 | Reproducible signed APK, checksum, clean install, first launch and critical workflow acceptance on emulator and HONOR ALI-AN00 / Android 15. | No APK or Android build project exists. | 0 |

**Android-only scope baseline: 5/100.** This credits only repository source/provenance/CI. The previous 68/100 score remains a historical result for the earlier scope and is not carried into this register. No Android feature is currently claimed complete.

## 8. Delivery sequence and exit gates

1. **Mobile architecture and Core decision.** Inspect actual Core modules/dependencies; determine a phone-local runtime strategy without a PC server; publish an ADR and a testable contract.
2. **Android build foundation.** Add a native Kotlin project, pinned Gradle/AGP/Kotlin dependencies, manifest, app identity, CI build, debug APK artifact and basic install/start smoke test.
3. **Native app shell.** Implement onboarding, dashboard, assistant/task list, logs/settings, permission status, Stop/Take Over and local persistence.
4. **Android device bridge.** Implement AccessibilityService, bounded observations, screenshot path, safe gestures, app allowlist, lifecycle recovery and device tests.
5. **Free-first multimodal pipeline.** Implement image, audio, and video/frame workflows using genuinely available on-device/free runtimes; add capability probes, bounded streaming and resource tests.
6. **Core parity, security and durability.** Integrate the actual mobile authority; test stale observations, approval replay, process death, cancellation, sensitive surfaces, prompt injection and offline behavior.
7. **APK and device release acceptance.** Build reproducibly, inspect APK metadata/signature/checksum, install and test on an emulator, then physically test HONOR ALI-AN00 / Android 15. Capture and inspect screenshots/logs. Record remaining hardware/API limitations.

No paid service is a required dependency at any stage. CI and artifact hosting must use a free/public workflow. If free usage limits prevent a task, stop and document it rather than silently switching to a paid service.

## 9. Definition of done

The new scope is complete only when the APK can be installed and used directly on the Android phone; critical assistant, task, phone-control, approval, stop/recovery, image, audio and video workflows work; free/local inference is the default; the app has no hidden paid calls; and security/performance/recovery acceptance passes with real Android evidence.

Physical HONOR device compatibility cannot be claimed from a cloud emulator. An API feature cannot be claimed available merely because it is listed in Android documentation. Each model capability must be probed on the target device and tested with real media inputs.

## 10. Technical references

- [Android AI overview](https://developer.android.com/ai): current on-device and cloud AI pathways.
- [Gemini Nano and ML Kit GenAI](https://developer.android.com/ai/gemini-nano/): AICore-backed local inference and capability boundaries.
- [Gemini Nano agent workflows](https://developer.android.com/ai/gemini-nano/mlkit-agent-api): preview status, supported-device and dependency requirements.
- [Android AccessibilityService API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService): user-enabled accessibility service, UI access and screenshot API.
- [Media3](https://developer.android.com/media/media3): Android media pipelines and audio/video processing components.

These references guide implementation; they do not prove compatibility with the HONOR device or confer completion credit.
