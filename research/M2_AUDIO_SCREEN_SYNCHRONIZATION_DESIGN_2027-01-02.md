# M2 — bounded audio/screen synchronization design

**Research date:** 2027-01-02  
**Repository baseline inspected:** `4ffdf9f6cd18b90596de0cc2a9d501c7d1e5e33b`  
**Status:** design and source audit; no M2 runtime implementation is included in this document.

## 1. Current state verified in source

NEXUS has working, separate capture paths, but they are not yet a unified audiovisual observation stream.

- `AndroidMicrophoneCapture` reads 16 kHz mono PCM16 in short frames. It samples `SystemClock.elapsedRealtimeNanos()` after each blocking read and estimates the start time by subtracting the sample duration. The source explicitly describes this as an estimate.
- `AudioPcmWavChunker` assembles ordered PCM frames into a bounded WAV chunk and carries a monotonic start timestamp. The current MainActivity uses it for optional local or cloud speech recognition.
- `ScreenCaptureService` samples a screen frame at a maximum of two frames per second. It stamps the frame with `elapsedRealtimeNanos()` when the ImageReader callback runs, before JPEG encoding.
- `MainActivity` retains only the latest owned screen frame and sends that image alone when the user requests screen analysis. The microphone pipeline separately processes audio. There is no current path that selects a time-related audio segment and screen frame and sends both in one `streamMultimodalBytes` request.
- `LiteRtMultimodalRuntime.streamMultimodalBytes` already accepts bounded image and audio bytes in one request, but model modality support must be verified at runtime; the API itself does not prove the selected model supports both.
- CameraX `LiveVideoFrame.timestampNs` is deliberately not labelled as elapsed-realtime. Its own source comment says it must be calibrated before fusion.

The current architecture therefore provides user-controlled screen analysis and independent microphone transcription, not synchronized live A/V understanding.

## 2. Clock contract

### Audio

Use `AudioRecord.getTimestamp(AudioTimestamp, AudioTimestamp.TIMEBASE_BOOTTIME)` as the preferred capture-clock source on API 24 and later. Android documents that the BOOTTIME timebase is the same timebase and units as `SystemClock.elapsedRealtimeNanos()`. The returned `AudioTimestamp` associates a stream frame position with an estimated capture time. Android also describes the estimate as best-effort and notes that unknown pipeline delay cannot be accounted for.

Implementation requirements:

1. Record a monotonically increasing count of PCM samples read from each AudioRecord session.
2. Poll the hardware timestamp after reads, validate that its frame position and nanosecond value are non-negative and move consistently, and derive the start time of each delivered PCM block from that anchor and the stream-frame offset.
3. Keep the current read-completion-minus-duration calculation only as an explicit fallback. Attach timestamp provenance/confidence (for example, `HARDWARE_BOOTTIME` or `READ_COMPLETION_ESTIMATE`) instead of silently presenting both as equivalent.
4. Reject clock regressions, impossible offsets, stale anchors and implausible jumps. Do not fabricate a hardware timestamp when the platform returns `ERROR_INVALID_OPERATION`.
5. Validate offset and drift on physical devices. The API provides a best-effort pipeline estimate, not an assertion of zero hardware/driver latency.

### Screen

Do not assume `Image.timestamp` is comparable with audio time merely because it is nanoseconds. Android's `Image.getTimestamp()` documentation says timestamp meaning and timebase depend on the image source, and timestamps from different sources may not be comparable.

For the existing MediaProjection path, keep the current elapsed-realtime callback sample but name its meaning accurately: it is the time the frame was delivered to the app's ImageReader callback, not proven photon/display capture time. Preserve the source timestamp separately for diagnostics. Only promote it to a shared capture timeline after its MediaProjection timebase has been measured and confirmed.

### CameraX

Keep sensor timestamp separate from the screen/audio BOOTTIME domain until a documented or experimentally verified clock bridge is available. Do not compare camera sensor nanoseconds directly against `elapsedRealtimeNanos()`.

## 3. M2 implementation sequence

### M2.1 — Audio timestamp anchor

Introduce a pure timestamp-mapping policy plus a small AudioRecord adapter. Keep Android API reads out of the pure policy. The mapper should accept timestamp frame position, timestamp nanoseconds, cumulative frames read, sample rate and current block size; return a start timestamp and provenance only when all consistency checks pass.

Tests must cover:
- first anchor, normal successive anchors and cumulative frame offsets;
- unavailable timestamp and estimated fallback;
- negative values, overflow, frame-position regression, clock regression and implausible discontinuity;
- reset between AudioRecord sessions, where the stream frame counter starts again;
- a short/partial AudioRecord read without sample loss.

### M2.2 — Capture timeline identity

Give each simultaneous screen/microphone capture session one non-reusable session ID. Each media sample carries that ID, a sequence number, interval/start/end timestamps, and timestamp provenance. A sample from an old session must never be paired with a new session.

Keep screen callback time distinct from source time. Keep CameraX sensor time separate until calibrated.

### M2.3 — Bounded synchronizer

Build a pure, deterministic synchronizer. It should:
- retain at most one pending screen frame and one bounded audio window for inference;
- select by overlap/nearest-time rules, not arrival order alone;
- reject stale, future, cross-session or uncertain samples;
- drop/zero displaced media immediately;
- never queue a backlog while local inference is busy;
- expose an explicit “no synchronized pair available” result rather than silently joining unrelated samples.

Do not default to a ten-second audio chunk for interactive visual reasoning without measuring latency. Start by evaluating short windows (for example, one to four seconds) and keep speech-recognition chunking independent.

### M2.4 — One local multimodal inference lane

Use the existing `streamMultimodalBytes(prompt, imageBytes, audioBytes)` contract only after the selected model advertises support for both modalities. Use one active inference at a time and a latest-only pending pair. Preserve current payload limits, owned copies and guaranteed buffer wiping on success, failure and cancellation. No cloud fallback is allowed in this path.

### M2.5 — User-visible session semantics

A single explicit user action starts the permitted capture session. Stop must revoke the session ID first, cancel inference and capture, wipe pending media and wait for recorder/resource cleanup before the foreground service changes type or exits. Screen sharing and microphone controls must remain independently understandable.

## 4. Acceptance gates

| Gate | Required evidence |
|---|---|
| Clock integrity | Hardware BOOTTIME timestamps when available; fallback is visibly/structurally marked; no timebase mixing |
| Audio continuity | Sample count and sequence remain contiguous; no unexplained timestamp regression or sample loss |
| Screen provenance | Callback delivery time and source Image timestamp are distinct; no unverified timebase assumption |
| Pairing | Same session ID; bounded temporal distance; stale/future/uncertain pairs rejected |
| Backpressure | At most one pending frame and one pending audio window; displaced media wiped |
| Model safety | Runtime confirms both modalities; local-only; no cloud fallback |
| Memory | Peak input and copy budgets measured on device; every cancellation path releases media |
| UX | Explicit start/stop; stop works from notification and while Activity is backgrounded |
| Physical qualification | HONOR X50 log with clock provenance, p50/p95 alignment error, sample loss, inference latency, thermal and memory results |

Initial qualification targets (to be validated, not assumed): audio timestamp mapping p95 error no more than 100 ms against a device-side reference; selected screen sample age no more than 750 ms at the moment the pair is submitted; zero cross-session pairs; zero stale backlog submissions. If a device cannot satisfy the clock gate, keep its A/V fusion disabled and retain separate screen and audio features.

## 5. Known limits and decisions

- A best-effort AudioTimestamp still cannot correct unknown hardware/driver delay. The target is measured alignment, not theoretical perfect sync.
- A MediaProjection Image timestamp has source-specific semantics. Do not use it as BOOTTIME without validating that exact producer path.
- A single screenshot paired to an audio window is a multimodal snapshot, not full video understanding. Continuous video requires a separate temporal frame-selection policy and significantly higher memory/inference cost.
- The installed LiteRT-LM model may not accept both image and audio in a single request. Verify its actual capability before exposing an A/V control.
- The user’s target is HONOR X50. Emulator CI is necessary but cannot certify its audio routing, vendor AudioRecord timestamps, thermal behavior or MagicOS foreground-service lifecycle.

## 6. Primary Android references

- [AudioRecord.getTimestamp](https://developer.android.com/reference/android/media/AudioRecord#getTimestamp(android.media.AudioTimestamp,int)) — available since API 24; returns capture-frame position/time and allows BOOTTIME or MONOTONIC selection.
- [AudioTimestamp](https://developer.android.com/reference/android/media/AudioTimestamp) — defines `framePosition`, `nanoTime`, the best-effort estimate and the two timebases. BOOTTIME matches `elapsedRealtimeNanos()`.
- [SystemClock](https://developer.android.com/reference/android/os/SystemClock) — defines elapsed-realtime behavior and why it is suitable as a general-purpose boot-relative clock.
- [Image.getTimestamp](https://developer.android.com/reference/android/media/Image#getTimestamp()) — warns that the meaning/timebase depends on the source and different image sources may not be comparable.
- [ImageReader](https://developer.android.com/reference/android/media/ImageReader) — describes image source and buffer behavior; timebase assumptions must remain producer-specific.
