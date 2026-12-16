# NEXUS Native Model Track — Core 0.9

This folder contains the first reproducible, educational NEXUS language-model training pipeline.

## What this is

`NEXUS Tiny 0.9` is a small, conventional decoder-only Transformer baseline (not a novel architecture) with:

- a Unicode character tokenizer built from the declared local corpus;
- randomly initialized neural-network parameters (no pretrained model or downloaded weights);
- causal self-attention, feed-forward blocks and next-character prediction;
- a deterministic seed, train/validation split, gradient clipping and AdamW optimizer;
- atomic checkpoint writing, evaluation and greedy generation;
- a dataset manifest that checks declared rights metadata and the file's SHA-256.

It is a pipeline demonstration, not a novel architecture, not a capable assistant, not a frontier model and not yet connected to the NEXUS app. The included text file is a tiny original illustrative corpus restricted to `pipeline-smoke-test`; it must not be repurposed as the real NEXUS training corpus.

## Environment

Run this folder in a Python environment that supports PyTorch. The current smoke test was run using PyTorch 2.10.0+cpu on a CPU. A larger run needs more memory and compute. Your Android phone remains the NEXUS control device; this PyTorch training kit is not designed to train on the phone.

Install a PyTorch build appropriate for your operating system and compute device using the official selector: <https://pytorch.org/get-started/locally/>. Then install the project dependency:

```bash
python -m pip install -r requirements.txt
```

## Reproduce the included software smoke test

From inside `native_model/`:

```bash
python -m nexus_tiny.train --data data/nexus_demo_corpus.txt --manifest data/nexus_demo_corpus.txt.manifest.json --out runs/nexus-tiny-demo --steps 80 --batch-size 8 --eval-interval 20 --seed 42
python -m nexus_tiny.evaluate --checkpoint runs/nexus-tiny-demo/best.pt --data data/nexus_demo_corpus.txt --manifest data/nexus_demo_corpus.txt.manifest.json --out runs/nexus-tiny-demo/evaluation.json
python -m nexus_tiny.generate --checkpoint runs/nexus-tiny-demo/best.pt --prompt "NEXUS is" --max-new-tokens 100
```

The checked-in `runs/nexus-tiny-demo/` artifacts contain the 80-step CPU run, its checkpoint, evaluation report and a short generation sample. The generated text is intentionally shown as weak: the model is learning character patterns from a tiny corpus, not demonstrating useful general language intelligence.

## Prepare a real training corpus

1. Create a UTF-8 `.txt` file containing text you have the right to use.
2. Record its source, creator/attribution, exact license, permitted use and any source URL.
3. Generate a matching manifest, for example:

```bash
python tools/create_manifest.py \
  --data data/my_corpus.txt \
  --dataset-id my-dataset-v1 \
  --title "My documented corpus" \
  --source-type original \
  --rights-status owned \
  --license "YOUR ACTUAL LICENSE" \
  --attribution "Creator or source attribution" \
  --allowed-use model-training
```

The command records what you declare; it cannot prove ownership or license compliance. Check terms yourself before training. The training code verifies that the SHA-256 still matches the manifest and refuses missing or incompatible provenance metadata. Custom training runs receive a dataset-specific model ID by default; you can override it with `--model-id`.

Then run training with your corpus and manifest. The script reads only local files and does not automatically download datasets.

## Files

- `nexus_tiny/model.py` — model architecture and random initialization.
- `nexus_tiny/tokenizer.py` — character tokenizer.
- `nexus_tiny/data_policy.py` — dataset provenance and hash checks.
- `nexus_tiny/train.py` — training loop and checkpoint generation.
- `nexus_tiny/evaluate.py` — held-out next-character loss.
- `nexus_tiny/generate.py` — greedy text generation.
- `tools/create_manifest.py` — manifest creator.
- `tests/` — unit and training smoke tests.
- `MODEL_CARD.json` — model identity, lineage and limitations.
- `MODEL_REGISTRY.json` — machine-readable record of NEXUS and external model roles.

## Important measurement boundary

The 80-step smoke run lowered sampled train loss from 3.861347 to 2.785168 and sampled validation loss from 3.868308 to 2.836646 under the recorded configuration. That is evidence that the optimization pipeline updated the random-initialized parameters and reduced next-character prediction loss on this tiny split. It is not evidence of reasoning, factual knowledge, generalization to unrelated text or assistant capability. The sample generation is poor and should remain part of the report.
