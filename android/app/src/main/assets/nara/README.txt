Nara Mini v1 offline Burmese and English text-to-speech integration

This integration adapts the Android Kotlin phonemizer and ONNX runtime from
amkyawdev/mm-tts-app, Nara Mini v1, Apache License 2.0:
https://github.com/amkyawdev/mm-tts-app

The voice ONNX weights are NOT bundled in the APK or repository. A voice is
downloaded only after the user explicitly selects and confirms it. Downloads
are pinned to Hugging Face revision
3e1f6a19bbdae43e0f1dccbe915bdd3e95d0228c and SHA-256 checked before activation.

The runtime synthesizes short, bounded phoneme pieces and streams each
completed PCM piece into Android AudioTrack. It is chunked synthesis, not
token-level incremental output from the ONNX model. Text, transcripts and
generated audio remain on-device; this integration has no network upload path.

Nara Mini v1 is adapted from Kokoro and uses synthetic voice material from
VoxCPM2. Full upstream LICENSE, NOTICE, and CMUdict license are bundled beside
the phonemizer assets.
