# NEXUS Skydive — M1.6 capture hardening and M2 observation identity specification

**Specification date:** 2027-01-02 (Asia/Yangon)  
**Product baseline:** PR #57, draft and unmerged; exact verified Android code checkpoint `d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e`.  
**Current PR documentation head:** `fa68b780d4b36e40d55b1b483fcdae4e54974baf`.  
**Target device:** HONOR ALI-AN00 / HONOR X50, Android 15, MagicOS 9, ARM64.  
**Status:** implementation specification; product-distribution choice remains owner-controlled. No generic accessibility action executor is authorized by this document.

## 1. Decisions and findings

The next work is not model shopping or a large rewrite. It is to make capture Stop, frame ownership and screen-observation identity enforceable at the boundaries where Android callbacks and UI state cross.

| Priority | Finding | Evidence level | Required disposition |
|---|---|---|---|
| P0 | A general-purpose assistant cannot rely on the Google Play AccessibilityService exception for LLM-driven autonomous planning and execution. | Confirmed by current Play policy | Owner chooses distribution profile before expanding accessibility action scope. |
| P1 | The microphone-only notification says “Stop to end it”, but its intent stops the foreground service, not necessarily the Activity-owned AudioRecord job while MainActivity remains STARTED. | Confirmed by source path; not yet physically reproduced | Separate microphone Stop from screen-share Stop and route microphone Stop to the Activity-owned recorder. |
| P1 | An ImageReader callback can still be encoding while Stop clears the capacity-one channel; the callback currently has no session-identity check at the final publish boundary. | Source-inferred race; not yet reproduced | Fence every capture callback and serialize final publish with session invalidation. |
| P2 | The accessibility observer listens only for window-state changes. Existing observation data can remain readable for up to 120 seconds, while the policy's stricter 5-second freshness function is not enforced by the current MainActivity chat/tool read paths. | Confirmed from current source paths | Track content revisions and separate historical display from model-context freshness. |

The existing NEXUS approval-capability implementation is not part of this repair and must remain unchanged. No generic tap/type/swipe executor is introduced.

## 2. Source evidence — exact inspected code

All NEXUS paths below were inspected at `d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e`. The PR documentation commits after that code checkpoint did not change Android source.

### 2.1 Notification Stop mismatch

- [ScreenCaptureService.kt — notification actions and start/stop routing](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/java/com/bochishido/nexus/skydive/screen/ScreenCaptureService.kt)
  - `onStartCommand` routes `ACTION_STOP` to `stopCapture()`.
  - `buildMicrophoneNotification()` uses the same `ACTION_STOP` PendingIntent and tells the user: “Live voice capture is active. Tap Stop to end it.”
  - The microphone's actual `AudioRecord` collector is not owned by this service.
- [MainActivity.kt — capture status receiver and microphone owner](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/java/com/bochishido/nexus/skydive/MainActivity.kt)
  - The status receiver stops the microphone after screen-share stop only when Activity state is below STARTED.
  - When the Activity remains STARTED, the microphone job can remain active after a user taps the microphone-only notification's Stop action.
  - `stopMicrophoneCapture(flushPartial)` cancels the Activity-owned capture coroutine; its structured cleanup must remain the path that releases the recorder and wipes the chunker.
- The screen-sharing notification has different wording: “Stop sharing”. Preserve this distinction. Do not silently change screen-share Stop to terminate foreground Listen when the Activity remains visible; that is existing behavior and may be intentional.

### 2.2 In-flight frame publish race

- [ScreenCaptureService.kt — ImageReader callback and teardown](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/java/com/bochishido/nexus/skydive/screen/ScreenCaptureService.kt)
  - `onImageAvailable` acquires/encodes a frame and calls `ScreenFrameDelivery.offer(frame)`.
  - `stopCapture` disables the listener, releases resources and clears the pending channel.
  - A callback already in progress can reach `offer` after the clear because the callback carries no capture-session identity and there is no final publish fence.
- [ScreenFrameDelivery.kt](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/java/com/bochishido/nexus/skydive/screen/ScreenFrameDelivery.kt) uses a capacity-one channel and wipes undelivered frames. Keep that ownership model.
- [ScreenFrame.kt](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/java/com/bochishido/nexus/skydive/screen/ScreenFrame.kt) copies its input bytes and wipes its owned payload on close. Preserve this behavior.

### 2.3 Observation freshness gap

- [SkydiveAccessibilityService.kt](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/java/com/bochishido/nexus/skydive/accessibility/SkydiveAccessibilityService.kt) currently handles only `TYPE_WINDOW_STATE_CHANGED` and increments a window generation.
- [skydive_accessibility_service.xml](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/res/xml/skydive_accessibility_service.xml) subscribes only to `typeWindowStateChanged`.
- [ScreenObservationPolicy.kt](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/java/com/bochishido/nexus/skydive/accessibility/ScreenObservationPolicy.kt) defines `MAX_OBSERVATION_AGE_MS = 5_000`, `MAX_DISPLAY_AGE_MS = 120_000`, and `isFresh(...)`.
- [ScreenObservationStore.kt](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/java/com/bochishido/nexus/skydive/accessibility/ScreenObservationStore.kt) exposes `latest(now)`, which uses the longer display TTL.
- [MainActivity.kt](https://github.com/Bochishido/nexus-skydive-project/blob/d5b46c2a66573fe428e6cf4a4fa5cd7107fbaa4e/android/app/src/main/java/com/bochishido/nexus/skydive/MainActivity.kt) uses `ScreenObservationStore.latest(...)` to prepare a local-chat draft and to service `read_current_screen_observation`. These paths do not currently enforce the policy's 5-second model-context freshness predicate or a content revision.
- The current one-shot capture correctly omits editable/password values and treats screen text as untrusted. Those safeguards must remain.

## 3. P0 — product and distribution gate

Google Play's current AccessibilityService policy says that an app using the API for automation must be limited to a narrow, clearly understood purpose and prohibits an app from autonomously initiating, planning and executing actions or decisions through the API. The exception is for verified accessibility tools whose primary purpose is assisting people with disabilities. A general-purpose assistant does not qualify merely because some users may benefit from voice interaction.

Official references reviewed 2027-01-02:
- [Google Play — Use of the AccessibilityService API](https://support.google.com/googleplay/android-developer/answer/10964491)
- [Google Play — Permissions and APIs that Access Sensitive Information](https://support.google.com/googleplay/android-developer/answer/16558241)

### Required owner choice

Select one before expanding native cross-app UI action scope:

1. **Private sideload profile.** May explore a broader user-authorized personal-agent capability, while still respecting Android security, consent, foreground-service and sensitive-data boundaries. This does not make arbitrary automation safe or remove platform restrictions.
2. **Google Play general-assistant profile.** Keep AccessibilityService read-only for observation/compatibility where permitted; prefer narrower Android APIs, explicit app intents, content providers and user-directed handoff. Do not implement LLM-driven AccessibilityService action planning/execution.
3. **Both profiles.** Use separate capability sets and truthful UI/store disclosures. Do not ship one unrestricted action module and assume the Play declaration can neutralize the restriction.

Do not set `isAccessibilityTool=true` unless the product is genuinely designed primarily to assist people with disabilities and satisfies the policy. Do not implement a generic AccessibilityService executor before this decision is recorded.

### Architecture consequence

Keep the model/planner independent from platform capability. Add capability profiles to the registered-tool catalogue, not hidden runtime heuristics. A tool unavailable in the selected distribution profile must be absent or return a deterministic blocked capability result. Android remains the authority for permissions, capture, approval and dispatch. A cloud model may propose work; it cannot authorize it.

**Exit:** one recorded owner decision, a Play/sideload capability matrix, and a reviewed disclosure/data-egress statement. No implementation of generic cross-app action dispatch is part of M1.6.

## 4. P1 — M1.6 capture Stop and session fencing

### 4.1 Stop actions must be semantically distinct

Keep two independent commands:

- `ACTION_STOP` (or a renamed constant with a migration-safe intent action): stop MediaProjection screen sharing. The visible action remains “Stop sharing”.
- `ACTION_STOP_MICROPHONE`: stop Activity-owned microphone capture. The microphone-only notification action must use this action, not the screen-share action.

The microphone-only service cannot directly release the Activity-owned `AudioRecord`; it must send an app-private, non-exported/receiver-not-exported stop request to the Activity-side capture owner. Register that action with the existing app-private receiver and handle it regardless of whether the Activity is STARTED. The notification action's effect must not depend on Activity visibility.

On a microphone stop request:
1. Cancel the Activity-owned microphone collection with `flushPartial = false`; explicit Stop must not submit a final partial audio segment.
2. Cancel pending transcription/check jobs, clear queued offline audio chunks, clear/wipe the active chunker through the existing capture coroutine's `finally`, and allow `AudioRecord` release to complete.
3. Set truthful status. Do not say “App left the foreground” when the user stopped from the notification.
4. If screen projection is not active, remove the microphone-only foreground notification and stop the service.
5. If a stale microphone notification action arrives after the service has become a screen-share session, stop only the microphone and preserve projection. The normal screen-share notification continues to expose “Stop sharing”.

For a screen-share stop:
- Stop MediaProjection, frame collection, current frame analysis and pending frame delivery.
- Preserve Listen only while the Activity is visible if that remains the desired, explicitly presented behavior. When the Activity leaves STARTED, the existing lifecycle rule stops it.
- If product UX later chooses “Stop all capture”, expose a separate, clearly named action. Do not overload “Stop sharing”.

### 4.2 Pure notification-stop policy

Introduce a small JVM-testable policy with two action identities:
- `MICROPHONE_STOP` always stops microphone capture, independent of Activity lifecycle.
- `SCREEN_SHARE_STOP` stops microphone capture only when the Activity is not STARTED, preserving the current foreground Listen behavior.

The policy must be used by the Activity receiver. Avoid duplicating a subtly different conditional inside the service and UI.

### 4.3 Capture-session fence

Introduce a pure Kotlin, synchronized `CaptureSessionFence` (name may change, semantics must not):

- `begin(): Long` returns a unique, strictly increasing session ID and makes it current.
- `isCurrent(sessionId): Boolean` checks identity, not merely a Boolean “capturing” flag.
- `publishIfCurrent(sessionId) { ... }` holds the same lock used by Stop while performing the final non-blocking queue offer.
- `end(sessionId): Boolean` invalidates only the matching active session. An old callback/old MediaProjection stop callback must not invalidate a newer session.
- IDs are never reused after stop/restart; invalid or stale tokens fail closed.

Service integration:
1. Begin a session before attaching ImageReader callbacks.
2. Each callback captures the session ID in its listener closure. The MediaProjection callback also captures the same ID.
3. On Stop/onStop, invalidate the session synchronously before disabling listeners, closing readers, releasing displays or clearing the delivery channel.
4. After encoding, recheck session ID and reader identity inside the serialized publish gate immediately before `ScreenFrameDelivery.offer`.
5. If the session or reader is stale, do not offer; close the frame so its owned JPEG bytes are wiped.
6. Resized/replaced ImageReaders must not publish a late frame from the old reader. Check the reader identity or include a monotonically increasing reader generation.
7. After invalidation, clear pending delivery and reset frame cadence state.
8. A late callback from an old session is a no-op. An old projection callback cannot stop a new session.

Do not hold the fence lock while doing image encoding, bitmap allocation, JPEG compression, disk/network I/O or model inference. The lock covers only identity validation and the final fast in-process offer.

### 4.4 M1.6 tests and acceptance

**JVM RED/GREEN tests**
- Microphone notification Stop requests microphone cancellation while Activity is STARTED.
- Microphone notification Stop also requests cancellation while Activity is stopped.
- Screen-share Stop preserves foreground Listen but stops it after the Activity is backgrounded.
- A stopped session cannot publish after a new session starts.
- An old Stop callback cannot invalidate the new session.
- Stop serializes with an already-admitted final publish; after Stop returns, no old-session publish can occur.
- Rejected frames are closed/wiped.
- Repeated start/end cycles yield different IDs.

**Android instrumentation**
- Tap the microphone-only notification Stop while MainActivity remains STARTED; assert capture job stops and recorder releases.
- Tap microphone Stop while MainActivity is backgrounded; assert microphone stops and service notification is removed.
- Start Listen, then Share screen; verify the combined service type and microphone stop semantics.
- Tap screen-share Stop while Activity is STARTED; verify projection/frame collection stops and foreground Listen behavior matches the explicit UX policy.
- Repeat screen-share grant/stop/regrant; verify fresh consent and no old-session frames.
- Force an in-flight encode to overlap Stop and immediate restart; assert no old frame enters the new session.
- Exercise projection revoke, service destruction, permission revoke and Activity destruction.
- Exercise rotation/resize while a callback is in progress; old reader frames must not be published.

**Exit:** JVM suite and Android 15 instrumentation pass on the exact code SHA. No stale frame after Stop/restart; microphone Stop actually stops the recorder. Physical HONOR qualification remains a separate gate.

## 5. P2 — observation content identity and freshness

### 5.1 Separate window identity from content identity

Keep `windowGeneration` for a foreground package/window transition. Add a content revision that advances when the selected window visibly changes without changing its identity.

A proposed observation identity is:

`(packageName, windowId, windowGeneration, contentGeneration, capturedAtElapsedRealtimeMs, requestId)`

Do not use a raw AccessibilityNodeInfo object or a bare coordinate as a persistent identity. Store only stable primitive metadata and the already-sanitized bounded observation.

### 5.2 Event subscription

The current service observes only `TYPE_WINDOW_STATE_CHANGED`. Extend metadata event coverage in a controlled, measured way:
- `TYPE_WINDOW_STATE_CHANGED`: new visually distinct window/pane; update active package/window identity and invalidate the old observation.
- `TYPE_WINDOWS_CHANGED`: system window added/removed/bounds/layer changes; reconcile the active window identity using the event window ID and current window list.
- `TYPE_WINDOW_CONTENT_CHANGED`: content/subtree mutation.
- `TYPE_VIEW_SCROLLED`: scroll position changed.
- `TYPE_VIEW_TEXT_CHANGED`: editable content changed; use only as a change signal, never copy the event's text into the observation/event log.
- Add `TYPE_VIEW_FOCUSED` only if target freshness tests show it is needed; filter IME/system-window noise.

Android defines window-content, view-scroll and system-windows events separately. The existing 100 ms `notificationTimeout` is an event-delivery coalescing setting, not proof that a screen is fully settled. Use a deterministic debounce/quiet period as well.

Official API reference:
- [AccessibilityEvent](https://developer.android.com/reference/android/view/accessibility/AccessibilityEvent)
- [AccessibilityServiceInfo notificationTimeout](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo)

### 5.3 Event handling rules

- Event callbacks update only package/window identifiers, monotonically increasing revisions and timestamps. They do not traverse the node tree or retain raw UI text.
- Ignore NEXUS's own overlay, IME and unrelated system events for the selected external app.
- Only a user-authorized one-shot request may initiate a content read. Content events alone never arm or trigger a screen capture.
- When the active package/window changes, invalidate the previous “current” observation immediately.
- For content events in the currently selected package/window, advance the content revision and reschedule the pending one-shot capture after a quiet interval.
- Bind the capture claim to the latest content revision after the quiet interval. If the revision changes while the tree is being read, discard the partial observation and retry only within the same unexpired one-shot request and a bounded attempt/deadline budget.
- A new request, clear action, service disconnect or window change revokes the old claim.
- Use a monotonic clock. Reject timestamp regression and window-ID reuse without a new generation.

### 5.4 Historical display versus model context

Split the current `latest(now)` contract into two explicit reads:

- **Latest for display:** may retain the last sanitized observation for the existing display TTL (up to 120 seconds), but must label it with its capture time and a stale/current state. Historical display must never be mistaken for current screen state.
- **Latest for model context:** usable only when the age is within `MAX_OBSERVATION_AGE_MS`, package/window generation matches the active window, and content generation has not changed since capture. Otherwise return a stable `STALE_OBSERVATION` result and require a new user-authorized observation.

Both `prepareScreenObservationForLocalChat` and `read_current_screen_observation` must use the model-context read. Preserve the user-reviewed chat draft; never auto-send a screen observation.

### 5.5 P2 tests and acceptance

- Content revision advances on content/text/scroll events for the active window.
- Events from another package/window do not mutate the selected window's content revision.
- Window state/windows-changed invalidates an observation from the previous window.
- A content change during the debounce period restarts the settle timer and captures only the stable revision.
- A content change during node traversal rejects the partially read snapshot.
- A new request or clear action revokes the pending capture.
- A five-second-old observation is rejected for model context even if still retained for historical display.
- A display-retained stale observation is visibly labelled stale and cannot be read through the “current” tool.
- Window-ID reuse cannot make an old observation current again.
- Password and editable values remain omitted; screen text remains delimited as untrusted input.
- Event storms remain bounded: no tree traversals per event, no unbounded work queue and no continuous capture without a request.

**Exit:** no stale “current screen” context can be attached to chat/tool input; event-to-observation latency and meaningful-change recall are measured on a labelled screen corpus.

## 6. HONOR X50 qualification matrix

Emulator CI is necessary but cannot qualify MagicOS behavior. Record handset/build details and a sanitized test ID, not personal screen contents.

| Scenario | Evidence to collect | Pass condition |
|---|---|---|
| Microphone-only notification Stop, Activity STARTED | State transition, recorder-release status, queue count | Capture and recorder stop; no final partial chunk |
| Microphone-only notification Stop, Activity background | Notification/service state and recorder release | Capture stops; service removed |
| Screen-share Stop with foreground Listen | Projection and microphone states | Screen ends; Listen follows the documented foreground policy |
| Listen-before-Share | FGS type, mic state, screen frame state | Both active only after required consent/permission |
| Projection denial/revoke | Status, callback and resource state | Fail closed; all screen resources released |
| Stop/restart during encode | Session IDs, frame ownership, queue depth | No old-session frame delivered |
| Rotation/resize during capture | Reader generation, dimensions, callback result | Only current reader frames delivered |
| App switching and content updates | Window/content revisions, timestamps | Old observations become stale immediately |
| Process death / service disconnect | Task/session state | No capture resumes without fresh consent |
| Sustained local analysis | p50/p95 latency, memory, thermal, battery | Within predeclared device thresholds; no unbounded queue/OOM |

Never upload raw screenshots, private UI text, audio or transcripts in public diagnostics. A physical device report should include only allowlisted, redacted status/metrics.

## 7. Performance and “50×” measurement

Do not claim a 50× improvement from source review. Measure:
- baseline frame sampling rate and bytes produced during a static screen;
- post-change model-bound bytes during the same static interval;
- recall of labelled meaningful events (text changes, toggles, dialog, scroll, navigation);
- p50/p95 event-to-stable-observation latency;
- stale-target rejection and false invalidation rates;
- CPU, peak RSS, dropped-frame count, battery drain and thermal state on the X50.

The 50× target from the existing architecture plan remains a hypothesis: reduce model-bound screen data by at least 50× versus naive every-frame forwarding while preserving at least 99% recall on a labelled meaningful-change corpus. Accuracy and truthful observation take priority over the ratio.

## 8. Implementation order and change controls

1. Complete the RED/GREEN regression tests for P1 before refactoring capture ownership.
2. Fix notification Stop semantics and implement the session fence in a narrowly scoped code branch based on the accepted PR #57 source line.
3. Run JVM tests, lint, ARM64 build and Android 15 emulator instrumentation on the exact source commit.
4. Record the actual run IDs, JUnit totals, lint findings, APK hash and any failed tests. Do not infer physical device results from emulator success.
5. Implement P2 content revisions and freshness as a separate change set with its own tests; do not combine it with the P1 capture patch.
6. Decide the P0 distribution profile before any cross-app action executor work.
7. Keep PR #57 draft, do not merge/release/sign, do not install over the existing app, do not modify user data and do not perform public diagnostic uploads as part of this work.

### Explicit non-goals

- No unrestricted AccessibilityService executor.
- No new model runtime, ASR dependency, paid provider, cloud relay or plugin marketplace.
- No Room/SQLite migration in the same patch.
- No blanket lint suppression or SDK/dependency upgrade.
- No automatic screen, microphone or camera capture.
- No retry of an uncertain external side effect.
- No branch merge or release action.

## 9. Official platform references

Reviewed 2027-01-02; refresh before release:
- [Google Play AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491)
- [Google Play sensitive API policy summary](https://support.google.com/googleplay/android-developer/answer/16558241)
- [Android MediaProjection guide](https://developer.android.com/media/grow/media-projection)
- [Android foreground-service types](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Android foreground-service background-start restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- [Android AccessibilityEvent API](https://developer.android.com/reference/android/view/accessibility/AccessibilityEvent)
- [Android AccessibilityServiceInfo API](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo)
