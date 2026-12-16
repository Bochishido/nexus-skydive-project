"""Load a NEXUS v0.19 checkpoint and generate a text continuation."""
from __future__ import annotations

import argparse
from pathlib import Path
import torch

from . import CHECKPOINT_SCHEMA
from .model import ModelConfig, NexusLanguageModel
from .tokenizer import BOS_ID, HybridUnicodeByteTokenizer


def load_model(checkpoint_path: str | Path, device_name: str = "auto"):
    if device_name == "auto":
        device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    else:
        device = torch.device(device_name)
    if device.type == "cuda" and not torch.cuda.is_available():
        raise RuntimeError("CUDA requested but not available")
    payload = torch.load(Path(checkpoint_path), map_location=device, weights_only=True)
    if payload.get("schema") != CHECKPOINT_SCHEMA or payload.get("checkpoint_kind") != "best_model":
        raise ValueError("file is not a NEXUS v0.19 best-model checkpoint")
    config = ModelConfig(**payload["config"])
    tokenizer = HybridUnicodeByteTokenizer.from_dict(payload["tokenizer"])
    if tokenizer.vocab_size != config.vocab_size:
        raise ValueError("checkpoint tokenizer and model vocabulary sizes differ")
    model = NexusLanguageModel(config).to(device)
    model.load_state_dict(payload["model_state_dict"], strict=True)
    model.eval()
    return model, tokenizer, payload, device


def generate(checkpoint_path: str | Path, prompt: str, *, max_new_tokens: int = 128,
             temperature: float = 0.8, top_k: int = 40, device_name: str = "auto") -> dict:
    model, tokenizer, payload, device = load_model(checkpoint_path, device_name)
    ids = tokenizer.encode(prompt, add_bos=True)
    if len(ids) > model.config.block_size:
        ids = ids[-model.config.block_size:]
        if ids and ids[0] != BOS_ID:
            ids[0] = BOS_ID
    input_tensor = torch.tensor([ids], dtype=torch.long, device=device)
    output = model.generate(input_tensor, max_new_tokens=max_new_tokens,
                            temperature=temperature, top_k=top_k)
    full_text = tokenizer.decode(output[0].tolist())
    return {"model_id": payload.get("model_id"), "prompt": prompt, "text": full_text,
            "continuation": full_text[len(prompt):] if full_text.startswith(prompt) else full_text,
            "warning": "Experimental base language model; prompt continuation does not establish instruction-following or assistant capability."}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Generate from a NEXUS v0.19 checkpoint.")
    parser.add_argument("--checkpoint", required=True)
    parser.add_argument("--prompt", required=True)
    parser.add_argument("--max-new-tokens", type=int, default=128)
    parser.add_argument("--temperature", type=float, default=0.8)
    parser.add_argument("--top-k", type=int, default=40)
    parser.add_argument("--device", choices=["auto", "cpu", "cuda"], default="auto")
    args = parser.parse_args(argv)
    result = generate(args.checkpoint, args.prompt, max_new_tokens=args.max_new_tokens,
                      temperature=args.temperature, top_k=args.top_k, device_name=args.device)
    print(result["text"])
    print("\n[NOTE] " + result["warning"])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
