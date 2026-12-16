"""Re-evaluate a saved v0.19 model against the held-out test split."""
from __future__ import annotations

import argparse
import json
import math
from pathlib import Path
import torch

from . import CHECKPOINT_SCHEMA
from .data import load_prepared_dataset
from .model import ModelConfig, NexusLanguageModel
from .tokenizer import HybridUnicodeByteTokenizer
from .trainer import evaluate_loss, pack_records


def evaluate_checkpoint(checkpoint_path: str | Path, dataset_dir: str | Path, *,
                        device_name: str = "auto", batches: int = 32) -> dict:
    if not isinstance(batches, int) or isinstance(batches, bool) or not 1 <= batches <= 512:
        raise ValueError("batches must be an integer between 1 and 512")
    dataset = load_prepared_dataset(dataset_dir)
    if device_name == "auto":
        device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    else:
        device = torch.device(device_name)
    if device.type == "cuda" and not torch.cuda.is_available():
        raise RuntimeError("CUDA requested but not available")
    payload = torch.load(Path(checkpoint_path), map_location=device, weights_only=True)
    if not isinstance(payload, dict) or payload.get("schema") != CHECKPOINT_SCHEMA or payload.get("checkpoint_kind") != "best_model":
        raise ValueError("invalid NEXUS v0.19 best-model checkpoint")
    if payload.get("dataset_manifest_sha256") != dataset["manifest_sha256"]:
        raise ValueError("dataset manifest differs from the checkpoint's training dataset")
    if payload.get("dataset_split_sha256") != dataset["split_sha256"]:
        raise ValueError("one or more dataset splits differ from the checkpoint")
    if payload.get("training_approval_sha256") != dataset["approval_sha256"]:
        raise ValueError("human review attestation differs from the checkpoint's training approval")
    config = ModelConfig(**payload["config"])
    tokenizer = HybridUnicodeByteTokenizer.from_dict(payload["tokenizer"])
    if tokenizer.vocab_size != config.vocab_size:
        raise ValueError("tokenizer and model vocabulary mismatch")
    model = NexusLanguageModel(config).to(device)
    model.load_state_dict(payload["model_state_dict"], strict=True)
    test = pack_records(dataset["splits"]["test"], tokenizer)
    loss = evaluate_loss(model, test, block_size=config.block_size, batch_size=8,
                        batches=batches, seed=900_001, device=device)
    return {
        "schema": "nexus-native-test-evaluation-v019",
        "model_id": payload.get("model_id"),
        "test_records": len(dataset["splits"]["test"]),
        "test_groups": len(dataset["groups"]["test"]),
        "test_next_token_loss": loss,
        "test_perplexity": round(math.exp(min(loss, 20)), 6),
        "test_used_for_checkpoint_selection": False,
        "test_split_sha256": dataset["split_sha256"]["test"],
        "interpretation": "Held-out next-token prediction only; not assistant quality or general intelligence.",
    }


def main(argv=None) -> int:
    p = argparse.ArgumentParser(description="Evaluate a NEXUS v0.19 checkpoint on its untouched test split.")
    p.add_argument("--checkpoint", required=True)
    p.add_argument("--dataset", required=True)
    p.add_argument("--out", default=None)
    p.add_argument("--device", choices=["auto", "cpu", "cuda"], default="auto")
    p.add_argument("--batches", type=int, default=32)
    a = p.parse_args(argv)
    if not 1 <= a.batches <= 512:
        p.error("batches must be between 1 and 512")
    result = evaluate_checkpoint(a.checkpoint, a.dataset, device_name=a.device, batches=a.batches)
    rendered = json.dumps(result, ensure_ascii=False, indent=2)
    if a.out:
        Path(a.out).write_text(rendered + "\n", encoding="utf-8")
    print(rendered)
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
