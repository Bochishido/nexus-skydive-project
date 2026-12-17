# Alpha.27 ARM64 and bilingual TTS QA — 2026-12-17

## Exact source checkpoint

- Branch: `feature/m2-burmese-english-tts`
- Commit: `0648f20cda36cc81f80c2d7f6b01c833339d1da9`
- Commit URL: https://github.com/Bochishido/nexus-skydive-project/commit/0648f20cda36cc81f80c2d7f6b01c833339d1da9
- Android workflow: https://github.com/Bochishido/nexus-skydive-project/actions/runs/50052990999
- Node workflow: https://github.com/Bochishido/nexus-skydive-project/actions/runs/50052990915

## Alpha.26 qualification

Alpha.26 exact head `88e9d240ccb39c75ef6c30c9dee4bc5f6b32b37a` passed both push workflows. Android artifact checks, signature verification and upload passed. The downloaded JVM reports contain 93 tests across 17 suites, with zero failures, errors or skips.

The Alpha.26 APK was 240,181,099 bytes and contained four native ABIs (ARM64, ARMv7, x86 and x86_64). That was unnecessary for the stated ARM64-only HONOR target.

## Alpha.27 implementation

- Restricts Android native packaging to `arm64-v8a`.
- Adds a CI assertion that the APK contains ARM64 libraries and no ARMv7/x86/x86_64 libraries.
- Closes ONNX Runtime session options after session creation; if decoder creation fails, the already-created encoder is closed. Engine close is idempotent and attempts to close both sessions.
- Adds persisted, explicit opt-in automatic speech for completed local chat replies. It requires an installed, verified offline voice and only speaks `COMPLETE` output; empty, truncated and interrupted results are excluded.
- No model weights are bundled in the APK or repository. No automatic paid speech or inference provider is introduced.

## Alpha.27 exact-head CI

Both push workflows passed on the exact commit above.

Android run `50052990999`: Gradle unit tests, lint, APK assembly, package/version and permission checks, APK signature verification, ARM64-only assertion, checksum generation and artifact upload all passed.

Node run `50052990915`: Skydive normal/strict and Durable suites, Core root, Agent Workflow and Core–Skydive API integration suites all passed.

Downloaded Android test reports: 94 tests across 17 JVM suites; 0 failures, 0 errors and 0 skipped. The additional case tests the automatic speech consent/outcome policy. Lint completed with 14 warnings and 1 hint; no lint failure. Findings include the existing target-SDK advisory, dependency/version advisories, the intentional ARM64-only ABI / ChromeOS warning, state autoboxing, usable-space calls and KTX suggestions.

## Alpha.27 APK artifact

- GitHub artifact: `nexus-skydive-android-alpha-27-debug`
- Artifact ID: `17117365189`
- SHA-256 (artifact ZIP): `728d5ab9a5838083729ced46ca51b9b63ff9ec4c1f916e2fc7fc542f0b8df4bb`
- APK file: `NEXUS_Skydive_Android_Alpha27_debug.apk`
- APK size: 102,832,245 bytes
- APK SHA-256: `71bd12bbb10cd47245f53dc63085b6c2e9d062e85d2349d783ab1b74ce3bb29b`
- ABI inspection of the downloaded APK: `arm64-v8a` only (9 native library entries).
- Build metadata: version `0.1.0-alpha.27`, package `com.bochishido.nexus.skydive`, min SDK 30, target SDK 35, compile SDK 36, debug signing.
- Artifact expires 2027-01-16.

Compared with Alpha.26, Alpha.27 removes 137,348,854 bytes (approximately 57.2%) from the APK by excluding the three non-target ABIs. This comparison is based on the downloaded APK byte sizes.

## Acceptance boundary — do not overstate

- Alpha.27 is **CI-qualified**, not device-accepted.
- The APK is a debug-signed test build, not a production release.
- No physical HONOR ALI-AN00 installation, real Nara voice-pack download, Burmese/English speech quality test, automatic TTS playback test, microphone test or performance/thermal/battery measurement has been recorded.
- A cloud Android 15 emulator install was not completed in this QA cycle. Do not infer emulator acceptance from CI.
- The current local Burmese/English TTS is still Nara Mini v1 chunked synthesis, not token-level audio streaming.
- Nara SAR offline ASR is not yet integrated. Its current upstream workflow is completed-audio chunk transcription, not true continuous streaming, VAD or turn-taking. Model download, integrity, decoder, memory admission and handset inference still need implementation and independent validation.

## Next engineering priorities

1. Integrate an optional, explicitly started, offline Burmese/English ASR path using a pinned upstream model revision and SHA-256-verified assets; preserve the current cloud transcription as an explicitly separate consent path.
2. Port and test the upstream normalization, CTC beam search, language-model lookup and Burmese syllable constraints rather than substituting greedy decoding.
3. Bound download size, free storage, working memory and CPU threads; stop cleanly on backgrounding, permission revocation and cancellation.
4. Surface completed chunk transcripts to the chat draft for user review; do not auto-send recognized speech.
5. Add device acceptance instructions and collect actual HONOR logs/screenshots, memory/latency and audio-quality evidence before raising the Android-only acceptance score.

## Existing project scope remains in force

Android-only, free-first, no required PC companion, no paid fallback, no bundled model weights, user-controlled microphone/camera capture and truthful distinction between source/CI proof and actual device behavior. Continue on this feature branch; do not restart from main.
