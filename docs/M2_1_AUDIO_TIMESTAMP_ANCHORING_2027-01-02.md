# M2.1 — AudioRecord timestamp anchoring

**Date:** 2027-01-02  
**Branch:** `android/m2-1-audio-timestamp-anchor-2027-01-02`  
**Scope:** audio capture timestamping only. This milestone does not enable audiovisual pairing or fused inference.

## Clock contract

The capture path requests `AudioRecord.getTimestamp(AudioTimestamp, TIMEBASE_BOOTTIME)` after each successful PCM read. Android documents that BOOTTIME uses the same clock and units as `SystemClock.elapsedRealtimeNanos()`. The timestamp associates an AudioRecord stream frame position with an estimated capture time.

The mapper converts the anchor into the first-sample time of the just-read block:

`blockStartNs = anchor.nanoTimeNs + (blockFirstFramePosition - anchor.framePosition) * 1e9 / 16000`

The mapper is created per AudioRecord session. Android resets the stream frame counter when `startRecording()` follows `stop()`, so anchor history must not leak between recording sessions.

## Validation and failure behavior

- Reject negative frame positions/times, invalid sample counts, frame-position arithmetic overflow, negative mapped times, future timestamps, and capture times older than the configured recorder-buffer budget.
- Reject non-increasing frame-position or clock anchors.
- Compare successive anchor deltas against the expected 16 kHz stream interval. Accepted drift is bounded by 250 ms or 1% of the anchor interval, whichever is larger.
- Bound anchor distance and capture age from the actual AudioRecord buffer size, plus one 100 ms read block and a 250 ms margin. The existing recorder allocation remains capped at 1 MiB.
- If the API returns `ERROR_INVALID_OPERATION`, use the existing read-completion-minus-duration estimate and label it `READ_COMPLETION_ESTIMATE`.
- If the API reports success but its timestamp is invalid or inconsistent, fail the capture flow. Do not silently relabel invalid AudioRecord data as an estimate.
- Carry `AUDIORECORD_BOOTTIME` versus `READ_COMPLETION_ESTIMATE` provenance on every in-memory PCM frame and on the first-sample timestamp of each WAV chunk.
- Check delivered frame timestamps for regressions, including transitions between the BOOTTIME and fallback paths.

## Tests

Pure JVM tests cover offset mapping, successive anchors, frame/clock regressions, duplicate anchors, implausible drift, negative metadata, stale/future timestamps, configured recorder-buffer limits, overflow, rejected-anchor state preservation, and recorder-session reset. WAV chunker tests verify that each chunk retains the provenance of its first sample.

## Limits and next gates

Android defines AudioTimestamp as a best-effort estimate at the earliest available point in the capture pipeline and notes that unknown pipeline delay cannot be accounted for. This implementation establishes a consistent clock domain; it does not claim zero end-to-end capture latency or perfect acoustic alignment.

Android 15 emulator CI can validate compilation, deterministic policies, and existing instrumentation. It cannot qualify the HONOR X50 microphone driver, vendor timestamp quality, physical audio routing, thermal behavior, or p50/p95 alignment. Physical qualification remains required before M2.2 enables any audio/screen fusion.

## Platform references

- [AudioRecord.getTimestamp](https://developer.android.com/reference/android/media/AudioRecord#getTimestamp(android.media.AudioTimestamp,int)) — API 24+, BOOTTIME selection, unavailable-timestamp return, and frame-counter reset behavior.
- [AudioTimestamp](https://developer.android.com/reference/android/media/AudioTimestamp) — frame position, timestamp meaning, BOOTTIME clock definition, and best-effort limitations.
