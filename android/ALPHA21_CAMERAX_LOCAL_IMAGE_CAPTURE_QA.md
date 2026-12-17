# NEXUS Skydive Alpha.21 — CameraX local image capture QA

**Version:** `0.1.0-alpha.21` / versionCode 21  
**Branch:** `feature/alpha21-camerax-local-image-capture`  
**Base:** Alpha.20 `395fcaf8cf503558c7bf94ae7246621dea6ad42e`  
**Target:** Android 15 / HONOR ALI-AN00 / ARM64  
**Status:** Source implementation; CI qualification and physical-device acceptance pending.

## Source implementation

- Camera hardware is declared optional. Android CAMERA permission is requested only after the user presses Start camera.
- CameraX 1.7.0 provides an Activity-lifecycle-bound back-camera Preview and ImageCapture use case. The Compose dashboard uses PreviewView interop.
- Still-image capture requires a separate Capture & analyze user action. No video is recorded and no continuous camera frames are processed by this Alpha.21 still-image feature.
- A still is written temporarily to app cache. Source JPEG is bounded to 24 MiB; EXIF rotation and mirroring are normalized; decoded dimensions are downsampled without upscaling to a maximum 1,280-pixel edge; the JPEG supplied to LiteRT-LM is bounded to 6 MiB.
- The existing LiteRT-LM 0.20.1 `streamMultimodal(imageFile=...)` path performs image reasoning locally. The camera path does not invoke the Core Worker or upload an image.
- Temporary source and model-input files are deleted after inference, error, cancellation or Activity teardown. Stale `nexus-camera-*` files are cleaned on next app start.
- CameraX use cases are unbound when preview is stopped, the camera view is removed, or the Activity leaves foreground. In-flight local inference is cancellable.
- Camera policy unit tests cover permission gating, source/model byte limits, dimension bounds, aspect ratio, and decode sampling. Model import/initialization is blocked during an image request so the native runtime is not replaced mid-analysis.

## Important distinction

This is one-shot local still-image understanding. It is not continuous live vision, object tracking, camera-frame streaming, video-file processing, timestamped visual event history, or audio/video fusion. Device preview and capture behavior still requires an actual Android device test.

## Not accepted yet

- HONOR ALI-AN00 preview initialization, rear-camera compatibility, focus/exposure behavior, image orientation and still capture.
- Real local image reasoning using a compatible installed model on the HONOR handset.
- Peak bitmap/model memory, capture-to-answer latency, thermal behavior and battery impact.
- Continuous CameraX ImageAnalysis, bounded frame inference, video-file decoding, and timestamped A/V event fusion.
- End-to-end emergency-stop integration with the camera and all future Android tool actions.

## Manual device qualification

1. Install the successful Alpha.21 APK on Android 15 / HONOR ALI-AN00.
2. Confirm no camera permission prompt appears before Start camera.
3. Start the camera, deny permission, and confirm preview does not initialize.
4. Grant CAMERA permission and verify the preview displays the back camera correctly.
5. Press Capture & analyze with a compatible local model initialized; verify a local image-authored description is returned.
6. Enable airplane mode and repeat to confirm the image path is local-only.
7. Cancel during capture and during native inference; leave the Activity during an active preview; verify preview closes and temporary `nexus-camera-*` files are removed.
8. Repeat with high-detail and low-light scenes; record image byte size, model latency, peak memory, temperature and battery changes.
9. Inspect sanitized logs to verify no camera image is sent to NEXUS Core or any network endpoint.

Source tests or a successful APK build do not prove HONOR camera operation or real image understanding.
