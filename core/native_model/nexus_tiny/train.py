"""Train NEXUS Tiny from random initialization on a local, provenance-declared corpus."""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import random
import re
import tempfile

import torch

from .data_policy import load_and_validate_manifest
from .model import ModelConfig, NexusTinyLanguageModel, count_parameters
from .tokenizer import CharacterTokenizer


def set_seed(seed: int) -> None:
    random.seed(seed)
    torch.manual_seed(seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(seed)
    if hasattr(torch.backends, "cudnn"):
        torch.backends.cudnn.deterministic = True
        torch.backends.cudnn.benchmark = False


def build_splits(text: str, tokenizer: CharacterTokenizer, block_size: int, device: torch.device):
    ids = torch.tensor(tokenizer.encode(text), dtype=torch.long, device=device)
    split_index = int(len(ids) * 0.9)
    train_ids, validation_ids = ids[:split_index], ids[split_index:]
    if len(train_ids) <= block_size + 1 or len(validation_ids) <= block_size + 1:
        raise ValueError("dataset is too short for the selected block_size and 90/10 split")
    return train_ids, validation_ids


def sample_batch(data: torch.Tensor, block_size: int, batch_size: int, generator: torch.Generator):
    starts = torch.randint(0, len(data) - block_size - 1, (batch_size,), generator=generator, device=data.device)
    x = torch.stack([data[int(start):int(start) + block_size] for start in starts])
    y = torch.stack([data[int(start) + 1:int(start) + block_size + 1] for start in starts])
    return x, y


@torch.no_grad()
def estimate_loss(model: NexusTinyLanguageModel, train_data: torch.Tensor, validation_data: torch.Tensor,
                  block_size: int, batch_size: int, seed: int, batches: int = 8) -> dict:
    was_training = model.training
    model.eval()
    result = {}
    for split_name, data, offset in (("train", train_data, 0), ("validation", validation_data, 10_000)):
        generator = torch.Generator(device=data.device).manual_seed(seed + offset)
        losses = []
        for _ in range(batches):
            x, y = sample_batch(data, block_size, batch_size, generator)
            _, loss = model(x, y)
            losses.append(float(loss.item()))
        result[split_name] = round(sum(losses) / len(losses), 6)
    if was_training:
        model.train()
    return result


def train_model(data_path: str | Path, manifest_path: str | Path, out_dir: str | Path,
                steps: int = 80, batch_size: int = 16, learning_rate: float = 3e-4,
                seed: int = 42, device_name: str = "auto", eval_interval: int = 20,
                block_size: int = 96, d_model: int = 64, n_heads: int = 4, n_layers: int = 2,
                model_id: str | None = None) -> dict:
    if not isinstance(steps, int) or not 1 <= steps <= 20_000:
        raise ValueError("steps must be an integer between 1 and 20000")
    if not isinstance(batch_size, int) or not 1 <= batch_size <= 128:
        raise ValueError("batch_size must be an integer between 1 and 128")
    if not isinstance(learning_rate, (int, float)) or not 1e-6 <= learning_rate <= 1e-2:
        raise ValueError("learning_rate must be between 1e-6 and 1e-2")
    if not isinstance(eval_interval, int) or eval_interval < 1 or eval_interval > steps:
        raise ValueError("eval_interval must be an integer between 1 and steps")
    if not isinstance(seed, int) or not 0 <= seed <= 0xffffffff:
        raise ValueError("seed must be an integer between 0 and 4294967295")
    if device_name not in {"auto", "cpu", "cuda"}:
        raise ValueError("device must be auto, cpu or cuda")

    manifest = load_and_validate_manifest(data_path, manifest_path)
    if not ({"model-training", "pipeline-smoke-test"} & set(manifest["allowed_uses"])):
        raise ValueError("training requires a dataset manifest that permits model-training or pipeline-smoke-test")
    if model_id is None:
        if manifest["dataset_id"] == "nexus-demo-corpus-0.9":
            model_id = "nexus-tiny-0.9-demo"
        else:
            slug = re.sub(r"[^a-z0-9]+", "-", manifest["dataset_id"].lower()).strip("-")[:32] or "dataset"
            model_id = f"nexus-tiny-0.9-{slug}-{manifest['verified_sha256'][:8]}"
    if not isinstance(model_id, str) or not re.fullmatch(r"[a-z0-9][a-z0-9._-]{2,95}", model_id):
        raise ValueError("model_id must be a 3–96 character lowercase identifier")
    text = manifest.pop("_text")
    set_seed(seed)
    if device_name == "auto":
        device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    else:
        device = torch.device(device_name)
    if device.type == "cuda" and not torch.cuda.is_available():
        raise RuntimeError("CUDA was requested but is not available")

    tokenizer = CharacterTokenizer.from_text(text)
    config = ModelConfig(
        vocab_size=tokenizer.vocab_size, block_size=block_size,
        d_model=d_model, n_heads=n_heads, n_layers=n_layers, dropout=0.0
    )
    config.validate()
    train_data, validation_data = build_splits(text, tokenizer, block_size, device)
    is_demo_corpus = manifest["rights_status"] == "original-demo-text"
    training_scope = (
        "educational pipeline smoke test; not a capable assistant model"
        if is_demo_corpus
        else "experimental native-from-scratch prototype; assistant capability is not established"
    )
    model = NexusTinyLanguageModel(config).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=learning_rate)
    generator = torch.Generator(device=device).manual_seed(seed + 1)
    initial_loss = estimate_loss(model, train_data, validation_data, block_size, batch_size, seed)
    history = [{"step": 0, **initial_loss}]
    best_validation = initial_loss["validation"]
    best_state = {key: value.detach().cpu().clone() for key, value in model.state_dict().items()}

    model.train()
    for step in range(1, steps + 1):
        x, y = sample_batch(train_data, block_size, batch_size, generator)
        optimizer.zero_grad(set_to_none=True)
        _, loss = model(x, y)
        if not torch.isfinite(loss):
            raise RuntimeError(f"non-finite training loss at step {step}")
        loss.backward()
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        optimizer.step()
        if step % eval_interval == 0 or step == steps:
            metrics = estimate_loss(model, train_data, validation_data, block_size, batch_size, seed)
            history.append({"step": step, **metrics})
            if metrics["validation"] < best_validation:
                best_validation = metrics["validation"]
                best_state = {key: value.detach().cpu().clone() for key, value in model.state_dict().items()}

    model.load_state_dict(best_state)
    model.eval()
    final_metrics = estimate_loss(model, train_data, validation_data, block_size, batch_size, seed)
    output = Path(out_dir)
    output.mkdir(parents=True, exist_ok=True)
    checkpoint = {
        "schema": "nexus-native-checkpoint-0.9",
        "model_id": model_id,
        "initialized_from": "random",
        "base_model": None,
        "config": config.to_dict(),
        "tokenizer": tokenizer.to_dict(),
        "model_state_dict": best_state,
        "training": {
            "seed": seed,
            "steps_requested": steps,
            "steps_completed": steps,
            "batch_size": batch_size,
            "learning_rate": learning_rate,
            "device": str(device),
            "trained_at": datetime.now(timezone.utc).isoformat(),
            "dataset_id": manifest["dataset_id"],
            "dataset_sha256": manifest["verified_sha256"],
            "dataset_manifest": manifest,
            "initial_metrics": initial_loss,
            "best_validation_loss": round(best_validation, 6),
            "final_metrics": final_metrics,
            "history": history,
            "parameter_count": count_parameters(model),
            "training_scope": training_scope
        }
    }
    # Atomic replacement prevents a partially written checkpoint on interruption.
    with tempfile.NamedTemporaryFile(dir=output, suffix=".tmp", delete=False) as temp:
        temporary_path = Path(temp.name)
    try:
        torch.save(checkpoint, temporary_path)
        temporary_path.replace(output / "best.pt")
    finally:
        if temporary_path.exists():
            temporary_path.unlink()
    report = {key: value for key, value in checkpoint["training"].items() if key != "dataset_manifest"}
    report["model_id"] = checkpoint["model_id"]
    report["initialized_from"] = "random"
    report["dataset_manifest"] = manifest
    (output / "training_report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    return checkpoint


def main() -> None:
    parser = argparse.ArgumentParser(description="Train the NEXUS Tiny educational model from random initialization.")
    parser.add_argument("--data", required=True, help="Local UTF-8 text corpus; no automatic downloads.")
    parser.add_argument("--manifest", required=True, help="JSON file documenting dataset origin, rights and SHA-256.")
    parser.add_argument("--out", default="runs/nexus-tiny", help="Output directory for checkpoint and report.")
    parser.add_argument("--steps", type=int, default=80)
    parser.add_argument("--batch-size", type=int, default=16)
    parser.add_argument("--learning-rate", type=float, default=3e-4)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--device", choices=["auto", "cpu", "cuda"], default="auto")
    parser.add_argument("--eval-interval", type=int, default=20)
    parser.add_argument("--block-size", type=int, default=96)
    parser.add_argument("--model-id", default=None, help="Optional unique ID; defaults to dataset ID and fingerprint.")
    args = parser.parse_args()
    checkpoint = train_model(args.data, args.manifest, args.out, args.steps, args.batch_size,
                             args.learning_rate, args.seed, args.device, args.eval_interval, args.block_size,
                             model_id=args.model_id)
    info = checkpoint["training"]
    print(json.dumps({"model_id": checkpoint["model_id"], "initialized_from": checkpoint["initialized_from"],
                      "parameters": info["parameter_count"], "device": info["device"],
                      "initial_metrics": info["initial_metrics"], "final_metrics": info["final_metrics"],
                      "checkpoint": str(Path(args.out) / "best.pt")}, indent=2))


if __name__ == "__main__":
    main()
