# M1.6 and P2 integration — 2027-01-02

## M1.6: microphone stop handshake

The microphone notification now sends a dedicated ACTION_STOP_MICROPHONE request. The screen-share notification stop is bound to the projection session that existed when the user tapped it; a delayed request cannot stop a newer session. The service keeps or removes its microphone foreground-service state only after the Activity confirms the capture policy and, when stopping, the capture coroutine has completed and AudioRecord.release() has run. The Activity joins the capture job before completing the ordered broadcast. When screen projection remains active, the service downgrades to the media-projection foreground-service type; otherwise it removes the foreground notification and stops.

The policy intentionally distinguishes a direct microphone Stop from a screen-share Stop: the direct microphone action always stops the microphone, while stopping screen sharing preserves a foreground Listen session and stops it when the Activity is in the background.

## P2: observation freshness and provenance

- Captures carry window generation and content revision.
- Same-window content events invalidate stale in-flight or model-eligible observations.
- Window transitions revoke active claims and model context while retaining short-lived display history.
- Model eligibility expires after five seconds; display history remains bounded separately.
- Drafts prepared from a screen observation retain the originating observation ID and are rejected at send time if the observation is stale or replaced.
- Accessibility event handling is debounced so a burst of content-change notifications does not repeatedly publish snapshots.
- The currently selected input method (IME) is excluded from one-shot window claims. If the IME appears during the selected app's debounce, the still-active claim is returned to pending state with its original 60-second expiry; stale claims cannot requeue or replace a newer request. The prior model context is still invalidated, and the selected IME is resolved from Android's `Settings.Secure.DEFAULT_INPUT_METHOD` component ID.

## Integration boundaries

This branch is stacked on PR #67. It retains PR #67's session-bound ScreenFrame, active session tracking, reader-identity fence, atomic frame publication and stale-broadcast rejection. It deliberately does not reintroduce the older standalone CaptureSessionFence, which is redundant with the integrated reader and delivery fences.

The accessibility observer remains read-only. No new cross-app action or gesture capability is added. No merge, production signing, release, or HONOR X50 installation is included.

## Validation

The source changes are adapted from the exact previously validated M1.6 (4ffdf9f) and P2 (42b3e7e) checkpoints. This stacked integration still requires its own exact-head JVM/lint/ARM64, Android 15 emulator, Node and security validation. Passing earlier isolated branches is not a substitute for validation of this combined head.
