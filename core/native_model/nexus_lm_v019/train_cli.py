"""CLI wrapper for NEXUS native training v0.19."""
from __future__ import annotations
import argparse, json
from .trainer import train_model


def main(argv=None) -> int:
    p = argparse.ArgumentParser(description="Train NEXUS from random initialization on a reviewed Core 0.14 dataset.")
    p.add_argument("--dataset", required=True, help="Prepared dataset folder from Dataset Readiness v0.14")
    p.add_argument("--out", required=True)
    p.add_argument("--steps", type=int, default=1000)
    p.add_argument("--batch-size", type=int, default=8)
    p.add_argument("--grad-accum", type=int, default=1)
    p.add_argument("--learning-rate", type=float, default=3e-4)
    p.add_argument("--seed", type=int, default=42)
    p.add_argument("--device", choices=["auto", "cpu", "cuda"], default="auto")
    p.add_argument("--block-size", type=int, default=128)
    p.add_argument("--d-model", type=int, default=128)
    p.add_argument("--heads", type=int, default=4)
    p.add_argument("--layers", type=int, default=4)
    p.add_argument("--dropout", type=float, default=0.1)
    p.add_argument("--eval-interval", type=int, default=100)
    p.add_argument("--eval-batches", type=int, default=8)
    p.add_argument("--warmup-steps", type=int, default=50)
    p.add_argument("--resume", default=None)
    p.add_argument("--amp", action="store_true", help="CUDA mixed precision; use only after confirming hardware support")
    a = p.parse_args(argv)
    result = train_model(a.dataset, a.out, steps=a.steps, batch_size=a.batch_size,
        grad_accum=a.grad_accum, learning_rate=a.learning_rate, seed=a.seed,
        device_name=a.device, block_size=a.block_size, d_model=a.d_model,
        n_heads=a.heads, n_layers=a.layers, dropout=a.dropout,
        eval_interval=a.eval_interval, eval_batches=a.eval_batches,
        warmup_steps=a.warmup_steps, resume=a.resume, use_amp=a.amp)
    print(json.dumps({"checkpoint": result["checkpoint"], "model_id": result["report"]["model_id"],
                      "parameters": result["report"]["parameter_count"],
                      "best_validation_loss": result["report"]["best_validation_loss"],
                      "held_out_test": result["evaluation"]}, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
