# ADR-0002 — Private personal-use sideload distribution

**Status:** ACCEPTED BY OWNER  
**Decision date:** 2027-01-02 (Asia/Yangon)  
**Product:** NEXUS Skydive / Karen Android assistant  
**Target:** Owner's HONOR X50 (ALI-AN00), Android 15 / MagicOS 9, ARM64  
**Implementation tracking:** [Issue #63](https://github.com/Bochishido/nexus-skydive-project/issues/63)

## Context

The owner clarified that NEXUS is intended **for personal use**, installed privately on the owner's own Android phone. The current product is not being prepared for Google Play or public distribution.

This resolves the distribution choice that was blocking the proposed VAI-M1 cross-app control architecture. It does not authorize unrestricted automation or remove Android platform, user-consent, privacy or security requirements.

## Decision

1. Treat the current product as a **private sideloaded Android application**. Build and test owner-installed APK candidates; do not prepare a Play Store listing, Play declaration or public release as part of this product path.
2. Use Android's documented AccessibilityService and accessible AccessibilityNodeInfo actions for cross-app control where the user has explicitly enabled the service and the foreground application exposes a usable semantic node tree.
3. Keep Android as the local authority. The model proposes; a local deterministic policy validates; the user authorizes; the Android adapter revalidates; only then may the platform action be dispatched.
4. Continue using the existing ExecutionGate, one-shot approval capability, durable dispatch journal, emergency-stop epoch and no-replay recovery. Do not replace them with prompt-only checks or label heuristics.
5. Start with a narrow semantic action surface. The first slice is a labelled, visible, enabled, non-sensitive accessibility-node click. It must bind to a user-requested observation, package, window generation, target path, label, class and bounds. No coordinate fallback, arbitrary gestures or typing in the first slice.
6. Every device side effect remains approval-bound for now. An approved click is ACCEPTED_UNVERIFIED, never COMPLETED; a new observation and a postcondition check are required before claiming the task succeeded.
7. Reject targets that are stale, ambiguous, hidden, disabled, editable, password-bearing, protected or associated with high-impact side effects. No message sending, posting, purchases, payments, deletion, account/security changes, credential/OTP entry or permission bypass is part of the initial executor.
8. Screen capture remains user initiated with a fresh MediaProjection consent for each session. Microphone/camera capture, foreground-service types, persistent notifications, emergency stop and secure-window behavior remain subject to Android's documented restrictions.
9. Keep the system local-first and free-first. No automatic cloud transmission, provider switch, paid fallback, new model runtime or new speech dependency is implied by this distribution decision.
10. Keep the current PR #57 open and draft. Work on a separate branch stacked from its verified documentation head. No merge, release, production signing or installation on the owner's phone is authorized by this ADR.

## Consequences

### Enabled by this decision

- A private AccessibilityService action adapter can be evaluated and built for the owner's own device without treating Google Play's Accessibility API distribution policy as the current release gate.
- NEXUS can progress from read-only screen observation toward bounded semantic UI control.
- Device testing can prioritize HONOR/MagicOS behavior and private APK qualification rather than Play Console publication preparation.

### Still mandatory

- The user must enable AccessibilityService explicitly in Android settings and understand the system warning.
- Runtime permissions, MediaProjection consent, microphone/camera foreground-service prerequisites, notification visibility and app lifecycle rules remain in force.
- Secure windows, DRM content, authentication screens, permission prompts and inaccessible/custom-rendered surfaces must not be bypassed.
- The agent must keep target identity/freshness checks, explicit approval, emergency stop, user takeover, bounded timeouts, truthful outcomes and no automatic retries of uncertain side effects.
- Raw screen, audio, editable text, password values, OTPs and credentials must not be persisted or sent to a provider by default.
- Physical HONOR acceptance is separate from emulator/CI results and must be performed on the exact reviewed APK.

## Reconsideration triggers

Reopen this decision before any Google Play, public app-store, commercial or general distribution. Such a change requires a new current policy review and appropriate disclosure/consent/product-purpose analysis. Do not assume this private-use decision transfers to public distribution.

## First implementation milestone

See [Issue #63](https://github.com/Bochishido/nexus-skydive-project/issues/63). The initial scope is one semantic click action only, with exact target re-resolution and regression coverage. Text entry, scrolling, gestures, app-specific adapters and autonomous multi-step execution require separate measured stages and safety reviews.
