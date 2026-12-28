# Voice Access-inspired Android Intelligence

**Status:** Architecture and reusable PEC milestone-update prompt recorded for cross-chat continuity. No Android implementation is authorized by these documents.

## Read these first in a new chat

1. [Architecture specification](ARCHITECTURE_SPEC.md) — owner decisions, feature catalogue, module boundaries, autonomy/safety model, Android lifecycle, dependencies, risks, milestones, acceptance criteria and unresolved M0 questions.
2. [PEC milestone-update prompt](PEC_MILESTONE_UPDATE_PROMPT.md) — copy/paste operating instructions for a fresh ChatGPT session.

## Canonical repository handoff

- [NEXUS_START_HERE.md](../../NEXUS_START_HERE.md)
- [Engineering Companion audit](../ENGINEERING_COMPANION_AUDIT_2026-12-28.md)
- [Android-only acceptance register](../ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Engineering evidence ledger](../ENGINEERING_EVIDENCE_LEDGER.md)
- [Screen-share + live-voice requirements](../ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md)

## Owner decisions (2026-12-28)

- Hybrid Android control.
- High autonomy, safety-bounded.
- Study/adapt all useful Voice Access features and add NEXUS capabilities.
- English launch language.
- Fused accessibility, screen and camera perception.
- Persistent availability and permitted background work, respecting Android/OEM limits.
- Adaptive local/cloud intelligence; no automatic paid fallback.
- Aim for all accessible apps, with explicit compatibility tiers.

## Important status boundary

This is a product/architecture specification, not implementation evidence. The active source architecture, current branch/PR head, dependencies and tests must be re-audited before VAI-M0 is accepted. No code, APK, physical-device qualification, merge or release is claimed.
