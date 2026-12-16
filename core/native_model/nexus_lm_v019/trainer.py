"""Reproducible training, safe checkpointing and held-out test evaluation."""
from __future__ import annotations

from datetime import datetime, timezone
import hashlib
import json
import math
from pathlib import Path
import tempfile

import torch

from . import CHECKPOINT_SCHEMA
from .data import load_prepared_dataset
from .model import ModelConfig, NexusLanguageModel, count_parameters
from .tokenizer import BOS_ID, EOS_ID, HybridUnicodeByteTokenizer


def set_seed(seed: int) -> None:
    torch.manual_seed(seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(seed)
    if hasattr(torch.backends, "cudnn"):
        torch.backends.cudnn.deterministic = True
        torch.backends.cudnn.benchmark = False


def pack_records(rows: list[dict], tokenizer: HybridUnicodeByteTokenizer) -> torch.Tensor:
    tokens: list[int] = []
    for row in rows:
        tokens.append(BOS_ID)
        tokens.extend(tokenizer.encode(row["text"]))
        tokens.append(EOS_ID)
    return torch.tensor(tokens, dtype=torch.long, device="cpu")


def sample_batch(data: torch.Tensor, block_size: int, batch_size: int,
                 generator: torch.Generator, device: torch.device) -> tuple[torch.Tensor, torch.Tensor]:
    maximum_start = len(data) - block_size - 1
    if maximum_start < 0:
        raise ValueError("split has too few tokens for block_size; reduce context length or add data")
    starts = torch.randint(0, maximum_start + 1, (batch_size,), generator=generator, device="cpu")
    x = torch.stack([data[int(i):int(i) + block_size] for i in starts])
    y = torch.stack([data[int(i) + 1:int(i) + block_size + 1] for i in starts])
    return x.to(device), y.to(device)


@torch.no_grad()
def evaluate_loss(model: NexusLanguageModel, data: torch.Tensor, *, block_size: int,
                  batch_size: int, batches: int, seed: int, device: torch.device) -> float:
    if len(data) <= block_size + 1:
        raise ValueError("evaluation split is too short for the requested block_size")
    was_training = model.training
    model.eval()
    generator = torch.Generator(device="cpu").manual_seed(seed)
    losses = []
    for _ in range(batches):
        x, y = sample_batch(data, block_size, batch_size, generator, device)
        _, loss = model(x, y)
        if loss is None or not torch.isfinite(loss):
            raise RuntimeError("evaluation produced a non-finite loss")
        losses.append(float(loss.item()))
    if was_training:
        model.train()
    return round(sum(losses) / len(losses), 6)


def _atomic_torch_save(payload: dict, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=path.parent, suffix=".tmp", delete=False) as handle:
        tmp = Path(handle.name)
    try:
        torch.save(payload, tmp)
        tmp.replace(path)
    finally:
        if tmp.exists():
            tmp.unlink()


def _atomic_json(payload: dict, path: Path) -> None:
    temp = path.with_suffix(path.suffix + ".tmp")
    temp.write_text(json.dumps(payload, ensure_ascii=False, indent=2, allow_nan=False) + "\n", encoding="utf-8")
    temp.replace(path)


def _data_fingerprint(dataset: dict) -> str:
    packed = {"manifest": dataset["manifest_sha256"], "splits": dataset["split_sha256"]}
    return hashlib.sha256(json.dumps(packed, sort_keys=True).encode()).hexdigest()


def _learning_rate(step: int, *, total_steps: int, base_lr: float, warmup_steps: int, min_lr_ratio: float = 0.1) -> float:
    if warmup_steps and step <= warmup_steps:
        return base_lr * step / warmup_steps
    progress = min(1.0, max(0.0, (step - warmup_steps) / max(1, total_steps - warmup_steps)))
    cosine = 0.5 * (1.0 + math.cos(math.pi * progress))
    return base_lr * (min_lr_ratio + (1.0 - min_lr_ratio) * cosine)


def _load_checkpoint(path: Path, device: torch.device) -> dict:
    try:
        payload = torch.load(path, map_location=device, weights_only=True)
    except TypeError:  # Compatibility with PyTorch builds before weights_only support.
        raise RuntimeError("This pipeline requires a PyTorch build supporting safe weights_only checkpoint loading")
    if not isinstance(payload, dict) or payload.get("schema") != CHECKPOINT_SCHEMA:
        raise ValueError("unsupported or invalid NEXUS checkpoint")
    return payload


def train_model(dataset_dir: str | Path, out_dir: str | Path, *, steps: int = 1000,
                batch_size: int = 8, grad_accum: int = 1, learning_rate: float = 3e-4,
                seed: int = 42, device_name: str = "auto", block_size: int = 128,
                d_model: int = 128, n_heads: int = 4, n_layers: int = 4,
                dropout: float = 0.1, eval_interval: int = 100, eval_batches: int = 8,
                warmup_steps: int = 50, resume: str | Path | None = None,
                use_amp: bool = False) -> dict:
    if not isinstance(steps, int) or isinstance(steps, bool) or not 1 <= steps <= 200_000:
        raise ValueError("steps must be an integer between 1 and 200000")
    if not isinstance(batch_size, int) or isinstance(batch_size, bool) or not 1 <= batch_size <= 128:
        raise ValueError("batch_size must be an integer between 1 and 128")
    if not isinstance(grad_accum, int) or isinstance(grad_accum, bool) or not 1 <= grad_accum <= 64:
        raise ValueError("grad_accum must be an integer between 1 and 64")
    if not isinstance(learning_rate, (int, float)) or isinstance(learning_rate, bool) or not math.isfinite(learning_rate) or not 1e-6 <= learning_rate <= 3e-3:
        raise ValueError("learning_rate must be between 1e-6 and 3e-3")
    if not isinstance(seed, int) or isinstance(seed, bool) or not 0 <= seed <= 0xFFFFFFFF:
        raise ValueError("seed must be an integer from 0 through 4294967295")
    if device_name not in {"auto", "cpu", "cuda"}:
        raise ValueError("device must be auto, cpu or cuda")
    if not isinstance(eval_interval, int) or not 1 <= eval_interval <= steps:
        raise ValueError("eval_interval must be an integer between 1 and steps")
    if not isinstance(eval_batches, int) or not 1 <= eval_batches <= 256:
        raise ValueError("eval_batches must be between 1 and 256")
    if not isinstance(warmup_steps, int) or not 0 <= warmup_steps < steps:
        raise ValueError("warmup_steps must be between 0 and steps-1")
    if not isinstance(use_amp, bool):
        raise ValueError("use_amp must be boolean")

    dataset = load_prepared_dataset(dataset_dir)
    train_rows = dataset["splits"]["train"]
    validation_rows = dataset["splits"]["validation"]
    test_rows = dataset["splits"]["test"]
    tokenizer = HybridUnicodeByteTokenizer.fit([row["text"] for row in train_rows])
    train_data = pack_records(train_rows, tokenizer)
    validation_data = pack_records(validation_rows, tokenizer)
    test_data = pack_records(test_rows, tokenizer)
    if device_name == "auto":
        device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    else:
        device = torch.device(device_name)
    if device.type == "cuda" and not torch.cuda.is_available():
        raise RuntimeError("CUDA requested but not available")
    if use_amp and device.type != "cuda":
        raise ValueError("mixed-precision AMP is available only on CUDA")

    config = ModelConfig(vocab_size=tokenizer.vocab_size, block_size=block_size,
                         d_model=d_model, n_heads=n_heads, n_layers=n_layers, dropout=dropout)
    config.validate()
    for name, data in (("train", train_data), ("validation", validation_data), ("test", test_data)):
        if len(data) <= block_size + 1:
            raise ValueError(f"{name} split contains {len(data)} tokens; block_size {block_size} requires at least {block_size + 2}")

    set_seed(seed)
    generator = torch.Generator(device="cpu").manual_seed(seed + 1)
    model = NexusLanguageModel(config).to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=learning_rate, weight_decay=0.1, betas=(0.9, 0.95))
    data_fingerprint = _data_fingerprint(dataset)
    output = Path(out_dir)
    output.mkdir(parents=True, exist_ok=True)
    if resume is None and ((output / "best.pt").exists() or (output / "last.pt").exists()):
        raise FileExistsError("output already contains checkpoints; choose a new run directory or resume from last.pt")
    history: list[dict] = []
    start_step = 0
    best_validation = float("inf")

    run_config = {
        "batch_size": batch_size, "grad_accum": grad_accum,
        "learning_rate": float(learning_rate), "seed": seed,
        "warmup_steps": warmup_steps, "eval_interval": eval_interval,
        "eval_batches": eval_batches, "use_amp": use_amp,
        "device_type": device.type,
    }
    resume_payload = None
    resume_scaler_state = None
    if resume is not None:
        resume_path = Path(resume)
        resume_payload = _load_checkpoint(resume_path, device)
        if resume_payload.get("checkpoint_kind") != "training_state":
            raise ValueError("resume file must be a last.pt training-state checkpoint")
        if resume_payload.get("data_fingerprint") != data_fingerprint:
            raise ValueError("resume checkpoint dataset fingerprint does not match current dataset")
        if resume_payload.get("config") != config.to_dict():
            raise ValueError("resume checkpoint model config does not match current config")
        if resume_payload.get("tokenizer") != tokenizer.to_dict():
            raise ValueError("resume checkpoint tokenizer does not match current training split")
        if resume_payload.get("run_config") != run_config:
            raise ValueError("resume checkpoint training configuration changed; keep batch size, gradient accumulation, learning rate, seed, warmup, AMP and device type unchanged")
        start_step = int(resume_payload.get("step", -1))
        if start_step < 0 or start_step >= steps:
            raise ValueError("resume checkpoint step must be less than requested total steps")
        if not isinstance(resume_payload.get("optimizer_state_dict"), dict):
            raise ValueError("resume checkpoint is missing optimizer state")
        model.load_state_dict(resume_payload["model_state_dict"], strict=True)
        optimizer.load_state_dict(resume_payload["optimizer_state_dict"])
        generator.set_state(resume_payload["batch_rng_state"].cpu())
        if isinstance(resume_payload.get("torch_rng_state"), torch.Tensor):
            torch.set_rng_state(resume_payload["torch_rng_state"].cpu())
        saved_cuda_rng = resume_payload.get("cuda_rng_state_all")
        if device.type == "cuda":
            if not isinstance(saved_cuda_rng, list) or not saved_cuda_rng:
                raise ValueError("resume checkpoint lacks CUDA RNG state; exact CUDA resume is unavailable")
            torch.cuda.set_rng_state_all([state.cpu() for state in saved_cuda_rng])
        history = list(resume_payload.get("history", []))
        best_validation = float(resume_payload.get("best_validation_loss", float("inf")))
        if not (output / "best.pt").is_file():
            raise FileNotFoundError("resume requires the matching best.pt in the same run directory; move neither checkpoint independently")
        best_payload = _load_checkpoint(output / "best.pt", device)
        if best_payload.get("data_fingerprint") != data_fingerprint:
            raise ValueError("existing best checkpoint belongs to a different dataset")
        if best_payload.get("config") != config.to_dict() or best_payload.get("tokenizer") != tokenizer.to_dict():
            raise ValueError("existing best checkpoint configuration does not match resume state")
    else:
        initial_train = evaluate_loss(model, train_data, block_size=block_size, batch_size=batch_size,
                                      batches=eval_batches, seed=seed + 11, device=device)
        initial_validation = evaluate_loss(model, validation_data, block_size=block_size, batch_size=batch_size,
                                           batches=eval_batches, seed=seed + 22, device=device)
        history.append({"step": 0, "train_loss": initial_train, "validation_loss": initial_validation})
        best_validation = initial_validation

    scaler = torch.amp.GradScaler("cuda", enabled=use_amp) if hasattr(torch, "amp") else None
    if use_amp and scaler is None:
        raise RuntimeError("AMP scaler is unavailable in this PyTorch build")
    if resume_payload is not None and use_amp:
        resume_scaler_state = resume_payload.get("grad_scaler_state_dict")
        if not isinstance(resume_scaler_state, dict):
            raise ValueError("AMP resume checkpoint is missing GradScaler state")
        scaler.load_state_dict(resume_scaler_state)

    def make_best_payload(step: int, val_loss: float) -> dict:
        return {
            "schema": CHECKPOINT_SCHEMA, "checkpoint_kind": "best_model",
            "model_id": f"nexus-native-v0.19-{dataset['manifest'].get('dataset_id','dataset')}-{data_fingerprint[:10]}",
            "initialized_from": "random", "base_model": None,
            "config": config.to_dict(), "tokenizer": tokenizer.to_dict(),
            "model_state_dict": {key: value.detach().cpu() for key, value in model.state_dict().items()},
            "best_validation_loss": float(val_loss), "best_step": int(step),
            "dataset_id": dataset["manifest"].get("dataset_id"),
            "dataset_manifest_sha256": dataset["manifest_sha256"],
            "dataset_split_sha256": dataset["split_sha256"],
            "data_fingerprint": data_fingerprint,
            "training_approval_sha256": dataset["approval_sha256"],
            "parameter_count": count_parameters(model),
            "created_utc": datetime.now(timezone.utc).isoformat(),
            "model_scope": "experimental native-from-random-initialization base language-model research; instruction following and assistant quality are not established",
        }

    if resume is None:
        initial_validation = history[0]["validation_loss"]
        _atomic_torch_save(make_best_payload(0, initial_validation), output / "best.pt")

    try:
        model.train()
        for step in range(start_step + 1, steps + 1):
            lr = _learning_rate(step, total_steps=steps, base_lr=float(learning_rate), warmup_steps=warmup_steps)
            for group in optimizer.param_groups:
                group["lr"] = lr
            optimizer.zero_grad(set_to_none=True)
            losses = []
            for _ in range(grad_accum):
                x, y = sample_batch(train_data, block_size, batch_size, generator, device)
                if use_amp:
                    with torch.autocast(device_type="cuda", dtype=torch.float16):
                        _, loss = model(x, y)
                else:
                    _, loss = model(x, y)
                if loss is None or not torch.isfinite(loss):
                    raise RuntimeError(f"non-finite training loss at step {step}")
                losses.append(float(loss.detach().item()))
                scaled_loss = loss / grad_accum
                if use_amp:
                    scaler.scale(scaled_loss).backward()
                else:
                    scaled_loss.backward()
            if use_amp:
                scaler.unscale_(optimizer)
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            if use_amp:
                scaler.step(optimizer)
                scaler.update()
            else:
                optimizer.step()

            if step % eval_interval == 0 or step == steps:
                train_loss = evaluate_loss(model, train_data, block_size=block_size, batch_size=batch_size,
                                           batches=eval_batches, seed=seed + step * 2 + 1, device=device)
                validation_loss = evaluate_loss(model, validation_data, block_size=block_size, batch_size=batch_size,
                                                batches=eval_batches, seed=seed + step * 2 + 2, device=device)
                history.append({"step": step, "train_loss": train_loss, "validation_loss": validation_loss,
                                "learning_rate": round(lr, 10), "last_batch_loss": round(sum(losses) / len(losses), 6)})
                if validation_loss < best_validation:
                    best_validation = validation_loss
                    _atomic_torch_save(make_best_payload(step, validation_loss), output / "best.pt")
                last_payload = {
                    "schema": CHECKPOINT_SCHEMA, "checkpoint_kind": "training_state",
                    "config": config.to_dict(), "tokenizer": tokenizer.to_dict(),
                    "model_state_dict": {key: value.detach().cpu() for key, value in model.state_dict().items()},
                    "optimizer_state_dict": optimizer.state_dict(),
                    "step": step, "steps_target": steps, "history": history,
                    "best_validation_loss": best_validation,
                    "dataset_manifest_sha256": dataset["manifest_sha256"],
                    "dataset_split_sha256": dataset["split_sha256"],
                    "data_fingerprint": data_fingerprint,
                    "run_config": run_config,
                    "amp_enabled": use_amp,
                    "grad_scaler_state_dict": scaler.state_dict() if use_amp else None,
                    "batch_rng_state": generator.get_state(), "torch_rng_state": torch.get_rng_state(),
                    "cuda_rng_state_all": torch.cuda.get_rng_state_all() if device.type == "cuda" else None,
                }
                _atomic_torch_save(last_payload, output / "last.pt")
    except KeyboardInterrupt:
        # The last interval checkpoint remains valid and resumable.
        raise

    best_path = output / "best.pt"
    if not best_path.is_file():
        raise RuntimeError("training ended without a valid best checkpoint")
    best_payload = _load_checkpoint(best_path, device)
    model.load_state_dict(best_payload["model_state_dict"], strict=True)
    test_loss = evaluate_loss(model, test_data, block_size=block_size, batch_size=batch_size,
                              batches=max(eval_batches, 8), seed=seed + 90_001, device=device)
    evaluation = {
        "schema": "nexus-native-test-evaluation-v019",
        "model_id": best_payload["model_id"],
        "dataset_id": dataset["manifest"].get("dataset_id"),
        "test_split_sha256": dataset["split_sha256"]["test"],
        "test_records": len(test_rows),
        "test_groups": len(dataset["groups"]["test"]),
        "test_next_token_loss": test_loss,
        "test_perplexity": round(math.exp(min(test_loss, 20)), 6),
        "test_used_for_checkpoint_selection": False,
        "interpretation": "Held-out next-token prediction metric only; not a reasoning, instruction-following, factuality or assistant-quality score.",
    }
    report = {
        "schema": "nexus-native-training-report-v019",
        "created_utc": datetime.now(timezone.utc).isoformat(),
        "model_id": best_payload["model_id"], "initialized_from": "random", "base_model": None,
        "dataset_id": dataset["manifest"].get("dataset_id"),
        "dataset_manifest_sha256": dataset["manifest_sha256"],
        "dataset_split_sha256": dataset["split_sha256"], "data_fingerprint": data_fingerprint,
        "training_approval_sha256": dataset["approval_sha256"],
        "parameter_count": count_parameters(model), "device": str(device),
        "steps_target": steps, "steps_completed": steps, "resumed_from_step": start_step,
        "batch_size": batch_size, "gradient_accumulation": grad_accum,
        "effective_batch_size": batch_size * grad_accum,
        "learning_rate_peak": float(learning_rate), "warmup_steps": warmup_steps,
        "amp_enabled": use_amp, "config": config.to_dict(),
        "tokenizer_schema": tokenizer.to_dict()["schema"], "tokenizer_vocab_size": tokenizer.vocab_size,
        "best_validation_loss": best_validation, "best_checkpoint_step": best_payload["best_step"],
        "history": history, "held_out_test": evaluation,
        "group_counts": {name: len(groups) for name, groups in dataset["groups"].items()},
        "record_counts": {name: len(rows) for name, rows in dataset["splits"].items()},
        "limitations": ["The model is trained from random initialization and has no pretrained knowledge.",
                        "A lower token prediction loss does not establish assistant ability.",
                        "Dataset rights and review status are user declarations.",
                        "No frontier-model comparison has been conducted."],
    }
    _atomic_json(evaluation, output / "test_evaluation.json")
    _atomic_json(report, output / "training_report.json")
    return {"checkpoint": str(best_path), "report": report, "evaluation": evaluation}
