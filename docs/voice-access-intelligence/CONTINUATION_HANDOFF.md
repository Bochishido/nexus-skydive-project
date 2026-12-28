# NEXUS Skydive — continuation handoff addendum

**Updated:** 2026-12-28  
**Repository:** `Bochishido/nexus-skydive-project`  
**Documentation branch at authoring:** `audit/engineering-companion-2026-12-28`  
**Documentation parent SHA:** `608f2d07096ea1c52be2eeabe4b291bfe232ab07`  
**Active PR at authoring:** [#57](https://github.com/Bochishido/nexus-skydive-project/pull/57), draft, based on PR #52. Recheck live state before continuing.

## New cross-chat continuity record

The user asked to study Google Voice Access and adapt its useful behaviors into NEXUS Skydive. The user then explicitly approved these architecture decisions:

- Android control: hybrid native NEXUS control plus compatible Android accessibility integrations.
- Autonomy: high, within strict safety boundaries.
- Scope: every useful Voice Access behavior plus NEXUS-specific improvements.
- Launch language: English.
- Vision: fused accessibility + screen + camera perception.
- Background: persistent availability and permitted work, subject to Android/OEM restrictions.
- Intelligence: adaptive local/cloud, local-first where practical; no automatic paid fallback.
- Compatibility: aim for all accessible Android applications, with honest support tiers.
- Existing constraints: Android-first, phone-only product use, HONOR X50 / ALI-AN00 Android 15 / MagicOS 9 / ARM64, free-first, target overall NEXUS runtime below 2.5 GB RAM.

## Canonical new documents

- [Voice Access-inspired architecture specification](voice-access-intelligence/ARCHITECTURE_SPEC.md)
- [PEC milestone-update prompt for new chats](voice-access-intelligence/PEC_MILESTONE_UPDATE_PROMPT.md)
- [Voice Access intelligence document index](voice-access-intelligence/README.md)

## Critical technical caveats

- "Persistent" means persistent availability and eligible user-visible work, not unlimited background microphone/camera/screen capture.
- Android 15 foreground-service, BOOT_COMPLETED, microphone, camera and MediaProjection restrictions apply; MediaProjection requires user consent.
- NEXUS-native control must remain independent of Google Voice Access. Do not depend on private APIs or copy proprietary source/assets/grammars.
- Accessibility and visual models can be wrong; every consequential action requires policy validation and post-action verification.
- High autonomy does not permit bypassing permissions, approvals, secure screens or user interruption.
- All-app support is a goal, not a guarantee. Classify app support as semantic, fused fallback or restricted.
- The architecture is proposed; the active source branch must be audited before implementation. VAI-M0 is repository/architecture audit; VAI-M1+ implementation requires separate approval.

## Continuation rule

In a new chat, read this file and the three linked documents first, then read the live repository handoff, acceptance register, evidence ledger and active PR. Recheck the branch and exact SHA. Never trust old workflow IDs as current evidence. Do not merge/release or alter protected/default branches without explicit approval.
