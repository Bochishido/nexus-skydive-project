"""Greedy text generation from a saved NEXUS Tiny checkpoint."""
from __future__ import annotations
import argparse
import torch
from .model import ModelConfig, NexusTinyLanguageModel
from .tokenizer import CharacterTokenizer


def generate_text(checkpoint_path: str, prompt: str, max_new_tokens: int = 120) -> str:
    checkpoint = torch.load(checkpoint_path, map_location="cpu", weights_only=True)
    if checkpoint.get("schema") != "nexus-native-checkpoint-0.9":
        raise ValueError("unsupported checkpoint schema")
    tokenizer = CharacterTokenizer.from_dict(checkpoint["tokenizer"])
    config = ModelConfig(**checkpoint["config"])
    model = NexusTinyLanguageModel(config)
    model.load_state_dict(checkpoint["model_state_dict"])
    encoded = tokenizer.encode(prompt)
    if not encoded:
        encoded = [0]
    model.eval()
    with torch.no_grad():
        result = model.generate(torch.tensor([encoded], dtype=torch.long), max_new_tokens=max_new_tokens)
    return tokenizer.decode(result[0].tolist())


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", required=True)
    parser.add_argument("--prompt", default="NEXUS is")
    parser.add_argument("--max-new-tokens", type=int, default=120)
    args = parser.parse_args()
    print(generate_text(args.checkpoint, args.prompt, args.max_new_tokens))


if __name__ == "__main__":
    main()
