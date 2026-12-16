from __future__ import annotations

import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

NATIVE = Path(__file__).resolve().parents[1]
ROOT = NATIVE.parent.parent
sys.path.insert(0, str(NATIVE))

from nexus_tiny.v014.dataset_readiness import (
    DatasetReadinessError, SOURCE_SCHEMA, find_near_duplicates,
    load_source_registry, normalize_for_dedup, prepare_dataset,
)


def source_registry(*, training=True):
    return {
        "schema": SOURCE_SCHEMA,
        "sources": [{
            "source_id": "owned-001", "title": "User-created test corpus",
            "source_type": "original", "rights_status": "owned",
            "license": "Created by the dataset owner; declaration only",
            "attribution": "Dataset owner", "source_uri": "",
            "allowed_uses": ["model-training", "research-only"] if training else ["evaluation-only"],
        }],
    }


def body(label: str) -> str:
    import hashlib
    import random
    seed = int.from_bytes(hashlib.sha256(label.encode("utf-8")).digest()[:8], "big")
    rng = random.Random(seed)
    vocabulary = [
        f"topic{index:04d}" for index in range(1200)
    ]
    tokens = [rng.choice(vocabulary) for _ in range(140)]
    return (f"NEXUS research record {label} documents experimental methods and reproducibility. " + " ".join(tokens))


class DatasetReadiness014Tests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.input = self.root / "corpus.jsonl"
        self.sources = self.root / "sources.json"
        self.out = self.root / "prepared"
        self.sources.write_text(json.dumps(source_registry(), indent=2), encoding="utf-8")

    def tearDown(self):
        self.tmp.cleanup()

    def write_records(self, records, *, extra_lines=()):
        lines = [json.dumps(row, ensure_ascii=False) for row in records]
        lines.extend(extra_lines)
        self.input.write_text("\n".join(lines) + "\n", encoding="utf-8")

    def rows(self, count=12):
        return [
            {"id": f"doc-{i:02d}", "group_id": f"group-{i:02d}", "source_id": "owned-001", "text": body(str(i))}
            for i in range(count)
        ]

    def run_prepare(self, **kwargs):
        options = dict(dataset_id="nexus-test-v014", title="NEXUS regression corpus", seed=77)
        options.update(kwargs)
        return prepare_dataset(self.input, self.sources, self.out, **options)

    def test_happy_path_produces_three_group_disjoint_splits_and_hashes(self):
        self.write_records(self.rows())
        result = self.run_prepare()
        self.assertEqual(result["status"], "READY_FOR_HUMAN_REVIEW")
        report = result["report"]
        self.assertEqual(report["counts"]["accepted_unique_records"], 12)
        groups = report["splits"]["stats"]["group_ids"]
        self.assertFalse(set(groups["train"]) & set(groups["validation"]))
        self.assertFalse(set(groups["train"]) & set(groups["test"]))
        self.assertFalse(set(groups["validation"]) & set(groups["test"]))
        for split in ("train", "validation", "test"):
            path = self.out / f"{split}.jsonl"
            self.assertTrue(path.is_file())
            self.assertEqual(report["splits"]["files"][split]["sha256"], __import__("hashlib").sha256(path.read_bytes()).hexdigest())
        self.assertFalse(report["rights_boundary"]["legal_status_verified"])

    def test_normalization_handles_unicode_and_whitespace_for_exact_dedup(self):
        self.assertEqual(normalize_for_dedup("  ＮＥＸＵＳ\nAI  "), normalize_for_dedup("nexus   ai"))
        rows = self.rows(4)
        rows[1]["text"] = "  " + rows[0]["text"].replace(" ", "  ") + "  "
        rows[1]["text"] = rows[0]["text"].upper()  # casefold normalization
        self.write_records(rows)
        result = self.run_prepare()
        self.assertEqual(result["report"]["counts"]["accepted_unique_records"], 3)
        self.assertEqual(result["report"]["quarantine_reason_counts"]["EXACT_NORMALIZED_DUPLICATE"], 1)

    def test_unlicensed_or_evaluation_only_source_is_quarantined(self):
        self.sources.write_text(json.dumps(source_registry(training=False)), encoding="utf-8")
        self.write_records(self.rows(4))
        result = self.run_prepare()
        self.assertEqual(result["status"], "BLOCKED")
        self.assertEqual(result["report"]["counts"]["accepted_unique_records"], 0)
        self.assertEqual(result["report"]["quarantine_reason_counts"]["SOURCE_NOT_DECLARED_FOR_MODEL_TRAINING"], 4)

    def test_malformed_json_is_quarantined_without_raw_line_leak(self):
        self.write_records(self.rows(4), extra_lines=['{"id":"private","text":"secret@example.com"'])
        result = self.run_prepare()
        q = (self.out / "quarantine.jsonl").read_text(encoding="utf-8")
        self.assertIn("INVALID_JSON", q)
        self.assertNotIn("secret@example.com", q)
        self.assertEqual(result["report"]["counts"]["quarantined_records"], 1)

    def test_possible_sensitive_data_is_flagged_not_redacted(self):
        rows = self.rows(4)
        rows[0]["text"] += " Contact security@example.net or call +1 202-555-0177. api_key=abcdef0123456789XYZ"
        self.write_records(rows)
        result = self.run_prepare()
        flags = result["report"]["quality_flag_counts"]
        self.assertGreaterEqual(flags.get("POSSIBLE_EMAIL_ADDRESS", 0), 1)
        self.assertGreaterEqual(flags.get("POSSIBLE_CREDENTIAL_OR_SECRET", 0), 1)
        train_text = "".join(p.read_text(encoding="utf-8") for p in [self.out / "train.jsonl", self.out / "validation.jsonl", self.out / "test.jsonl"])
        # Text is preserved in split files; the scanner only flags, it does not modify.
        self.assertIn("security@example.net", train_text)

    def test_near_duplicate_detects_longer_record_containing_short_record(self):
        short = body("shared")
        records = [
            {"id": "short", "text": short},
            {"id": "long", "text": "BEGIN EXTRA MATERIAL. " + short + " END EXTRA MATERIAL."},
        ]
        result = find_near_duplicates(records, containment_threshold=0.82)
        self.assertEqual(result["status"], "COMPLETED")
        self.assertEqual(len(result["pairs"]), 1)
        self.assertGreaterEqual(result["pairs"][0]["shingle_containment"], 0.82)

    def test_near_duplicate_record_limit_is_not_reported_as_clear(self):
        result = find_near_duplicates([{"id": str(i), "text": body(str(i))} for i in range(3)], max_records=2)
        self.assertEqual(result["status"], "SKIPPED_RECORD_LIMIT")

    def test_missing_group_id_causes_review_warning(self):
        rows = self.rows(4)
        for row in rows:
            row.pop("group_id")
        self.write_records(rows)
        result = self.run_prepare()
        self.assertEqual(result["status"], "REVIEW_REQUIRED")
        self.assertIn("MISSING_GROUP_IDS_MAY_ALLOW_DOCUMENT_LEAKAGE", result["report"]["review_items"])

    def test_missing_source_id_single_source_fallback_is_reviewed(self):
        rows = self.rows(4)
        for row in rows:
            row.pop("source_id")
        self.write_records(rows)
        result = self.run_prepare()
        self.assertIn("MISSING_SOURCE_ID_SINGLE_SOURCE_FALLBACK", result["report"]["warning_counts"])
        self.assertIn("SOURCE_ID_ASSIGNED_FROM_SINGLE_SOURCE_REGISTRY_ENTRY", result["report"]["review_items"])
        self.assertEqual(result["report"]["counts"]["accepted_unique_records"], 4)

    def test_fewer_than_three_groups_is_blocked(self):
        rows = self.rows(2)
        rows[1]["group_id"] = rows[0]["group_id"]
        self.write_records(rows)
        result = self.run_prepare()
        self.assertEqual(result["status"], "BLOCKED")
        self.assertIn("INSUFFICIENT_GROUPS_FOR_THREE_WAY_SPLIT", result["report"]["blockers"])


    def test_invalid_first_record_does_not_reserve_id_against_valid_record(self):
        invalid = {"id": "reuse-id", "group_id": "g-invalid", "source_id": "not-registered", "text": body("invalid")}
        valid = {"id": "reuse-id", "group_id": "g-valid", "source_id": "owned-001", "text": body("valid")}
        rows = [invalid, valid] + self.rows(3)
        self.write_records(rows)
        result = self.run_prepare()
        self.assertEqual(result["report"]["counts"]["accepted_unique_records"], 4)
        self.assertNotIn("DUPLICATE_RECORD_ID", result["report"]["quarantine_reason_counts"])

    def test_duplicate_ids_are_quarantined(self):
        rows = self.rows(4)
        rows[1]["id"] = rows[0]["id"]
        rows[1]["text"] += " additional distinction "
        self.write_records(rows)
        result = self.run_prepare()
        self.assertEqual(result["report"]["quarantine_reason_counts"]["DUPLICATE_RECORD_ID"], 1)

    def test_existing_output_is_never_overwritten(self):
        self.write_records(self.rows())
        self.out.mkdir()
        marker = self.out / "keep.txt"
        marker.write_text("keep", encoding="utf-8")
        with self.assertRaises(FileExistsError):
            self.run_prepare()
        self.assertEqual(marker.read_text(encoding="utf-8"), "keep")

    def test_invalid_utf8_is_rejected(self):
        self.input.write_bytes(b'{"id":"x","text":"\xff"}\n')
        with self.assertRaises(DatasetReadinessError):
            self.run_prepare()

    def test_bad_split_ratios_are_rejected(self):
        self.write_records(self.rows())
        with self.assertRaises(DatasetReadinessError):
            self.run_prepare(train_ratio=0.7, validation_ratio=0.2, test_ratio=0.2)

    def test_bad_source_registry_schema_is_rejected(self):
        self.sources.write_text(json.dumps({"schema": "wrong", "sources": []}), encoding="utf-8")
        self.write_records(self.rows())
        with self.assertRaises(DatasetReadinessError):
            self.run_prepare()

    def test_cli_help_and_prepare_exit_code(self):
        tool = NATIVE / "tools" / "dataset_readiness_v014.py"
        help_result = subprocess.run([sys.executable, str(tool), "--help"], capture_output=True, text=True)
        self.assertEqual(help_result.returncode, 0)
        self.assertIn("NEXUS JSONL dataset", help_result.stdout)
        self.write_records(self.rows())
        run = subprocess.run([
            sys.executable, str(tool), "prepare", "--input-jsonl", str(self.input),
            "--sources", str(self.sources), "--out", str(self.out),
            "--dataset-id", "nexus-cli-test", "--title", "CLI test corpus",
        ], capture_output=True, text=True)
        self.assertEqual(run.returncode, 0, run.stderr + run.stdout)


    def test_same_document_chunks_are_kept_in_one_split(self):
        rows = self.rows(8)
        rows[0]["group_id"] = "chapter-shared"
        rows[1]["group_id"] = "chapter-shared"
        self.write_records(rows)
        result = self.run_prepare()
        group_map = result["report"]["splits"]["stats"]["group_ids"]
        containing = [name for name, groups in group_map.items() if "chapter-shared" in groups]
        self.assertEqual(len(containing), 1)
        split_records = {name: [json.loads(line) for line in (self.out / f"{name}.jsonl").read_text(encoding="utf-8").splitlines() if line] for name in ("train", "validation", "test")}
        locations = [name for name, rows_in_split in split_records.items() if any(row["group_id"] == "chapter-shared" for row in rows_in_split)]
        self.assertEqual(locations, containing)

    def test_near_duplicate_character_budget_is_not_reported_as_clear(self):
        result = find_near_duplicates([{"id": "a", "text": body("a")}, {"id": "b", "text": body("b")}], max_total_characters=10)
        self.assertEqual(result["status"], "SKIPPED_CHARACTER_BUDGET")

    def test_split_is_reproducible_for_same_input_and_seed(self):
        self.write_records(self.rows(15))
        first = self.run_prepare(seed=987)
        first_groups = first["report"]["splits"]["stats"]["group_ids"]
        out2 = self.root / "prepared-second"
        second = prepare_dataset(self.input, self.sources, out2, dataset_id="nexus-test-v014", title="NEXUS regression corpus", seed=987)
        self.assertEqual(first_groups, second["report"]["splits"]["stats"]["group_ids"])
        for split in ("train", "validation", "test"):
            self.assertEqual((self.out / f"{split}.jsonl").read_bytes(), (out2 / f"{split}.jsonl").read_bytes())



    def test_source_registry_rejects_template_placeholders(self):
        doc = source_registry()
        doc["sources"][0]["license"] = "Replace with the exact license"
        self.sources.write_text(json.dumps(doc), encoding="utf-8")
        with self.assertRaises(DatasetReadinessError):
            load_source_registry(self.sources)

    def test_source_type_and_rights_status_must_match(self):
        doc = source_registry()
        doc["sources"][0]["source_type"] = "public-domain"
        self.sources.write_text(json.dumps(doc), encoding="utf-8")
        with self.assertRaises(DatasetReadinessError):
            load_source_registry(self.sources)

    def test_near_duplicate_candidate_cap_is_reported_as_incomplete(self):
        records = [{"id": f"r{i}", "text": body("shared") + f" tail {i}"} for i in range(5)]
        result = find_near_duplicates(records, containment_threshold=0.5, max_candidate_pairs=1)
        self.assertEqual(result["status"], "TRUNCATED_CANDIDATE_LIMIT")

    def test_prepare_reports_skipped_near_duplicate_budget_for_human_review(self):
        self.write_records(self.rows(4))
        result = self.run_prepare(near_duplicate_max_characters=1)
        self.assertEqual(result["report"]["near_duplicate_scan"]["status"], "SKIPPED_CHARACTER_BUDGET")
        self.assertEqual(result["status"], "REVIEW_REQUIRED")
        self.assertIn("NEAR_DUPLICATE_SCAN_NOT_COMPLETE", result["report"]["review_items"])

    def test_empty_jsonl_is_blocked_but_reported(self):
        self.input.write_text("\n  \n", encoding="utf-8")
        result = self.run_prepare()
        self.assertEqual(result["status"], "BLOCKED")
        self.assertIn("EMPTY_INPUT_JSONL", result["report"]["blockers"])

    def test_source_registry_rejects_duplicate_ids(self):
        doc = source_registry()
        doc["sources"].append(dict(doc["sources"][0]))
        self.sources.write_text(json.dumps(doc), encoding="utf-8")
        with self.assertRaises(DatasetReadinessError):
            load_source_registry(self.sources)

    def test_output_reports_never_embed_source_text(self):
        rows = self.rows(4)
        marker = "UNIQUE_PRIVATE_MARKER_DO_NOT_COPY"
        rows[0]["text"] += marker
        self.write_records(rows)
        self.run_prepare()
        for name in ("dataset_readiness_report.json", "dataset.manifest.json", "dataset_card.json", "quarantine.jsonl", "review_flags.jsonl"):
            self.assertNotIn(marker, (self.out / name).read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
