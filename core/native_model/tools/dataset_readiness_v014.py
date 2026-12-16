#!/usr/bin/env python3
"""CLI for NEXUS Core 0.14 Dataset Readiness."""
from __future__ import annotations
import argparse
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve()
NATIVE_DIR = HERE.parents[1]
if str(NATIVE_DIR) not in sys.path:
    sys.path.insert(0, str(NATIVE_DIR))
from nexus_tiny.v014.dataset_readiness import DatasetReadinessError, prepare_dataset


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="NEXUS JSONL dataset readiness audit and preparation without modifying its input.")
    sub = parser.add_subparsers(dest="command", required=True)
    prep = sub.add_parser("prepare", help="validate source metadata, deduplicate, flag, split and report a corpus")
    prep.add_argument("--input-jsonl", required=True)
    prep.add_argument("--sources", required=True, help="JSON source registry")
    prep.add_argument("--out", required=True, help="new output directory; existing directories are never overwritten")
    prep.add_argument("--dataset-id", required=True)
    prep.add_argument("--title", required=True)
    prep.add_argument("--seed", type=int, default=42)
    prep.add_argument("--train-ratio", type=float, default=0.8)
    prep.add_argument("--validation-ratio", type=float, default=0.1)
    prep.add_argument("--test-ratio", type=float, default=0.1)
    prep.add_argument("--min-characters", type=int, default=40)
    prep.add_argument("--near-duplicate-threshold", type=float, default=0.82)
    prep.add_argument("--near-duplicate-max-records", type=int, default=5000)
    prep.add_argument("--near-duplicate-max-characters", type=int, default=2_000_000)
    return parser


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    try:
        result = prepare_dataset(
            args.input_jsonl, args.sources, args.out,
            dataset_id=args.dataset_id, title=args.title, seed=args.seed,
            train_ratio=args.train_ratio, validation_ratio=args.validation_ratio, test_ratio=args.test_ratio,
            min_characters=args.min_characters,
            near_duplicate_threshold=args.near_duplicate_threshold,
            near_duplicate_max_records=args.near_duplicate_max_records,
            near_duplicate_max_characters=args.near_duplicate_max_characters,
        )
    except (DatasetReadinessError, FileNotFoundError, FileExistsError, OSError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 2
    print(json.dumps({"status": result["status"], "output_dir": result["output_dir"], "counts": result["report"]["counts"], "review_items": result["report"]["review_items"], "blockers": result["report"]["blockers"]}, indent=2))
    return {"READY_FOR_HUMAN_REVIEW": 0, "REVIEW_REQUIRED": 3, "BLOCKED": 4}.get(result["status"], 2)


if __name__ == "__main__":
    raise SystemExit(main())
