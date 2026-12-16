# Multimodal AI — free-first architecture decision

- User requirement: built-in video understanding, audio understanding and real-time updates; all required runtime services must remain free.
- Current branch checkpoint: alpha.13 Android foundation.
- Primary candidate: LiteRT-LM Android with Gemma 3n E2B int4, with local frame sampling and timestamped audio/video fusion.
- Audio low-latency candidate: sherpa-onnx streaming ASR/VAD; optional MediaPipe AUDIO_STREAM sound classification.
- Media path: CameraX ImageAnalysis for live camera; Media3 frame extraction and Android media decoding for files.
- Live event updates: Kotlin Flow/StateFlow with timestamped partial transcripts, sound events, visual changes and streamed model output.
- Model file: approximately 3.66 GB, separate from APK; gated repository; Google Gemma terms must be reviewed/accepted. No model license is represented as OSI-approved.
- HONOR ALI-AN00: third-party records suggest Snapdragon 6 Gen 1 / SM6450 and Adreno 710; exact handset RAM and available accelerator must be read from Android at runtime. No target-device performance is claimed.
- Security: user-initiated foreground A/V sessions, visible indicators, explicit stop, no media upload, no raw media persistence by default, no background auto-start.
- Implementation status: architecture only. No A/V capture, inference, model download or live A/V execution has been implemented or QA-tested. Android acceptance score unchanged.

External research:
- LiteRT-LM Android multimodal API: https://developers.google.com/edge/litert-lm/android
- Gemma 3n E2B LiteRT-LM model: https://huggingface.co/google/gemma-3n-E2B-it-litert-lm
- sherpa-onnx: https://github.com/k2-fsa/sherpa-onnx
- MediaPipe Audio Classifier: https://developers.google.com/edge/mediapipe/solutions/audio/audio_classifier
- CameraX ImageAnalysis: https://developer.android.com/media/camera/camerax/analyze
- Android foreground service types: https://developer.android.com/develop/background-work/services/fgs/service-types
- HONOR ALI-AN00 device record: https://browser.geekbench.com/v7/cpu/1102654
