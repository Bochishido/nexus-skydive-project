# M2.1 — AudioRecord BOOTTIME timestamp anchoring

**Date:** 2027-01-02  
**Base:** PR #68 / M1.6-P2 stack, head `357f54477510b4915528b23a47a1a18de193967b`.  
**Scope:** map microphone PCM blocks to the Android BOOTTIME clock and preserve timestamp provenance.  
**Status:** implementation candidate; CI and physical-device qualification are required.

## Implementation

- Poll `AudioRecord.getTimestamp(AudioTimestamp, AudioTimestamp.TIMEBASE_BOOTTIME)` after each successful PCM read.
- Map the AudioTimestamp frame position to the first sample in the delivered PCM block.
- Verify the initialized recorder is actually 16 kHz mono before mapping timestamps or emitting PCM. Count frames from zero for each AudioRecord instance. Create a new mapper for each recording session.
- Use the read-completion-minus-block-duration estimate only when hardware timestamps are unavailable or rejected.
- Avoid a second PCM copy until timestamp validation succeeds. Wipe each transport byte array after the synchronous consumer copies it, and wipe the reusable sample array when capture exits.
- The WAV chunker regression test wipes the caller-owned frame array immediately after append and verifies that the completed WAV still contains the original sample bytes.
- Label each PCM block as `HARDWARE_BOOTTIME` or `READ_COMPLETION_ESTIMATE`.
- Propagate provenance into WAV chunks. A chunk spanning both sources is marked `MIXED`.
- Keep the clock source stable for one AudioRecord session. If the first usable block requires fallback, the mapper remains in fallback mode until reset. Fallback starts from read-completion time minus block duration; if a later estimate overlaps the previous block, the mapper advances it to the previous block end. That continuity adjustment preserves sample duration but is not a capture-time measurement and is not suitable for tight audiovisual synchronization.
- Reject invalid frame positions, non-positive hardware timestamps, stale/far-away anchors, frame/time regressions, implausible anchor drift, future mappings and arithmetic overflow.
- A failed or unavailable timestamp does not stop otherwise healthy PCM reads. AudioRecord read failures retain their existing error handling.

## Bounds and assumptions

- Capture format remains 16 kHz, mono, PCM16.
- The mapper accepts anchors no more than two seconds from the current block and allows at most 50 ms disagreement between successive frame/time deltas.
- These are rejection bounds, not a claim that the device's actual alignment error is below 50 ms.
- Android documents BOOTTIME as sharing the timebase and units of `SystemClock.elapsedRealtimeNanos()`.
- Android describes AudioTimestamp as a best-effort estimate. Unknown hardware and driver pipeline delay remains possible.
- The selected model is not enabled for fused audio/video inference by this change. No cloud fallback is introduced.

## Test coverage

The pure JVM mapper tests cover hardware mapping, successive anchors, partial reads, unavailable timestamps, invalid and future values, out-of-range anchors, frame/time regression, implausible drift, buffered-read fallback continuity, stable fallback mode, recorder-session reset and arithmetic overflow.

WAV chunker tests cover provenance preservation and mixed-source chunks. Existing PCM sequence, chunk-boundary, partial-read and buffer-clear tests remain in place.

## Acceptance gates

1. Exact-head JVM tests, lint and ARM64 debug APK build pass.
2. Android 15 emulator instrumentation passes.
3. Security analysis and repository guardrails pass. Node CI is scope-skipped because no Node source or Node workflow changes are included.
4. Read the committed source and diff back from GitHub after CI.
5. Physical HONOR X50 qualification measures timestamp availability, p50/p95 alignment against a device-side reference, sample continuity, route changes, memory, thermal load and stop latency.

Emulator CI cannot establish vendor AudioRecord timestamp quality or physical-device timing accuracy. Until HONOR X50 measurements exist, the hardware mapping is an implemented best-effort clock bridge, not a qualified synchronization guarantee.
