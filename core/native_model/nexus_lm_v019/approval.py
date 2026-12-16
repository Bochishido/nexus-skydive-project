"""Create explicit human review attestations for prepared datasets."""
from __future__ import annotations

from datetime import datetime, timezone
import json
from pathlib import Path

from .data import read_json, sha256_file


def create_attestation(dataset_dir: str | Path, *, reviewer: str,
                       rights_reviewed: bool, quality_flags_reviewed: bool,
                       quarantine_reviewed: bool, near_duplicates_reviewed: bool,
                       approved_for_training: bool) -> dict:
    root = Path(dataset_dir)
    manifest_path = root / "dataset.manifest.json"
    report_path = root / "dataset_readiness_report.json"
    if manifest_path.is_symlink() or report_path.is_symlink():
        raise ValueError("dataset manifest and report must not be symbolic links")
    if not manifest_path.is_file() or not report_path.is_file():
        raise FileNotFoundError("Run Dataset Readiness v0.14 before creating an attestation")
    if not isinstance(reviewer, str) or not reviewer.strip() or len(reviewer.strip()) > 100:
        raise ValueError("reviewer must be a non-empty name or identifier of at most 100 characters")
    report = read_json(report_path)
    if report.get("status") not in {"READY_FOR_HUMAN_REVIEW", "REVIEW_REQUIRED"} or report.get("blockers"):
        raise ValueError("only technically unblocked datasets can be approved; resolve blockers first")
    flags = int(report.get("counts", {}).get("records_with_review_flags", 0))
    quarantined = int(report.get("counts", {}).get("quarantined_records", 0))
    near = report.get("near_duplicate_scan", {})
    near_pairs = int(near.get("pair_count", 0))
    if flags and not quality_flags_reviewed:
        raise ValueError("review_flags exist; quality_flags_reviewed must be true after manual review")
    if quarantined and not quarantine_reviewed:
        raise ValueError("quarantine records exist; quarantine_reviewed must be true after manual review")
    if near_pairs and not near_duplicates_reviewed:
        raise ValueError("near-duplicate candidates exist; near_duplicates_reviewed must be true after manual review")
    if near.get("status") not in {"COMPLETE", "NO_CANDIDATES"} and not near_duplicates_reviewed:
        raise ValueError("near-duplicate scan is incomplete; manually review and set near_duplicates_reviewed")
    confirmations = (rights_reviewed, quality_flags_reviewed, quarantine_reviewed, near_duplicates_reviewed)
    if any(value is not True for value in confirmations):
        raise ValueError("all four review confirmations must be explicitly true")
    if approved_for_training is not True:
        raise ValueError("approved_for_training must be true explicitly")
    payload = {
        "schema": "nexus-human-review-attestation-v019",
        "created_utc": datetime.now(timezone.utc).isoformat(),
        "reviewer": reviewer.strip(),
        "dataset_id": read_json(manifest_path).get("dataset_id"),
        "dataset_manifest_sha256": sha256_file(manifest_path),
        "dataset_report_sha256": sha256_file(report_path),
        "reviewed_counts": {"flagged_records": flags, "quarantined_records": quarantined, "near_duplicate_pairs": near_pairs},
        "rights_reviewed": True,
        "quality_flags_reviewed": True,
        "quarantine_reviewed": True,
        "near_duplicates_reviewed": True,
        "approved_for_training": True,
        "limitation": "This is a human declaration, not an automated legal or privacy clearance.",
    }
    path = root / "human_review_attestation.json"
    temporary = path.with_suffix(".json.tmp")
    temporary.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temporary.replace(path)
    return payload
