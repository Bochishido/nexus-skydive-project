"""Conservative dataset readiness checks for NEXUS.

This module never claims legal clearance, never silently edits source text, and
never deletes input records. It writes accepted split files plus a quarantine
ledger and a report containing hashes and record identifiers, not raw text.
"""
from __future__ import annotations

import hashlib
import json
import math
import random
import re
import statistics
import unicodedata
from collections import Counter, defaultdict
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Iterable
from urllib.parse import urlparse

SCHEMA = "nexus-dataset-readiness-manifest-v014"
SOURCE_SCHEMA = "nexus-source-registry-v014"
REPORT_SCHEMA = "nexus-dataset-readiness-report-v014"
ALLOWED_SOURCE_TYPES = {"original", "public-domain", "licensed", "synthetic"}
ALLOWED_RIGHTS = {"owned", "public-domain", "licensed", "synthetic"}
ALLOWED_USES = {"model-training", "evaluation-only", "redistribution", "research-only", "pipeline-smoke-test"}
DATASET_ID_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{1,95}$")
EMAIL_RE = re.compile(r"(?i)(?<![\w.+-])[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}(?![\w.-])")
PHONE_RE = re.compile(r"(?<!\w)(?:\+?\d[\d ().-]{7,}\d)(?!\w)")
SECRET_PATTERNS = [
    re.compile(r"(?i)\b(api[_-]?key|secret|access[_-]?token|password)\s*[:=]\s*['\"]?[A-Za-z0-9_./+=-]{12,}"),
    re.compile(r"\bsk-[A-Za-z0-9_-]{16,}\b"),
    re.compile(r"(?i)\bBearer\s+[A-Za-z0-9._~+/=-]{20,}"),
]
CONTROL_RE = re.compile(r"[\x00-\x08\x0B\x0C\x0E-\x1F\x7F]")


class DatasetReadinessError(ValueError):
    """Raised when a configuration or input contract is invalid."""


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def _write_json_atomic(path: Path, payload: Any) -> None:
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(json.dumps(payload, ensure_ascii=False, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    tmp.replace(path)


def _write_jsonl_atomic(path: Path, records: Iterable[dict[str, Any]]) -> None:
    tmp = path.with_suffix(path.suffix + ".tmp")
    with tmp.open("w", encoding="utf-8", newline="\n") as stream:
        for record in records:
            stream.write(json.dumps(record, ensure_ascii=False, sort_keys=True) + "\n")
    tmp.replace(path)


def normalize_for_dedup(text: str) -> str:
    """Unicode-normalize, casefold and collapse whitespace for exact matching."""
    return " ".join(unicodedata.normalize("NFKC", text).casefold().split())


def _valid_http_url(value: Any, field: str) -> None:
    if value in (None, ""):
        return
    if not isinstance(value, str) or len(value) > 2048:
        raise DatasetReadinessError(f"{field} must be an HTTP(S) URL no longer than 2048 characters")
    parsed = urlparse(value)
    if parsed.scheme not in {"http", "https"} or not parsed.hostname or parsed.username or parsed.password:
        raise DatasetReadinessError(f"{field} must be an HTTP(S) URL without embedded credentials")


def load_source_registry(path: str | Path) -> tuple[dict[str, dict[str, Any]], str]:
    source_path = Path(path)
    if not source_path.is_file():
        raise FileNotFoundError(f"Source registry not found: {source_path}")
    raw = source_path.read_bytes()
    try:
        document = json.loads(raw.decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise DatasetReadinessError(f"Source registry is not valid UTF-8 JSON: {exc}") from exc
    if not isinstance(document, dict) or document.get("schema") != SOURCE_SCHEMA:
        raise DatasetReadinessError(f"Source registry schema must be {SOURCE_SCHEMA!r}")
    sources = document.get("sources")
    if not isinstance(sources, list) or not sources:
        raise DatasetReadinessError("Source registry must contain a non-empty 'sources' array")
    registry: dict[str, dict[str, Any]] = {}
    required_strings = ("source_id", "title", "source_type", "rights_status", "license", "attribution")
    for index, source in enumerate(sources):
        if not isinstance(source, dict):
            raise DatasetReadinessError(f"sources[{index}] must be an object")
        for key in required_strings:
            value = source.get(key)
            if not isinstance(value, str) or not value.strip():
                raise DatasetReadinessError(f"sources[{index}].{key} must be a non-empty string")
        source_id = source["source_id"].strip()
        if len(source_id) > 128 or not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._:-]{0,127}", source_id) or source_id in registry:
            raise DatasetReadinessError(f"sources[{index}].source_id is invalid, too long or duplicated")
        if len(source["title"]) > 256 or len(source["license"]) > 512 or len(source["attribution"]) > 2000:
            raise DatasetReadinessError(f"sources[{index}] title, license or attribution exceeds its length limit")
        for field in ("title", "license", "attribution"):
            normalized_value = source[field].strip().casefold()
            if normalized_value.startswith(("replace with", "replace-", "your actual", "todo:", "tbd")):
                raise DatasetReadinessError(f"sources[{index}].{field} still contains a template placeholder")
        if source["source_type"] not in ALLOWED_SOURCE_TYPES:
            raise DatasetReadinessError(f"sources[{index}].source_type is unsupported")
        if source["rights_status"] not in ALLOWED_RIGHTS:
            raise DatasetReadinessError(f"sources[{index}].rights_status is unsupported")
        expected_rights = {"original": {"owned", "licensed"}, "public-domain": {"public-domain"}, "licensed": {"licensed"}, "synthetic": {"synthetic"}}
        if source["rights_status"] not in expected_rights[source["source_type"]]:
            raise DatasetReadinessError(f"sources[{index}] source_type and rights_status are incompatible")
        uses = source.get("allowed_uses")
        if not isinstance(uses, list) or not uses or any(not isinstance(x, str) or x not in ALLOWED_USES for x in uses):
            raise DatasetReadinessError(f"sources[{index}].allowed_uses must be a non-empty list of supported uses")
        if len(set(uses)) != len(uses):
            raise DatasetReadinessError(f"sources[{index}].allowed_uses must not contain duplicates")
        _valid_http_url(source.get("source_uri", ""), f"sources[{index}].source_uri")
        _valid_http_url(source.get("terms_url", ""), f"sources[{index}].terms_url")
        registry[source_id] = dict(source)
    return registry, sha256_bytes(raw)


def _script_bucket(char: str) -> str:
    if char.isspace() or not char.isalpha():
        return "other"
    try:
        name = unicodedata.name(char)
    except ValueError:
        return "unknown"
    for label, markers in (
        ("latin", ("LATIN",)), ("burmese", ("MYANMAR",)),
        ("cyrillic", ("CYRILLIC",)), ("arabic", ("ARABIC",)),
        ("devanagari", ("DEVANAGARI",)), ("han", ("CJK", "IDEOGRAPH")),
        ("hangul", ("HANGUL",)), ("hiragana-katakana", ("HIRAGANA", "KATAKANA")),
        ("greek", ("GREEK",)),
    ):
        if any(marker in name for marker in markers):
            return label
    return "other-letter"


def _quality_flags(text: str, *, min_characters: int) -> list[str]:
    flags: list[str] = []
    stripped = text.strip()
    if len(stripped) < min_characters:
        flags.append("SHORT_TEXT_REVIEW")
    if "\ufffd" in text:
        flags.append("UNICODE_REPLACEMENT_CHARACTER")
    if CONTROL_RE.search(text):
        flags.append("CONTROL_CHARACTERS_PRESENT")
    if len(stripped) >= 80 and len(set(stripped)) <= 4:
        flags.append("LOW_CHARACTER_DIVERSITY")
    if len(stripped) >= 200 and max(Counter(stripped).values(), default=0) / len(stripped) > 0.45:
        flags.append("HIGH_SINGLE_CHARACTER_REPETITION")
    if EMAIL_RE.search(text):
        flags.append("POSSIBLE_EMAIL_ADDRESS")
    if PHONE_RE.search(text):
        flags.append("POSSIBLE_PHONE_NUMBER")
    if any(pattern.search(text) for pattern in SECRET_PATTERNS):
        flags.append("POSSIBLE_CREDENTIAL_OR_SECRET")
    return flags


def _char_shingles(text: str, size: int) -> set[str]:
    if len(text) < size:
        return set()
    return {text[i:i + size] for i in range(len(text) - size + 1)}


def find_near_duplicates(
    records: list[dict[str, Any]], *, shingle_size: int = 7,
    containment_threshold: float = 0.82, max_records: int = 5000,
    max_candidate_pairs: int = 250_000,
    max_total_characters: int = 2_000_000,
) -> dict[str, Any]:
    """Find likely embedded/near duplicate pairs using shorter-side shingle containment.

    The scan has explicit bounds. A truncated scan is never reported as clear.
    """
    if not isinstance(shingle_size, int) or isinstance(shingle_size, bool) or shingle_size < 3:
        raise DatasetReadinessError("shingle_size must be an integer of at least 3")
    if not isinstance(containment_threshold, (int, float)) or isinstance(containment_threshold, bool) or not 0.5 <= containment_threshold <= 1.0:
        raise DatasetReadinessError("containment_threshold must be in [0.5, 1.0]")
    for name, value in (("max_records", max_records), ("max_candidate_pairs", max_candidate_pairs), ("max_total_characters", max_total_characters)):
        if not isinstance(value, int) or isinstance(value, bool) or value < 1:
            raise DatasetReadinessError(f"{name} must be a positive integer")
    if len(records) > max_records:
        return {"status": "SKIPPED_RECORD_LIMIT", "pairs": [], "candidate_pairs": 0,
                "scanned_records": 0, "message": f"Near-duplicate scan is capped at {max_records} records."}
    total_characters = sum(len(str(r["text"])) for r in records)
    if total_characters > max_total_characters:
        return {"status": "SKIPPED_CHARACTER_BUDGET", "pairs": [], "candidate_pairs": 0,
                "scanned_records": 0, "message": f"Near-duplicate scan character budget is {max_total_characters:,}."}
    texts = [normalize_for_dedup(str(r["text"])) for r in records]
    shingles = [_char_shingles(t, shingle_size) for t in texts]
    postings: dict[str, list[int]] = defaultdict(list)
    for idx, grams in enumerate(shingles):
        for gram in grams:
            postings[gram].append(idx)
    pair_counts: Counter[tuple[int, int]] = Counter()
    truncated = False
    for idx, grams in enumerate(shingles):
        candidates: set[int] = set()
        for gram in grams:
            for other in postings[gram]:
                if other > idx:
                    candidates.add(other)
            if len(pair_counts) + len(candidates) > max_candidate_pairs:
                truncated = True
                break
        if truncated:
            break
        for other in candidates:
            pair_counts[(idx, other)] = sum(1 for gram in grams if gram in shingles[other])
            if len(pair_counts) >= max_candidate_pairs:
                truncated = True
                break
        if truncated:
            break
    pairs = []
    for (left, right), shared in pair_counts.items():
        smaller = min(len(shingles[left]), len(shingles[right]))
        if smaller < 30:
            continue
        containment = shared / smaller
        if containment >= containment_threshold:
            pairs.append({
                "left_id": records[left]["id"], "right_id": records[right]["id"],
                "shingle_containment": round(containment, 6),
                "shorter_text_characters": min(len(texts[left]), len(texts[right])),
                "longer_text_characters": max(len(texts[left]), len(texts[right])),
            })
    pairs.sort(key=lambda item: (-item["shingle_containment"], item["left_id"], item["right_id"]))
    status = "TRUNCATED_CANDIDATE_LIMIT" if truncated else "COMPLETED"
    return {"status": status, "pairs": pairs, "candidate_pairs": len(pair_counts),
            "scanned_records": len(records), "message": "Candidate scan reached its configured safety bound; inspect the report." if truncated else ""}


def _split_groups(records: list[dict[str, Any]], ratios: tuple[float, float, float], seed: int) -> tuple[dict[str, list[dict[str, Any]]], dict[str, Any]]:
    names = ("train", "validation", "test")
    groups: dict[str, list[dict[str, Any]]] = defaultdict(list)
    for record in records:
        groups[record["group_id"]].append(record)
    if len(groups) < 3:
        return {name: [] for name in names}, {"group_count": len(groups), "warning": "At least three independent groups are required for non-empty train/validation/test splits."}
    items = list(groups.items())
    random.Random(seed).shuffle(items)
    items.sort(key=lambda pair: len(pair[1]), reverse=True)
    total_records = len(records)
    targets = {name: ratios[i] * total_records for i, name in enumerate(names)}
    assigned: dict[str, list[dict[str, Any]]] = {name: [] for name in names}
    assigned_counts = {name: 0 for name in names}
    # Guarantee at least one whole group per split before greedy balancing.
    for index, (group_id, docs) in enumerate(items[:3]):
        name = names[index]
        assigned[name].extend(docs)
        assigned_counts[name] += len(docs)
    for group_id, docs in items[3:]:
        # Choose the split with the largest remaining proportional deficit.
        name = max(names, key=lambda candidate: (targets[candidate] - assigned_counts[candidate], -names.index(candidate)))
        assigned[name].extend(docs)
        assigned_counts[name] += len(docs)
    for name in names:
        assigned[name].sort(key=lambda row: row["id"])
    group_map = {name: sorted({row["group_id"] for row in assigned[name]}) for name in names}
    overlap = (set(group_map["train"]) & set(group_map["validation"]) |
               set(group_map["train"]) & set(group_map["test"])
               | set(group_map["validation"]) & set(group_map["test"]))
    if overlap:
        raise AssertionError("Internal group leakage detected during split")
    counts = {name: len(assigned[name]) for name in names}
    fractions = {name: counts[name] / total_records for name in names}
    return assigned, {"group_count": len(groups), "record_counts": counts,
                      "actual_fractions": fractions, "group_ids": group_map,
                      "group_overlap": sorted(overlap), "seed": seed}


def _percentile(values: list[int], percentile: float) -> int:
    if not values:
        return 0
    ordered = sorted(values)
    position = (len(ordered) - 1) * percentile
    lower = math.floor(position)
    upper = math.ceil(position)
    if lower == upper:
        return ordered[lower]
    return round(ordered[lower] * (upper - position) + ordered[upper] * (position - lower))


def prepare_dataset(
    input_jsonl: str | Path,
    source_registry_path: str | Path,
    output_dir: str | Path,
    *, dataset_id: str, title: str, seed: int = 42,
    train_ratio: float = 0.8, validation_ratio: float = 0.1, test_ratio: float = 0.1,
    min_characters: int = 40, near_duplicate_threshold: float = 0.82,
    near_duplicate_max_records: int = 5000,
    near_duplicate_max_characters: int = 2_000_000,
) -> dict[str, Any]:
    """Validate, deduplicate, flag, split and report a UTF-8 JSONL corpus."""
    if not isinstance(dataset_id, str) or not DATASET_ID_RE.fullmatch(dataset_id):
        raise DatasetReadinessError("dataset_id must be 2–96 characters using letters, digits, dots, underscores or hyphens")
    if not isinstance(title, str) or not title.strip() or len(title) > 256:
        raise DatasetReadinessError("title must be a non-empty string of at most 256 characters")
    if not isinstance(seed, int) or isinstance(seed, bool) or not 0 <= seed <= 2**32 - 1:
        raise DatasetReadinessError("seed must be an integer from 0 through 4294967295")
    ratios = (train_ratio, validation_ratio, test_ratio)
    if any(not isinstance(x, (int, float)) or isinstance(x, bool) or not math.isfinite(x) or x <= 0 for x in ratios):
        raise DatasetReadinessError("all split ratios must be finite positive numbers")
    if not math.isclose(sum(ratios), 1.0, rel_tol=0, abs_tol=1e-8):
        raise DatasetReadinessError("train, validation and test ratios must sum to 1.0")
    if not isinstance(min_characters, int) or not 1 <= min_characters <= 100_000:
        raise DatasetReadinessError("min_characters must be an integer from 1 through 100000")
    if not isinstance(near_duplicate_threshold, (int, float)) or isinstance(near_duplicate_threshold, bool) or not 0.5 <= near_duplicate_threshold <= 1:
        raise DatasetReadinessError("near_duplicate_threshold must be in [0.5, 1.0]")
    if not isinstance(near_duplicate_max_records, int) or isinstance(near_duplicate_max_records, bool) or near_duplicate_max_records < 1:
        raise DatasetReadinessError("near_duplicate_max_records must be a positive integer")
    if not isinstance(near_duplicate_max_characters, int) or isinstance(near_duplicate_max_characters, bool) or near_duplicate_max_characters < 1:
        raise DatasetReadinessError("near_duplicate_max_characters must be a positive integer")

    input_path = Path(input_jsonl)
    if not input_path.is_file():
        raise FileNotFoundError(f"Input JSONL not found: {input_path}")
    output_path = Path(output_dir)
    if output_path.exists():
        raise FileExistsError(f"Output path already exists; choose a new path to avoid overwriting: {output_path}")
    registry, source_registry_hash = load_source_registry(source_registry_path)
    input_hash = sha256_file(input_path)
    input_bytes = input_path.stat().st_size

    accepted: list[dict[str, Any]] = []
    quarantine: list[dict[str, Any]] = []
    warnings: Counter[str] = Counter()
    seen_ids: dict[str, int] = {}
    seen_texts: dict[str, str] = {}
    source_fallback = next(iter(registry)) if len(registry) == 1 else None
    lines_seen = 0
    try:
        with input_path.open("r", encoding="utf-8", errors="strict") as corpus_stream:
            for line_number, raw_line in enumerate(corpus_stream, start=1):
                raw_line = raw_line.rstrip("\r\n")
                if not raw_line.strip():
                    continue
                lines_seen += 1
                try:
                    row = json.loads(raw_line)
                except json.JSONDecodeError as exc:
                    quarantine.append({"line_number": line_number, "reason": "INVALID_JSON", "detail": f"column {exc.colno}", "line_sha256": sha256_bytes(raw_line.encode("utf-8"))})
                    continue
                if not isinstance(row, dict):
                    quarantine.append({"line_number": line_number, "reason": "RECORD_NOT_OBJECT", "line_sha256": sha256_bytes(raw_line.encode("utf-8"))})
                    continue
                record_id = row.get("id")
                text_value = row.get("text")
                if not isinstance(record_id, str) or not record_id.strip() or len(record_id) > 160:
                    quarantine.append({"line_number": line_number, "reason": "INVALID_OR_MISSING_ID", "text_sha256": sha256_bytes(str(text_value or "").encode("utf-8"))})
                    continue
                record_id = record_id.strip()
                if record_id in seen_ids:
                    quarantine.append({"line_number": line_number, "id": record_id, "reason": "DUPLICATE_RECORD_ID", "first_line_number": seen_ids[record_id]})
                    continue
                if not isinstance(text_value, str) or not text_value.strip():
                    quarantine.append({"line_number": line_number, "id": record_id, "reason": "EMPTY_OR_MISSING_TEXT"})
                    continue
                if len(text_value) > 2_000_000:
                    quarantine.append({"line_number": line_number, "id": record_id, "reason": "TEXT_EXCEEDS_2M_CHAR_SAFETY_LIMIT", "text_sha256": sha256_bytes(text_value.encode("utf-8"))})
                    continue
                source_id = row.get("source_id")
                if source_id is None and source_fallback:
                    source_id = source_fallback
                    warnings["MISSING_SOURCE_ID_SINGLE_SOURCE_FALLBACK"] += 1
                if not isinstance(source_id, str) or source_id not in registry:
                    quarantine.append({"line_number": line_number, "id": record_id, "reason": "UNKNOWN_OR_MISSING_SOURCE_ID"})
                    continue
                source = registry[source_id]
                if "model-training" not in source["allowed_uses"] or "pipeline-smoke-test" in source["allowed_uses"]:
                    quarantine.append({"line_number": line_number, "id": record_id, "reason": "SOURCE_NOT_DECLARED_FOR_MODEL_TRAINING", "source_id": source_id})
                    continue
                group_id = row.get("group_id")
                if group_id is None or group_id == "":
                    group_id = f"__record__:{record_id}"
                    warnings["MISSING_GROUP_ID_RECORD_LEVEL_FALLBACK"] += 1
                if not isinstance(group_id, str) or not group_id.strip() or len(group_id) > 256:
                    quarantine.append({"line_number": line_number, "id": record_id, "reason": "INVALID_GROUP_ID"})
                    continue
                normalized = normalize_for_dedup(text_value)
                if not normalized:
                    quarantine.append({"line_number": line_number, "id": record_id, "reason": "EMPTY_AFTER_NORMALIZATION"})
                    continue
                normalized_hash = sha256_bytes(normalized.encode("utf-8"))
                prior_id = seen_texts.get(normalized_hash)
                if prior_id:
                    quarantine.append({"line_number": line_number, "id": record_id, "reason": "EXACT_NORMALIZED_DUPLICATE", "duplicate_of": prior_id, "normalized_text_sha256": normalized_hash})
                    continue
                seen_texts[normalized_hash] = record_id
                seen_ids[record_id] = line_number
                flags = _quality_flags(text_value, min_characters=min_characters)
                language_hints = Counter(_script_bucket(char) for char in text_value if char.isalpha())
                accepted.append({
                    "id": record_id, "group_id": group_id.strip(), "source_id": source_id,
                    "text": text_value, "quality_flags": flags,
                    "text_characters": len(text_value), "text_utf8_bytes": len(text_value.encode("utf-8")),
                    "_language_hints": dict(language_hints), "_line_number": line_number,
                    "_normalized_text_sha256": normalized_hash,
                })
    except UnicodeDecodeError as exc:
        raise DatasetReadinessError(f"Input corpus must be valid UTF-8; decoding failed near byte {exc.start}") from exc


    near = find_near_duplicates(accepted, containment_threshold=near_duplicate_threshold,
                                 max_records=near_duplicate_max_records,
                                 max_total_characters=near_duplicate_max_characters)
    split_records, split_stats = _split_groups(accepted, ratios, seed) if accepted else ({"train": [], "validation": [], "test": []}, {"group_count": 0, "warning": "No accepted records."})
    blockers: list[str] = []
    review_items: list[str] = []
    if lines_seen == 0:
        blockers.append("EMPTY_INPUT_JSONL")
    if not accepted:
        blockers.append("NO_ACCEPTED_TRAINING_RECORDS")
    if split_stats.get("group_count", 0) < 3:
        blockers.append("INSUFFICIENT_GROUPS_FOR_THREE_WAY_SPLIT")
    if any(q.get("reason") in {"UNKNOWN_OR_MISSING_SOURCE_ID", "SOURCE_NOT_DECLARED_FOR_MODEL_TRAINING", "INVALID_OR_MISSING_ID", "EMPTY_OR_MISSING_TEXT"} for q in quarantine):
        review_items.append("SOURCE_OR_RECORD_METADATA_REQUIRES_REVIEW")
    if warnings["MISSING_GROUP_ID_RECORD_LEVEL_FALLBACK"]:
        review_items.append("MISSING_GROUP_IDS_MAY_ALLOW_DOCUMENT_LEAKAGE")
    if warnings["MISSING_SOURCE_ID_SINGLE_SOURCE_FALLBACK"]:
        review_items.append("SOURCE_ID_ASSIGNED_FROM_SINGLE_SOURCE_REGISTRY_ENTRY")
    if any(r["quality_flags"] for r in accepted):
        review_items.append("QUALITY_OR_POSSIBLE_SENSITIVE_DATA_FLAGS_PRESENT")
    if near["pairs"]:
        review_items.append("NEAR_DUPLICATE_CANDIDATES_REQUIRE_REVIEW")
    if near["status"] != "COMPLETED":
        review_items.append("NEAR_DUPLICATE_SCAN_NOT_COMPLETE")
    if any("evaluation-only" in src["allowed_uses"] and "model-training" not in src["allowed_uses"] for src in registry.values()):
        # This is recorded as non-training metadata; records from such sources were quarantined above.
        review_items.append("REGISTRY_CONTAINS_EVALUATION_ONLY_SOURCES")

    status = "BLOCKED" if blockers else ("REVIEW_REQUIRED" if review_items or quarantine else "READY_FOR_HUMAN_REVIEW")
    output_path.mkdir(parents=True, exist_ok=False)
    # Keep private text out of reports/quarantine. Accepted split files contain the actual text as intended training data.
    clean_splits: dict[str, list[dict[str, Any]]] = {}
    for split_name, split_rows in split_records.items():
        clean_splits[split_name] = [{"id": r["id"], "group_id": r["group_id"], "source_id": r["source_id"], "text": r["text"]} for r in split_rows]
        _write_jsonl_atomic(output_path / f"{split_name}.jsonl", clean_splits[split_name])
    _write_jsonl_atomic(output_path / "quarantine.jsonl", quarantine)
    record_flags = [{"id": r["id"], "source_id": r["source_id"], "group_id": r["group_id"], "flags": r["quality_flags"], "text_sha256": r["_normalized_text_sha256"], "line_number": r["_line_number"]} for r in accepted if r["quality_flags"]]
    _write_jsonl_atomic(output_path / "review_flags.jsonl", record_flags)

    char_lengths = [r["text_characters"] for r in accepted]
    byte_lengths = [r["text_utf8_bytes"] for r in accepted]
    script_counts: Counter[str] = Counter()
    for row in accepted:
        script_counts.update(row["_language_hints"])
    near_ids = {pair[key] for pair in near["pairs"] for key in ("left_id", "right_id")}
    split_file_data = {}
    for split_name in ("train", "validation", "test"):
        path = output_path / f"{split_name}.jsonl"
        split_file_data[split_name] = {"file": path.name, "sha256": sha256_file(path), "records": len(clean_splits[split_name]), "bytes": path.stat().st_size}
    source_summary = []
    for source_id in sorted(registry):
        src = registry[source_id]
        source_summary.append({"source_id": source_id, "title": src["title"], "source_type": src["source_type"], "rights_status": src["rights_status"], "license": src["license"], "attribution": src["attribution"], "allowed_uses": sorted(src["allowed_uses"]), "source_uri": src.get("source_uri", ""), "terms_url": src.get("terms_url", ""), "legal_status_verified": False})
    report = {
        "schema": REPORT_SCHEMA, "status": status,
        "created_utc": datetime.now(timezone.utc).isoformat(),
        "dataset_id": dataset_id, "title": title,
        "input": {"filename": input_path.name, "sha256": input_hash, "bytes": input_bytes, "nonblank_lines": lines_seen},
        "source_registry_sha256": source_registry_hash,
        "rights_boundary": {"legal_status_verified": False, "meaning": "Source rights and allowed uses are user declarations. This software does not verify ownership, copyright, contracts or legal permission."},
        "counts": {"accepted_unique_records": len(accepted), "quarantined_records": len(quarantine), "records_with_review_flags": len(record_flags), "near_duplicate_candidate_records": len(near_ids), "sources": len(registry), "unique_groups": split_stats.get("group_count", 0)},
        "quarantine_reason_counts": dict(sorted(Counter(q["reason"] for q in quarantine).items())),
        "warning_counts": dict(sorted(warnings.items())),
        "quality_flag_counts": dict(sorted(Counter(flag for r in accepted for flag in r["quality_flags"]).items())),
        "language_script_character_counts": dict(sorted(script_counts.items())),
        "text_statistics": {"characters_total": sum(char_lengths), "utf8_bytes_total": sum(byte_lengths), "characters_min": min(char_lengths, default=0), "characters_median": statistics.median(char_lengths) if char_lengths else 0, "characters_p95": _percentile(char_lengths, 0.95), "characters_max": max(char_lengths, default=0), "vocabulary_unique_characters": len(set("".join(r["text"] for r in accepted)))},
        "splits": {"seed": seed, "requested_ratios": {"train": train_ratio, "validation": validation_ratio, "test": test_ratio}, "stats": split_stats, "files": split_file_data, "group_leakage_detected": bool(split_stats.get("group_overlap"))},
        "near_duplicate_scan": {key: value for key, value in near.items() if key != "pairs"} | {"pair_count": len(near["pairs"]), "pairs": near["pairs"][:500]},
        "review_items": sorted(set(review_items)), "blockers": sorted(set(blockers)),
        "source_registry": source_summary,
        "output_files": {"train.jsonl": split_file_data["train"]["sha256"], "validation.jsonl": split_file_data["validation"]["sha256"], "test.jsonl": split_file_data["test"]["sha256"], "quarantine.jsonl": sha256_file(output_path / "quarantine.jsonl"), "review_flags.jsonl": sha256_file(output_path / "review_flags.jsonl")},
        "interpretation": "READY_FOR_HUMAN_REVIEW means technical checks passed, not legal clearance or model-training approval. REVIEW_REQUIRED means inspect flags/quarantine/near-duplicate candidates. BLOCKED means the output must not proceed to training until blockers are resolved.",
    }
    manifest = {
        "schema": SCHEMA, "dataset_id": dataset_id, "title": title,
        "created_utc": report["created_utc"], "source_registry_sha256": source_registry_hash,
        "input_sha256": input_hash, "seed": seed,
        "splits": split_file_data,
        "counts": report["counts"], "status": status,
        "legal_status_verified": False,
        "training_use_is_declaration_only": True,
    }
    dataset_card = {
        "schema": "nexus-dataset-card-v014", "dataset_id": dataset_id, "title": title,
        "intended_use": "Candidate training corpus after human review; not approved by this tool.",
        "source_registry": source_summary, "data_processing": [
            "UTF-8 JSONL parsing", "Unicode NFKC + casefold + whitespace normalization for exact duplicate checks only",
            "Exact normalized duplicates and invalid records are logged in quarantine; source data is not modified.",
            "Near-duplicate candidate detection uses character-shingle containment and requires human review.",
            "Train/validation/test splitting is group-aware and deterministic for a fixed input and seed.",
            "Possible email, phone and credential patterns are heuristic flags, not complete PII detection.",
        ],
        "limitations": ["Rights declarations are not independently verified.", "Possible sensitive-data detection is heuristic and incomplete.", "Near-duplicate scans have configured record/candidate caps.", "Group leakage protection depends on correct group_id values supplied by the dataset owner."],
        "legal_status_verified": False,
    }
    _write_json_atomic(output_path / "dataset_readiness_report.json", report)
    _write_json_atomic(output_path / "dataset.manifest.json", manifest)
    _write_json_atomic(output_path / "dataset_card.json", dataset_card)
    return {"status": status, "output_dir": str(output_path), "report": report, "manifest": manifest}
