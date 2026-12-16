from __future__ import annotations

import hashlib
import json
import sys
import tempfile
import threading
import unittest
from http.server import ThreadingHTTPServer
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

NATIVE = Path(__file__).resolve().parents[1]
PROJECT = NATIVE.parent
sys.path.insert(0, str(NATIVE))
sys.path.insert(0, str(PROJECT))

import torch

# These fixtures train tiny CPU-only models. Limit PyTorch's default machine-wide
# thread pool so chained CI suites cannot oversubscribe constrained runners.
torch.set_num_threads(1)

from nexus_lm_v019.approval import create_attestation
from nexus_lm_v019.data import DatasetContractError, load_prepared_dataset
from nexus_lm_v019.evaluate import evaluate_checkpoint
from nexus_lm_v019.generate import generate
from nexus_lm_v019.model import ModelConfig, NexusLanguageModel, count_parameters
from nexus_lm_v019.serve import Runtime, is_loopback_host, make_handler
from nexus_lm_v019.tokenizer import BOS_ID, BYTE_OFFSET, CHAR_OFFSET, EOS_ID, HybridUnicodeByteTokenizer
from nexus_lm_v019.trainer import train_model
from nexus_tiny.v014.dataset_readiness import prepare_dataset


def synthetic_record(index: int) -> str:
    subjects = ["amber river", "quiet engine", "silver orchard", "copper signal", "hidden valley", "blue lantern", "patient robot", "distant planet", "forest archive", "curious scientist", "violet harbor", "winter garden"]
    actions = ["measures changing patterns", "records careful observations", "compares several outcomes", "stores verified examples", "tests a new hypothesis", "maps unusual signals", "checks the measured result", "revises its working model", "tracks a repeated process", "summarizes a small experiment", "observes a stable cycle", "labels the collected sample"]
    objects = ["under soft morning light", "beside an old research station", "during a controlled simulation", "inside a quiet laboratory", "across a distant coastline", "through a sequence of trials", "near a mountain observatory", "within a documented study", "after a careful review", "using a fixed random seed", "along a narrow forest path", "beneath a clear night sky"]
    a = subjects[index % len(subjects)]
    b = actions[(index * 5 + 3) % len(actions)]
    c = objects[(index * 7 + 2) % len(objects)]
    suffix = ["The record is synthetic and intended only for reproducible software tests.",
              "No personal data or external source material is included in this example.",
              "The experiment stores its source group so that data splits remain separate."][index % 3]
    burmese = [" မြန်မာစာ စမ်းသပ်မှုအတွက် စာသားလည်း ပါဝင်သည်။", " စမ်းသပ်ချက်ကို မှတ်တမ်းတင်ပြီး ရလဒ်ကို စစ်ဆေးသည်။", " အချက်အလက်ကို အုပ်စုအလိုက် ခွဲထားသည်။"][index % 3]
    return f"{a} {b} {c}. Run identifier {index} belongs to an isolated document group. {suffix}{burmese}"


class DatasetFixture:
    def __init__(self, base: Path):
        self.base = base
        self.input = base / "synthetic.jsonl"
        self.sources = base / "sources.json"
        self.prepared = base / "prepared"
        source = {
            "schema": "nexus-source-registry-v014",
            "sources": [{
                "source_id": "synthetic-qa",
                "title": "NEXUS synthetic QA corpus",
                "source_type": "synthetic",
                "rights_status": "synthetic",
                "license": "NEXUS-INTERNAL-SYNTHETIC-QA",
                "attribution": "Generated in unit tests; not a real training corpus.",
                "allowed_uses": ["model-training"],
            }],
        }
        self.sources.write_text(json.dumps(source, ensure_ascii=False, indent=2), encoding="utf-8")
        with self.input.open("w", encoding="utf-8") as stream:
            for i in range(42):
                row = {"id": f"doc-{i:03d}", "group_id": f"group-{i:03d}",
                       "source_id": "synthetic-qa", "text": synthetic_record(i)}
                stream.write(json.dumps(row, ensure_ascii=False) + "\n")
        result = prepare_dataset(self.input, self.sources, self.prepared,
                                 dataset_id="nexus-v019-synthetic-qa", title="Synthetic QA corpus",
                                 seed=17, min_characters=40, near_duplicate_threshold=1.0)
        if result["status"] == "BLOCKED":
            raise RuntimeError(f"test fixture unexpectedly blocked: {result['report']['blockers']}")
        create_attestation(self.prepared, reviewer="NEXUS automated test suite",
                           rights_reviewed=True, quality_flags_reviewed=True,
                           quarantine_reviewed=True, near_duplicates_reviewed=True,
                           approved_for_training=True)


class TokenizerTests(unittest.TestCase):
    def test_round_trip_english_and_burmese(self):
        text = "Hello, NEXUS! မင်္ဂလာပါ။ စမ်းသပ်မှု ၁၂၃"
        tokenizer = HybridUnicodeByteTokenizer.fit([text])
        self.assertEqual(tokenizer.decode(tokenizer.encode(text)), text)

    def test_unseen_character_uses_utf8_byte_fallback(self):
        tokenizer = HybridUnicodeByteTokenizer.fit(["English and မြန်မာ"])
        ids = tokenizer.encode("雪")
        self.assertTrue(all(BYTE_OFFSET <= token < CHAR_OFFSET for token in ids))
        self.assertEqual(tokenizer.decode(ids), "雪")

    def test_special_tokens_are_added_and_skipped(self):
        tokenizer = HybridUnicodeByteTokenizer.fit(["abc"])
        ids = tokenizer.encode("abc", add_bos=True, add_eos=True)
        self.assertEqual(ids[0], BOS_ID)
        self.assertEqual(ids[-1], EOS_ID)
        self.assertEqual(tokenizer.decode(ids), "abc")

    def test_vocab_is_fit_only_from_supplied_text(self):
        tokenizer = HybridUnicodeByteTokenizer.fit(["abc"])
        self.assertNotIn("z", tokenizer._char_to_id)
        self.assertEqual(tokenizer.decode(tokenizer.encode("z")), "z")

    def test_tokenizer_round_trip_serialization(self):
        tokenizer = HybridUnicodeByteTokenizer.fit(["abc မြန်မာ"])
        restored = HybridUnicodeByteTokenizer.from_dict(tokenizer.to_dict())
        self.assertEqual(restored.to_dict(), tokenizer.to_dict())

    def test_tokenizer_rejects_duplicate_characters(self):
        with self.assertRaisesRegex(ValueError, "duplicates"):
            HybridUnicodeByteTokenizer(["a", "a"])

    def test_tokenizer_rejects_unsorted_characters(self):
        with self.assertRaisesRegex(ValueError, "sorted"):
            HybridUnicodeByteTokenizer(["b", "a"])

    def test_tokenizer_rejects_invalid_token_id(self):
        tokenizer = HybridUnicodeByteTokenizer.fit(["abc"])
        with self.assertRaisesRegex(ValueError, "outside"):
            tokenizer.decode([999999])

    def test_tokenizer_rejects_non_string_text(self):
        tokenizer = HybridUnicodeByteTokenizer.fit(["abc"])
        with self.assertRaises(TypeError):
            tokenizer.encode(123)


class ModelTests(unittest.TestCase):
    def tiny_model(self):
        config = ModelConfig(vocab_size=300, block_size=32, d_model=32, n_heads=4, n_layers=1, dropout=0.0)
        return NexusLanguageModel(config)

    def test_forward_shape_and_finite_loss(self):
        model = self.tiny_model()
        ids = torch.randint(0, 300, (2, 16))
        logits, loss = model(ids, ids)
        self.assertEqual(tuple(logits.shape), (2, 16, 300))
        self.assertTrue(torch.isfinite(loss))

    def test_parameter_count_positive(self):
        self.assertGreater(count_parameters(self.tiny_model()), 0)

    def test_input_cannot_exceed_block_size(self):
        model = self.tiny_model()
        with self.assertRaisesRegex(ValueError, "block_size"):
            model(torch.ones((1, 33), dtype=torch.long))

    def test_input_tokens_must_be_in_vocabulary(self):
        model = self.tiny_model()
        with self.assertRaisesRegex(ValueError, "outside"):
            model(torch.tensor([[300]]))

    def test_invalid_targets_rejected(self):
        model = self.tiny_model()
        with self.assertRaisesRegex(ValueError, "same shape"):
            model(torch.ones((1, 4), dtype=torch.long), torch.ones((1, 3), dtype=torch.long))

    def test_causal_attention_does_not_leak_future_tokens(self):
        torch.manual_seed(19)
        model = self.tiny_model().eval()
        a = torch.tensor([[4, 5, 6, 7, 8, 9]])
        b = torch.tensor([[4, 5, 6, 100, 101, 102]])
        with torch.no_grad():
            logits_a, _ = model(a)
            logits_b, _ = model(b)
        self.assertTrue(torch.allclose(logits_a[:, :3], logits_b[:, :3], atol=1e-6))

    def test_token_embeddings_are_weight_tied(self):
        model = self.tiny_model()
        self.assertIs(model.token_embedding.weight, model.lm_head.weight)

    def test_generation_rejects_empty_input(self):
        model = self.tiny_model()
        with self.assertRaisesRegex(ValueError, "non-empty"):
            model.generate(torch.empty((1, 0), dtype=torch.long))

    def test_generation_returns_valid_shape(self):
        model = self.tiny_model().eval()
        result = model.generate(torch.tensor([[1, 4, 5]]), max_new_tokens=3, temperature=1.0, top_k=10)
        self.assertEqual(result.shape[0], 1)
        self.assertGreaterEqual(result.shape[1], 4)

    def test_model_config_rejects_invalid_dimensions(self):
        with self.assertRaisesRegex(ValueError, "divisible"):
            ModelConfig(vocab_size=300, block_size=32, d_model=32, n_heads=3, n_layers=1).validate()


class DataAndTrainingTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.base = Path(self.temp.name)
        self.fixture = DatasetFixture(self.base)

    def tearDown(self):
        self.temp.cleanup()

    def config_kwargs(self):
        return dict(steps=2, batch_size=2, grad_accum=1, learning_rate=3e-4,
                    seed=123, device_name="cpu", block_size=32, d_model=32,
                    n_heads=4, n_layers=1, dropout=0.0, eval_interval=1,
                    eval_batches=1, warmup_steps=0)

    def test_prepared_dataset_has_non_overlapping_groups(self):
        loaded = load_prepared_dataset(self.fixture.prepared)
        self.assertEqual(len(loaded["splits"]), 3)
        self.assertFalse(loaded["groups"]["train"] & loaded["groups"]["validation"])
        self.assertFalse(loaded["groups"]["train"] & loaded["groups"]["test"])

    def test_missing_approval_blocks_training(self):
        approval = self.fixture.prepared / "human_review_attestation.json"
        payload = json.loads(approval.read_text(encoding="utf-8"))
        approval.unlink()
        with self.assertRaisesRegex(DatasetContractError, "attestation is required"):
            load_prepared_dataset(self.fixture.prepared)
        approval.write_text(json.dumps(payload), encoding="utf-8")

    def test_modified_report_invalidates_attestation(self):
        report = self.fixture.prepared / "dataset_readiness_report.json"
        report.write_text(report.read_text(encoding="utf-8") + "\n", encoding="utf-8")
        with self.assertRaisesRegex(DatasetContractError, "report changed"):
            load_prepared_dataset(self.fixture.prepared)

    def test_modified_split_invalidates_manifest_hash(self):
        train = self.fixture.prepared / "train.jsonl"
        train.write_text(train.read_text(encoding="utf-8") + "\n", encoding="utf-8")
        with self.assertRaisesRegex(DatasetContractError, "SHA-256"):
            load_prepared_dataset(self.fixture.prepared)

    def test_training_requires_all_explicit_review_flags(self):
        with self.assertRaisesRegex(ValueError, "all four review"):
            create_attestation(self.fixture.prepared, reviewer="tester",
                rights_reviewed=True, quality_flags_reviewed=False,
                quarantine_reviewed=True, near_duplicates_reviewed=True,
                approved_for_training=True)

    def test_training_produces_best_last_and_reports(self):
        out = self.base / "run"
        result = train_model(self.fixture.prepared, out, **self.config_kwargs())
        self.assertTrue((out / "best.pt").is_file())
        self.assertTrue((out / "last.pt").is_file())
        self.assertTrue((out / "training_report.json").is_file())
        self.assertTrue((out / "test_evaluation.json").is_file())
        self.assertEqual(result["report"]["initialized_from"], "random")
        self.assertFalse(result["evaluation"]["test_used_for_checkpoint_selection"])
        self.assertGreater(result["report"]["parameter_count"], 0)

    def test_training_cannot_overwrite_existing_run_without_resume(self):
        out = self.base / "run"
        train_model(self.fixture.prepared, out, **self.config_kwargs())
        with self.assertRaisesRegex(FileExistsError, "choose a new run directory"):
            train_model(self.fixture.prepared, out, **self.config_kwargs())

    def test_training_resume_continues_from_last_checkpoint(self):
        out = self.base / "run"
        train_model(self.fixture.prepared, out, **self.config_kwargs())
        kwargs = self.config_kwargs()
        kwargs["steps"] = 3
        result = train_model(self.fixture.prepared, out, resume=out / "last.pt", **kwargs)
        self.assertEqual(result["report"]["resumed_from_step"], 2)
        self.assertEqual(result["report"]["steps_completed"], 3)

    def test_resume_rejects_changed_optimizer_batch_configuration(self):
        out = self.base / "run"
        train_model(self.fixture.prepared, out, **self.config_kwargs())
        kwargs = self.config_kwargs()
        kwargs["steps"] = 3
        kwargs["batch_size"] = 3
        with self.assertRaisesRegex(ValueError, "training configuration changed"):
            train_model(self.fixture.prepared, out, resume=out / "last.pt", **kwargs)

    def test_evaluator_rejects_changed_human_approval(self):
        out = self.base / "run"
        train_model(self.fixture.prepared, out, **self.config_kwargs())
        create_attestation(self.fixture.prepared, reviewer="a different reviewer",
            rights_reviewed=True, quality_flags_reviewed=True,
            quarantine_reviewed=True, near_duplicates_reviewed=True,
            approved_for_training=True)
        with self.assertRaisesRegex(ValueError, "training approval"):
            evaluate_checkpoint(out / "best.pt", self.fixture.prepared, device_name="cpu", batches=1)

    def test_resume_rejects_different_dataset(self):
        out = self.base / "run"
        train_model(self.fixture.prepared, out, **self.config_kwargs())
        other_dir = self.base / "other"
        # Copy and modify split content while updating manifests/approval through a fresh prep.
        input2 = self.base / "other.jsonl"
        with input2.open("w", encoding="utf-8") as stream:
            for i in range(42):
                row = {"id": f"other-{i:03d}", "group_id": f"other-group-{i:03d}",
                       "source_id": "synthetic-qa", "text": synthetic_record(i) + " A separate dataset."}
                stream.write(json.dumps(row, ensure_ascii=False) + "\n")
        prepare_dataset(input2, self.fixture.sources, other_dir,
                        dataset_id="nexus-v019-other-qa", title="Other QA corpus",
                        seed=19, min_characters=40, near_duplicate_threshold=1.0)
        create_attestation(other_dir, reviewer="tester", rights_reviewed=True,
                           quality_flags_reviewed=True, quarantine_reviewed=True,
                           near_duplicates_reviewed=True, approved_for_training=True)
        kwargs = self.config_kwargs()
        kwargs["steps"] = 3
        with self.assertRaisesRegex(ValueError, "fingerprint"):
            train_model(other_dir, out, resume=out / "last.pt", **kwargs)

    def test_evaluator_rechecks_frozen_test_split_hash(self):
        out = self.base / "run"
        result = train_model(self.fixture.prepared, out, **self.config_kwargs())
        report = evaluate_checkpoint(out / "best.pt", self.fixture.prepared, device_name="cpu", batches=1)
        self.assertEqual(report["test_split_sha256"], result["evaluation"]["test_split_sha256"])
        self.assertFalse(report["test_used_for_checkpoint_selection"])

    def test_evaluator_rejects_changed_dataset_manifest(self):
        out = self.base / "run"
        train_model(self.fixture.prepared, out, **self.config_kwargs())
        manifest = self.fixture.prepared / "dataset.manifest.json"
        obj = json.loads(manifest.read_text(encoding="utf-8"))
        obj["title"] = "Tampered"
        manifest.write_text(json.dumps(obj), encoding="utf-8")
        with self.assertRaisesRegex(DatasetContractError, "attestation is stale"):
            evaluate_checkpoint(out / "best.pt", self.fixture.prepared, device_name="cpu", batches=1)

    def test_generator_loads_best_checkpoint(self):
        out = self.base / "run"
        train_model(self.fixture.prepared, out, **self.config_kwargs())
        result = generate(out / "best.pt", "NEXUS", max_new_tokens=4, temperature=0.8, top_k=10, device_name="cpu")
        self.assertIn("model_id", result)
        self.assertIn("warning", result)
        self.assertIsInstance(result["text"], str)

    def test_cli_configuration_rejects_invalid_gradient_accumulation(self):
        with self.assertRaisesRegex(ValueError, "grad_accum"):
            train_model(self.fixture.prepared, self.base / "run", grad_accum=0, **{k:v for k,v in self.config_kwargs().items() if k != "grad_accum"})


class FakeRuntime:
    def __init__(self):
        class C:
            vocab_size = 300
        class M:
            config = C()
        self.model = M()
        self.payload = {"model_id": "fake-nexus-test"}

    def complete(self, messages, *, max_tokens, temperature, top_k):
        return "tested response", 7, 2


class LocalServerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.api_key = "nexus-test-api-key-0123456789abcdef"
        cls.server = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(FakeRuntime(), cls.api_key))
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()
        cls.base_url = f"http://127.0.0.1:{cls.server.server_port}"

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join(timeout=2)

    def test_handler_rejects_weak_api_key(self):
        with self.assertRaisesRegex(ValueError, "at least 24 characters"):
            make_handler(FakeRuntime(), "too-short")

    def test_health_endpoint(self):
        with urlopen(self.base_url + "/health", timeout=2) as response:
            payload = json.loads(response.read())
        self.assertEqual(payload["status"], "ok")

    def test_openai_compatible_chat_completion_shape(self):
        body = json.dumps({"messages": [{"role": "user", "content": "Hello"}], "max_tokens": 8}).encode()
        req = Request(self.base_url + "/v1/chat/completions", data=body, headers={"Content-Type": "application/json", "Authorization": f"Bearer {self.api_key}"})
        with urlopen(req, timeout=2) as response:
            payload = json.loads(response.read())
        self.assertEqual(payload["object"], "chat.completion")
        self.assertEqual(response.headers.get("Cache-Control"), "no-store")
        self.assertEqual(payload["choices"][0]["message"]["content"], "tested response")
        self.assertEqual(payload["usage"], {"prompt_tokens": 7, "completion_tokens": 2, "total_tokens": 9})

    def test_chat_endpoint_requires_bearer_authentication(self):
        body = json.dumps({"messages": [{"role": "user", "content": "Hello"}]}).encode()
        req = Request(self.base_url + "/v1/chat/completions", data=body,
                      headers={"Content-Type": "application/json"})
        with self.assertRaises(HTTPError) as caught:
            urlopen(req, timeout=2)
        self.assertEqual(caught.exception.code, 401)

    def test_chat_endpoint_rejects_wrong_bearer_token(self):
        body = json.dumps({"messages": [{"role": "user", "content": "Hello"}]}).encode()
        req = Request(self.base_url + "/v1/chat/completions", data=body,
                      headers={"Content-Type": "application/json", "Authorization": "Bearer wrong-token-that-is-long-enough"})
        with self.assertRaises(HTTPError) as caught:
            urlopen(req, timeout=2)
        self.assertEqual(caught.exception.code, 401)

    def test_chat_endpoint_rejects_non_json_content_type(self):
        body = b'{"messages":[{"role":"user","content":"Hello"}]}'
        req = Request(self.base_url + "/v1/chat/completions", data=body,
                      headers={"Content-Type": "text/plain", "Authorization": f"Bearer {self.api_key}"})
        with self.assertRaises(HTTPError) as caught:
            urlopen(req, timeout=2)
        self.assertEqual(caught.exception.code, 415)

    def test_chat_endpoint_rejects_unsupported_role(self):
        body = json.dumps({"messages": [{"role": "tool", "content": "run"}]}).encode()
        req = Request(self.base_url + "/v1/chat/completions", data=body, headers={"Content-Type": "application/json", "Authorization": f"Bearer {self.api_key}"})
        with self.assertRaises(HTTPError) as caught:
            urlopen(req, timeout=2)
        self.assertEqual(caught.exception.code, 400)

    def test_chat_endpoint_rejects_streaming_and_tools_as_unimplemented(self):
        for extra in ({"stream": True}, {"tools": [{"type": "function"}]}):
            body = json.dumps({"messages": [{"role": "user", "content": "x"}], **extra}).encode()
            req = Request(self.base_url + "/v1/chat/completions", data=body, headers={"Content-Type": "application/json", "Authorization": f"Bearer {self.api_key}"})
            with self.assertRaises(HTTPError) as caught:
                urlopen(req, timeout=2)
            self.assertEqual(caught.exception.code, 400)

    def test_chat_endpoint_rejects_non_finite_temperature(self):
        body = b'{"messages":[{"role":"user","content":"x"}],"temperature":NaN}'
        req = Request(self.base_url + "/v1/chat/completions", data=body, headers={"Content-Type": "application/json", "Authorization": f"Bearer {self.api_key}"})
        with self.assertRaises(HTTPError) as caught:
            urlopen(req, timeout=2)
        self.assertEqual(caught.exception.code, 400)

    def test_host_binding_guard_defaults_to_loopback(self):
        self.assertTrue(is_loopback_host("127.0.0.1"))
        self.assertTrue(is_loopback_host("localhost"))
        self.assertFalse(is_loopback_host("0.0.0.0"))
        self.assertFalse(is_loopback_host("192.0.2.1"))

    def test_unknown_endpoint_returns_404(self):
        with self.assertRaises(HTTPError) as caught:
            urlopen(self.base_url + "/unknown", timeout=2)
        self.assertEqual(caught.exception.code, 404)


if __name__ == "__main__":
    unittest.main(verbosity=2)


class RealCheckpointInferenceIntegrationTests(unittest.TestCase):
    def test_real_checkpoint_is_served_over_openai_compatible_subset(self):
        with tempfile.TemporaryDirectory() as temp:
            base = Path(temp)
            fixture = DatasetFixture(base)
            out = base / "trained-run"
            kwargs = dict(steps=1, batch_size=2, grad_accum=1, learning_rate=3e-4,
                          seed=123, device_name="cpu", block_size=32, d_model=32,
                          n_heads=4, n_layers=1, dropout=0.0, eval_interval=1,
                          eval_batches=1, warmup_steps=0)
            result = train_model(fixture.prepared, out, **kwargs)
            runtime = Runtime(result["checkpoint"], "cpu")
            api_key = "nexus-real-checkpoint-api-key-0123456789"
            server = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(runtime, api_key))
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                body = json.dumps({"messages": [{"role": "user", "content": "Hello NEXUS"}],
                                   "max_tokens": 3, "temperature": 0.8, "top_k": 5}).encode()
                req = Request(f"http://127.0.0.1:{server.server_port}/v1/chat/completions",
                              data=body, headers={"Content-Type": "application/json", "Authorization": f"Bearer {api_key}"})
                with urlopen(req, timeout=10) as response:
                    payload = json.loads(response.read())
                self.assertEqual(payload["model"], result["report"]["model_id"])
                self.assertIsInstance(payload["choices"][0]["message"]["content"], str)
                self.assertIn("experimental base language model", payload["nexus_warning"])
            finally:
                server.shutdown()
                server.server_close()
                thread.join(timeout=2)
