# Voice Access-inspired Android Intelligence

**Status:** Owner-approved English-first, local-first hybrid direction. Private personal-use sideload distribution was selected on 2027-01-02. The first VAI-M1 semantic-click slice is implemented on an isolated branch and awaiting exact-head CI; physical HONOR qualification is not run.

## 2027-01-02 owner decision

NEXUS is currently a private, personal-use Android sideload, not a Google Play product. The choice is recorded in [ADR-0002](ADR-0002-PRIVATE-SIDELOAD-DISTRIBUTION.md). This decision permits implementation of narrowly bounded AccessibilityService actions for the owner's device, but Android consent, permissions, protected surfaces, privacy, user takeover and emergency-stop rules remain mandatory.

The first semantic-click slice is tracked in [Issue #63](https://github.com/Bochishido/nexus-skydive-project/issues/63) on branch `android/personal-sideload-action-foundation-2027-01-02`. It is awaiting exact-head CI and has not been installed on the HONOR phone.
 
## Read these first in a new chat

1. [VAI-M0 repository and architecture audit](VAI_M0_REPOSITORY_AUDIT_2027-01-01.md) — active source map and remaining capability gaps. The former distribution question was resolved by the 2027-01-02 owner decision.
2. [Karen hybrid implementation plan](KAREN_HYBRID_IMPLEMENTATION_PLAN_2027-01-01.md) — latest owner direction, verified source baseline, branch/CI status, English ASR candidate, and ordered implementation sequence.
3. [Architecture specification](ARCHITECTURE_SPEC.md) — feature catalogue, module boundaries, autonomy/safety model, Android lifecycle, dependencies, risks, milestones and acceptance criteria.
4. [PEC milestone-update prompt](PEC_MILESTONE_UPDATE_PROMPT.md) — repository continuity and engineering operating instructions.

## Canonical repository handoff

- [NEXUS_START_HERE.md](../../NEXUS_START_HERE.md)
- [Engineering Companion audit](../ENGINEERING_COMPANION_AUDIT_2026-12-28.md)
- [Android-only acceptance register](../ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Engineering evidence ledger](../ENGINEERING_EVIDENCE_LEDGER.md)
- [Screen-share + live-voice requirements](../ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md)

## Current owner direction

- Android-first personal assistant, with English as the initial language.
- Local-first hybrid intelligence: local for routine, private and offline tasks; online for difficult reasoning and research when configured and useful.
- One shared assistant identity, memory, task state and policy layer across models.
- Screen sharing, live screen understanding, voice interaction and safe multi-step task execution are core capabilities.
- High autonomy within strict local permissions, approvals, user takeover and verification.
- Adaptive routing; no silent data upload and no automatic paid fallback.
- Compatibility must be measured and reported honestly; universal app support is not assumed.

## Important status boundary

The implementation plan records verified source presence separately from missing functionality and test/device evidence. The latest PR #57 Android emulator failure remains open. Do not treat old emulator passes, a successful build, or an unmerged experimental branch as proof of current acceptance. No merge, production signing or release is authorized by this document.


## Latest milestone checkpoint — 2027-01-01

PR #57 exact-head CI and Android 15 emulator qualification passed on e88625ce90e084f503a84ac31855a47e2cfccbf1. This does not complete VAI-M0 or qualify the physical HONOR handset. No sherpa-onnx runtime or English streaming ASR model has been integrated. Read the hybrid implementation plan for verified baseline and remaining gates.
