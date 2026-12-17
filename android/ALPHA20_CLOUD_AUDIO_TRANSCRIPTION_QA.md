# NEXUS Skydive Alpha.20 — bounded cloud audio transcription QA

**Version:** `0.1.0-alpha.20` / versionCode 20  
**Branch:** `feature/alpha20-bounded-cloud-audio-transcription`  
**Target:** Android 15 / HONOR ALI-AN00 / ARM64  
**Status:** Source implementation present; exact-head Android CI and real account/device acceptance required.

## Implemented in source

- Alpha.18 microphone capture remains foreground-only, permission-gated and user-initiated; PCM frames are 16 kHz mono, signed PCM16, nominally 100 ms each.
- Alpha.20 assembles ordered frames into canonical WAV chunks using a maximum ten-second PCM window and minimum one-second final flush.
- Cloud transcription is disabled by default. Enabling it requires saved/tested Core settings and a Worker readiness response showing the administrator-configured Free-plan flag.
- The Android client sends one bounded chunk to authenticated `POST /api/audio/transcribe`; it validates response ID, transcript, model and duration.
- At most one request is active. New chunks while a transcription runs are dropped; there is no backlog queue.
- The UI displays the transcript. Captured audio is not written to disk by this feature.
- Withdrawing consent turns off the upload gate, clears and detaches the WAV chunker, stops further frame accumulation and cancels pending client work. Already transmitted audio cannot be recalled.
- Leaving the foreground stops capture without flushing partial audio and cancels pending cloud transcription jobs.
- Worker validation enforces authentication, a configured Free-plan attestation flag, Workers AI binding, bounded JSON/base64, canonical WAV headers, duration and payload length before provider dispatch.
- The Worker fixes the model ID to `@cf/openai/whisper`, uses the existing server-side admission reservation and does not persist audio in this endpoint.

## Automated verification

- Previous Alpha.20 Node run on pre-fix head `8b5b1df` failed two of 28 Agent Workflow tests: oversized base64 classification and a test fixture that crossed the independent 460 KB JSON body ceiling before reaching WAV validation.
- Fix commit `4cd47d4f5cf959f86b4fe86f3ee969ef9338dfdf` separates malformed Base64 from encoded-payload overflow.
- Test commit `bb79784dff8bfd41d923de77c2bcccb670d0f5e0` uses a 10.5-second WAV fixture (over the WAV policy but below the JSON request cap) and asserts HTTP 400, `AUDIO_SIZE_OUT_OF_RANGE`, and zero provider calls.
- GitHub Node CI run `50006491109` on `bb79784` completed successfully. Agent Workflow sequential suite reported 171/171 passed; strict mode reported 116/118 pass with two expected skips and zero failures; Durable suite reported 32/32. See [Node CI run](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50006491109).
- The previous Alpha.20 Android run `50005947930` failed Kotlin compilation because `MainActivity.kt` omitted imports for `AudioPcmWavChunker` and `AudioPcmWavChunk`. The import correction, Alpha.20 package version and APK naming are included in the current source update. The failed run produced no APK; new exact-head Android CI is required.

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
- Physical Android 15 install, mic permission UX, HONOR OEM lifecycle behavior, acoustic input, battery, thermal and memory benchmarks.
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

A passing Node suite or APK build does not prove the account/device behavior above.
