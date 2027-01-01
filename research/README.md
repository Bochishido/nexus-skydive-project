# NEXUS Skydive — repository research and restart baseline

**Research date:** 2027-01-02 (Asia/Yangon)  
**Canonical repository:** [Bochishido/nexus-skydive-project](https://github.com/Bochishido/nexus-skydive-project)  
**Research branch:** `research/50x-repository-audit-2027-01-02`  
**Research branch base:** `fa68b780d4b36e40d55b1b483fcdae4e54974baf`  
**Product baseline:** PR #57, open / draft / unmerged  
**Target device:** HONOR ALI-AN00 (HONOR X50), Android 15, MagicOS 9, ARM64

This directory records the comparative repository audit, the proposed NEXUS architecture and implementation plan, the source register, and the restart handoff. It is a documentation-only research branch. It does not merge PR #57, modify `main`, change Android source, install an APK, upload diagnostics, deploy a service, or publish a release.

## Read in this order

1. [Comparative repository audit](REPOSITORY_COMPARATIVE_AUDIT_2027-01-02.md) — findings from Mika, DeftHand, OpenUltron, nanoMuse, Mobilerun and Freefall; license and adoption boundaries.
2. [NEXUS architecture and implementation plan](NEXUS_50X_ARCHITECTURE_AND_IMPLEMENTATION_PLAN_2027-01-02.md) — the integrated design, safety contracts, measurable targets, phases and acceptance gates.
3. [Source register](SOURCE_REGISTER_2027-01-02.md) — exact repository commits, releases, NEXUS PR/CI/issues and official Android/Google policy sources.
4. [Detailed M1.6–M2 implementation specification](IMPLEMENTATION_SPEC_M1_6_TO_M2_2027-01-02.md) — exact Stop/session-fence repair, observation freshness design, regression matrix and HONOR X50 qualification.
5. [Restart handoff](RESTART_FROM_ZERO_HANDOFF_2027-01-02.md) — the clean starting point, current state, known defects, decisions still open and the first implementation sequence.
7. [Implementation progress](IMPLEMENTATION_PROGRESS_2027-01-02.md) — isolated branch commits, exact CI counts, evidence limitations and the next safe implementation gates.
6. [M2 audio/screen synchronization design](M2_AUDIO_SCREEN_SYNCHRONIZATION_DESIGN_2027-01-02.md) — current separate capture paths, Android timestamp semantics, bounded pairing, privacy and qualification gates.

## What “50× better” means here

“50×” is a product ambition, not a measured claim that NEXUS is currently fifty times better than any repository. This research turns the ambition into a plan to improve the whole interaction loop: intent understanding, live context, latency, verified task completion, safety, continuity, memory and device reliability. Performance claims must come from repeatable same-device comparisons. One defensible 50×-class target is reducing model-bound screen data during static periods by at least 50× relative to naïvely sending every sampled frame, while preserving at least 99% recall of meaningful UI changes on the qualification corpus. That is a target to test, not an existing result.

## Baseline discipline

The research branch starts from the exact PR #57 head above, not from a stale feature branch or the repository default branch. The January 1 live-voice/VAD branch was found to have diverged badly from the complete tree; see the audit and restart handoff. Do not use that branch as a clean product base or merge it as-is.
