# NEXUS Skydive Alpha.15 — local inference hardening

**Date:** 2026-12-16  
**Branch:** `feature/android-live-alpha14`  
**Target:** HONOR ALI-AN00 / Android 15  
**Scope:** local inference lifecycle, response handling, model and Android foundation hardening

## Implemented in source

- A bounded response accumulator keeps only `Role.MODEL` text, ignores user/tool messages, never splits UTF-16 surrogate pairs, and distinguishes normal completion, empty output, truncation and interruption.
- LiteRT-LM 0.20.1 Engine/Conversation operations are serialized on a dedicated single-thread dispatcher.
- Streaming requests cap generated output at 256 tokens for the diagnostic smoke test.
- Kotlin Flow cancellation invokes LiteRT-LM `Conversation.cancelProcess()`. The cancelled Conversation is closed and never reused; a fresh Conversation is created on the existing Engine before the next request. If cancellation/disposal fails, the Engine is discarded.
- A ViewModel retains the native runtime across Activity configuration changes and arranges asynchronous cleanup after permanent screen removal.
- Android reports allocatable private storage through `StorageManager` and available/total RAM through `ActivityManager.MemoryInfo`; these are diagnostics, not hardware compatibility claims.
- Low-memory and out-of-memory paths report a recoverable status without marking the engine ready.
- Alpha.15 uses versionCode 15 / versionName `0.1.0-alpha.15`.

## Test-first and CI history

- Test-first commit `5ecd8f0` added response accumulator tests before the implementation. The expected red build failed because the accumulator class had not yet been added.
- The first implementation attempt at `08c4b20` compiled, but three tests failed when they instantiated LiteRT-LM's `Message` factories. The JUnit XML showed that the 0.20.1 Message bytecode is class-file version 69 (Java 25), while CI's Java 17 test worker supports class-file version 61.
- Commit `81d3fac` moved unit-test inputs to a pure Kotlin role/text-parts seam. Production still adapts real LiteRT-LM `Message` objects. Five tests now cover role filtering, aggregation, empty output, bounded output, interrupted-stream classification and Unicode-safe truncation.
- The full Android workflow for `81d3fac` is being validated. Replace this line with the final run result, test totals, lint count, APK digest and artifact reference after the run completes.
- Node/Core CI for `81d3fac` has passed. Android CI is not considered passed until the Android workflow finishes its APK identity/permission/signature checks and uploads both artifacts.

## External API validation

The dependency is pinned to `com.google.ai.edge.litertlm:litertlm-android:0.20.1`. Google's v0.20.1 Kotlin API exposes `sendMessageAsync(contents, maxOutputToken)` as a Kotlin Flow and `Conversation.cancelProcess()`. The matching native API documents that a Conversation cancelled with `CancelProcess()` must not be reused. Alpha.15 stops native generation, disposes the cancelled Conversation and replaces it before another request.

## Runtime/device verification boundary

- The current Android code has not yet been installed/launched on an Android 15 emulator or the HONOR ALI-AN00.
- The cloud Android 15 device session could be started, but the prior APK upload endpoint did not resolve through DNS. That attempt did not install the app; no app screenshot or app Logcat was captured.
- No actual `.litertlm` model file was supplied/imported. No real model response, parser compatibility, inference latency, peak memory, thermal behavior or physical HONOR test is claimed.
- The Gemma 3n E2B candidate is a separate multi-gigabyte model asset with its own access and terms; it is not bundled in the APK or committed to GitHub.
- No CameraX capture, microphone/AudioRecord capture, offline speech recognition, video decoding or timestamped A/V fusion is included in this phase.

## Manual on-device acceptance

1. Install the successful Alpha.15 debug artifact on Android 15.
2. Import a real compatible `.litertlm` model after reviewing and accepting its license terms.
3. Complete full SHA-256 verification and LiteRT-LM initialization.
4. Run the text smoke test; a clean pass requires normally completed, model-authored streamed text.
5. Cancel a longer request, then immediately run another prompt to verify that a fresh Conversation works.
6. Rotate the Activity while idle and during inference to verify ViewModel retention and cancellation recovery.
7. Capture screenshots and sanitized Logcat, and repeat on HONOR ALI-AN00. Record memory, storage, thermals, latency and any crash/recovery behavior.
