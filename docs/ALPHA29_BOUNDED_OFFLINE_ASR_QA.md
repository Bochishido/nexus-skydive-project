# Alpha.29 — bounded offline Nara SAR audio backpressure

**Version:** 0.1.0-alpha.29  
**Source branch:** `feature/alpha29-bounded-offline-asr`  
**Source head at initial implementation:** `d5b4c4136a21488ac0ca6fb8c5fd9d701431b494`  
**Base:** Nocturne Observatory `ab948c736da18c45a0ab9b69ffd88e7f23701c46`

## Problem

The Alpha.28 offline Nara SAR path started one 1–10 second chunk decode and discarded any subsequent completed chunk while that decode was active. This bounded memory, but it could lose a whole chunk even when one small pending slot would smooth temporary decode variance.

## Change

- Introduces `BoundedAudioChunkQueue<T>`, a synchronized FIFO with a fixed capacity.
- Offline Nara SAR uses capacity one: at most one completed WAV chunk waits behind the currently active decode.
- The worker removes pending chunks in FIFO order and runs one Nara SAR decode at a time.
- If a newer completed chunk arrives while the pending slot is full, the new chunk is rejected, the drop counter increments and the user-visible status explains the backpressure.
- The cloud transcription route is intentionally unchanged: one in-flight request and no pending network queue.
- Disabling offline recognition, Activity foreground loss, Activity destruction and OOM recovery clear and zero pending PCM.
- Processed and rejected WAV buffers are zeroed after use.

## Memory bound

A default 10-second 16 kHz mono PCM16 chunk contains 320,000 PCM bytes plus a 44-byte WAV header. The offline pending queue can retain at most one such chunk, in addition to the currently processed chunk and the audio capture chunker's bounded buffer. It does not form an unbounded queue.

## Tests

Three JVM tests validate:
1. Capacity enforcement, FIFO order and acceptance of a new item after a slot is freed.
2. Drain returns all pending entries in order and empties the queue.
3. Non-positive capacity is rejected.

These tests validate the pure queue contract only. The exact-head Android CI must additionally compile MainActivity, run the full JVM suite, lint, assemble and verify the Alpha.29 APK. Physical device throughput and Burmese-English transcription quality remain unverified.

## Explicit limits

This does not implement VAD, streaming partial ASR, automatic end-of-turn, audio diarization, barge-in, live TTS or continuous live conversation. If the decoder is consistently slower than capture, the one-item buffer will still overflow and discard new chunks; that is deliberate backpressure, not silent unbounded accumulation.
