from __future__ import annotations
import json
import tempfile
import unittest
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

import torch

from nexus_tiny.data_policy import load_and_validate_manifest
from nexus_tiny.evaluate import evaluate_checkpoint
from nexus_tiny.model import ModelConfig, NexusTinyLanguageModel, count_parameters
from nexus_tiny.tokenizer import CharacterTokenizer
from nexus_tiny.train import train_model

DATA = ROOT / "data" / "nexus_demo_corpus.txt"
MANIFEST = ROOT / "data" / "nexus_demo_corpus.txt.manifest.json"


class NativeModelTests(unittest.TestCase):
    def test_character_tokenizer_round_trip(self):
        tokenizer = CharacterTokenizer.from_text("NEXUS tiny model")
        self.assertEqual(tokenizer.decode(tokenizer.encode("NEXUS tiny model")), "NEXUS tiny model")
        self.assertEqual(CharacterTokenizer.from_dict(tokenizer.to_dict()).decode([0]), tokenizer.vocabulary[0])

    def test_tokenizer_rejects_unknown_character(self):
        tokenizer = CharacterTokenizer.from_text("abc")
        with self.assertRaisesRegex(ValueError, "not in tokenizer"):
            tokenizer.encode("z")

    def test_manifest_checks_sha_and_usage(self):
        manifest = load_and_validate_manifest(DATA, MANIFEST)
        self.assertEqual(manifest["rights_status"], "original-demo-text")
        self.assertEqual(manifest["allowed_uses"], ["pipeline-smoke-test"])
        self.assertEqual(len(manifest["verified_sha256"]), 64)

    def test_manifest_rejects_changed_dataset(self):
        with tempfile.TemporaryDirectory() as temp:
            data = Path(temp) / "changed.txt"
            data.write_text(DATA.read_text(encoding="utf-8") + "changed", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "SHA-256"):
                load_and_validate_manifest(data, MANIFEST)

    def test_manifest_restricts_demo_text_to_smoke_test(self):
        with tempfile.TemporaryDirectory() as temp:
            data = Path(temp) / "demo.txt"
            data.write_text(DATA.read_text(encoding="utf-8"), encoding="utf-8")
            manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
            manifest["allowed_uses"] = ["model-training"]
            import hashlib
            manifest["sha256"] = hashlib.sha256(data.read_bytes()).hexdigest()
            meta = Path(temp) / "manifest.json"
            meta.write_text(json.dumps(manifest), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "restricted to pipeline smoke tests"):
                load_and_validate_manifest(data, meta)

    def test_evaluation_only_manifest_is_valid_but_cannot_be_used_for_training(self):
        with tempfile.TemporaryDirectory() as temp:
            data = Path(temp) / "evaluation.txt"
            data.write_text(DATA.read_text(encoding="utf-8"), encoding="utf-8")
            manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
            manifest.update({"rights_status": "owned", "source_type": "original", "license": "USER-DECLARED-OWNED", "allowed_uses": ["evaluation-only"]})
            import hashlib
            manifest["sha256"] = hashlib.sha256(data.read_bytes()).hexdigest()
            meta = Path(temp) / "manifest.json"
            meta.write_text(json.dumps(manifest), encoding="utf-8")
            loaded = load_and_validate_manifest(data, meta, required_use="evaluation-only")
            self.assertEqual(loaded["allowed_uses"], ["evaluation-only"])
            with self.assertRaisesRegex(ValueError, "does not permit required use"):
                load_and_validate_manifest(data, meta, required_use="model-training")
            with self.assertRaisesRegex(ValueError, "requires a dataset manifest"):
                train_model(data, meta, Path(temp) / "out", steps=2, batch_size=4, eval_interval=1,
                            block_size=48, d_model=16, n_heads=2, n_layers=1, seed=21)

            checkpoint_dir = Path(temp) / "training"
            train_model(DATA, MANIFEST, checkpoint_dir, steps=2, batch_size=4, eval_interval=1,
                        block_size=48, d_model=16, n_heads=2, n_layers=1, seed=21)
            independent_data = Path(temp) / "independent_eval.txt"
            independent_data.write_text(DATA.read_text(encoding="utf-8") + DATA.read_text(encoding="utf-8")[:512], encoding="utf-8")
            manifest["dataset_id"] = "independent-evaluation-v1"
            manifest["sha256"] = hashlib.sha256(independent_data.read_bytes()).hexdigest()
            meta.write_text(json.dumps(manifest), encoding="utf-8")
            evaluation = evaluate_checkpoint(checkpoint_dir / "best.pt", independent_data, meta)
            self.assertFalse(evaluation["same_dataset_as_training"])
            self.assertEqual(evaluation["evaluation_mode"], "independent_evaluation_corpus")
            self.assertIn("evaluation", evaluation["metrics"])

    def test_custom_training_run_gets_dataset_specific_model_id(self):
        with tempfile.TemporaryDirectory() as temp:
            data = Path(temp) / "research_corpus.txt"
            data.write_text(DATA.read_text(encoding="utf-8"), encoding="utf-8")
            manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
            manifest.update({"dataset_id": "my-research-corpus-v1", "rights_status": "owned", "source_type": "original", "license": "USER-DECLARED-OWNED", "allowed_uses": ["model-training"]})
            import hashlib
            manifest["sha256"] = hashlib.sha256(data.read_bytes()).hexdigest()
            meta = Path(temp) / "manifest.json"
            meta.write_text(json.dumps(manifest), encoding="utf-8")
            result = train_model(data, meta, Path(temp) / "out", steps=2, batch_size=4, eval_interval=1,
                                 block_size=48, d_model=16, n_heads=2, n_layers=1, seed=23)
            self.assertTrue(result["model_id"].startswith("nexus-tiny-0.9-my-research-corpus-v1-"))
            self.assertEqual(result["training"]["training_scope"], "experimental native-from-scratch prototype; assistant capability is not established")

    def test_custom_model_id_is_validated(self):
        with self.assertRaisesRegex(ValueError, "model_id"):
            train_model(DATA, MANIFEST, "/tmp/nexus-invalid-model-id", steps=1, batch_size=4, eval_interval=1,
                        block_size=48, d_model=16, n_heads=2, n_layers=1, seed=23, model_id="INVALID ID")

    def test_manifest_rejects_duplicate_or_non_string_allowed_uses(self):
        for allowed_uses in (["pipeline-smoke-test", "pipeline-smoke-test"], ["pipeline-smoke-test", {}]):
            with tempfile.TemporaryDirectory() as temp:
                data = Path(temp) / "data.txt"
                data.write_text(DATA.read_text(encoding="utf-8"), encoding="utf-8")
                manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
                manifest["allowed_uses"] = allowed_uses
                import hashlib
                manifest["sha256"] = hashlib.sha256(data.read_bytes()).hexdigest()
                meta = Path(temp) / "manifest.json"
                meta.write_text(json.dumps(manifest), encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "allowed_uses"):
                    load_and_validate_manifest(data, meta)

    def test_manifest_rejects_source_url_with_embedded_credentials(self):
        with tempfile.TemporaryDirectory() as temp:
            data = Path(temp) / "data.txt"
            data.write_text(DATA.read_text(encoding="utf-8"), encoding="utf-8")
            manifest = json.loads(MANIFEST.read_text(encoding="utf-8"))
            manifest["source_uri"] = "https://user:secret@example.com/data.txt"
            import hashlib
            manifest["sha256"] = hashlib.sha256(data.read_bytes()).hexdigest()
            meta = Path(temp) / "manifest.json"
            meta.write_text(json.dumps(manifest), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "without embedded credentials"):
                load_and_validate_manifest(data, meta)

    def test_model_forward_and_loss(self):
        config = ModelConfig(vocab_size=23, block_size=16, d_model=32, n_heads=4, n_layers=2)
        model = NexusTinyLanguageModel(config)
        inputs = torch.randint(0, 23, (2, 16))
        logits, loss = model(inputs, inputs)
        self.assertEqual(tuple(logits.shape), (2, 16, 23))
        self.assertTrue(torch.isfinite(loss))
        self.assertGreater(count_parameters(model), 0)

    def test_model_uses_causal_mask(self):
        torch.manual_seed(7)
        config = ModelConfig(vocab_size=19, block_size=12, d_model=24, n_heads=4, n_layers=2, dropout=0.0)
        model = NexusTinyLanguageModel(config).eval()
        first = torch.tensor([[1, 2, 3, 4, 5, 6]])
        second = torch.tensor([[1, 2, 3, 15, 16, 17]])
        with torch.no_grad():
            logits_a, _ = model(first)
            logits_b, _ = model(second)
        self.assertTrue(torch.allclose(logits_a[:, :3], logits_b[:, :3], atol=1e-6))

    def test_model_rejects_invalid_sequence(self):
        model = NexusTinyLanguageModel(ModelConfig(vocab_size=8, block_size=8, d_model=16, n_heads=2, n_layers=1))
        with self.assertRaisesRegex(ValueError, "block_size"):
            model(torch.zeros((1, 9), dtype=torch.long))

    def test_model_config_rejects_non_integer_or_excessive_dimensions(self):
        with self.assertRaisesRegex(ValueError, "must be integers"):
            ModelConfig(vocab_size=20, block_size=16.5, d_model=32, n_heads=4, n_layers=2).validate()
        with self.assertRaisesRegex(ValueError, "block_size must be between"):
            ModelConfig(vocab_size=20, block_size=5000, d_model=32, n_heads=4, n_layers=2).validate()

    def test_generation_rejects_empty_or_invalid_token_inputs(self):
        model = NexusTinyLanguageModel(ModelConfig(vocab_size=12, block_size=8, d_model=16, n_heads=2, n_layers=1))
        with self.assertRaisesRegex(ValueError, "non-empty"):
            model.generate(torch.empty((1, 0), dtype=torch.long), max_new_tokens=1)
        with self.assertRaisesRegex(ValueError, "outside the model vocabulary"):
            model.generate(torch.tensor([[12]], dtype=torch.long), max_new_tokens=1)
        with self.assertRaisesRegex(ValueError, "integer between"):
            model.generate(torch.tensor([[1]], dtype=torch.long), max_new_tokens=1.5)

    def test_character_tokenizer_rejects_multi_codepoint_entries(self):
        with self.assertRaisesRegex(ValueError, "one Unicode code point"):
            CharacterTokenizer(["ab", "c"])

    def test_short_training_run_saves_random_init_checkpoint_and_report(self):
        with tempfile.TemporaryDirectory() as temp:
            result = train_model(DATA, MANIFEST, temp, steps=4, batch_size=4, eval_interval=2,
                                 block_size=48, d_model=16, n_heads=2, n_layers=1, seed=91)
            checkpoint = Path(temp) / "best.pt"
            report = Path(temp) / "training_report.json"
            self.assertTrue(checkpoint.is_file())
            self.assertTrue(report.is_file())
            self.assertEqual(result["initialized_from"], "random")
            self.assertIsNone(result["base_model"])
            self.assertEqual(result["training"]["steps_completed"], 4)
            self.assertGreater(result["training"]["parameter_count"], 0)

    def test_evaluator_rejects_changed_dataset(self):
        with tempfile.TemporaryDirectory() as temp:
            train_model(DATA, MANIFEST, temp, steps=2, batch_size=4, eval_interval=1,
                        block_size=48, d_model=16, n_heads=2, n_layers=1, seed=21)
            other = Path(temp) / "changed.txt"
            other.write_text(DATA.read_text(encoding="utf-8") + "extra", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "does not match"):
                evaluate_checkpoint(Path(temp) / "best.pt", other, MANIFEST)

    def test_checkpoint_can_be_evaluated(self):
        with tempfile.TemporaryDirectory() as temp:
            train_model(DATA, MANIFEST, temp, steps=3, batch_size=4, eval_interval=1,
                        block_size=48, d_model=16, n_heads=2, n_layers=1, seed=33)
            result = evaluate_checkpoint(Path(temp) / "best.pt", DATA, MANIFEST)
            self.assertEqual(result["initialized_from"], "random")
            self.assertTrue(result["same_dataset_as_training"])
            self.assertEqual(result["evaluation_mode"], "training_dataset_internal_split")
            self.assertIn("validation", result["metrics"])
            self.assertIn("not an assistant capability score", result["warning"])


if __name__ == "__main__":
    unittest.main(verbosity=2)
