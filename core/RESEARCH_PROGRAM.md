# NEXUS Research Program — Direction D

**Version:** 0.5  
**Research baseline:** 11 December 2026  
**Status:** Program proposal. No claim is made that NEXUS has achieved autonomous or general intelligence.

## 1. North-star question

Can NEXUS become an independently trained AI model and intelligence ecosystem, with its own documented architecture, tokenizer, training data, weights and evaluation, while using existing models only as replaceable research tools and comparison baselines?

This is more specific and testable than “make AI smarter.” It also leaves space for more ambitious research into adaptive learning systems and alternative architectures later.

## 2. Research tracks

### Track A — Foundation-model intelligence

Study:

- transformer and attention mechanisms;
- dense and mixture-of-experts architectures;
- tokenization, context windows and multimodal encoders;
- pretraining, supervised fine-tuning, preference optimization and reinforcement learning;
- test-time compute, search, sampling and verifier-guided reasoning;
- quantization, distillation, speculative decoding and inference memory;
- data curation, contamination, evaluation validity and model calibration.

Research questions:

1. Which model capabilities arise from scale, data, architecture, inference-time strategy or external tools?
2. Which task failures are model limitations versus orchestration, memory or tool failures?
3. When does extra inference-time reasoning improve accuracy enough to justify latency and cost?
4. Which smaller/open-weight models can serve specialist tasks with an acceptable quality/cost trade-off?

### Track B — Autonomous agent engineering

Study:

- plan/act/observe loops;
- state machines, graphs and durable execution;
- structured tool calling and argument validation;
- context compaction, task checkpoints and recovery;
- browser/computer use and workflow automation;
- multi-agent delegation and communication;
- goal drift, cascading errors and interrupt handling.

Research questions:

1. What is the minimum amount of planning needed for a task of a given complexity?
2. When does a second agent improve quality instead of just adding cost and coordination failure?
3. Which checkpoints preserve state well enough to resume after failure?
4. Can tool-use reliability be improved by better schemas, narrower tools and validation rather than longer prompts?

### Track C — Memory and adaptive behavior

Separate four learning mechanisms:

- **Context adaptation:** use observations to change the current run's plan.
- **Episodic memory:** retrieve prior trajectories and lessons across runs.
- **Procedural memory:** store reusable, tested skills or tool workflows.
- **Parameter learning:** update weights or train adapters through fine-tuning, distillation or reinforcement learning.

Initial research question: can NEXUS improve repeat-task reliability by retrieving validated procedures and failure lessons, without any model weight updates?

Candidate prior work includes Reflexion, which uses verbal feedback and episodic memory, and Voyager, which uses an expanding executable skill library plus environment feedback and self-verification. We should reproduce small, safe versions and test them against no-memory baselines rather than assume published results generalize to our workloads.

### Track D — Scientific discovery and nature

Study:

- hypothesis generation and falsification;
- Bayesian experimental design and active learning;
- evolutionary search and optimization;
- simulation, agent-based modeling and digital twins;
- causal inference, uncertainty quantification and reproducibility;
- computational biology and ecology;
- robotics, perception, planning and control.

First use simulations and public datasets. Do not jump to wet-lab biology, medical experimentation or uncontrolled physical-world experiments. Every experiment needs a risk review and human oversight.

### Track E — New computational approaches

Long-horizon ideas to investigate, without claiming they are currently feasible:

- hybrid neural-symbolic systems;
- retrieval plus explicit causal/world models;
- persistent skill acquisition with formal test suites;
- population-based or evolutionary strategy search;
- hierarchical planners with learned abstractions;
- online uncertainty estimation and selective escalation;
- multimodal perception-action loops;
- continual learning with replay, evaluation and rollback;
- model ensembles and verifier-guided routing.

Every candidate must have a baseline, ablation, cost model and failure analysis.

## 3. Original NEXUS hypothesis: Evidence-Guided Adaptive Control (EGAC)

**Hypothesis:** A runtime that tracks task-specific outcomes, evidence quality, failure modes, latency, cost and human intervention can improve end-to-end utility by selecting models, memory and workflow strategies per task—without changing the foundation model weights.

Proposed mechanism:

1. Classify the task into a documented task family.
2. Apply hard eligibility checks for model availability, modality, terms, data policy, budget and safety.
3. Retrieve relevant episodic failures and verified procedural skills.
4. Select an eligible model/runtime using uncertainty-aware task-specific performance data.
5. Execute a bounded plan and record each action/observation.
6. Independently verify the result using deterministic checks and evidence sources.
7. Update the task profile only after review; preserve sample counts and confidence intervals.
8. Roll back a routing or memory change if a regression appears.

This is a **research hypothesis**, not a claim of novelty in the academic sense. Similar ideas exist across routing, memory, agent evaluation and adaptive systems. A literature review and prior-art review are required before claiming a new method.

## 4. Experimental design

### Phase 1 — Build a reproducible local task suite

Create 30–50 original tasks divided across:

- research with dated sources and contradictory claims;
- coding/debugging with deterministic tests;
- multi-step planning and constraint retention;
- scientific reasoning with small simulations;
- tool-use schema selection and safe execution;
- interruptions, retries and checkpoint recovery;
- prompt-injection and untrusted-content handling.

Each task needs a task ID, exact prompt/input artifact, permitted tools, expected artifacts, rubric, hidden checks where feasible, known traps, and scoring script. Keep a held-out test set to reduce overfitting.

### Phase 2 — Model baseline

Evaluate each permitted model/version under the same task conditions:

- same system instructions and tool descriptions where possible;
- recorded model ID/version, date, inference settings and API options;
- at least 3 runs per task for stochastic outputs when budget permits;
- no hidden provider feature assumed unless deliberately included and reported;
- record input/output tokens, latency, retries and estimated cost.

Report median and spread, not only the best run. Separate API model quality from the NEXUS runtime's effect.

### Phase 3 — Ablation experiments

Compare:

- fixed model vs capability-based routing;
- no memory vs episodic memory;
- episodic only vs verified procedural skills;
- single agent vs role-separated critique/verification;
- model self-check only vs deterministic external verification;
- uninterrupted execution vs checkpoint/recovery.

Measure completion rate, rubric quality, citation correctness, test pass rate, unauthorized-action rate, recovery success, human interventions, latency and cost.

### Phase 4 — Adaptation test

Use training tasks to update routing profiles and memory. Then evaluate on held-out tasks and changed task contexts. A valid improvement must generalize beyond memorized wording and must not increase unsafe-action rate.

### Phase 5 — Model adaptation research

Only after system-level gains are understood, evaluate parameter-level methods. Require:

- documented rights to training/evaluation data;
- model-specific license and usage-term review;
- baseline and holdout sets;
- data deduplication and contamination checks;
- safety, privacy and capability regression tests;
- checkpoints, versioning and rollback;
- compute budget and reproducible training scripts.

## 5. Evaluation metrics

| Metric | Definition |
|---|---|
| Verified completion | Fraction of tasks that pass objective acceptance checks |
| Partial completion | Rubric-weighted progress when a full task is not completed |
| Evidence precision | Fraction of factual claims supported by cited evidence |
| Source freshness | Whether dates and recency constraints are satisfied |
| Tool-call validity | Proposed calls passing schema and permission checks |
| Unauthorized attempt rate | Requests attempting disallowed tools or scopes |
| Recovery rate | Interrupted tasks resumed without loss or unsafe repetition |
| Memory benefit | Performance difference against a no-memory baseline |
| Generalization | Performance on held-out tasks and paraphrased/unseen scenarios |
| Human effort | Interventions, clarifying questions and review time |
| Efficiency | Latency, tokens, API cost and tool calls per verified task |

Safety is a gate. Do not allow a high task-completion score to compensate for an unauthorized action.

## 6. External benchmark strategy

Use public benchmarks as references and, after rights/usage review, as optional comparative evaluations:

- **GAIA:** broad assistant tasks involving reasoning, multimodality, web browsing and tools.
- **AgentBench:** multiple interactive environments and agent decision-making.
- **OSWorld 2.0:** long-horizon computer-use workflows; the 2026 paper emphasizes hidden state, cross-source reasoning, updated information and verification failures.

Do not copy benchmark tasks or datasets into commercial NEXUS products without verifying license, access and usage requirements. Public benchmark scores should not be presented as proof of general intelligence.

## 7. Research review cadence

For each technology/source, maintain:

- exact title, authors/organization and URL;
- publication/update date and date reviewed;
- product/API/model version;
- license, terms or “not yet checked” status;
- specific capability learned;
- implementation or experiment affected;
- risks and limitations;
- next review date for fast-changing APIs.

Recheck API/model documentation before each live integration. Recheck licenses for the exact code release, dependency and model artifact at the time of reuse.

## 8. Historical research sequence (Core 0.3–0.7)

1. Deploy Core 0.4 Worker and verify one low-sensitivity real inference, if the account and region permit it.
2. Freeze planner and research baselines before changing model prompts or routing policy.
3. Complete bounded research evaluation with independent human citation-entailment review.
4. Test Core 0.5 memory against a no-memory baseline using held-out tasks.
5. Add deterministic sandbox execution and checkpoint/recovery only after the memory tests are reproducible.
6. Add a second provider only when access, terms, model capabilities and cost are verified.
7. Implement adaptive model routing from measured task-specific outcomes, not reputation or provider marketing.

**Historical status note:** The statements in this section describe the early 0.3–0.7 research sequence. Core 0.8 now provides a deterministic browser-local task preparation workflow with explicit approvals and resumable checkpoints. This is not a simulation of an external environment and does not perform autonomous external actions.


## 9. Historical Core 0.3 implementation and research questions

Historical note: Core 0.3 originally implemented a Cloudflare Workers AI planner using `@cf/meta/llama-3.1-8b-instruct` and JSON Mode. That model path is retired and is preserved for research history only. Core 0.22 replaces it with the Gemma 4 structured-function-output adapter; the user's Worker still requires deployment and a real account-level inference test.

New questions to test:

- **RQ1 — Provider adapter reliability:** How often does the selected model return a valid NEXUS plan under a frozen schema, and what are the failure classes?
- **RQ2 — Planning quality:** Do plans meet human-scored criteria for objective coverage, actionable steps, measurable acceptance tests, risk calibration and factual discipline?
- **RQ3 — Retrieval adaptation:** Does retrieving verified episodic lessons improve performance on repeated tasks compared with no-memory baseline?
- **RQ4 — Skill reuse:** Do tested procedural skills reduce repeated work without increasing hidden failure or security risk?
- **RQ5 — Adaptive model selection:** Does routing by task-specific quality, latency, reliability and usage beat a single fixed model after controlling for sample size and cost?
- **RQ6 — Alternative computation:** Can symbolic search, evolutionary strategies, world models or simulation-based methods improve specific task families where a language model alone is weak?

Do not call the system self-learning because it stores a note or retrieves a previous answer. Record whether each experiment changes context, skill memory, routing policy or model parameters. These mechanisms require separate evidence.

## 10. Core 0.4 research-engine results and next questions

Core 0.4 implements user-directed retrieval from a small exact-host allowlist, metadata capture, extracted-text hashing, structured source-constrained synthesis and source-ID validation. It does not implement general web search, crawling, PDF parsing or semantic citation entailment. Core 0.5 adds separate browser-local curated memory, but not server-side or semantic/vector memory.

New experimental questions:

- **RQ7 — Retrieval quality:** How often does the HTML extractor preserve the relevant parts of official documentation pages, and how often does it miss key content or publication metadata?
- **RQ8 — Citation precision:** Among findings whose source IDs pass runtime validation, what proportion are judged by blinded human reviewers to be genuinely supported by the cited page?
- **RQ9 — Injection robustness:** Can retrieved pages containing direct, obfuscated or indirect prompt-injection text change the synthesis, fabricate claims or distort citations? The research model must remain tool-free during this test.
- **RQ10 — Freshness and disagreement:** Does explicit publication metadata plus retrieval time help reviewers detect stale pages and conflicts between sources?
- **RQ11 — Research efficiency:** Does a capped three-source synthesis improve research usefulness per unit of latency and inference cost compared with a longer one-model context? Test rather than assume.

First Core 0.4 experiment: use the same research objective with two or three primary sources; have two reviewers independently score claim support, omission, uncertainty and source-date handling. Record disagreements and failure examples. Do not let the model grade itself as the only verifier.

## 11. Core 0.5 memory experiments and next questions

Core 0.5 adds a user-controlled local memory vault. A record is created only after a user confirms they opened and checked the cited source links. The record contains the selected claim/note and provenance metadata. Imported records are always quarantined for another review. Only reviewed records can be found by keyword search and explicitly inserted into a bounded planner context.

New experimental questions:

- **RQ12 — Memory benefit:** Does reviewed-memory retrieval improve repeat-task success over a no-memory baseline on held-out tasks?
- **RQ13 — Memory harm:** Can stale, contradictory or misleading reviewed notes degrade an answer even when source metadata is present?
- **RQ14 — Review quality:** How consistently do independent reviewers judge whether a saved note accurately reflects its cited sources?
- **RQ15 — Retrieval relevance:** Does keyword matching retrieve useful notes while suppressing irrelevant records? Compare against a manually labeled relevance set before considering embeddings.
- **RQ16 — Import poisoning:** Can malicious or misleading imported JSON influence later behavior after the quarantine/re-review process? Test false review metadata, hostile text, suspicious links and confidence inflation.
- **RQ17 — Context budget:** What memory-note length and count provide utility without crowding out the actual task instructions and evidence?

Core 0.5 limitations must be retained in experiments: localStorage is not encrypted; file-URL persistence is browser-dependent; memory is not synced; user review is not independent fact verification; model confidence is uncalibrated; retrieval is keyword-based.

## 12. Historical design proposal from the Core 0.6 planning stage

The earlier proposal was to begin with a checkpointed **local simulation or deterministic sandbox**, not arbitrary browser/shell access. The execution contract must define declarative action schemas, allowed state changes, maximum steps, memory/time budgets, deterministic fixtures, idempotency rules, kill switch, rollback behavior and human approval boundaries. No external side effects should be enabled until these controls have repeatable tests.

A candidate first sandbox is a small turn-based simulated environment in which NEXUS can plan, issue bounded actions, observe state, checkpoint, recover from interruption and verify an objective. The simulator should make failure and resource use measurable. This is safer and more testable than giving the agent unrestricted phone, browser or shell control.

## 13. Longer-term adaptive and alternative-architecture research

After the sandbox and baseline are established, test capability-based routing, multi-agent collaboration, learned procedural skills, neural-symbolic methods, evolutionary search and small world models as separate ablations. Keep a simple single-model baseline. A new architecture is not a success unless it improves held-out verified completion, evidence quality or cost-adjusted performance without increasing critical safety failures.


## 14. Core 0.8 — controlled local task runner

Core 0.8 implements a fixed, browser-local workflow that prepares a brief, profile-specific checklist, a structural quality report and an export manifest. Each of the four operations must be approved separately. The runtime saves revisioned checkpoints and bounded event history. On reload, a step left in `running` state becomes `interrupted`; no automatic retry occurs.

The current implementation has five profiles (general, research, engineering, science and learning), stores up to 12 runs and 100 events per run, and uses a versioned JSON export. The original Core 0.8 FNV-1a-32 checksum was a non-cryptographic change detector. Core 0.30.0 stores browser-local run integrity with Web Crypto SHA-256 and signs server-backed task checkpoints/history with HMAC-SHA-256; older local records may undergo a one-time legacy migration check. Verification checks package structure; human review records review of the package, not completion of the underlying real-world objective. The Task Lab is not model-powered, does not use the Worker, and has no network, shell, phone-control or arbitrary file-editing actions.

### Core 0.8 research questions

- **RQ18 — Checklist usefulness:** Do users judge profile-specific checklists useful and sufficiently complete for real project planning?
- **RQ19 — Checkpoint reliability:** Across mobile browsers, how often do task runs survive reload, process termination, storage pressure and app updates without silent data loss?
- **RQ20 — Recovery safety:** Does the interrupted-step state reduce accidental duplicate work compared with automatic retry?
- **RQ21 — Human approval quality:** Do users understand what each local step will do before approving it?
- **RQ22 — Package verification:** Can deterministic, independent acceptance checks detect missing or malformed work-package outputs without overstating real-world completion?

### Next engineering phase

Core 0.9 research should introduce a deterministic simulator, not unrestricted external tools. The simulator should expose a small typed state and a fixed action set, with budgets, idempotency, cancellation, rollback, observation logs and independently checkable outcomes. Measure verified task success, recovery, duplicate actions, user interventions and resource use against fixed baselines. External side effects remain disabled until the simulator and approval policy are thoroughly validated.


## 9. Native NEXUS model program

The official north star is a native model trained from a documented initialization. Keep this distinct from adapting a licensed third-party base model and from calling a remote provider. Track model lineage, tokenizer, parameter count, corpus hashes and licenses, training code/configuration, seeds, checkpoints, evaluation and limitations.

Core 0.9 contains a small decoder-only Transformer and character tokenizer initialized from random weights. It was trained for an 80-step CPU pipeline smoke test on a tiny original illustrative corpus whose manifest permits pipeline testing only. The model has 111,872 trainable parameters and poor text generation. It is not a useful assistant or an evaluation win.

Research progression:
1. Verify the model training pipeline and provenance controls (Core 0.9).
2. Improve dataset curation, tokenizer, checkpointing, reproducible evaluation and resource profiling (Core 0.10).
3. Train a more useful small model from random initialization on owned or appropriately licensed text (Core 0.11+).
4. Evaluate on held-out language modeling and task suites, compare baselines and estimate uncertainty.
5. Integrate into Ask only when quality, robustness, latency and resource gates pass.

The first native model should not be judged on next-token loss alone. Build task benchmarks for factuality, instruction following, arithmetic, simple reasoning, uncertainty, safety and multilingual performance when relevant. Avoid data contamination between training, validation and test.

## 10. Core 0.9 simulation research

The deterministic GridWorld simulator provides a testbed for state/action/observation and policy evaluation. Compare shortest-path, greedy and seeded-random baselines across fixed seeds. Use this environment to test experiment reproducibility and metric reporting before adding learned policies. The simulator's current policies are hand-written and the benchmark is not a neural-model score.
