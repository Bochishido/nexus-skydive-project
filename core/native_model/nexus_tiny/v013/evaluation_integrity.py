"""NEXUS Core 0.13 evaluation-integrity utilities.

Local-only helpers for benchmark metadata/contamination audits and blinded,
independent human review of two Core 0.12 evaluation reports. This module does
not call model APIs, train weights, or send data over the network.
"""
from __future__ import annotations

import hashlib
import json
import math
import re
import secrets
import unicodedata
from collections import Counter
from datetime import datetime, timezone
from itertools import combinations
from pathlib import Path
from typing import Any, Iterable, Iterator

REPORT_SCHEMA = "nexus-evaluation-report-0.12"
AUDIT_SCHEMA = "nexus-evaluation-integrity-audit-0.13"
PACKET_SCHEMA = "nexus-blind-review-packet-0.13"
SCORES_SCHEMA = "nexus-blind-review-scores-0.13"
KEY_SCHEMA = "nexus-blind-review-key-0.13"
RESULT_SCHEMA = "nexus-blind-review-result-0.13"
MAX_FILE_BYTES = 100 * 1024 * 1024
MAX_JSONL_LINE_BYTES = 2 * 1024 * 1024
TEXT_KEYS = {
    "text", "content", "prompt", "completion", "response", "output",
    "target", "answer", "instruction", "input", "body", "document",
    "value", "question", "query", "chosen", "rejected", "preferred",
    "dispreferred", "passage", "article", "summary", "rationale", "caption",
}


class IntegrityError(ValueError):
    """Raised when a suite, report, or review file fails an integrity gate."""


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        while chunk := handle.read(1024 * 1024):
            digest.update(chunk)
    return digest.hexdigest()


def canonical_json_bytes(value: Any) -> bytes:
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")


def normalize_text(value: str) -> str:
    value = unicodedata.normalize("NFKC", value).casefold()
    value = re.sub(r"\s+", " ", value).strip()
    return value


def char_shingles(value: str, width: int = 5) -> set[str]:
    compact = re.sub(r"\s+", " ", normalize_text(value))
    if len(compact) < width:
        return {compact} if compact else set()
    return {compact[i:i + width] for i in range(len(compact) - width + 1)}


def jaccard(left: set[str], right: set[str]) -> float:
    if not left or not right:
        return 0.0
    union = left | right
    return len(left & right) / len(union) if union else 0.0


def shingle_containment(reference: set[str], candidate: set[str]) -> float:
    """Fraction of benchmark shingles present in a corpus record.

    Unlike whole-record Jaccard, this remains sensitive when a benchmark prompt
    is embedded in a much longer training document.
    """
    if not reference or not candidate:
        return 0.0
    return len(reference & candidate) / len(reference)


def _read_json(path: Path) -> dict[str, Any]:
    raw = path.read_bytes()
    if len(raw) > MAX_FILE_BYTES:
        raise IntegrityError(f"File exceeds 100 MiB safety limit: {path.name}")
    try:
        data = json.loads(raw.decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise IntegrityError(f"Invalid UTF-8 JSON in {path.name}: {exc}") from exc
    if not isinstance(data, dict):
        raise IntegrityError(f"Expected a JSON object in {path.name}")
    return data


def _load_tasks(path: Path) -> list[dict[str, Any]]:
    if path.stat().st_size > MAX_FILE_BYTES:
        raise IntegrityError(f"Tasks file exceeds 100 MiB safety limit: {path.name}")
    tasks: list[dict[str, Any]] = []
    with path.open("rb") as handle:
        for number, raw_line in enumerate(handle, 1):
            if not raw_line.strip():
                continue
            if len(raw_line) > MAX_JSONL_LINE_BYTES:
                raise IntegrityError(f"JSONL line {number} exceeds 2 MiB")
            try:
                item = json.loads(raw_line.decode("utf-8"))
            except (UnicodeDecodeError, json.JSONDecodeError) as exc:
                raise IntegrityError(f"Invalid JSONL at line {number}: {exc}") from exc
            if not isinstance(item, dict):
                raise IntegrityError(f"Task at line {number} must be a JSON object")
            tasks.append(item)
    if not tasks:
        raise IntegrityError("Tasks file is empty")
    return tasks


def _validate_task_records(tasks: list[dict[str, Any]]) -> None:
    seen: set[str] = set()
    for index, task in enumerate(tasks, 1):
        task_id = task.get("task_id")
        prompt = task.get("prompt")
        if not isinstance(task_id, str) or not task_id or len(task_id) > 100:
            raise IntegrityError(f"Task {index} has an invalid task_id")
        if task_id in seen:
            raise IntegrityError(f"Duplicate task_id: {task_id}")
        seen.add(task_id)
        if not isinstance(prompt, str) or not prompt.strip() or len(prompt) > 32000:
            raise IntegrityError(f"Task {task_id} has an invalid prompt")
        if task.get("task_type") == "manual_rubric":
            rubric = task.get("rubric")
            if not isinstance(rubric, str) or not rubric.strip() or len(rubric) > 12000:
                raise IntegrityError(f"Manual-rubric task {task_id} has no usable rubric")


def load_verified_suite(manifest_path: Path, tasks_path: Path) -> tuple[dict[str, Any], list[dict[str, Any]], dict[str, str]]:
    manifest = _read_json(manifest_path)
    tasks = _load_tasks(tasks_path)
    _validate_task_records(tasks)
    hashes = {
        "manifest_sha256": sha256_file(manifest_path),
        "tasks_sha256": sha256_file(tasks_path),
    }
    if manifest.get("schema") != "nexus-evaluation-suite-0.12":
        raise IntegrityError("This tool currently accepts the versioned Core 0.12 evaluation-suite manifest")
    if manifest.get("purpose") != "evaluation":
        raise IntegrityError("Suite purpose is not evaluation")
    if manifest.get("tasks_file") != tasks_path.name:
        raise IntegrityError("Manifest tasks_file does not match the supplied tasks filename")
    if manifest.get("tasks_sha256") != hashes["tasks_sha256"]:
        raise IntegrityError("Task file SHA-256 does not match the manifest")
    if manifest.get("tasks_count") != len(tasks):
        raise IntegrityError("Task count does not match the manifest")
    manifest_allowed = manifest.get("allowed_uses")
    source_policy = manifest.get("source_policy")
    if not isinstance(manifest_allowed, list) or "evaluation-only" not in manifest_allowed:
        raise IntegrityError("Manifest must explicitly allow evaluation-only use")
    if not isinstance(source_policy, dict):
        raise IntegrityError("Manifest source_policy is missing")
    source_allowed = source_policy.get("allowed_uses")
    if not isinstance(source_allowed, list) or "evaluation-only" not in source_allowed:
        raise IntegrityError("Source policy must explicitly allow evaluation-only use")
    return manifest, tasks, hashes


def _record_strings(value: Any, key: str = "") -> Iterable[str]:
    if isinstance(value, str) and key.casefold() in TEXT_KEYS and value.strip():
        yield value
    elif isinstance(value, dict):
        for child_key, child_value in value.items():
            yield from _record_strings(child_value, str(child_key))
    elif isinstance(value, list):
        for child_value in value:
            yield from _record_strings(child_value, key)


def _yield_text_chunks(value: str, line_number: int, window: int = 65536, overlap: int = 32768) -> Iterator[tuple[int, str]]:
    value = value.strip()
    if not value:
        return
    if len(value) <= window:
        yield line_number, value
        return
    step = window - overlap
    for offset in range(0, len(value), step):
        chunk = value[offset:offset + window]
        if chunk:
            yield line_number, chunk
        if offset + window >= len(value):
            break


def _corpus_records(path: Path) -> Iterator[tuple[int, str]]:
    if not path.is_file():
        raise IntegrityError(f"Training corpus path is not a file: {path}")
    size = path.stat().st_size
    if size > MAX_FILE_BYTES:
        raise IntegrityError(f"Training corpus exceeds 100 MiB safety limit: {path.name}")
    if path.suffix.casefold() in {".jsonl", ".ndjson"}:
        with path.open("rb") as handle:
            for number, raw_line in enumerate(handle, 1):
                if not raw_line.strip():
                    continue
                if len(raw_line) > MAX_JSONL_LINE_BYTES:
                    raise IntegrityError(f"{path.name}:{number} exceeds 2 MiB")
                try:
                    item = json.loads(raw_line.decode("utf-8"))
                except (UnicodeDecodeError, json.JSONDecodeError) as exc:
                    raise IntegrityError(f"Malformed JSONL training record at {path.name}:{number}") from exc
                values = list(_record_strings(item))
                if not values and isinstance(item, str):
                    values = [item]
                for value in values:
                    yield from _yield_text_chunks(value, number)
        return
    with path.open("r", encoding="utf-8") as handle:
        for number, line in enumerate(handle, 1):
            yield from _yield_text_chunks(line, number)


def audit_suite(manifest_path: Path, tasks_path: Path, corpus_paths: list[Path], threshold: float = 0.82,
                intended_use: str = "internal") -> dict[str, Any]:
    if not 0.70 <= threshold <= 0.98:
        raise IntegrityError("Near-duplicate threshold must be between 0.70 and 0.98")
    if intended_use not in {"internal", "redistribution"}:
        raise IntegrityError("intended_use must be 'internal' or 'redistribution'")
    manifest, tasks, hashes = load_verified_suite(manifest_path, tasks_path)
    if not corpus_paths:
        raise IntegrityError("At least one training corpus file is required; an empty scan is not a clearance")
    prompts = [(task["task_id"], task["prompt"]) for task in tasks]
    duplicate_tasks: list[dict[str, Any]] = []
    near_duplicate_tasks: list[dict[str, Any]] = []
    normalized_seen: dict[str, str] = {}
    prompt_sets: list[tuple[str, str, set[str]]] = []
    for task_id, prompt in prompts:
        normalized = normalize_text(prompt)
        if normalized in normalized_seen:
            duplicate_tasks.append({"task_id": task_id, "duplicate_of": normalized_seen[normalized]})
        else:
            normalized_seen[normalized] = task_id
        prompt_sets.append((task_id, prompt, char_shingles(prompt)))
    for (id_a, prompt_a, set_a), (id_b, prompt_b, set_b) in combinations(prompt_sets, 2):
        if min(len(normalize_text(prompt_a)), len(normalize_text(prompt_b))) < 80:
            continue
        similarity = jaccard(set_a, set_b)
        if similarity >= threshold:
            near_duplicate_tasks.append({"task_a": id_a, "task_b": id_b, "jaccard": round(similarity, 4)})

    corpus_meta: list[dict[str, Any]] = []
    contamination_matches: list[dict[str, Any]] = []
    contamination_texts: list[tuple[str, str, str, str, set[str]]] = []
    for task in tasks:
        for field in ("prompt", "expected", "rubric", "reference", "ideal_answer", "scoring_criteria"):
            value = task.get(field)
            values = value if isinstance(value, list) else [value]
            for item_index, candidate_text in enumerate(values):
                if isinstance(candidate_text, str) and len(normalize_text(candidate_text)) >= 20:
                    part = field if len(values) == 1 else f"{field}_{item_index + 1}"
                    contamination_texts.append((task["task_id"], part, candidate_text, normalize_text(candidate_text), char_shingles(candidate_text)))
    for corpus_path in corpus_paths:
        records_scanned = 0
        for line_number, text in _corpus_records(corpus_path):
            records_scanned += 1
            normalized_record = normalize_text(text)
            if not normalized_record:
                continue
            record_hash = sha256_bytes(normalized_record.encode("utf-8"))
            record_shingles = char_shingles(text)
            for task_id, task_part, benchmark_text, normalized_benchmark_text, benchmark_shingles in contamination_texts:
                match_type = None
                similarity = None
                if normalized_benchmark_text == normalized_record or normalized_benchmark_text in normalized_record:
                    match_type = "exact_or_embedded_benchmark_text"
                    similarity = 1.0
                elif len(normalized_benchmark_text) >= 100 and len(normalized_record) >= 80:
                    score = shingle_containment(benchmark_shingles, record_shingles)
                    if score >= threshold:
                        match_type = "near_duplicate_benchmark_text"
                        similarity = round(score, 4)
                if match_type:
                    contamination_matches.append({
                        "task_id": task_id,
                        "task_part": task_part,
                        "corpus_file": corpus_path.name,
                        "record_number": line_number,
                        "record_sha256": record_hash,
                        "match_type": match_type,
                        "similarity": similarity,
                    })
        if records_scanned == 0:
            raise IntegrityError(f"Training corpus contains no text records: {corpus_path.name}")
        corpus_meta.append({
            "file": corpus_path.name,
            "sha256": sha256_file(corpus_path),
            "records_scanned": records_scanned,
            "bytes": corpus_path.stat().st_size,
        })

    source_policy = manifest.get("source_policy", {})
    metadata_fields = {
        "source_type": source_policy.get("source_type"),
        "rights_status": source_policy.get("rights_status"),
        "license": source_policy.get("license"),
        "attribution": source_policy.get("attribution"),
    }
    missing_rights_fields = [key for key, value in metadata_fields.items() if not isinstance(value, str) or not value.strip()]
    allowed_uses = set(source_policy.get("allowed_uses", [])) if isinstance(source_policy.get("allowed_uses"), list) else set()
    manifest_allowed = set(manifest.get("allowed_uses", [])) if isinstance(manifest.get("allowed_uses"), list) else set()
    model_training_allowed = bool({"model-training", "training"} & (allowed_uses | manifest_allowed))
    internal_license = str(metadata_fields.get("license", "")).upper() in {"NEXUS-INTERNAL-EVALUATION-ONLY", "INTERNAL-ONLY"}
    unverified_license = str(metadata_fields.get("license", "")).strip().casefold() in {"unknown", "not checked", "pending", "n/a", "none"}
    rights_notes: list[str] = []
    if missing_rights_fields:
        rights_notes.append("Missing source metadata: " + ", ".join(missing_rights_fields))
    if unverified_license:
        rights_notes.append("The declared license is unverified or unknown.")
    if model_training_allowed:
        rights_notes.append("The suite metadata permits training use; evaluation suites must be excluded from training corpora.")
    if internal_license and intended_use == "redistribution":
        rights_notes.append("The declared license is internal-only and does not authorize redistribution.")
    if "review before redistribution" in str(metadata_fields.get("rights_status", "")).casefold() and intended_use == "redistribution":
        rights_notes.append("Rights metadata explicitly requires review before redistribution.")

    exact_matches = [item for item in contamination_matches if item["match_type"] == "exact_or_embedded_benchmark_text"]
    near_matches = [item for item in contamination_matches if item["match_type"] == "near_duplicate_benchmark_text"]
    flags: list[str] = []
    if duplicate_tasks:
        flags.append("duplicate_prompts_inside_suite")
    if near_duplicate_tasks:
        flags.append("near_duplicate_prompts_inside_suite")
    if exact_matches:
        flags.append("exact_or_embedded_training_contamination_match")
    if near_matches:
        flags.append("near_duplicate_training_contamination_match")
    if missing_rights_fields or unverified_license or model_training_allowed or (internal_license and intended_use == "redistribution"):
        flags.append("rights_metadata_requires_review")
    status = "CLEAR_WITHIN_SCANNED_FILES"
    if exact_matches or model_training_allowed or duplicate_tasks:
        status = "BLOCKED_PENDING_REMEDIATION"
    elif near_matches or near_duplicate_tasks or missing_rights_fields or rights_notes:
        status = "REVIEW_REQUIRED"
    return {
        "schema": AUDIT_SCHEMA,
        "created_utc": datetime.now(timezone.utc).isoformat(),
        "status": status,
        "scope": "Only the supplied corpus files were scanned. A clear result is not proof of zero contamination or legal clearance.",
        "intended_use": intended_use,
        "suite": {
            "suite_id": manifest.get("suite_id"),
            "suite_version": manifest.get("version"),
            "manifest_sha256": hashes["manifest_sha256"],
            "tasks_sha256": hashes["tasks_sha256"],
            "tasks_count": len(tasks),
        },
        "rights_metadata": {
            "declared": metadata_fields,
            "missing_fields": missing_rights_fields,
            "model_training_allowed_by_declaration": model_training_allowed,
            "internal_only_license": internal_license,
            "notes": rights_notes,
            "legal_status_verified": False,
        },
        "contamination_scan": {
            "threshold": threshold,
            "near_duplicate_metric": "benchmark_character_shingle_containment",
            "corpora": corpus_meta,
            "exact_or_embedded_matches": exact_matches,
            "near_duplicate_matches": near_matches,
            "suite_duplicate_prompts": duplicate_tasks,
            "suite_near_duplicate_prompts": near_duplicate_tasks,
        },
        "flags": flags,
    }


def _validate_report(report_path: Path, report: dict[str, Any], manifest: dict[str, Any], tasks: list[dict[str, Any]], hashes: dict[str, str]) -> None:
    if report.get("schema") != REPORT_SCHEMA or report.get("status") != "complete":
        raise IntegrityError(f"{report_path.name} must be a complete Core 0.12 evaluation report")
    model = report.get("model")
    suite = report.get("suite")
    protocol = report.get("protocol")
    summary = report.get("summary")
    results = report.get("results")
    if not isinstance(model, dict) or not isinstance(model.get("model_id"), str) or not model.get("model_id"):
        raise IntegrityError(f"{report_path.name} has no valid model identity")
    if model.get("lineage") not in {"native_from_scratch", "external_provider"}:
        raise IntegrityError(f"{report_path.name} has an unsupported model lineage")
    if not isinstance(model.get("adapter"), str) or not model["adapter"] or not isinstance(model.get("provider"), str) or not model["provider"]:
        raise IntegrityError(f"{report_path.name} is missing adapter/provider metadata")
    checkpoint_hash = model.get("checkpoint_sha256")
    if checkpoint_hash is not None and (not isinstance(checkpoint_hash, str) or not re.fullmatch(r"[a-f0-9]{64}", checkpoint_hash)):
        raise IntegrityError(f"{report_path.name} has an invalid checkpoint hash")
    if not isinstance(suite, dict) or suite.get("suite_id") != manifest.get("suite_id"):
        raise IntegrityError(f"{report_path.name} suite ID does not match the supplied suite")
    if suite.get("manifest_sha256") != hashes["manifest_sha256"] or suite.get("tasks_sha256") != hashes["tasks_sha256"]:
        raise IntegrityError(f"{report_path.name} suite hashes do not match the supplied files")
    if not isinstance(protocol, dict):
        raise IntegrityError(f"{report_path.name} has no protocol metadata")
    repeats = protocol.get("repeats_per_task")
    if isinstance(repeats, bool) or not isinstance(repeats, int) or not 1 <= repeats <= 5:
        raise IntegrityError(f"{report_path.name} has an invalid repeat count")
    if not isinstance(summary, dict) or summary.get("tasks_completed") != len(tasks) or summary.get("tasks_requested") != len(tasks) or summary.get("generation_errors") != 0:
        raise IntegrityError(f"{report_path.name} summary is inconsistent with a complete run")
    if not isinstance(results, list) or len(results) != len(tasks):
        raise IntegrityError(f"{report_path.name} does not contain the complete task set")
    expected_ids = [task["task_id"] for task in tasks]
    actual_ids = [item.get("task_id") if isinstance(item, dict) else None for item in results]
    if actual_ids != expected_ids:
        raise IntegrityError(f"{report_path.name} task order/coverage does not match the suite")
    for task, result in zip(tasks, results):
        if result.get("task_type") != task.get("task_type"):
            raise IntegrityError(f"Task type mismatch for {task['task_id']} in {report_path.name}")
        samples = result.get("samples")
        if not isinstance(samples, list) or len(samples) != repeats:
            raise IntegrityError(f"Sample count does not match the repeat protocol for {task['task_id']} in {report_path.name}")
        sample_indexes = []
        for sample in samples:
            if not isinstance(sample, dict) or not isinstance(sample.get("response"), str) or not isinstance(sample.get("generation"), dict):
                raise IntegrityError(f"Malformed sample for {task['task_id']} in {report_path.name}")
            sample_index = sample.get("sample_index")
            if isinstance(sample_index, bool) or not isinstance(sample_index, int):
                raise IntegrityError(f"Invalid sample index for {task['task_id']} in {report_path.name}")
            sample_indexes.append(sample_index)
            response_hash = sample.get("response_sha256")
            actual_hash = sha256_bytes(sample["response"].encode("utf-8"))
            if response_hash != actual_hash:
                raise IntegrityError(f"Response hash mismatch for {task['task_id']} in {report_path.name}")
        if sorted(sample_indexes) != list(range(repeats)):
            raise IntegrityError(f"Sample indexes are incomplete for {task['task_id']} in {report_path.name}")


def _sample_block(result: dict[str, Any]) -> str:
    chunks = []
    for sample in sorted(result["samples"], key=lambda item: item.get("sample_index", 0)):
        response = sample.get("response", "")
        chunks.append(response if response.strip() else "[The model returned an empty response]")
    return "\n\n--- repeated sample ---\n\n".join(chunks)


def prepare_blind_review(report_a_path: Path, report_b_path: Path, manifest_path: Path, tasks_path: Path,
                         out_dir: Path, reviewers: int = 3) -> dict[str, Any]:
    if not 2 <= reviewers <= 10:
        raise IntegrityError("Reviewer count must be from 2 to 10")
    manifest, tasks, hashes = load_verified_suite(manifest_path, tasks_path)
    report_a = _read_json(report_a_path)
    report_b = _read_json(report_b_path)
    _validate_report(report_a_path, report_a, manifest, tasks, hashes)
    _validate_report(report_b_path, report_b, manifest, tasks, hashes)
    if report_a.get("model", {}).get("model_id") == report_b.get("model", {}).get("model_id") and sha256_file(report_a_path) == sha256_file(report_b_path):
        raise IntegrityError("The two inputs are byte-identical reports; select two distinct evaluations")
    protocol_a, protocol_b = report_a["protocol"], report_b["protocol"]
    protocol_keys = ("repeats_per_task", "temperature", "seed_base", "few_shot", "tools_enabled")
    if any(protocol_a.get(key) != protocol_b.get(key) for key in protocol_keys):
        raise IntegrityError("Reports use different evaluation protocols")
    manual_tasks = [task for task in tasks if task.get("task_type") == "manual_rubric"]
    if not manual_tasks:
        raise IntegrityError("Suite contains no human-rubric tasks")
    results_a = {item["task_id"]: item for item in report_a["results"]}
    results_b = {item["task_id"]: item for item in report_b["results"]}
    out_dir.mkdir(parents=True, exist_ok=True)
    study_id = secrets.token_hex(12)
    rng = secrets.SystemRandom()
    mapping: dict[str, dict[str, str]] = {}
    prepared_files: list[dict[str, str]] = []

    for task in manual_tasks:
        task_id = task["task_id"]
        # One orientation is shared by all reviewers for a task. The key is kept separate.
        a_left = bool(rng.getrandbits(1))
        mapping[task_id] = {"X_report": "A" if a_left else "B", "Y_report": "B" if a_left else "A"}

    for index in range(1, reviewers + 1):
        reviewer_id = f"reviewer_{index:02d}"
        packet_tasks = []
        score_rows = []
        for task in manual_tasks:
            task_id = task["task_id"]
            x_report = mapping[task_id]["X_report"]
            result_x = results_a[task_id] if x_report == "A" else results_b[task_id]
            result_y = results_b[task_id] if x_report == "A" else results_a[task_id]
            packet_tasks.append({
                "task_id": task_id,
                "domain": task.get("domain", "unknown"),
                "prompt": task["prompt"],
                "rubric": task["rubric"],
                "candidate_X": _sample_block(result_x),
                "candidate_Y": _sample_block(result_y),
            })
            score_rows.append({"task_id": task_id, "candidate_X_score": None, "candidate_Y_score": None, "comment": ""})
        packet = {
            "schema": PACKET_SCHEMA,
            "study_id": study_id,
            "reviewer_id": reviewer_id,
            "suite_id": manifest.get("suite_id"),
            "instruction": "Score each candidate independently from 1 (poor) to 5 (excellent) against the supplied rubric. Judge only the response quality. Candidate X/Y identities are intentionally hidden. Do not discuss scores with other reviewers before submitting.",
            "tasks": packet_tasks,
        }
        packet_hash = sha256_bytes(canonical_json_bytes(packet))
        packet["packet_sha256"] = packet_hash
        packet_name = f"{reviewer_id}_blind_packet.json"
        score_name = f"{reviewer_id}_scores_template.json"
        (out_dir / packet_name).write_text(json.dumps(packet, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        score_template = {
            "schema": SCORES_SCHEMA,
            "study_id": study_id,
            "reviewer_id": reviewer_id,
            "suite_id": manifest.get("suite_id"),
            "packet_sha256": packet_hash,
            "scores": score_rows,
        }
        (out_dir / score_name).write_text(json.dumps(score_template, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        prepared_files.append({"reviewer_id": reviewer_id, "packet": packet_name, "scores_template": score_name, "packet_sha256": packet_hash})

    key = {
        "schema": KEY_SCHEMA,
        "study_id": study_id,
        "suite_id": manifest.get("suite_id"),
        "manifest_sha256": hashes["manifest_sha256"],
        "tasks_sha256": hashes["tasks_sha256"],
        "report_a": {"model_id": report_a["model"]["model_id"], "provider": report_a["model"].get("provider"), "sha256": sha256_file(report_a_path)},
        "report_b": {"model_id": report_b["model"]["model_id"], "provider": report_b["model"].get("provider"), "sha256": sha256_file(report_b_path)},
        "candidate_mapping_by_task": mapping,
        "reviewers": prepared_files,
        "warning": "CONFIDENTIAL: do not distribute this key with reviewer packets or score templates.",
    }
    key_path = out_dir / "CONFIDENTIAL_blind_review_key.json"
    key_path.write_text(json.dumps(key, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return {"study_id": study_id, "reviewers": reviewers, "human_rubric_tasks": len(manual_tasks), "out_dir": str(out_dir), "key_file": key_path.name, "files": prepared_files}


def _weighted_cohen_kappa(scores_a: list[int], scores_b: list[int], categories: int = 5) -> tuple[float | None, float]:
    if len(scores_a) != len(scores_b) or not scores_a:
        return None, 0.0
    observed = 0.0
    observed_exact = 0
    n = len(scores_a)
    counts_a = Counter(scores_a)
    counts_b = Counter(scores_b)
    for a, b in zip(scores_a, scores_b):
        observed += 1.0 - ((a - b) ** 2 / ((categories - 1) ** 2))
        observed_exact += int(a == b)
    observed /= n
    expected = 0.0
    for a in range(1, categories + 1):
        for b in range(1, categories + 1):
            weight = 1.0 - ((a - b) ** 2 / ((categories - 1) ** 2))
            expected += weight * (counts_a[a] / n) * (counts_b[b] / n)
    if math.isclose(1.0 - expected, 0.0, abs_tol=1e-12):
        kappa = None
    else:
        kappa = (observed - expected) / (1.0 - expected)
    return kappa, observed_exact / n


def score_blind_reviews(key_path: Path, review_paths: list[Path], out_path: Path) -> dict[str, Any]:
    key = _read_json(key_path)
    if key.get("schema") != KEY_SCHEMA:
        raise IntegrityError("Invalid confidential blind-review key")
    if len(review_paths) < 2:
        raise IntegrityError("At least two independent reviewer files are required")
    if len(review_paths) > 10:
        raise IntegrityError("At most ten reviewer files are supported")
    expected = {item["reviewer_id"]: item for item in key.get("reviewers", [])}
    if not expected:
        raise IntegrityError("Blind-review key has no reviewer assignments")
    reviews_by_id: dict[str, dict[str, Any]] = {}
    task_ids = list(key.get("candidate_mapping_by_task", {}).keys())
    for review_path in review_paths:
        review = _read_json(review_path)
        if review.get("schema") != SCORES_SCHEMA or review.get("study_id") != key.get("study_id") or review.get("suite_id") != key.get("suite_id"):
            raise IntegrityError(f"Review file {review_path.name} does not belong to this study")
        reviewer_id = review.get("reviewer_id")
        if reviewer_id not in expected:
            raise IntegrityError(f"Unknown reviewer ID in {review_path.name}")
        if reviewer_id in reviews_by_id:
            raise IntegrityError(f"Duplicate reviewer submission: {reviewer_id}")
        if review.get("packet_sha256") != expected[reviewer_id].get("packet_sha256"):
            raise IntegrityError(f"Packet hash mismatch for {reviewer_id}; the reviewer packet may have been edited")
        rows = review.get("scores")
        if not isinstance(rows, list):
            raise IntegrityError(f"No scores array in {review_path.name}")
        by_task = {row.get("task_id"): row for row in rows if isinstance(row, dict)}
        if len(by_task) != len(task_ids) or set(by_task) != set(task_ids):
            raise IntegrityError(f"Incomplete or duplicated task scoring in {review_path.name}")
        for task_id, row in by_task.items():
            for field in ("candidate_X_score", "candidate_Y_score"):
                value = row.get(field)
                if isinstance(value, bool) or not isinstance(value, int) or not 1 <= value <= 5:
                    raise IntegrityError(f"{reviewer_id} must provide integer scores 1–5 for {task_id}")
            comment = row.get("comment", "")
            if not isinstance(comment, str) or len(comment) > 2000:
                raise IntegrityError(f"Invalid reviewer comment for {task_id}")
        reviews_by_id[reviewer_id] = {"rows": by_task, "source_file": review_path.name}

    reviewer_ids = sorted(reviews_by_id)
    aligned_a: dict[str, list[int]] = {task_id: [] for task_id in task_ids}
    aligned_b: dict[str, list[int]] = {task_id: [] for task_id in task_ids}
    x_ratings: dict[str, list[int]] = {task_id: [] for task_id in task_ids}
    y_ratings: dict[str, list[int]] = {task_id: [] for task_id in task_ids}
    reviewer_rows = []
    for reviewer_id in reviewer_ids:
        record = reviews_by_id[reviewer_id]
        reviewer_rows.append({"reviewer_id": reviewer_id, "score_file": record["source_file"]})
        for task_id in task_ids:
            row = record["rows"][task_id]
            x_score, y_score = row["candidate_X_score"], row["candidate_Y_score"]
            x_ratings[task_id].append(x_score)
            y_ratings[task_id].append(y_score)
            mapping = key["candidate_mapping_by_task"][task_id]
            if mapping["X_report"] == "A":
                aligned_a[task_id].append(x_score)
                aligned_b[task_id].append(y_score)
            else:
                aligned_a[task_id].append(y_score)
                aligned_b[task_id].append(x_score)

    a_values = [score for task_id in task_ids for score in aligned_a[task_id]]
    b_values = [score for task_id in task_ids for score in aligned_b[task_id]]
    mean_a = sum(a_values) / len(a_values)
    mean_b = sum(b_values) / len(b_values)
    per_task = []
    task_wins_a = task_wins_b = task_ties = 0
    for task_id in task_ids:
        mean_task_a = sum(aligned_a[task_id]) / len(aligned_a[task_id])
        mean_task_b = sum(aligned_b[task_id]) / len(aligned_b[task_id])
        if math.isclose(mean_task_a, mean_task_b, abs_tol=1e-12):
            task_ties += 1
            winner = "tie"
        elif mean_task_a > mean_task_b:
            task_wins_a += 1
            winner = "report_a"
        else:
            task_wins_b += 1
            winner = "report_b"
        per_task.append({
            "task_id": task_id,
            "report_a_mean_score": round(mean_task_a, 4),
            "report_b_mean_score": round(mean_task_b, 4),
            "mean_difference_a_minus_b": round(mean_task_a - mean_task_b, 4),
            "task_preference": winner,
        })

    pairwise = []
    all_units_by_reviewer: dict[str, list[int]] = {}
    for reviewer_id in reviewer_ids:
        unit_scores: list[int] = []
        record = reviews_by_id[reviewer_id]
        for task_id in task_ids:
            unit_scores.extend([record["rows"][task_id]["candidate_X_score"], record["rows"][task_id]["candidate_Y_score"]])
        all_units_by_reviewer[reviewer_id] = unit_scores
    for left_id, right_id in combinations(reviewer_ids, 2):
        kappa, exact = _weighted_cohen_kappa(all_units_by_reviewer[left_id], all_units_by_reviewer[right_id])
        pairwise.append({
            "reviewer_a": left_id,
            "reviewer_b": right_id,
            "quadratic_weighted_cohen_kappa": None if kappa is None else round(kappa, 4),
            "exact_agreement": round(exact, 4),
            "interpretation": "undefined_due_to_no_marginal_variation" if kappa is None else "descriptive_only",
        })
    valid_kappas = [item["quadratic_weighted_cohen_kappa"] for item in pairwise if item["quadratic_weighted_cohen_kappa"] is not None]
    exact_agreements = [item["exact_agreement"] for item in pairwise]
    result = {
        "schema": RESULT_SCHEMA,
        "study_id": key.get("study_id"),
        "suite_id": key.get("suite_id"),
        "report_a": key.get("report_a"),
        "report_b": key.get("report_b"),
        "reviewers": reviewer_rows,
        "human_rubric_tasks": len(task_ids),
        "ratings_per_report": len(a_values),
        "aggregate": {
            "report_a_mean_rating_1_to_5": round(mean_a, 4),
            "report_b_mean_rating_1_to_5": round(mean_b, 4),
            "mean_difference_a_minus_b": round(mean_a - mean_b, 4),
            "tasks_preferred_report_a": task_wins_a,
            "tasks_preferred_report_b": task_wins_b,
            "tasks_tied": task_ties,
        },
        "inter_rater_reliability": {
            "method": "pairwise quadratic-weighted Cohen's kappa across task-by-candidate ratings",
            "pairwise": pairwise,
            "mean_pairwise_kappa": round(sum(valid_kappas) / len(valid_kappas), 4) if valid_kappas else None,
            "mean_pairwise_exact_agreement": round(sum(exact_agreements) / len(exact_agreements), 4) if exact_agreements else None,
            "items_rated_per_reviewer": len(task_ids) * 2,
            "warning": "Small internal rubric set. Agreement estimates are descriptive and must not be generalized beyond these tasks and reviewers.",
        },
        "per_task": per_task,
        "limitations": [
            "Only human-rubric tasks from the selected Core 0.12 suite were reviewed.",
            "Reviewer blinding hides report identities in packet metadata, but response text can still reveal identity or style.",
            "Rubric ratings are subjective and are not objective capability scores.",
            "This report does not establish statistical superiority or general intelligence.",
        ],
    }
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return result
