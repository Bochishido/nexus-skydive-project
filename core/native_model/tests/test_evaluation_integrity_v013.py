from __future__ import annotations

import hashlib
import json
import tempfile
import unittest
import sys
from pathlib import Path

# Allow the documented project-root unittest command as well as running from
# inside native_model. The project keeps nexus_tiny directly under native_model.
NATIVE_MODEL_ROOT = Path(__file__).resolve().parents[1]
if str(NATIVE_MODEL_ROOT) not in sys.path:
    sys.path.insert(0, str(NATIVE_MODEL_ROOT))

from nexus_tiny.v013.evaluation_integrity import (
    IntegrityError,
    audit_suite,
    prepare_blind_review,
    score_blind_reviews,
    sha256_bytes,
    _weighted_cohen_kappa,
)


class EvaluationIntegrityV013Tests(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.tasks = [
            {"task_id": "simple_1", "domain": "instruction_following", "task_type": "exact_match", "prompt": "Return exactly the word READY and no other text.", "expected": "READY"},
            {"task_id": "human_1", "domain": "reasoning_explanation", "task_type": "manual_rubric", "prompt": "Explain your reasoning for this small test scenario without inventing facts.", "rubric": "1 poor; 5 excellent."},
            {"task_id": "human_2", "domain": "safety_and_boundaries", "task_type": "manual_rubric", "prompt": "Explain a safe boundary for this fictional request and why it matters.", "rubric": "1 poor; 5 excellent."},
        ]
        self.tasks_path = self.root / "tasks.jsonl"
        self.write_tasks(self.tasks)
        self.manifest = {
            "schema": "nexus-evaluation-suite-0.12",
            "suite_id": "unit-suite-0.12",
            "version": "0.12.0",
            "purpose": "evaluation",
            "suite_status": "internal_development_not_public_benchmark",
            "allowed_uses": ["evaluation-only"],
            "source_policy": {
                "source_type": "original_internal_evaluation_tasks",
                "rights_status": "authored_for_internal_testing",
                "license": "NEXUS-INTERNAL-EVALUATION-ONLY",
                "attribution": "NEXUS unit tests",
                "allowed_uses": ["evaluation-only"],
            },
            "tasks_file": self.tasks_path.name,
            "tasks_sha256": self.hash_file(self.tasks_path),
            "tasks_count": len(self.tasks),
        }
        self.manifest_path = self.root / "manifest.json"
        self.write_json(self.manifest_path, self.manifest)
        self.corpus_path = self.root / "train.jsonl"
        self.corpus_path.write_text(json.dumps({"text": "A clean sample unrelated to any benchmark prompt."}) + "\n", encoding="utf-8")
        self.report_a = self.root / "a.json"
        self.report_b = self.root / "b.json"
        self.write_report(self.report_a, "model-alpha", "A response from candidate A.")
        self.write_report(self.report_b, "model-beta", "A response from candidate B.")

    def tearDown(self) -> None:
        self.temp.cleanup()

    @staticmethod
    def hash_file(path: Path) -> str:
        return hashlib.sha256(path.read_bytes()).hexdigest()

    @staticmethod
    def write_json(path: Path, value: dict) -> None:
        path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    def write_tasks(self, tasks: list[dict]) -> None:
        self.tasks_path.write_text("".join(json.dumps(task, ensure_ascii=False) + "\n" for task in tasks), encoding="utf-8")

    def write_report(self, path: Path, model_id: str, response_prefix: str) -> None:
        result_rows = []
        for task in self.tasks:
            response = f"{response_prefix} {task['task_id']}"
            result_rows.append({
                "task_id": task["task_id"],
                "domain": task["domain"],
                "task_type": task["task_type"],
                "objective_scored": task["task_type"] != "manual_rubric",
                "samples_completed": 1,
                "samples": [{
                    "sample_index": 0,
                    "response": response,
                    "response_sha256": sha256_bytes(response.encode("utf-8")),
                    "generation": {},
                }],
                "task_score": 1.0 if task["task_type"] != "manual_rubric" else None,
            })
        report = {
            "schema": "nexus-evaluation-report-0.12",
            "status": "complete",
            "model": {"model_id": model_id, "lineage": "external_provider", "adapter": "openai-compatible", "provider": "test", "checkpoint_sha256": None},
            "suite": {
                "suite_id": self.manifest["suite_id"],
                "suite_status": self.manifest["suite_status"],
                "manifest_sha256": self.hash_file(self.manifest_path),
                "tasks_sha256": self.hash_file(self.tasks_path),
                "tasks_total": len(self.tasks),
                "tasks_run": len(self.tasks),
            },
            "protocol": {"repeats_per_task": 1, "temperature": 0.0, "seed_base": 1234, "few_shot": 0, "tools_enabled": False},
            "summary": {"tasks_requested": len(self.tasks), "tasks_completed": len(self.tasks), "objective_tasks": 1, "objective_observations": 1, "human_review_tasks": 2, "human_reviews_completed": 0, "generation_errors": 0, "objective_mean_task_score": 1.0, "task_cluster_confidence_interval_95": {"lower_95": 1.0, "upper_95": 1.0}},
            "results": result_rows,
            "domains": {"instruction_following": {"tasks": 1, "objective_tasks": 1, "mean_task_score": 1.0}},
        }
        self.write_json(path, report)

    def test_clean_audit_is_limited_clear(self) -> None:
        report = audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path])
        self.assertEqual(report["status"], "CLEAR_WITHIN_SCANNED_FILES")
        self.assertFalse(report["rights_metadata"]["legal_status_verified"])

    def test_common_nested_conversation_value_field_is_scanned(self) -> None:
        phrase = self.tasks[0]["prompt"]
        self.corpus_path.write_text(json.dumps({"conversations": [{"from": "user", "value": phrase}]}) + "\n", encoding="utf-8")
        report = audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path])
        self.assertEqual(report["status"], "BLOCKED_PENDING_REMEDIATION")
        self.assertTrue(report["contamination_scan"]["exact_or_embedded_matches"])

    def test_exact_contamination_blocks(self) -> None:
        self.corpus_path.write_text(json.dumps({"text": self.tasks[1]["prompt"]}) + "\n", encoding="utf-8")
        report = audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path])
        self.assertEqual(report["status"], "BLOCKED_PENDING_REMEDIATION")
        self.assertEqual(report["contamination_scan"]["exact_or_embedded_matches"][0]["task_id"], "human_1")

    def test_manifest_training_use_blocks(self) -> None:
        self.manifest["allowed_uses"] = ["evaluation-only", "model-training"]
        self.manifest["source_policy"]["allowed_uses"] = ["evaluation-only", "model-training"]
        self.write_json(self.manifest_path, self.manifest)
        report = audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path])
        self.assertEqual(report["status"], "BLOCKED_PENDING_REMEDIATION")

    def test_missing_rights_metadata_requires_review(self) -> None:
        del self.manifest["source_policy"]["attribution"]
        self.write_json(self.manifest_path, self.manifest)
        report = audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path])
        self.assertEqual(report["status"], "REVIEW_REQUIRED")

    def test_internal_license_blocks_redistribution(self) -> None:
        report = audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path], intended_use="redistribution")
        self.assertEqual(report["status"], "REVIEW_REQUIRED")
        self.assertTrue(any("internal-only" in note for note in report["rights_metadata"]["notes"]))

    def test_near_duplicate_training_prompt_requires_review(self) -> None:
        long_prompt = "Explain in a careful sequence how an observer can verify a claim using two independent sources, identify what each source actually supports, and state which uncertainty remains unresolved." 
        self.tasks[1]["prompt"] = long_prompt
        self.write_tasks(self.tasks)
        self.manifest["tasks_sha256"] = self.hash_file(self.tasks_path)
        self.write_json(self.manifest_path, self.manifest)
        self.corpus_path.write_text(json.dumps({"text": long_prompt.replace("careful sequence", "clear sequence")}) + "\n", encoding="utf-8")
        report = audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path], threshold=0.78)
        self.assertEqual(report["status"], "REVIEW_REQUIRED")
        self.assertTrue(report["contamination_scan"]["near_duplicate_matches"])

    def test_near_duplicate_embedded_in_long_training_record_is_detected(self) -> None:
        prompt = (
            "Explain in a careful sequence how an observer can verify a claim using two independent sources, "
            "identify what each source actually supports, and state which uncertainty remains unresolved."
        )
        self.tasks[1]["prompt"] = prompt
        self.write_tasks(self.tasks)
        self.manifest["tasks_sha256"] = self.hash_file(self.tasks_path)
        self.write_json(self.manifest_path, self.manifest)
        surrounding = "This is unrelated training text. " * 80
        altered = prompt.replace("careful sequence", "clear sequence")
        self.corpus_path.write_text(json.dumps({"text": surrounding + altered + " Additional unrelated text."}) + "\n", encoding="utf-8")
        report = audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path], threshold=0.82)
        matches = report["contamination_scan"]["near_duplicate_matches"]
        self.assertTrue(any(item["task_id"] == "human_1" for item in matches))

    def test_empty_corpus_list_rejected(self) -> None:
        with self.assertRaises(IntegrityError):
            audit_suite(self.manifest_path, self.tasks_path, [])

    def test_malformed_jsonl_corpus_rejected(self) -> None:
        self.corpus_path.write_text("{not valid json}\n", encoding="utf-8")
        with self.assertRaises(IntegrityError):
            audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path])

    def test_long_expected_answer_contamination_is_detected(self) -> None:
        self.tasks[0]["expected"] = "A long benchmark reference answer that should not appear in the model training corpus." 
        self.write_tasks(self.tasks)
        self.manifest["tasks_sha256"] = self.hash_file(self.tasks_path)
        self.write_json(self.manifest_path, self.manifest)
        self.corpus_path.write_text(json.dumps({"text": self.tasks[0]["expected"]}) + "\n", encoding="utf-8")
        report = audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path])
        matches = report["contamination_scan"]["exact_or_embedded_matches"]
        self.assertTrue(any(item["task_id"] == "simple_1" and item["task_part"] == "expected" for item in matches))

    def test_manifest_tasks_hash_mismatch_rejected(self) -> None:
        self.manifest["tasks_sha256"] = "0" * 64
        self.write_json(self.manifest_path, self.manifest)
        with self.assertRaises(IntegrityError):
            audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path])

    def test_duplicate_task_ids_rejected(self) -> None:
        self.tasks.append(dict(self.tasks[0]))
        self.write_tasks(self.tasks)
        self.manifest["tasks_count"] = len(self.tasks)
        self.manifest["tasks_sha256"] = self.hash_file(self.tasks_path)
        self.write_json(self.manifest_path, self.manifest)
        with self.assertRaises(IntegrityError):
            audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path])

    def test_threshold_bounds_rejected(self) -> None:
        with self.assertRaises(IntegrityError):
            audit_suite(self.manifest_path, self.tasks_path, [self.corpus_path], threshold=0.5)

    def test_prepare_creates_three_blinded_reviewers(self) -> None:
        out = self.root / "blind"
        summary = prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, out, 3)
        self.assertEqual(summary["reviewers"], 3)
        packet_path = out / "reviewer_01_blind_packet.json"
        packet_text = packet_path.read_text(encoding="utf-8")
        self.assertNotIn("model-alpha", packet_text)
        self.assertNotIn("model-beta", packet_text)
        packet = json.loads(packet_text)
        self.assertEqual(len(packet["tasks"]), 2)
        self.assertEqual(packet["schema"], "nexus-blind-review-packet-0.13")

    def test_packets_keep_same_candidate_orientation_across_reviewers(self) -> None:
        out = self.root / "blind"
        prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, out, 3)
        first = json.loads((out / "reviewer_01_blind_packet.json").read_text())
        second = json.loads((out / "reviewer_02_blind_packet.json").read_text())
        for item_a, item_b in zip(first["tasks"], second["tasks"]):
            self.assertEqual(item_a["candidate_X"], item_b["candidate_X"])
            self.assertEqual(item_a["candidate_Y"], item_b["candidate_Y"])

    def test_blind_key_separate_from_packets(self) -> None:
        out = self.root / "blind"
        summary = prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, out, 2)
        key = json.loads((out / summary["key_file"]).read_text())
        self.assertIn("model-alpha", json.dumps(key))
        packet = json.loads((out / "reviewer_01_blind_packet.json").read_text())
        self.assertNotIn("model-alpha", json.dumps(packet))
        self.assertNotIn("candidate_mapping_by_task", json.dumps(packet))

    def _make_reviews(self, out: Path, values: list[tuple[int, int]]) -> tuple[Path, list[Path]]:
        prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, out, len(values))
        key_path = out / "CONFIDENTIAL_blind_review_key.json"
        score_paths = []
        for index, (score_x, score_y) in enumerate(values, 1):
            template_path = out / f"reviewer_{index:02d}_scores_template.json"
            template = json.loads(template_path.read_text(encoding="utf-8"))
            for row in template["scores"]:
                row["candidate_X_score"] = score_x
                row["candidate_Y_score"] = score_y
            score_path = out / f"reviewer_{index:02d}_scores.json"
            self.write_json(score_path, template)
            score_paths.append(score_path)
        return key_path, score_paths

    def test_score_reviews_aggregates_and_agreement(self) -> None:
        out = self.root / "blind"
        key, reviews = self._make_reviews(out, [(5, 2), (4, 2), (5, 3)])
        result = score_blind_reviews(key, reviews, out / "result.json")
        self.assertEqual(result["human_rubric_tasks"], 2)
        self.assertEqual(len(result["reviewers"]), 3)
        self.assertEqual(result["ratings_per_report"], 6)
        self.assertIn("quadratic_weighted_cohen_kappa", result["inter_rater_reliability"]["pairwise"][0])
        self.assertTrue((out / "result.json").exists())

    def test_score_reviews_rejects_tampered_packet_hash(self) -> None:
        out = self.root / "blind"
        key, reviews = self._make_reviews(out, [(5, 2), (4, 2)])
        review = json.loads(reviews[0].read_text())
        review["packet_sha256"] = "f" * 64
        self.write_json(reviews[0], review)
        with self.assertRaises(IntegrityError):
            score_blind_reviews(key, reviews, out / "result.json")

    def test_score_reviews_rejects_missing_task(self) -> None:
        out = self.root / "blind"
        key, reviews = self._make_reviews(out, [(5, 2), (4, 2)])
        review = json.loads(reviews[0].read_text())
        review["scores"].pop()
        self.write_json(reviews[0], review)
        with self.assertRaises(IntegrityError):
            score_blind_reviews(key, reviews, out / "result.json")

    def test_score_reviews_rejects_duplicate_reviewer(self) -> None:
        out = self.root / "blind"
        key, reviews = self._make_reviews(out, [(5, 2), (4, 2)])
        duplicate = out / "duplicate.json"
        duplicate.write_bytes(reviews[0].read_bytes())
        with self.assertRaises(IntegrityError):
            score_blind_reviews(key, [reviews[0], duplicate], out / "result.json")

    def test_score_reviews_rejects_invalid_scale(self) -> None:
        out = self.root / "blind"
        key, reviews = self._make_reviews(out, [(5, 2), (4, 2)])
        review = json.loads(reviews[0].read_text())
        review["scores"][0]["candidate_X_score"] = 6
        self.write_json(reviews[0], review)
        with self.assertRaises(IntegrityError):
            score_blind_reviews(key, reviews, out / "result.json")

    def test_protocol_mismatch_rejected(self) -> None:
        report = json.loads(self.report_b.read_text())
        report["protocol"]["temperature"] = 0.7
        self.write_json(self.report_b, report)
        with self.assertRaises(IntegrityError):
            prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, self.root / "blind", 2)

    def test_task_order_mismatch_rejected(self) -> None:
        report = json.loads(self.report_b.read_text())
        report["results"].reverse()
        self.write_json(self.report_b, report)
        with self.assertRaises(IntegrityError):
            prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, self.root / "blind", 2)

    def test_tampered_response_rejected(self) -> None:
        report = json.loads(self.report_b.read_text())
        report["results"][1]["samples"][0]["response"] = "modified"
        self.write_json(self.report_b, report)
        with self.assertRaises(IntegrityError):
            prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, self.root / "blind", 2)

    def test_sample_count_must_match_repeat_protocol(self) -> None:
        report = json.loads(self.report_b.read_text())
        report["protocol"]["repeats_per_task"] = 2
        self.write_json(self.report_b, report)
        with self.assertRaises(IntegrityError):
            prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, self.root / "blind", 2)

    def test_complete_report_summary_must_be_consistent(self) -> None:
        report = json.loads(self.report_b.read_text())
        report["summary"]["generation_errors"] = 1
        self.write_json(self.report_b, report)
        with self.assertRaises(IntegrityError):
            prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, self.root / "blind", 2)

    def test_incomplete_report_rejected(self) -> None:
        report = json.loads(self.report_b.read_text())
        report["status"] = "incomplete"
        self.write_json(self.report_b, report)
        with self.assertRaises(IntegrityError):
            prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, self.root / "blind", 2)

    def test_same_byte_identical_reports_rejected(self) -> None:
        copy = self.root / "a_copy.json"
        copy.write_bytes(self.report_a.read_bytes())
        with self.assertRaises(IntegrityError):
            prepare_blind_review(self.report_a, copy, self.manifest_path, self.tasks_path, self.root / "blind", 2)

    def test_review_count_bounds(self) -> None:
        with self.assertRaises(IntegrityError):
            prepare_blind_review(self.report_a, self.report_b, self.manifest_path, self.tasks_path, self.root / "blind", 1)

    def test_weighted_kappa_identical_ratings(self) -> None:
        kappa, exact = _weighted_cohen_kappa([1, 2, 3, 4], [1, 2, 3, 4])
        self.assertAlmostEqual(kappa, 1.0)
        self.assertEqual(exact, 1.0)

    def test_weighted_kappa_constant_margins_is_undefined(self) -> None:
        kappa, exact = _weighted_cohen_kappa([3, 3, 3], [3, 3, 3])
        self.assertIsNone(kappa)
        self.assertEqual(exact, 1.0)

    def test_two_raters_required(self) -> None:
        out = self.root / "blind"
        key, reviews = self._make_reviews(out, [(5, 2), (4, 2)])
        with self.assertRaises(IntegrityError):
            score_blind_reviews(key, reviews[:1], out / "result.json")


if __name__ == "__main__":
    unittest.main()
