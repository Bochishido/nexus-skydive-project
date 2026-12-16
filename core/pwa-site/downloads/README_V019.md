# NEXUS Native Language Model Workbench 0.19

## Scope

This is a newly-authored native-from-random-initialization research pipeline. It is **not** recovered Core 0.10–0.12 code, not a pretrained model, and not an assistant-quality system. The original NEXUS Tiny 0.9 experiment remains preserved alongside it as historical evidence.

The 0.19 workbench includes:

- a Unicode character vocabulary with UTF-8 byte fallback for unseen characters, including Burmese text;
- a Pre-LayerNorm decoder-only Transformer with tied token embeddings and causal attention;
- ingestion of the Core 0.14 provenance-labelled dataset format;
- deterministic document-group-disjoint train, validation and held-out test splits;
- hash-bound human-review attestation before training;
- resumable training checkpoints, validation-only best-checkpoint selection, and a held-out test evaluation after selection;
- safe `weights_only=True` checkpoint loading;
- prompt continuation and a loopback-only, text-only OpenAI-compatible API subset.

## What the model is not

The model is a base language-model experiment trained only by next-token prediction. It has no instruction tuning, preference tuning, retrieval, tool-use training, multimodal input, or demonstrated reasoning capability. An HTTP response is a text continuation, not proof that it understands a conversation. Do not present it as equivalent to ChatGPT, Claude, Gemini or Astra.

## Android / Colab route

The Android phone is the control device. Training happens in hosted Python/PyTorch compute such as Google Colab, not inside the browser app or on the phone. Open `notebooks/NEXUS_Native_Training_Workbench_0.19.ipynb` in Colab and follow the upload, review, train and evaluate cells. You must provide a corpus and a source registry yourself; none is included as a training dataset.

Each JSONL line in the corpus must be an object with:

```json
{"id":"doc-0001-chunk-001","group_id":"document-0001","source_id":"my-source","text":"A text chunk that belongs to this source document."}
```

`group_id` must identify the original document/book/chapter family, not each chunk. Related chunks must share a group ID so the same document cannot leak across train, validation and test.

The source registry must use schema `nexus-source-registry-v014` and declare an allowed use of `model-training` for every source. It records the user's declarations; NEXUS does not independently verify ownership, copyright, license terms, privacy or permission.

## Review gate

Training is blocked until `human_review_attestation.json` exists and matches the prepared dataset manifest and report hashes. Create it only after manually reviewing rights, quality flags, quarantine records and near-duplicate candidates. The attestation is a human declaration, not automated legal or privacy clearance. Do not approve material you do not have permission to use.

## Reproducibility and resume

The `last.pt` checkpoint contains optimizer, CPU RNG, CUDA RNG (when applicable), batch RNG, optional GradScaler state and run configuration. Resume requires the same prepared dataset, tokenizer, model configuration, batch settings, optimizer settings, seed, evaluation cadence, AMP setting and device type. Increase only the target step count when extending a run. Use the matching `best.pt` and `last.pt` from the same run directory; do not separate them.

Resume checkpoints are written at evaluation intervals. If a process stops between intervals, work since the previous checkpoint may need to be repeated. Always preserve the entire run directory.

## CLI examples

From the repository root, after preparing and reviewing data:

```bash
python -m pip install -r native_model/requirements-v019.txt
python native_model/tools_v019/approve_dataset.py --dataset /path/to/prepared-dataset --reviewer "Your reviewer ID" --rights-reviewed --quality-flags-reviewed --quarantine-reviewed --near-duplicates-reviewed --approve-training
python -m native_model.nexus_lm_v019.train_cli --dataset /path/to/prepared-dataset --out /path/to/run-001 --steps 500 --device auto
python -m native_model.nexus_lm_v019.evaluate --checkpoint /path/to/run-001/best.pt --dataset /path/to/prepared-dataset --out /path/to/run-001/re-evaluation.json
python -m native_model.nexus_lm_v019.generate --checkpoint /path/to/run-001/best.pt --prompt "NEXUS" --max-new-tokens 80
```

The module commands above assume the repository root is the current working directory. The Colab notebook sets `sys.path` and paths automatically.

## Local inference endpoint

```bash
python -m native_model.nexus_lm_v019.serve --checkpoint /path/to/run-001/best.pt --host 127.0.0.1 --port 8765
```

Only loopback binding is permitted by default. Every `/v1/chat/completions` request requires a bearer API key and `Content-Type: application/json`; if no key is supplied, the server generates a random one and prints it once at startup. Set `NEXUS_NATIVE_API_KEY` in the environment or use `--api-key` to provide a key of at least 24 characters. The endpoint supports a bounded, non-streaming, text-only subset of `/v1/chat/completions`; it does not implement tool calling, streaming, vision or a trained assistant. Exact browser origins must be added with `--allow-origin`. Public binding requires the explicit `--unsafe-public` flag and a separate authenticated TLS reverse proxy. Do not expose it directly to the internet.

## Tests

```bash
python -m compileall -q native_model/nexus_lm_v019 native_model/tests_v019
python -m unittest discover -s native_model/tests_v019 -v
npm run check:full
```

All performance and quality claims must cite a training report and an independently held-out evaluation. Synthetic test data is only for software QA.
