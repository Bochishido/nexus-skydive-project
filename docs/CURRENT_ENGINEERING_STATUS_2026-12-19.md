# NEXUS Skydive — current engineering status

**Updated:** 2026-12-19  
**Android app version:** `0.1.0-alpha.28` (versionCode 28).  
**Repository:** `Bochishido/nexus-skydive-project`  
**Latest verified source head:** `ab948c736da18c45a0ab9b69ffd88e7f23701c46`  
**Current qualification branch:** `feature/alpha29-qualification-hardening`  
**Target:** HONOR ALI-AN00 · Android 15 · ARM64 · phone-only  
**Policy:** Free-first; local inference where installed; optional explicitly configured cloud; no automatic paid fallback.

## Source and integration status

The Nocturne Observatory UI branch is the newest verified implementation as of this record. It is 21 commits ahead of `feature/m2-burmese-english-tts` and is the proposed UI continuation of the M2 speech/runtime foundation. Draft PR #15 remains open and targets the M2 branch. It is not merged into `main`.

The repository default branch is still an older Node/Core checkpoint and does not contain the current native Android app module. The native Android app exists on the feature branches. Do not use `main` as the Android continuation base until a deliberate promotion PR is reviewed and merged.

## CI evidence

| Check | Exact source | Result |
|---|---|---|
| Android unit tests, lint and debug APK | `ab948c736da18c45a0ab9b69ffd88e7f23701c46` · [run 50250410990](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410990) | Passed; 113 JVM tests, 0 failures/errors/skips |
| Node/Core regression | same SHA · [run 50250419220](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250419220) | Passed |
| APK artifact | [Alpha.28 debug artifact](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50250410990) · ID `17205573542` | Uploaded; debug signing only |

The APK workflow checks the application ID/version, required permissions, ARM64-only native libraries, APK v2 signature and SHA-256. This is build evidence, not device acceptance.

## Implemented in source

- Native Kotlin/Jetpack Compose application and Nocturne Observatory visual redesign.
- LiteRT-LM local text chat, cancellation and bounded local transcript.
- User-selected local photo attachment and bounded still-image preprocessing for local model input.
- Local model import with SHA-256 verification, atomic activation and RAM/storage preflight.
- Nara SAR completed-chunk local ASR path.
- Optional explicit-consent bounded cloud Whisper transcription.
- Nara Mini offline TTS voice packs with Speak/Stop and optional completed-reply auto-speech.
- Foreground CameraX preview and explicit still capture.
- Core HTTPS connection and proposal-only task planning.
- Fail-closed execution-gate state and a lifecycle-only AccessibilityService.

## Not implemented or not accepted

- Exact-head installation/launch and visual interaction tests on HONOR ALI-AN00.
- Real compatible model import, generation response and repeatable cold/warm initialization benchmarks.
- True streaming ASR with partial hypotheses, VAD, end-of-turn and barge-in.
- Natural low-latency live voice with synchronized speech/text and echo handling.
- Continuous camera/video understanding, local video-file audio/video fusion and timestamped event pipeline.
- Android MediaProjection screen sharing.
- General AccessibilityService tree observation, screenshot capture, redaction and action dispatch.
- Exact-action approval queue, verified execution, durable task journal and crash-safe recovery.
- HONOR memory, thermal, battery, frame-pacing and long-duration stability measurements.
- Production signing identity, upgrade-safe release process and GitHub release.

## Model admission boundary

The local importer currently caps the `.litertlm` file at 3,000,000,000 bytes and reserves 256 MiB of storage while importing. Initialization preflight requires available RAM at least equal to the model file size plus 1 GiB. File size is not a reliable predictor of runtime peak memory; this is a conservative preflight rather than proof of compatibility. The linked Gemma source is a candidate only: verify the exact asset size, terms, LiteRT-LM compatibility and device behavior before recommending or downloading it.

Do not remove or weaken these bounds to make a larger download appear supported. Model selection must be based on exact artifact metadata and target-device measurements.

## Release and acceptance

There is no production GitHub release. The current APK is a workflow-generated debug-signed test artifact. Target-device acceptance remains 0/100 until Android runtime evidence has been collected; this does not negate unit/CI success.

A release candidate must include:
1. Exact-source APK build and checksum.
2. Emulator installation/launch and UI regression evidence.
3. Physical HONOR ALI-AN00 installation/launch, model generation, microphone, camera, UI/font-scale, crash and recovery evidence.
4. RAM, latency, thermal, battery and long-session measurements.
5. Stable production signing and tested upgrade path.
6. Updated acceptance register with evidence references and explicit residual risks.

## Continuation rule

Continue from `feature/alpha29-qualification-hardening`, which is created directly from the green Nocturne head. Preserve the M2 speech/runtime foundation. Do not merge draft PRs in bulk, rewrite history, promote to `main`, alter billing policy, or relax model admission without exact-source evidence and review.
