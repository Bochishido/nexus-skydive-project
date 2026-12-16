"""Evaluate a NEXUS Tiny checkpoint on its training split or a separate declared corpus."""
from __future__ import annotations
import argparse
import json
from pathlib import Path
import torch
from .data_policy import load_and_validate_manifest
from .model import ModelConfig, NexusTinyLanguageModel
from .tokenizer import CharacterTokenizer
from .train import build_splits, estimate_loss, sample_batch


@torch.no_grad()
def evaluate_independent_corpus(model: NexusTinyLanguageModel, text: str, tokenizer: CharacterTokenizer,
                                block_size: int, batch_size: int, seed: int, batches: int = 8) -> float:
    token_ids = tokenizer.encode(text)
    data = torch.tensor(token_ids, dtype=torch.long)
    if len(data) <= block_size + 1:
        raise ValueError("independent evaluation corpus is too short for the checkpoint block_size")
    model.eval()
    generator = torch.Generator(device=data.device).manual_seed(seed + 20_000)
    losses = []
    for _ in range(batches):
        x, y = sample_batch(data, block_size, batch_size, generator)
        _, loss = model(x, y)
        losses.append(float(loss.item()))
    return round(sum(losses) / len(losses), 6)


def evaluate_checkpoint(checkpoint_path: str | Path, data_path: str | Path, manifest_path: str | Path) -> dict:
    checkpoint = torch.load(checkpoint_path, map_location="cpu", weights_only=True)
    if checkpoint.get("schema") != "nexus-native-checkpoint-0.9":
        raise ValueError("unsupported checkpoint schema")
    manifest = load_and_validate_manifest(data_path, manifest_path)
    if not ({"evaluation-only", "model-training", "pipeline-smoke-test"} & set(manifest["allowed_uses"])):
        raise ValueError("evaluation requires a dataset manifest that permits evaluation-only, model-training or pipeline-smoke-test")
    text = manifest.pop("_text")
    tokenizer = CharacterTokenizer.from_dict(checkpoint["tokenizer"])
    if tokenizer.vocab_size != checkpoint["config"]["vocab_size"]:
        raise ValueError("checkpoint tokenizer and model vocabulary disagree")
    config = ModelConfig(**checkpoint["config"])
    config.validate()
    model = NexusTinyLanguageModel(config)
    model.load_state_dict(checkpoint["model_state_dict"])
    training = checkpoint["training"]
    training_hash = training["dataset_sha256"]
    same_dataset = training_hash == manifest["verified_sha256"]
    if same_dataset:
        train_data, validation_data = build_splits(text, tokenizer, config.block_size, torch.device("cpu"))
        metrics = estimate_loss(
            model, train_data, validation_data, config.block_size,
            training["batch_size"], training["seed"]
        )
        evaluation_mode = "training_dataset_internal_split"
    else:
        metrics = {
            "evaluation": evaluate_independent_corpus(
                model, text, tokenizer, config.block_size, training["batch_size"], training["seed"]
            )
        }
        evaluation_mode = "independent_evaluation_corpus"
    return {
        "schema": "nexus-native-evaluation-0.9",
        "model_id": checkpoint["model_id"],
        "initialized_from": checkpoint["initialized_from"],
        "training_dataset_sha256": training_hash,
        "evaluation_dataset_id": manifest["dataset_id"],
        "evaluation_dataset_sha256": manifest["verified_sha256"],
        "same_dataset_as_training": same_dataset,
        "evaluation_mode": evaluation_mode,
        "metrics": metrics,
        "warning": "This evaluation measures next-character prediction on the declared text corpus; it is not an assistant capability score. Independent evaluation requires characters already present in the training tokenizer."
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", required=True)
    parser.add_argument("--data", required=True)
    parser.add_argument("--manifest", required=True)
    parser.add_argument("--out", default="evaluation.json")
    args = parser.parse_args()
    result = evaluate_checkpoint(args.checkpoint, args.data, args.manifest)
    Path(args.out).write_text(json.dumps(result, indent=2), encoding="utf-8")
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
