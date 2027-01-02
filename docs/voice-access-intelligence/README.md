# Voice Access-inspired Android Intelligence

**Status:** Owner-approved English-first, local-first hybrid direction. The private personal-use sideload decision is recorded for 2027-01-02. VAI-M1 implementation work is underway in draft PRs; no feature PR in this workstream is merged or release-qualified. Physical HONOR X50 qualification remains NOT RUN.

## Read these first

1. [Karen hybrid implementation plan](KAREN_HYBRID_IMPLEMENTATION_PLAN_2027-01-01.md) — product direction, verified source baseline, implementation sequence and open technical gates.
2. [VAI-M0 repository and architecture audit](VAI_M0_REPOSITORY_AUDIT_2027-01-01.md) — active source map, policy constraints and capability gaps.
3. [Architecture specification](ARCHITECTURE_SPEC.md) — feature catalogue, module boundaries, autonomy/safety model, Android lifecycle, dependencies, risks and acceptance criteria.
4. [Distribution decision](DISTRIBUTION_DECISION_2027-01-02.md) — private personal-use sideload scope and its engineering consequences.
5. [PEC milestone-update prompt](PEC_MILESTONE_UPDATE_PROMPT.md) — repository continuity and engineering operating instructions.

## Canonical repository handoff

- [NEXUS_START_HERE.md](../../NEXUS_START_HERE.md)
- [Project README](../../README.md)
- [Repository documentation index](../README.md)
- [Engineering Companion audit](../ENGINEERING_COMPANION_AUDIT_2026-12-28.md)
- [Android-only acceptance register](../ANDROID_ONLY_ACCEPTANCE_REGISTER.md)
- [Engineering evidence ledger](../ENGINEERING_EVIDENCE_LEDGER.md)
- [Screen-share + live-voice requirements](../ANDROID_SCREEN_SHARE_LIVE_VOICE_REQUIREMENTS.md)

## Current owner direction

- Android-first personal assistant, with English as the initial language.
- Local-first hybrid intelligence: local for routine, private and offline tasks; online for difficult reasoning and research when configured and useful.
- One assistant identity, memory, task state and policy layer across models.
- Screen sharing, live screen understanding, voice interaction and safe multi-step task execution are core capabilities.
- High autonomy within strict local permissions, approvals, user takeover and verification.
- Adaptive routing; no silent data upload and no automatic paid fallback.
- Compatibility must be measured and reported honestly; universal app support is not assumed.

## Active workstreams — 2027-01-02

All items below are draft/unmerged. Check each PR's current head SHA and exact-head checks before treating it as accepted.

| Area | Draft PR | Scope and current boundary |
|---|---|---|
| Approval-bound action | [#64](https://github.com/Bochishido/nexus-skydive-project/pull/64) | One semantic Accessibility click with exact observation/target binding, one-shot approval and no coordinate or generic-action fallback. This is not a general UI executor. |
| Capture/observation lifecycle | [#67](https://github.com/Bochishido/nexus-skydive-project/pull/67) → [#68](https://github.com/Bochishido/nexus-skydive-project/pull/68) | Session/reader isolation, microphone-stop handshake and freshness-bound screen observations. Emulator and physical-device acceptance remain separate. |
| Persistent memory | [#69](https://github.com/Bochishido/nexus-skydive-project/pull/69) and [#70](https://github.com/Bochishido/nexus-skydive-project/pull/70) | Two parallel SQLite memory approaches. They differ in encryption, key handling and review/lifecycle design; reconcile the canonical approach before integration. |
| Task evaluation | [#71](https://github.com/Bochishido/nexus-skydive-project/pull/71) | An 18-case state-based task protocol/catalog. It is a plan and catalog, not an executed benchmark result. |

## Important status boundaries

- PR #57 remains open/draft/unmerged. Its current head is `e0a18f5487dd8744628c0642a4b126b29850aa7b`; the verified code/test checkpoint is `d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e`. The six commits between those points are documentation-only.
- The exact PR #57 head has successful Android, Node/Core, Security and repository-guardrail workflow runs: [Android](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53197972452), [Node/Core](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53197972464), [Security](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53197972477), [Guardrails](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53197972481).
- The verified Android 15 emulator result is 12/12 instrumentation tests on an emulator, not on the HONOR X50. Physical ALI-AN00 / MagicOS 9 qualification, actual app-to-app behavior, thermal/battery impact and prolonged capture remain separate gates.
- PRs #64, #67, #68, #69, #70 and #71 are draft work. Their current heads need their own exact-head tests; an earlier base-branch pass does not qualify a child PR.
- PRs #69 and #70 are separate memory implementations. Do not merge or wire both into the app without comparing their schemas, security boundaries and user-facing contracts.
- The current AccessibilityService remains observation-oriented in the accepted baseline. PR #64 proposes one narrowly scoped click; it does not establish arbitrary gestures, typing, system-setting changes or a general cross-app executor.
- Completed chunk ASR is not streaming partial ASR. A microphone stop handshake and fresh screen observations do not by themselves implement synchronized live audiovisual inference. No physical HONOR qualification is claimed.
- No merge, production signing, release or handset installation is authorized by these status notes.

## Latest verified checkpoint — 2027-01-02

The M1.5 Android code/test checkpoint `d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e` passed 331 JVM tests and 12/12 Android 15 emulator instrumentation tests. The later PR #57 documentation head `e0a18f5487dd8744628c0642a4b126b29850aa7b` passed all four workflow categories listed above. This does not qualify the physical handset or the newer draft PRs.
