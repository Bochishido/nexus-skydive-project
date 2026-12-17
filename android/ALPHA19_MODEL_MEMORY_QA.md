# NEXUS Skydive Alpha.19 — model import and RAM admission QA

**Version:** `0.1.0-alpha.19` (versionCode 19)  
**Branch:** `feature/alpha19-memory-aware-model-admission`  
**Base:** Alpha.18 `f6d986f00f4d9e71a7430a7e9fb062b9bbe7b1c3`

## Implemented

- The local LiteRT-LM file importer now rejects any declared or streamed model file larger than `3,000,000,000` bytes.
- Unknown-length SAF streams remain bounded by the same actual-byte ceiling while copying; they cannot evade the cap by omitting file-size metadata.
- The existing 256 MiB storage headroom, exact declared-size check, SHA-256 calculation, atomic model-file activation and temporary-file cleanup remain in place.
- Before native LiteRT-LM Engine initialization, the app re-reads Android `ActivityManager.MemoryInfo` after the model's full SHA-256 verification.
- Initialization is denied when Android reports low system memory, available RAM is unavailable, the model size is outside the allowed range, or current available RAM is less than the model file size plus a 1 GiB reserve.
- The admission check is deliberately conservative. File size is not a reliable exact peak-RSS estimator: mmap behavior, quantization, runtime caches, tensor allocations and model architecture can change actual memory use. Clearing the preflight does not guarantee load success or acceptable performance. The existing OOM handling remains active.

## Automated policy coverage

- Accept a model at or below the 3 GB file ceiling with enough storage.
- Reject the previously allowed 3.66 GB example.
- Reject unknown-size streams if their actual byte count crosses the same hard ceiling.
- Test required RAM reserve boundary, system low-memory state, unavailable memory readings and invalid model size.
- The Alpha.19 Android workflow must pass on the exact branch head before CI qualification is claimed.

## Not accepted yet

- No target-device memory benchmark or verified peak process RSS.
- No proof that a 3 GB model loads on HONOR ALI-AN00.
- No model compatibility or real inference result.
- No measurement of thermal behavior, battery drain, load latency or sustained inference performance.

## Manual device check

1. Start with background apps open and record Android's available RAM value.
2. Attempt to import a `.litertlm` model above 3,000,000,000 bytes; verify the importer rejects it before copying.
3. Import a model under the cap with sufficient storage.
4. Attempt initialization when available RAM is below model size + 1 GiB; verify the preflight blocks engine creation and reports the required/current RAM.
5. Free memory, retry initialization, and record the actual process memory, load time, inference completion, thermal state and battery impact.
6. Repeat after app restart. Confirm the integrity hash is rechecked and memory is re-read before initialization.
