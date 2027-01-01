# Voice Access-inspired Android Intelligence

**Status:** Owner-approved private, personal-use sideload direction. P0 exact-head CI/emulator stabilization passed; VAI-M0 technical audit is complete. Distribution decision is now resolved. Shizuku UserService is the selected control-bridge candidate for an isolated proof of concept; it is not yet implemented or qualified. The verified Maven Central candidate is 13.1.5; upstream source manifest 13.1.6 is not yet verified as published. Physical HONOR qualification is not run.

## Read these first in a new chat

1. [ADR-0002 — Private sideload distribution and Shizuku-backed device control](ADR-0002-PRIVATE-SIDELOAD-SHIZUKU-CONTROL.md) — current distribution decision, AccessibilityService boundary, Shizuku design, typed action contract and staged acceptance plan.
2. [VAI-M0 repository and architecture audit](VAI_M0_REPOSITORY_AUDIT_2027-01-01.md) — active source map, policy constraints, exact capability gaps and original audit record. The new ADR supersedes its unresolved distribution-decision item.
3. [Karen hybrid implementation plan](KAREN_HYBRID_IMPLEMENTATION_PLAN_2027-01-01.md) — latest owner direction, verified source baseline, branch/CI status, English ASR candidate, and ordered implementation sequence.
4. [Architecture specification](ARCHITECTURE_SPEC.md) — feature catalogue, module boundaries, autonomy/safety model, Android lifecycle, dependencies, risks, milestones and acceptance criteria.
5. [PEC milestone-update prompt](PEC_MILESTONE_UPDATE_PROMPT.md) — repository continuity and engineering operating instructions.

## Canonical repository handoff

- [NEXUS_START_HERE.md](../../NEXUS_START_HERE.md)
- [Engineering Companion audit](../ENGINEERING_COMPANION_AUDIT_2026-12-28.md)
- [Android-only acceptance register](../ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Engineering evidence ledger](../ENGINEERING_EVIDENCE_LEDGER.md)
- [Screen-share + live-voice requirements](../ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md)

## Current owner direction

- Android-first personal assistant, with English as the initial language.
- Private sideload distribution for the owner's own HONOR X50; Google Play publishing is not a current requirement.
- Local-first hybrid intelligence: local for routine, private and offline tasks; online for difficult reasoning and research when configured and useful.
- One shared assistant identity, memory, task state and policy layer across models.
- Screen sharing, live screen understanding, voice interaction and safe multi-step task execution are core capabilities.
- High autonomy within strict local permissions, approvals, user takeover and verification.
- Adaptive routing; no silent data upload and no automatic paid fallback.
- Compatibility must be measured and reported honestly; universal app support is not assumed.
- Public Android intents and app APIs first; evaluate Shizuku's typed UserService for narrow private-use input control. Do not expand the general-purpose assistant's AccessibilityService into an action executor.

## Important status boundary

The VAI-M0 source audit remains an accurate record of the original code baseline. ADR-0002 resolves the owner's distribution choice and defines the next implementation investigation. It does not claim Shizuku integration, arbitrary UI control, physical-device support or completed VAI-M1 work. The existing task coordinator, one-shot approvals, emergency stop, exact-action binding and no-replay rules remain mandatory.

The implementation plan records verified source presence separately from missing functionality and test/device evidence. A successful build or unmerged experimental branch is not proof of current acceptance. No merge, production signing or release is authorized by this document.

## Latest milestone checkpoint — 2027-01-01

PR #57 exact-head CI and Android 15 emulator qualification passed on the then-current code source. This does not complete M1.5 overall or qualify the physical HONOR handset. No sherpa-onnx runtime or English streaming ASR model has been integrated. Read the hybrid implementation plan for verified baseline and remaining gates.

## Next engineering step

Complete ADR-0002 S0: inspect and pin the exact Shizuku API/UserService dependencies and lifecycle, then implement a read-only binder/UID status probe in a separate reviewable branch. Do not add tap, swipe, text-entry or generic shell execution to the app until the read-only bridge and its denial/reconnection tests pass.
