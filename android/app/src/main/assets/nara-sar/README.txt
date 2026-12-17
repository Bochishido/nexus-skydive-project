NEXUS Skydive · Nara SAR offline speech recognition

Upstream: https://huggingface.co/YeeNyunn/nara-sar
Immutable revision: d3c838894d9be4f4e8195a7abccaf00ebeb407ef
License: Apache-2.0 (see LICENSE.txt and NOTICE.txt)

Pinned assets downloaded only after the user explicitly confirms:
- acoustic.onnx (INT8): onnx/acoustic.onnx
  SHA-256 f16c6e4bc3274699004bef99af18bb4be08add6ec7d8b0a036fa48210cdab058
- language.lm (portable NARALM01 binary):
  SHA-256 a3d35159009285b32973acbfea40ebc1dd03df71032b83119217f255d4ce3558
- sar.json (matching tokenizer and decoder metadata):
  SHA-256 2ccd3f72f3db378ec2a2749d99ed8e28e532a356d8ed0ab634c2962f75852571

The installer uses HTTPS-only redirects, bounded asset sizes, temporary files,
SHA-256 verification and a ready marker published only after all assets verify.
Full SHA-256 is checked again immediately before native runtime initialization.
Assets stay in app-private storage and are not copied to shared storage.

Runtime contract:
- 16 kHz, mono, PCM16 audio.
- Explicit foreground microphone start and Android permission.
- Completed chunks bounded to 1–10 seconds; not streaming audio inference.
- CTC prefix beam search: beam 16, top-k 10, blank ID 0.
- N-gram language-model weight alpha 0.6; beta 0.
- Nara Burmese structural syllable constraints.
- CPU-only ONNX Runtime with two intra-op threads.
- Transcripts are placed in the editable chat draft; the app never auto-sends them.
- Cloud transcription is a separate opt-in route and cannot be active simultaneously.

Download is optional and free. The APK does not bundle the roughly 450 MB model.
The installer requires additional free-space reserve (about 1 GB total available
storage by conservative asset caps) and refuses low-memory runtime startup.
No HONOR ALI-AN00 device acceptance or speech-accuracy claim is implied by CI.
