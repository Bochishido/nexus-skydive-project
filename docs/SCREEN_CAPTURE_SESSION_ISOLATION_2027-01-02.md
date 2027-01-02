# Screen capture session isolation — 2027-01-02

## Purpose

Prevent a delayed MediaProjection callback, queued frame, analysis task, or status broadcast from an ended capture session from being adopted by a later session.

## Session ownership

- `ScreenFrameDelivery.beginSession()` allocates a monotonically increasing in-process session ID and clears the capacity-one pending-frame channel.
- Every `ScreenFrame` carries the session ID that created it.
- `ScreenFrameDelivery.offer()` rejects and wipes frames whose session ID is not active.
- `ScreenCaptureReaderFence` binds each active session to exactly one current `ImageReader` identity. Replacing a reader invalidates callbacks from the old reader; an old resize cannot replace a reader belonging to a newer session.
- `ScreenCaptureService` rechecks both the reader/session fence and the delivery session before admitting a sampled frame; its final reader check and queue handoff are atomic with respect to resize/end.
- Session end invalidates the reader fence and delivery channel before the underlying capture resources are released.

## Activity ownership

- The Activity stores the session ID announced by the service.
- Delayed start/stop broadcasts are ignored when they do not match the active delivery or Activity session.
- A newly announced session cancels the prior collector/analysis, closes the prior retained frame, clears the previous analysis output, and starts collecting for the new session.
- The collector and the local analysis entry point independently verify session ownership before retaining or consuming a frame.

## Regression coverage

- A frame from a previous session is rejected and wiped.
- Ending a previous session cannot end or clear the newer session.
- Replacing a reader invalidates callbacks from the old reader.
- A delayed resize from an older session cannot replace the current reader.
- Activity-side collector and analysis paths reject frames from inactive sessions.

## Verification boundary

This change requires exact-head JVM tests, lint, ARM64 packaging, Android 15 emulator tests, Node CI, repository guardrails, and security analysis. Passing emulator checks does not establish physical HONOR X50 behavior. The physical-device capture/restart/resize checks remain separate acceptance work.

No merge, production signing, release, or handset installation is implied by this record.

## Atomic publication boundary

The final frame handoff executes while the reader-identity fence is held. A resize/end transition therefore cannot interleave between the final reader identity check and the capacity-one queue offer. The queue independently checks the session ID, so an ended session is still rejected even if its callback had completed image encoding before shutdown.
