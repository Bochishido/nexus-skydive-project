# NEXUS implementation progress

**Updated:** 2027-01-02 (Asia/Yangon)  
**Repository:** [Bochishido/nexus-skydive-project](https://github.com/Bochishido/nexus-skydive-project)  
**Scope:** isolated Android hardening branches only. PR #57 and `main` are not modified.

## Completed and CI-verified

### M1.6 — microphone Stop and screen-frame session fencing

Branch: `android/capture-stop-session-fence-2027-01-02`  
Head: [`4ffdf9f6cd18b90596de0cc2a9d501c7d1e5e33b`](https://github.com/Bochishido/nexus-skydive-project/commit/4ffdf9f6cd18b90596de0cc2a9d501c7d1e5e33b)  
GitHub Actions run: [53191870007](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53191870007) — **success**.

Changes:
- Give the microphone notification its own Stop action; it no longer sends the full screen-share Stop command.
- Send a request ID through an app-scoped ordered broadcast. The foreground service waits for the Activity to stop the audio job and for the capture coroutine's cleanup path to release `AudioRecord` before it changes/removes its foreground state.
- Cancel pending transcription work and wipe queued offline audio when Stop is requested. A cloud request already transmitted cannot be recalled.
- Add a monotonically increasing capture-session fence. Each ImageReader listener captures its session ID; callbacks from an ended session cannot publish frames into a later session.

Evidence:
- JVM tests: **336 tests, 48 suites, 0 failures, 0 errors, 0 skipped**.
- Android 15 emulator instrumentation: **12 tests, 0 failures, 0 errors, 0 skipped**.
- Lint and ARM64 debug APK build/check steps succeeded.
- Emulator logcat had no recorded fatal exception, AndroidRuntime crash, ANR or fatal signal.
- Evidence artifacts: `nexus-skydive-android-unit-test-reports` (artifact 18422713112), `nexus-skydive-android-15-emulator-evidence` (artifact 18423412063), `nexus-skydive-m1-5-arm64-debug-candidate` (artifact 18423240549).

Limitations: the emulator self-test explicitly marked Accessibility service connection, NEXUS Core configuration and local-model readiness as blocked/not configured. It also did not start microphone, camera, screen recording or Accessibility observation. Therefore these CI results do not validate real MediaProjection + microphone behavior, nor physical HONOR X50 performance. The capture-generation race was a reasoned concurrency candidate; the unit test verifies the fence policy, not a real device callback race.

## Implemented; latest CI stage still pending

### P2 — fresh observation context and content revision invalidation

Test-only RED branch: `android/observation-freshness-2027-01-02`, commit `7de9158ac42dcbbea6b9276ee983383d51abc0f0`. Its workflow failed at the expected unresolved APIs (`latestForModel`, `invalidateForContentChange`, `invalidateForWindowChange`), confirming the missing behavior before implementation.

Implementation branch: `android/observation-freshness-impl-2027-01-02`  
Head: [`42b3e7ee4a93c909503887dbed790a31fb386ba2`](https://github.com/Bochishido/nexus-skydive-project/commit/42b3e7ee4a93c909503887dbed790a31fb386ba2)  
GitHub Actions run: [53193144511](https://github.com/Bochishido/nexus-skydive-project/actions/runs/53193144511) — unit/lint/ARM64 job **success**; Android 15 emulator job was still running at this update.

Changes:
- Separate a screen observation retained for display from one eligible for AI/model context.
- Enforce the existing five-second model freshness limit on both manual screen-context preparation and the agent screen-observation tool. Keep display history under its existing 120-second limit.
- Bind prepared screen text to an observation ID; block Send when that observation has expired or been invalidated. Keep the provenance marker after a blocked send so repeated taps cannot bypass the guard with stale draft text.
- Track same-window content revisions through accessibility event types (window/content/text/scroll/click). Debounce changes while a one-shot capture is pending; reject superseded claims and invalidate model context after a content or window change.
- Do not read raw text from AccessibilityEvent objects. UI content is still read only through the existing one-shot, bounded capture path.

Evidence:
- JVM tests: **343 tests, 48 suites, 0 failures, 0 errors, 0 skipped** in artifact 18423029261.
- The initial test-only RED workflow is distinct from the green implementation workflow; do not describe the intentional RED result as a production regression.
- The implementation workflow's Android 15 emulator instrumentation job was still in progress at the update time. Do not treat P2 as fully verified until it completes.

Limitations: event-based invalidation is conservative and best-effort; it is not a formal guarantee that every pixel/UI mutation generates a relevant accessibility event. Physical HONOR X50 testing is still required for event frequency, debounce behavior and service lifecycle.

## Next verification and implementation order

1. Finish and inspect the P2 Android 15 emulator run and evidence. Repair any real failure on its isolated branch.
2. After P2 passes, review both source diffs again and update this record with exact final CI states.
3. Implement M2.1 audio timestamp anchoring separately: use `AudioRecord.getTimestamp(..., TIMEBASE_BOOTTIME)` where valid, preserve a clearly labelled estimated fallback, and test monotonicity/offset/session resets.
4. Implement a bounded synchronizer that pairs only same-session audio windows and appropriately timed screen samples. Keep one pending frame and one bounded audio window; drop stale/cross-session input and wipe displaced buffers.
5. Verify the selected local model's actual image+audio capability before exposing fused inference. Do not create a cloud fallback.
6. Qualify MediaProjection, microphone Stop, timestamp drift, thermal load, memory and inference latency on the physical HONOR X50. Emulator CI is not a substitute.

## Explicitly unchanged

- PR #57 remains open/draft/unmerged.
- `main` is untouched.
- No branch was merged or deployed.
- No APK was installed and no HONOR X50 settings or permissions were changed.
