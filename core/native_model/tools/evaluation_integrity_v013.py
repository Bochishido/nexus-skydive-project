#!/usr/bin/env python3
"""CLI for NEXUS Core 0.13 evaluation integrity."""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from nexus_tiny.v013.evaluation_integrity import (  # noqa: E402
    IntegrityError,
    audit_suite,
    prepare_blind_review,
    score_blind_reviews,
)


def _write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="Audit evaluation-suite integrity and prepare blinded human review.")
    sub = parser.add_subparsers(dest="command", required=True)

    audit = sub.add_parser("audit", help="Check suite rights metadata, duplicate prompts, and supplied training corpora.")
    audit.add_argument("--manifest", type=Path, required=True)
    audit.add_argument("--tasks", type=Path, required=True)
    audit.add_argument("--corpus", type=Path, action="append", required=True, help="Training corpus file; repeat for multiple files.")
    audit.add_argument("--near-duplicate-threshold", type=float, default=0.82)
    audit.add_argument("--intended-use", choices=("internal", "redistribution"), default="internal")
    audit.add_argument("--out", type=Path, required=True)

    prepare = sub.add_parser("prepare-blind", help="Create anonymized paired review packets and a separate confidential key.")
    prepare.add_argument("--report-a", type=Path, required=True)
    prepare.add_argument("--report-b", type=Path, required=True)
    prepare.add_argument("--manifest", type=Path, required=True)
    prepare.add_argument("--tasks", type=Path, required=True)
    prepare.add_argument("--reviewers", type=int, default=3)
    prepare.add_argument("--out-dir", type=Path, required=True)

    score = sub.add_parser("score-blind", help="Merge reviewer scores and calculate weighted inter-rater agreement.")
    score.add_argument("--key", type=Path, required=True, help="Confidential mapping file created by prepare-blind.")
    score.add_argument("--review", type=Path, action="append", required=True, help="Completed score file; repeat once per reviewer.")
    score.add_argument("--out", type=Path, required=True)
    return parser


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    try:
        if args.command == "audit":
            result = audit_suite(args.manifest, args.tasks, args.corpus, args.near_duplicate_threshold, args.intended_use)
            _write_json(args.out, result)
            print(f"Audit status: {result['status']}")
            print(f"Exact/embedded training matches: {len(result['contamination_scan']['exact_or_embedded_matches'])}")
            print(f"Near-duplicate training matches: {len(result['contamination_scan']['near_duplicate_matches'])}")
            print(f"Report: {args.out}")
            if result["status"] == "BLOCKED_PENDING_REMEDIATION":
                return 2
            if result["status"] == "REVIEW_REQUIRED":
                return 3
            return 0
        if args.command == "prepare-blind":
            result = prepare_blind_review(args.report_a, args.report_b, args.manifest, args.tasks, args.out_dir, args.reviewers)
            print(f"Prepared study {result['study_id']} with {result['reviewers']} reviewers and {result['human_rubric_tasks']} tasks.")
            print(f"Keep {result['key_file']} private. Distribute each packet with its matching score template only.")
            print(f"Output folder: {result['out_dir']}")
            return 0
        if args.command == "score-blind":
            result = score_blind_reviews(args.key, args.review, args.out)
            print(f"Scored {result['human_rubric_tasks']} tasks with {len(result['reviewers'])} reviewers.")
            print(f"Mean report A: {result['aggregate']['report_a_mean_rating_1_to_5']:.3f}/5")
            print(f"Mean report B: {result['aggregate']['report_b_mean_rating_1_to_5']:.3f}/5")
            print(f"Mean pairwise weighted kappa: {result['inter_rater_reliability']['mean_pairwise_kappa']}")
            print(f"Report: {args.out}")
            return 0
    except (IntegrityError, OSError, KeyError, TypeError, ValueError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
