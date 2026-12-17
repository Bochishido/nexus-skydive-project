# NEXUS Skydive Alpha.20 — bounded cloud audio transcription QA

**Version:** `0.1.0-alpha.20` / versionCode 20  
**Branch:** `feature/alpha20-bounded-cloud-audio-transcription`  
**Target:** Android 15 / HONOR ALI-AN00 / ARM64  
**Status:** Android and Node CI verified on `bfe5d5fa`; Cloudflare account-backed inference and physical-device acceptance remain outstanding.

## Implemented in source

- Alpha.18 microphone capture remains foreground-only, permission-gated and user-initiated; PCM frames are 16 kHz mono, signed PCM16, nominally 100 ms each.
- Alpha.20 assembles ordered frames into canonical WAV chunks using a maximum ten-second PCM window and minimum one-second final flush. If an AudioRecord frame crosses a chunk boundary, the chunker preserves the unconsumed samples in the next buffer rather than dropping the frame tail.
- Cloud transcription is disabled by default. Enabling it requires saved/tested Core settings and a Worker readiness response showing the administrator-configured Free-plan flag.
- The Android client sends one bounded chunk to authenticated `POST /api/audio/transcribe`; it validates response ID, transcript, model and duration.
- At most one request is active. New chunks while a transcription runs are dropped; there is no backlog queue.
- The UI displays the transcript. Captured audio is not written to disk by this feature.
- Withdrawing consent turns off the upload gate, clears and detaches the WAV chunker, stops further frame accumulation and cancels pending client work. Already transmitted audio cannot be recalled.
- Leaving the foreground stops capture without flushing partial audio and cancels pending cloud transcription jobs.
- Worker validation enforces authentication, a configured Free-plan attestation flag, Workers AI binding, bounded JSON/base64, canonical WAV headers, duration and payload length before provider dispatch.
- The Worker fixes the model ID to `@cf/openai/whisper`, uses the existing server-side admission reservation and does not persist audio in this endpoint.

## Automated verification

- The earlier Node regression was fixed by separating malformed base64 from valid-but-oversized audio payloads. The 10.5-second WAV test remains below the separate 460 KB JSON body ceiling and asserts HTTP 400, `AUDIO_SIZE_OUT_OF_RANGE`, and zero provider calls.
- Android CI run [`50009248563`](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50009248563) passed on exact head `bfe5d5fa187b341b6c010f600b8654a4f258c46e`: **67/67 JVM unit tests passed**, zero failures/errors/skips across 11 XML suites; lint and `assembleDebug` succeeded; package/version identity, INTERNET and RECORD_AUDIO permissions, APK signature and SHA-256 verification succeeded; APK and report artifacts uploaded.
- Node CI run [`50009248321`](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50009248321) passed on the same exact head. Agent Workflow sequential tests: **171/171 passed**; strict mode: 116/118 passed, two skipped, zero failures; Durable Object tests: **32/32 passed**; project suites completed without failed jobs.
- The APK artifact is `nexus-skydive-android-alpha-20-debug` (artifact ID `17095595009`; ZIP size 37,474,357 bytes). Extracted APK: `NEXUS_Skydive_Android_Alpha20_debug.apk`, 90,228,779 bytes. SHA-256: `f7a65d9908cf2257c7d8922f8b40304f749e2dbd3a2ff9bf5804a5d34bfd17d1`. APK signing certificate SHA-256: `86c7190ead09c6824d147324647a55bbf6e90b97cba71a04df1a190be2c0e794`.
- The Alpha.20 Android source compile failures (missing audio imports and Kotlin/JVM setter-name collision) and the WAV chunker timestamp-fixture failure were corrected before the passing run.
- A new regression test exercises a 1,501 ms chunk duration where the 100 ms AudioRecord frame crosses the boundary; it verifies the 99 ms remainder survives with the expected start timestamp and first PCM sample.

The passing tests establish source/build behavior only. No deployed Worker account, real Whisper response or physical HONOR microphone behavior has been demonstrated.

## Free-plan and cost boundary

- Cloudflare's current official pricing page lists 10,000 Workers AI Neurons/day on Workers Free and a published reset at 00:00 UTC.
- Cloudflare lists Whisper at 41.14 Neurons/audio minute, approximately 6.86 Neurons per ten-second chunk.
- Workers Free separately permits 100,000 Worker requests/day and 10 ms CPU time per invocation.
- NEXUS's eight-attempt default daily cap and two-concurrent-call ceiling are independent throttles, not Neuron metering or proof of a zero-cost account.
- A Worker environment flag only records an owner-provided assertion. It cannot prove the Cloudflare billing plan, whether paid inference credits are attached, or actual Neuron usage.
- No Paid/BYOK/prepaid AI Gateway or paid-required fallback is permitted. Account billing and usage remain the account owner's verification responsibility.

## Not implemented or accepted

- Real authenticated inference through the user's deployed Worker account.
- Successful end-to-end transcription of live HONOR microphone audio.
- Local/offline ASR, continuous streaming partial ASR, VAD or sound-event classification.
- CameraX capture, local video decoding, timestamped A/V fusion or realtime cross-modal reasoning.
- Persistent conversation/task state for transcripts or durable media event timelines.
- Physical Android 15 install/launch, mic permission UX, HONOR OEM lifecycle behavior, acoustic input, battery, thermal and memory benchmarks.
- Production signing or Play Store release.

## Manual target-device acceptance

1. Install the APK from a successful Alpha.20 Android workflow.
2. Configure a deployed Core Worker over HTTPS and save a user-owned bearer token.
3. Test the Core connection without running inference.
4. Confirm cloud transcription is off by default.
5. Enable it; confirm the toggle only enables after the Worker reports its Free-plan readiness flag.
6. Start microphone capture and speak a test phrase. Verify capture activity and completed chunk transcription.
7. Disable cloud consent during capture; verify subsequent chunks are not sent and in-progress client work is cancelled as far as the transport allows.
8. Stop capture, leave the Activity, revoke microphone permission and repeat. Confirm capture remains stopped.
9. Check Cloudflare billing plan and Neuron dashboard; do not use the NEXUS attempt counter as a substitute.
10. Repeat on HONOR ALI-AN00; capture sanitized app logs, APK checksum, request result, memory, temperature and battery deltas.

A passing Node suite or APK build does not prove the account/device behavior above. The debug APK has not yet been installed or exercised on the HONOR ALI-AN00.
