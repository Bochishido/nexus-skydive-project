"""Strict reader for Core 0.14 prepared datasets and review attestations."""
from __future__ import annotations

import hashlib
import json
from pathlib import Path
from typing import Any


class DatasetContractError(ValueError):
    pass


def sha256_file(path: str | Path) -> str:
    h = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def read_json(path: Path) -> dict[str, Any]:
    try:
        value = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise DatasetContractError(f"Could not read valid JSON from {path.name}: {exc}") from exc
    if not isinstance(value, dict):
        raise DatasetContractError(f"{path.name} must contain a JSON object")
    return value


def read_jsonl(path: Path) -> list[dict[str, Any]]:
    rows: list[dict[str, Any]] = []
    try:
        with path.open("r", encoding="utf-8", errors="strict") as stream:
            for line_number, line in enumerate(stream, 1):
                if not line.strip():
                    continue
                try:
                    item = json.loads(line)
                except json.JSONDecodeError as exc:
                    raise DatasetContractError(f"{path.name}:{line_number}: invalid JSON ({exc.msg})") from exc
                if not isinstance(item, dict):
                    raise DatasetContractError(f"{path.name}:{line_number}: each record must be an object")
                rows.append(item)
    except UnicodeDecodeError as exc:
        raise DatasetContractError(f"{path.name} is not valid UTF-8: {exc}") from exc
    return rows


def load_prepared_dataset(dataset_dir: str | Path, approval_path: str | Path | None = None) -> dict[str, Any]:
    root = Path(dataset_dir)
    if not root.is_dir():
        raise FileNotFoundError(f"Prepared dataset directory not found: {root}")
    manifest_path = root / "dataset.manifest.json"
    report_path = root / "dataset_readiness_report.json"
    if manifest_path.is_symlink() or report_path.is_symlink():
        raise DatasetContractError("dataset manifest and report must not be symbolic links")
    if not manifest_path.is_file() or not report_path.is_file():
        raise DatasetContractError("dataset.manifest.json and dataset_readiness_report.json are required; run Dataset Readiness v0.14 first")
    manifest = read_json(manifest_path)
    report = read_json(report_path)
    manifest_hash = sha256_file(manifest_path)
    if manifest.get("schema") != "nexus-dataset-readiness-manifest-v014":
        raise DatasetContractError("unsupported dataset manifest schema")
    if report.get("schema") != "nexus-dataset-readiness-report-v014":
        raise DatasetContractError("unsupported dataset report schema")
    if report.get("status") == "BLOCKED" or report.get("blockers"):
        raise DatasetContractError("dataset is BLOCKED; resolve reported blockers and rerun readiness")
    if report.get("rights_boundary", {}).get("legal_status_verified") is not False:
        raise DatasetContractError("dataset report has an unexpected rights-verification state")
    if manifest.get("dataset_id") != report.get("dataset_id") or not isinstance(manifest.get("dataset_id"), str) or not manifest.get("dataset_id").strip():
        raise DatasetContractError("dataset ID does not match between manifest and report")
    if manifest.get("legal_status_verified") is not False or manifest.get("training_use_is_declaration_only") is not True:
        raise DatasetContractError("dataset manifest has an unexpected rights boundary")
    source_entries = report.get("source_registry")
    if not isinstance(source_entries, list) or not source_entries:
        raise DatasetContractError("dataset report must include its source registry")
    declared_sources: dict[str, dict] = {}
    for source in source_entries:
        if not isinstance(source, dict) or not isinstance(source.get("source_id"), str) or not source["source_id"].strip():
            raise DatasetContractError("dataset report contains an invalid source declaration")
        if source["source_id"] in declared_sources:
            raise DatasetContractError("dataset report contains duplicate source declarations")
        allowed_uses = source.get("allowed_uses")
        if not isinstance(allowed_uses, list) or "model-training" not in allowed_uses:
            raise DatasetContractError("every declared source must explicitly permit model training")
        if source.get("legal_status_verified") is not False:
            raise DatasetContractError("source legal status must remain explicitly unverified")
        declared_sources[source["source_id"]] = source
    split_meta = manifest.get("splits")
    if not isinstance(split_meta, dict):
        raise DatasetContractError("dataset manifest is missing split metadata")
    splits: dict[str, list[dict[str, Any]]] = {}
    split_hashes: dict[str, str] = {}
    all_ids: set[str] = set()
    group_sets: dict[str, set[str]] = {}
    for name in ("train", "validation", "test"):
        details = split_meta.get(name)
        if not isinstance(details, dict) or not isinstance(details.get("file"), str):
            raise DatasetContractError(f"manifest is missing {name} split file")
        filename = details["file"]
        if Path(filename).name != filename or filename in {".", ".."} or "/" in filename or "\\" in filename:
            raise DatasetContractError(f"{name} split filename must be a simple file name")
        path = root / filename
        if path.is_symlink():
            raise DatasetContractError(f"{name} split must not be a symbolic link")
        if not path.is_file():
            raise DatasetContractError(f"{name} split file is missing")
        digest = sha256_file(path)
        if digest != details.get("sha256"):
            raise DatasetContractError(f"{name} split SHA-256 does not match dataset manifest")
        rows = read_jsonl(path)
        if len(rows) != details.get("records"):
            raise DatasetContractError(f"{name} split record count does not match manifest")
        if not rows:
            raise DatasetContractError(f"{name} split is empty")
        groups: set[str] = set()
        for row in rows:
            record_id, group_id, text = row.get("id"), row.get("group_id"), row.get("text")
            source_id = row.get("source_id")
            if not isinstance(source_id, str) or source_id not in declared_sources:
                raise DatasetContractError(f"{name} record references an undeclared source")
            if not isinstance(record_id, str) or not record_id.strip() or not isinstance(group_id, str) or not group_id.strip():
                raise DatasetContractError(f"{name} records require non-empty id and group_id")
            if not isinstance(text, str) or not text.strip():
                raise DatasetContractError(f"{name} records require non-empty text")
            if record_id in all_ids:
                raise DatasetContractError("record IDs must be unique across all splits")
            all_ids.add(record_id)
            groups.add(group_id)
        splits[name] = rows
        group_sets[name] = groups
        split_hashes[name] = digest
        report_split = report.get("splits", {}).get("files", {}).get(name, {})
        if report_split.get("sha256") != digest or report_split.get("records") != len(rows):
            raise DatasetContractError(f"{name} split does not match its readiness report")
    overlaps = {
        "train_validation": sorted(group_sets["train"] & group_sets["validation"]),
        "train_test": sorted(group_sets["train"] & group_sets["test"]),
        "validation_test": sorted(group_sets["validation"] & group_sets["test"]),
    }
    if any(overlaps.values()):
        raise DatasetContractError(f"document-group leakage detected: {overlaps}")
    if manifest.get("counts") != report.get("counts"):
        raise DatasetContractError("dataset counts differ between manifest and readiness report")
    if approval_path is None:
        approval_file = root / "human_review_attestation.json"
    else:
        approval_file = Path(approval_path)
    if approval_file.is_symlink():
        raise DatasetContractError("human review attestation must not be a symbolic link")
    if not approval_file.is_file():
        raise DatasetContractError("human review attestation is required before training")
    approval = read_json(approval_file)
    if approval.get("schema") != "nexus-human-review-attestation-v019":
        raise DatasetContractError("unsupported human review attestation schema")
    if approval.get("dataset_id") != manifest.get("dataset_id"):
        raise DatasetContractError("human review attestation dataset ID does not match manifest")
    if approval.get("dataset_manifest_sha256") != manifest_hash:
        raise DatasetContractError("human review attestation is stale: dataset manifest changed")
    if approval.get("dataset_report_sha256") != sha256_file(report_path):
        raise DatasetContractError("human review attestation is stale: dataset report changed")
    if approval.get("reviewer", "").strip() == "":
        raise DatasetContractError("human review attestation is missing reviewer identity")
    if approval.get("approved_for_training") is not True:
        raise DatasetContractError("human reviewer has not explicitly approved model training")
    required_reviews = ("rights_reviewed", "quality_flags_reviewed", "quarantine_reviewed", "near_duplicates_reviewed")
    if any(approval.get(key) is not True for key in required_reviews):
        raise DatasetContractError("all review attestations must be explicitly true")
    return {
        "root": root, "manifest": manifest, "report": report, "manifest_sha256": manifest_hash,
        "splits": splits, "split_sha256": split_hashes, "groups": group_sets, "approval": approval,
        "approval_sha256": sha256_file(approval_file),
    }
