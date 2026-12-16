# NEXUS Native Model Foundation — Core 0.9

## Official objective

NEXUS's long-term objective is to research, design, train and develop its own model from a documented initialization, training corpus and evaluation process. External AI providers are temporary integrations and research references, not the identity of NEXUS.

## Keep the platform and model separate

**NEXUS Platform** manages UI, goals, orchestration, research retrieval, memory, tools, execution permissions, checkpoints, logs and evaluation.

**NEXUS Model** contains the model architecture, tokenizer, parameter initialization, training data, optimizer, checkpoints, inference runtime and model card.

The platform calls models through a stable adapter contract. A future native model must be switchable into that contract without rebuilding the app. The external provider connector can remain available as a comparison baseline and development assistant.

## Model lineage classes

1. `native_from_scratch`: initialized without a pretrained base-model checkpoint; architecture, tokenizer and training lineage are recorded.
2. `adapted_external`: starts from a third-party model's weights and is customized through fine-tuning, adapters, continued pretraining or another documented method.
3. `external_provider`: accessed through a remote API; weights are not owned or controlled by NEXUS.

Never label an adapted or API model as a native-from-scratch NEXUS model.

## Core 0.9 prototype

`native_model/nexus_tiny/` implements a small, conventional decoder-only Transformer baseline and Unicode character tokenizer in PyTorch. This is an educational architecture based on established Transformer practice, not a novel NEXUS invention or a claim of a better architecture. Model parameters are initialized from random distributions in `NexusTinyLanguageModel._initialize`; no pretrained model is loaded. The training process uses an explicit dataset manifest, SHA-256 data fingerprint, train/validation split, fixed random seed, AdamW, gradient clipping, periodic evaluation and a checkpoint containing architecture/tokenizer/training provenance.

The included 80-step demo checkpoint has 111,872 trainable parameters and uses a 48-character vocabulary, 96-character context, width 64, four attention heads and two Transformer blocks. Its corpus is restricted to pipeline smoke testing. The generated output is poor, as expected. It is not a capable assistant model and must not be deployed as one.

## Data governance

Every future dataset must have a manifest containing: dataset ID, title, creator/source, source type, rights status, precise license, allowed uses, attribution, source URI where applicable, and SHA-256. The validator checks required fields, allowed-use declarations and file integrity. It cannot verify legal rights; a human must inspect the dataset's actual license and terms. Do not scrape private data or use data with unclear rights.

Keep a held-out validation/test set. Do not tune on final test examples. Record deduplication, language composition, filtering, contamination risks and data versions before serious training.

## Evaluation gates

1. Training code executes and saves a loadable checkpoint.
2. Loss is finite and trends downward on training data.
3. Held-out loss is computed using a consistent evaluation procedure.
4. Model generation and tokenizer round-trip work.
5. Checkpoint metadata proves random initialization and binds the training dataset hash.
6. A separate task suite evaluates useful behavior; next-token loss alone is not an assistant score.
7. Compare against simple baselines and permitted external models on identical inputs, with sample count, confidence/uncertainty, latency and compute cost.
8. Do not integrate a native model into Ask until quality, safety, latency and resource requirements pass a defined gate.

## Compute reality

The Android phone can be the control interface, but serious model training requires a suitable Python/PyTorch environment and enough CPU/GPU memory. The current smoke run used CPU and a tiny dataset. Before a larger run, inspect available free/low-cost compute, storage, data transfer, session limits and license/terms. Never upload private or restricted training data to a third-party notebook without checking its data policy.

## Research references

- PyTorch training tutorial: <https://docs.pytorch.org/tutorials/beginner/introyt/trainingyt.html>
- PyTorch TransformerEncoder API: <https://docs.pytorch.org/docs/stable/generated/torch.nn.TransformerEncoder.html>
- PyTorch installation selector: <https://pytorch.org/get-started/locally/>
- Hugging Face Datasets streaming: <https://huggingface.co/docs/datasets/en/stream>
- Hugging Face Tokenizers training overview: <https://huggingface.co/docs/tokenizers/index>

These are implementation references, not endorsements of a particular NEXUS model design. The first prototype intentionally uses a simple tokenizer to reduce dependencies and make the training path inspectable.


## Research boundary

Core 0.9 establishes that NEXUS can define, initialize, train, checkpoint and evaluate a very small model from random weights. It does not establish that the current architecture is original, competitive or useful as an assistant. A future research track must compare alternative architectures and training methods on documented datasets and held-out tasks before selecting a larger design.
