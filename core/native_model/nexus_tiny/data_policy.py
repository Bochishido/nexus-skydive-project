"""Dataset provenance checks. This records declared rights; it cannot prove legal ownership."""
from __future__ import annotations

import hashlib
import json
import re
from pathlib import Path
from urllib.parse import urlparse

MANIFEST_SCHEMA = "nexus-dataset-manifest-0.9"
ALLOWED_RIGHTS = {"owned", "public-domain", "licensed", "original-demo-text"}
ALLOWED_USES = {"pipeline-smoke-test", "model-training", "evaluation-only"}
ALLOWED_SOURCE_TYPES = {"original", "public-domain", "licensed", "synthetic", "mixed"}
SHA256_PATTERN = re.compile(r"^[a-f0-9]{64}$")
DATASET_ID_PATTERN = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{1,95}$")


def sha256_bytes(content: bytes) -> str:
    return hashlib.sha256(content).hexdigest()


def _validate_metadata_string(manifest: dict, key: str, *, max_length: int = 2048) -> None:
    value = manifest.get(key)
    if not isinstance(value, str) or not value.strip() or len(value) > max_length:
        raise ValueError(f"manifest field {key!r} must be a non-empty string no longer than {max_length} characters")


def _validate_source_uri(source_uri: object) -> None:
    if source_uri in (None, ""):
        return
    if not isinstance(source_uri, str) or len(source_uri) > 2048:
        raise ValueError("source_uri must be an empty string or a valid HTTP(S) URL")
    parsed = urlparse(source_uri)
    if parsed.scheme not in {"http", "https"} or not parsed.hostname or parsed.username or parsed.password:
        raise ValueError("source_uri must be an HTTP(S) URL without embedded credentials")


def load_and_validate_manifest(
    data_path: str | Path,
    manifest_path: str | Path,
    *,
    required_use: str | None = None,
) -> dict:
    data_file = Path(data_path)
    manifest_file = Path(manifest_path)
    if not data_file.is_file() or not manifest_file.is_file():
        raise FileNotFoundError("Both the text dataset and its JSON manifest must exist")
    raw = data_file.read_bytes()
    text = raw.decode("utf-8")
    if len(text.strip()) < 256:
        raise ValueError("dataset must contain at least 256 non-whitespace characters")

    manifest = json.loads(manifest_file.read_text(encoding="utf-8"))
    required = ["schema", "dataset_id", "title", "source_type", "rights_status", "license", "allowed_uses", "attribution", "sha256"]
    missing = [key for key in required if key not in manifest or manifest[key] in (None, "")]
    if missing:
        raise ValueError("dataset manifest is missing: " + ", ".join(missing))
    if manifest["schema"] != MANIFEST_SCHEMA:
        raise ValueError("unsupported dataset manifest schema")

    dataset_id = manifest["dataset_id"]
    if not isinstance(dataset_id, str) or not DATASET_ID_PATTERN.fullmatch(dataset_id):
        raise ValueError("dataset_id must be a 2–96 character identifier using letters, numbers, dots, underscores or hyphens")
    for field, max_length in (("title", 256), ("license", 256), ("attribution", 2000)):
        _validate_metadata_string(manifest, field, max_length=max_length)
    if not isinstance(manifest["source_type"], str) or manifest["source_type"] not in ALLOWED_SOURCE_TYPES:
        raise ValueError("source_type must be one of: " + ", ".join(sorted(ALLOWED_SOURCE_TYPES)))
    if not isinstance(manifest["rights_status"], str) or manifest["rights_status"] not in ALLOWED_RIGHTS:
        raise ValueError("rights_status must be one of: " + ", ".join(sorted(ALLOWED_RIGHTS)))
    if not isinstance(manifest["allowed_uses"], list) or not manifest["allowed_uses"] or any(not isinstance(use, str) for use in manifest["allowed_uses"]):
        raise ValueError("allowed_uses must be a non-empty list of strings")
    if len(set(manifest["allowed_uses"])) != len(manifest["allowed_uses"]):
        raise ValueError("allowed_uses must not contain duplicates")
    if any(use not in ALLOWED_USES for use in manifest["allowed_uses"]):
        raise ValueError("manifest contains an unsupported allowed use")
    if required_use is not None:
        if required_use not in ALLOWED_USES:
            raise ValueError("unsupported required dataset use")
        if required_use not in manifest["allowed_uses"]:
            raise ValueError(f"dataset manifest does not permit required use: {required_use}")
    if manifest["rights_status"] == "original-demo-text":
        if manifest["source_type"] != "synthetic" or set(manifest["allowed_uses"]) != {"pipeline-smoke-test"}:
            raise ValueError("original-demo-text is synthetic and restricted to pipeline smoke tests")
    if manifest["rights_status"] == "public-domain" and manifest["source_type"] not in {"public-domain", "mixed"}:
        raise ValueError("public-domain rights status must use a public-domain or mixed source_type")
    if manifest["rights_status"] == "licensed" and manifest["source_type"] not in {"licensed", "mixed"}:
        raise ValueError("licensed rights status must use a licensed or mixed source_type")
    _validate_source_uri(manifest.get("source_uri", ""))

    if not isinstance(manifest["sha256"], str) or not SHA256_PATTERN.fullmatch(manifest["sha256"]):
        raise ValueError("manifest sha256 must be a lowercase 64-character hexadecimal digest")
    actual_hash = sha256_bytes(raw)
    if manifest["sha256"] != actual_hash:
        raise ValueError("dataset SHA-256 does not match its manifest")
    manifest["verified_sha256"] = actual_hash
    manifest["_text"] = text
    return manifest
