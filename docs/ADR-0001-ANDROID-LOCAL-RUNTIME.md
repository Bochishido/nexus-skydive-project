# ADR-0001: Phone-local NEXUS runtime for Android

**Status:** Accepted architectural direction; implementation not yet started  
**Date:** 16 December 2026 (Asia/Yangon)  
**Applies to:** NEXUS Skydive Android-only scope v0.2

## Context

The user requires a phone-only product. No PC, desktop control host, USB/ADB computer, remote desktop, or always-on external Node server may be required for normal operation. The product must be free-first and remain useful offline.

The existing implementation is not directly portable into an Android process:

- `core/integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js` defines `NexusControlPlane` as a Cloudflare Durable Object. Its constructor depends on `ctx.storage.sql`, `ctx.blockConcurrencyWhile()`, `ctx.storage.transactionSync()`, and `ctx.storage.setAlarm()`.
- `core/src/runtime/nexus-control-plane-client.mjs` requires a Cloudflare `env.NEXUS_CONTROL_PLANE` Durable Object binding and uses the Workers request/stream environment.
- `skydive/src/durable/durable-state-store.mjs` imports Node built-ins `node:sqlite`, `node:crypto`, `node:fs`, and `node:path`.
- `skydive/src/durable/device-rpc-server.mjs` uses Node HTTP/HTTPS server APIs and is not an Android app component.
- The repository currently has no Android source module, Gradle build, Android manifest, or APK.

The existing code and its tests are valuable source and behavioral evidence, but it cannot be described as a phone-local runtime.

## Decision

Build a native Kotlin Android application and a **phone-local Mobile Core Runtime** within the app process. The Android runtime is the only required authority for tasks initiated and executed on that phone. It must not depend on an external Core server for consent, authorization, approvals, action dispatch, stop, audit, or recovery.

This is a bounded mobile profile of Core semantics, not a claim that the existing Cloudflare Durable Object class has been embedded unchanged. The mobile profile will implement only the Core capabilities needed for phone computer-use and multimodal tasks:

1. Task/session identity, declared capability scope and expiry.
2. Policy evaluation and fail-closed action validation.
3. Single-use, action-bound human approvals with expiry and replay prevention.
4. Fresh observation sequence and target binding before dispatch.
5. Per-session budgets and idempotency.
6. Durable action state transitions and interrupted-action reconciliation.
7. Append-only, hash-linked audit events.
8. Versioned checkpoints, integrity validation, cancellation and emergency stop.

The phone-local runtime must expose narrow typed interfaces to the UI, Android AccessibilityService and multimodal pipeline. Model output is always an untrusted proposal; it cannot write policy, grant permissions, mark its own action approved, or assert completion.

## Implementation constraints

### Core behavioral parity

- Treat the existing Core implementation and tests as the behavioral reference for the selected mobile profile.
- Extract versioned JSON schemas, canonicalization rules and deterministic golden test vectors from the current Core implementation before porting behavior.
- Run the same golden vectors in the Node/Core tests and Kotlin tests. Include accepted, denied, stale, tampered, expired, duplicate/replay, budget-exceeded, cancellation and interrupted-dispatch cases.
- Record every intentional platform difference in a versioned compatibility matrix. Never silently loosen policy to make the mobile port easier.
- Keep the complete original Core source unchanged except for separately reviewed, documented changes.

### Persistence and cryptography

- Use Android's SQLite-backed persistence layer for atomic local state transitions. Choose Room or direct SQLite only after designing the schema and transaction boundaries.
- Use Android Keystore for supported key custody and device-bound secrets. Probe actual algorithm/keystore support on the target API and device; do not assume every cryptographic algorithm is hardware-backed.
- Use platform-supported authenticated encryption/MAC primitives and constant-time verification where required.
- Do not store raw screenshots, audio, or video in the audit ledger. Persist only bounded metadata, references and integrity values unless the user explicitly opts into retaining a media file.
- Define backup/export behavior so a restored database cannot restore an approval as unused or replay an uncertain device action.

### Android capability boundary

- Use a user-enabled AccessibilityService. Report actual service connection/capabilities, not a saved preference.
- Capture a bounded accessibility tree and supported screenshots; redact password, OTP, payment and protected surfaces.
- Resolve targets from a fresh observation immediately before action dispatch.
- Route every device action through the Mobile Core Runtime and the shared safety policy.
- A user touch, key input, Stop, or Take Over must take precedence over agent input.
- No root, hidden service enablement, ADB host, Shizuku, remote control agent, or PC relay.

### AI and cost boundary

- On-device/free inference is the default. A model adapter must report modalities, language support, hardware requirements, availability, size, latency, memory, thermal load and licence.
- ML Kit GenAI/AICore and other on-device runtimes are conditional adapters, not universal dependencies. The app must probe device capability and show unavailable features clearly.
- Audio/video operation must be consented, bounded and visible. Use incremental transcription and timestamped frame sampling with measured resource limits rather than unbounded continuous high-resolution inference.
- Optional online adapters must be explicitly enabled, currently verified to have a free allowance, and incapable of silently falling back to paid usage.
- No TinyFish, paid plugins, mandatory cloud services, or API key is required for baseline app operation.

## Alternatives considered

### A. Keep the current PC/Cloudflare control plane as a required service — rejected

It violates the phone-only and offline requirements. A remote host would remain a required runtime dependency and the user does not have that setup.

### B. Embed the existing Cloudflare Worker/Durable Object unchanged — rejected

The current control-plane implementation requires Cloudflare-specific Durable Object APIs and storage lifecycle semantics. It is not a self-contained Node library that can be started within an Android Activity or Service.

### C. Run the current Skydive Node package unchanged inside Android — rejected

It imports Node-specific filesystem, SQLite, HTTP/HTTPS and cryptographic APIs. A successful desktop Node test does not establish that those APIs exist in Android's application runtime.

### D. Add a Kotlin mobile runtime with parity-tested Core semantics — selected

This meets the phone-only requirement and uses Android-native lifecycle, SQLite, Keystore, accessibility, camera, audio and notification APIs. The cost is a maintained platform implementation, so cross-runtime golden tests and a compatibility register are mandatory.

## Consequences

**Positive**
- The phone can own its local task state, permissions, approvals, action control and emergency stop.
- Core safety semantics remain traceable to the existing source and test vectors.
- Critical phone-control functions can operate offline.
- Android permissions, Keystore, process lifecycle and media capture can be handled through platform APIs.

**Trade-offs**
- The mobile profile is a deliberate native port and requires independent tests; existing Node coverage cannot be counted as Android coverage.
- Some Core features not required for phone computer-use remain server/Worker-only.
- On-device multimodal quality and speed depend on HONOR hardware, model availability, supported languages, thermal state and memory.
- The mobile runtime must be kept behaviorally aligned with the Core reference as the protocol evolves.

## Required evidence before acceptance

1. Kotlin module builds in a clean Android CI job.
2. Golden Core-to-Kotlin contract tests pass, including negative/replay/tamper cases.
3. SQLite transaction, process-death and recovery tests pass on Android.
4. Keystore key creation/use/invalidated-key recovery tests pass on supported physical devices.
5. Accessibility service enable/disable, observation, safe action, takeover and process-restart tests pass.
6. Image/audio/video paths use actual models and media inputs; latency, RAM, battery and thermal behavior are measured.
7. Debug and release APKs are reproducible; artifact metadata and SHA-256 are recorded.
8. Emulator tests and physical HONOR ALI-AN00 / Android 15 results are reported separately.

No Android runtime or APK is claimed implemented by this ADR. The ADR selects the implementation direction; all runtime acceptance remains open.
