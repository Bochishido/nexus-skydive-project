# NEXUS Architecture — Core 0.9

## 1. Product thesis

NEXUS's ultimate product goal is an independently developed AI model trained from a documented initialization, dataset lineage and evaluation pipeline, together with the application and intelligence ecosystem that operates it. The near-term platform is model-agnostic so external models can serve as temporary research/development tools and comparison baselines. External provider access does not make those models NEXUS-owned.

Keep two deliverables separate: **NEXUS Platform** (UI, orchestration, memory, research, tools, permissions, execution and evaluation) and **NEXUS Model** (architecture, tokenizer, initialized weights, training data, optimizer, checkpoints, inference and model card). A future native model must connect through a stable model adapter without requiring the app to be rebuilt.

Model lineage must be explicit: `native_from_scratch`, `adapted_external`, or `external_provider`. Never label a fine-tuned third-party checkpoint or remote API model as a native-from-scratch NEXUS model. The current native prototype is a tiny educational model, not a capable assistant.

## 2. Runtime components

```text
User / Goal API
      │
      ▼
Goal interpreter ──► task contract (goal, constraints, success criteria)
      │
      ▼
Planner / scheduler ──► typed task graph + dependencies + budgets + stop rules
      │
      ▼
Evidence-guided model router ──► provider adapter(s)
      │                             │
      │                             ▼
      │                       normalized output
      │                             │
      ▼                             ▼
Policy controller ◄──── proposed tool calls / content
      │
      ├── deny / ask human / allow bounded operation
      │
      ▼
Tool gateway ──► isolated executors / retrieval / simulator
      │
      ▼
Observation + artifact store + provenance log
      │
      ▼
Verifier / evaluator ──► accept / reject / retry / escalate
      │
      ▼
Memory system ──► episodic traces / semantic knowledge / procedural skills
      │
      └──────────── feedback to planner and model router
```

### A. Goal interpreter

Convert natural language into a task contract:

- objective and non-goals;
- deliverables;
- constraints and permissions;
- success criteria and verification methods;
- risk class and budget;
- missing information that requires a user question.

Do not let model-generated interpretation grant new permissions.

### B. Planner and scheduler

Represent work as a task graph, not only a flat list. Each task should include `id`, `description`, `dependsOn`, `requiredCapabilities`, `risk`, `budget`, `deadline`, `acceptanceChecks`, and `state`. The scheduler should support retry limits, dependency failure handling, pause/resume, and explicit stop conditions.

### C. Model router

Select only among providers that are actually available and permitted. First apply hard filters: modality support, tool support, license/terms, region, budget, data policy, and safety restrictions. Then rank eligible providers using measured data for the task family.

A future scoring function can be:

`utility(model, task) = wq·quality + we·evidence + wr·reliability − wl·latency − wc·cost − wh·human_work`

Safety is a hard eligibility gate, not a small negative weight. Scores must include sample count and uncertainty. A provider with two successful runs must not be treated as definitively better than one with twenty.

### D. Provider adapters

Each adapter converts NEXUS messages and tool definitions into a provider-specific request, calls the provider through a secure backend, and converts its response into the common NEXUS response contract.

The adapter does **not** execute tools, decide user authorization, store secrets in the browser, or decide that work is complete. Provider-specific differences include message formats, structured tool-call blocks, parallel calls, refusal states, token usage, stream events and error types.

### E. Tool gateway and executor

The model returns a proposed operation. The runtime must then:

1. verify the tool name is registered and allowlisted;
2. validate arguments against the full JSON Schema;
3. check the requesting agent's identity and permission scope;
4. check data classification, policy, budget and idempotency;
5. ask the user for approval where required;
6. execute in the narrowest available sandbox or service account;
7. record the exact arguments, result, actor, time and policy decision.

A simple string allowlist is only an early preflight check. It is not production authorization or JSON Schema validation.

### F. Memory architecture

Keep four logically separate stores:

- **Working memory:** active task state, transient scratch data and current context.
- **Episodic memory:** timestamped task trajectories, actions, outcomes, errors, evidence and user feedback.
- **Semantic memory:** curated facts and knowledge with source URL, publication date, retrieval date, confidence, version and contradiction links.
- **Procedural memory / skill library:** reusable workflows or code only after validation, versioning, permission review and tests.

Memory writes require provenance and a confidence/verification label. Retrieved memories are untrusted inputs: memory can be stale, wrong or poisoned. Support corrections, expiry and deletion.

### G. Evaluator and verifier

Use deterministic checks first: tests, compilers, schema validation, arithmetic checks, source matching, simulation outputs and artifact inspection. A second model may critique an output, but model agreement is not independent proof. High-impact conclusions require human review or an appropriate external authority.

### H. Governance

Core security controls:

- least privilege and per-tool permission scopes;
- server-side credentials and secret rotation;
- prompt-injection isolation for retrieved content;
- human approval for external, irreversible, destructive, financial or privacy-sensitive actions;
- per-task and per-day token, money, time and tool-call budgets;
- loop/recursion limits and a kill switch;
- immutable audit events and resumable checkpoints;
- dependency, model, skill and tool supply-chain review.

## 3. Learning ladder

NEXUS must not conflate different kinds of adaptation:

1. **Prompt/context adaptation:** change task instructions during a run. No persistent learning.
2. **Episodic retrieval:** remember prior trajectories and retrieve relevant successes/failures. Model weights unchanged.
3. **Procedural skill acquisition:** store a verified reusable procedure, with tests and permissions. Model weights unchanged.
4. **Router/policy adaptation:** adjust model or tool selection using measured evaluation outcomes. Runtime policy changes, not foundation-model weights.
5. **Parameter adaptation:** fine-tuning, preference optimization, distillation, adapters or other training. Requires legal data rights, compute, evaluation, rollback and release controls.
6. **New architecture research:** investigate alternative learning systems, world models, causal models, search, memory substrates, evolutionary methods or hybrids. Treat as research hypotheses until demonstrated.

Core 0.3 introduced one server-side Workers AI planner adapter. That historical release did not implement persistent model learning or autonomous tool execution; Core 0.4 adds bounded source retrieval, but still does not implement either capability.

## 4. Why not begin with a multi-agent swarm?

Multi-agent orchestration adds handoff errors, repeated context, token cost, coordination overhead and attack surface. Start with one model behind clear roles or a single orchestrator. Add separate agents only when an ablation study shows improvement over a single-agent baseline after accounting for cost, latency and failure rates.

## 5. Deployment progression

- Static browser UI: safe project dashboard and offline tests only.
- Small server backend: model adapters, secret handling, quotas, logs and user authentication.
- Queue/checkpoint store: resumable long-running tasks.
- Sandboxed workers: constrained code or browser execution.
- Optional local runtime: only after device benchmarking. Android local inference is a possible offline/privacy path but is not assumed to be practical for every model or phone.


## 6. Historical Core 0.3 implementation status

| Component | Current implementation | Not yet implemented |
|---|---|---|
| Planner | Single structured-output planner endpoint using Workers AI | Multi-step planner scheduler and task DAG execution |
| Provider adapter | Cloudflare Workers AI adapter module; fixed Llama 3.1 8B model ID | OpenAI, Claude, Gemini API, DeepSeek and local model adapters |
| Output validation | Server-side JSON extraction and plan-shape validation, repeated in browser | Semantic correctness, factual evidence and calibrated risk scoring |
| Authentication | Worker secret `NEXUS_ACCESS_TOKEN`, bearer header, minimum secret length | Multi-user identity, scopes and persistent rate-limiting service |
| Memory | Browser-local mission notes and metadata-only live run ledger | Server-side episodic/semantic/procedural memory, provenance and retention controls |
| Tools | No live tools; no arbitrary model-selected actions | Full tool gateway, schemas, policy engine, sandbox, idempotency, audit log |
| Evaluation | Automated contract/security tests and manual run scores | Repeated provider comparisons and objective task-success benchmark |

### First provider request boundary

`worker/index.js` owns request validation, authentication, budgeted input limits, plan parsing, response validation and safe error handling. `src/adapters/cloudflare-workers-ai.mjs` owns the provider-specific `env.AI.run()` request. The Dashboard deployment artifact is generated by `scripts/build-dashboard-worker.mjs` from these maintained sources.

The first live endpoint accepts only an objective, task profile, success criteria and bounded context. The model ID and output-token cap are fixed server-side; user input cannot choose another model, supply tools or increase the token budget. Its response includes `executed: false`.

### Adaptation policy for future releases

NEXUS must distinguish retrieval-based adaptation from parameter learning. The first learning experiment should compare: (A) no memory, (B) retrieval of verified task episodes, and (C) retrieval of tested procedural skills. Use identical task sets and acceptance tests. Only later should a separate study examine parameter updates, fine-tuning or distillation with legally usable data and rollback controls.

## 7. Core 0.4 — bounded research and provenance

Core 0.4 delivers the first retrieval-backed research loop. It is deliberately narrower than general-purpose web browsing:

```text
User research objective + 1–3 explicit URLs
                 │
                 ▼
      URL policy / exact host allowlist
                 │
                 ▼
        HTTPS fetch (redirects blocked)
                 │
                 ▼
      content-type / byte / timeout gates
                 │
                 ▼
      HTML text extraction + metadata
                 │
                 ▼
       source IDs + timestamps + hashes
                 │
                 ▼
      source-constrained model synthesis
                 │
                 ▼
    citation-ID validation + JSON validation
                 │
                 ▼
    source-linked brief + human source review
```

### Retrieval controls

- At most three unique URLs per request.
- Exact hostname allowlist; HTTPS only; reject credentials, custom ports and fragments.
- `redirect: 'manual'`; all 3xx responses are rejected.
- 8-second per-source timeout and 300 KB response-body limit.
- Accept only HTML, plain text and JSON. PDF and binary parsing are deferred.
- Extracted source text is capped at 5,000 characters per source; API request body is capped at 10 KB.
- Record source URL, hostname, page title, optional publication metadata, retrieval timestamp and SHA-256 hash of cleaned text.
- Output findings must cite one to three source IDs from the current run; unknown IDs fail closed.

### Trust boundary

A URL on the allowlist is not automatically a trustworthy source. Retrieved documents may be wrong, stale, compromised or contain prompt injection. The source text is supplied to a model as untrusted content, not as authority. Core 0.4 reduces consequences by giving the research model no tools or privileged credentials, not storing fetched page bodies in persistent memory, validating output structure and requiring user review. Core 0.5 adds a separate user-controlled memory flow for selected findings and source metadata; that flow is not automatic ingestion. It does not claim to solve prompt injection or semantic fact verification.

### Current implementation table

| Component | Core 0.4 implementation | Not yet implemented |
|---|---|---|
| Research retrieval | Explicit user URLs; host allowlist; redirect block; body/time/type limits | Search discovery, crawling, PDF parsing, broad source ranking |
| Provenance | Source IDs, URLs, page title/date metadata, retrieval time, SHA-256 extracted-text hash | Publisher signatures, archived snapshots, semantic citation entailment |
| Research synthesis | Structured findings, source-ID validation, disagreements, unknowns, experiments and limitations | Independent verifier model, multi-model debate, calibrated confidence |
| Persistence | Core 0.4 returns the brief without server-side storage; Core 0.5 lets the user explicitly save selected findings and provenance in browser-local storage | Cloud sync, encrypted store, semantic/vector index, retention service and independent memory verification |
| Execution | No research tools or external actions | Sandbox, checkpointed tool runner and approval-gated effects |

Core 0.4 updates the previous status: the research retrieval milestone is implemented in bounded prototype form, but it is not a search engine and has not been tested against a live Cloudflare deployment.


## 8. Core 0.5 — curated local memory

Core 0.5 adds a browser-local Memory Vault on top of the unchanged Core 0.4 Worker API. The memory subsystem is intentionally separate from model-provider adapters and the research retrieval endpoint. It does not create a trusted memory simply because a model generated a finding.

### Promotion flow

```text
Core 0.4 research brief
        │
        ▼
User opens and checks every cited source
        │
        ▼
User edits title/note and confirms review declaration
        │
        ▼
Memory record stores claim, note, source IDs/URLs, retrieval time, hash and model metadata
        │
        ▼
Browser localStorage (no cloud sync)
        │
        ▼
Keyword search → user selects records → explicit context insertion
        │
        ▼
Planner receives bounded, labeled untrusted background context
```

### Trust and integrity rules

- Only a research finding with known source IDs and valid source metadata can be promoted.
- The UI requires an explicit user confirmation that the cited source pages were opened and checked. This is a user attestation, not independent semantic citation verification.
- Imports are always assigned new local IDs and reset to `needs-review`, regardless of an incoming file's review metadata.
- Only `user-reviewed` records can be searched for recall or formatted into planning context.
- Memory context is labeled as untrusted notes and carries source provenance. The user must select and insert it manually.
- Memory records are rendered with text-safe DOM methods; imported content is treated as untrusted data.
- Records can be exported as versioned JSON and deleted individually or in bulk.
- The browser access token is not stored in the memory export or localStorage.

### Storage limitations

The UI currently uses synchronous browser `localStorage`. It is not encrypted, is accessible to same-origin scripts and browser-profile users, and has no cross-device sync or server-side access control. Browser specifications do not define `file://` localStorage behavior; persistence can vary by browser and path. The user should export JSON backups and must not store credentials or sensitive data. A future encrypted and authenticated store requires separate threat modeling and migration design.

### Current implementation status

| Capability | Core 0.5 | Deferred |
|---|---|---|
| Promotion | Explicit user review, source-ID validation, provenance fields | Independent semantic citation checker |
| Retrieval | Local keyword scoring, reviewed records only | Embeddings, semantic retrieval, reranker, contradiction graph |
| Import/export | Versioned JSON, 300-record and 1 MB import caps, import quarantine | Signed exports, encryption-at-rest, cloud sync and conflict resolution |
| Learning | Explicit contextual reuse of a manually selected reviewed note | Automatic learning, parameter updates, skill execution and adaptive routing |
| Privacy | No token export; local-only memory | Encryption, account isolation, retention policy and secure deletion guarantees |

Core 0.5 should be evaluated against a no-memory baseline before NEXUS claims memory-related performance gains. A saved note is retrieval-based context adaptation, not neural-network learning.


## 14. Core 0.8 controlled local Task Lab

Core 0.8 adds a deliberately narrow task runtime in `src/runtime/task-runner.mjs`. It is a browser-local work-package builder, not an autonomous external-action agent. It defines four deterministic actions: `prepare_brief`, `build_checklist`, `quality_check` and `prepare_export`. The action registry is fixed in source; the model provider cannot add or invoke actions.

A task records an objective, one of five profiles, a finish line, four ordered step records, bounded output artifacts, an event history and checkpoint metadata. Every step must pass an explicit `approved: true` transition and dependency check before execution. Execution also validates the task record/checksum and checks that the exact corresponding step is running. Step results are bounded before storage.

Runs are stored separately in browser `localStorage` under `nexus_core_08_task_runs`, up to 12 task runs and 100 events per run. A task interrupted in `running` state at reload is changed to `interrupted`; it is never automatically retried. Pause/resume and manual retry create checkpoint events. Export uses the versioned `nexus-task-package-0.8` schema.

The quality-check and verification functions validate only the shape and completeness of the locally prepared work package. The human-review record means that the user inspected the package. Neither operation verifies that the real-world objective was completed. The original Core 0.8 FNV-1a-32 checksum was a non-cryptographic change detector. Core 0.30.0 writes browser-local checkpoints with Web Crypto SHA-256, and uses server-side HMAC-SHA-256 for authenticated durable checkpoints and history; local SHA-256 remains recomputable by an attacker with browser-storage write access.

The runtime module itself has no network, shell, arbitrary filesystem, phone-control, model-tool or DOM/localStorage access. Browser storage is handled by the UI layer. The Core 0.4 Worker API and Core 0.5 memory schema are unchanged.

### Next execution research stage

Before external actions are considered, add a deterministic simulator with typed state, declarative action schemas, idempotency, per-task budgets, cancellation, rollback, policy evaluation and independent outcome checks. Keep a human approval gate for every side effect. A future model may propose an action, but only a separate policy controller may authorize a registered operation.


## 15. Core 0.9 deterministic Simulation Lab

Core 0.9 adds `src/simulation/gridworld.mjs`, a deterministic 7×7 grid-world environment with bounded observation, a fixed action set, energy/step budgets, collision/hazard rewards, terminal states and immutable transitions. Three baselines are implemented: breadth-first shortest path, greedy local choice and seeded pseudo-random movement. Same scenario/policy/seed runs produce the same traces. Benchmark exports include per-episode results and aggregate success, steps, reward, collisions and energy use.

The environment is a safe stepping stone for agent research. It has no network, shell, filesystem or phone-control access. The policies are hand-written algorithms, not neural models. The shortest-path baseline knows the whole map, so comparisons must retain that information asymmetry in their interpretation. See `SIMULATION_LAB.md`.

## 16. Native model foundation

Core 0.9 adds `native_model/`, a separate PyTorch training pipeline for `NEXUS Tiny 0.9 Demo`. Its conventional, educational decoder-only Transformer baseline and character tokenizer are initialized from random weights. No novel architecture claim is made; this is a pipeline milestone, not an assistant model. The training pipeline records model config, tokenizer, seed, dataset ID and SHA-256, optimizer settings, evaluation history and checkpoint metadata. A dataset manifest must declare source type, rights status, license, attribution and allowed use. The validator checks declarations and file integrity but cannot establish legal ownership.

The recorded 80-step CPU smoke run created 111,872 parameters from random initialization and lowered sampled next-character loss on the tiny demonstration corpus. The corpus is restricted to `pipeline-smoke-test`; generated output is poor. This proves that a training pipeline executed, not that NEXUS has useful language or reasoning ability. The native model is not yet connected to Ask.

The app, model, dataset and checkpoints evolve independently. The app calls a model through a stable adapter contract. The model registry records lineage and provenance. External providers remain available as comparison baselines while the native model improves. See `NATIVE_MODEL_FOUNDATION.md` and `native_model/MODEL_CARD.json`.

## 17. Next native-model engineering gate

Core 0.10 should improve dataset preparation, tokenizer design, model registry validation, evaluation sets, checkpoint versioning and compute reproducibility. Core 0.11 should train a materially more useful small native model only after data rights, compute availability and held-out evaluation are established. Do not integrate a model into Ask merely because training completed; require measured task quality, robustness, safety, latency and resource gates.

## Core 0.27 — Browser-local Agent Workspace integration

Core 0.27 connects the existing policy-gated Agent Runtime to a narrow Project Vault tool executor. It is intentionally not a general-purpose shell or browser automation system.

### Components and trust boundaries

- `src/runtime/agent-runtime.mjs` validates a bounded plan, registered tool descriptors, argument schemas, dependency order, permissions, budgets, exact-step approvals and run transitions.
- `src/runtime/local-agent-tools.mjs` registers only `project-list`, `project-search`, `project-read` and `project-save-draft`. It validates the execution envelope and invokes a supplied Vault API; it has no network, shell, arbitrary filesystem or device-control access.
- `src/storage/project-vault.js` remains the authority for local project metadata and file bytes. Search/read operations revalidate indexed source content and OPFS digests. Draft writes are create-only under `NEXUS_Artifacts/`, protected by the Vault write lock and verified by reading committed bytes back and comparing SHA-256.
- `src/storage/agent-run-store.mjs` persists up to 30 validated checkpoints in an origin-local IndexedDB database. Where Web Locks are supported, mutations are serialized across tabs. Recovery marks in-flight steps interrupted and does not auto-retry them.
- `index.template.html` exposes the controls in Studio → Agent Workspace. Actions stay disabled until checkpoint storage is initialized. File-manager and opaque-preview origins receive a clear HTTPS requirement.

### Local execution sequence

1. The user chooses a local project and requests a bounded search, or prepares a draft.
2. The application creates a plan using the fixed tool registry and persists the initial checkpoint.
3. `beginAgentStep` rechecks the descriptor, permission, budget and step state and returns an execution envelope.
4. The local executor validates tool name, descriptor, arguments, risk and result bounds before invoking the Vault API.
5. For `project-save-draft`, the UI displays the exact path and content. The user approves that exact operation; the approval is bound to run ID, step ID, canonical arguments and tool descriptor. Without that approval no write is invoked.
6. The result and next run state are validated and saved. If the page closes during a tool call, the step is marked interrupted and must be inspected; the app never assumes that an interrupted write did or did not complete.

### Scope and limits

The workspace does not provide a production server queue, model-directed arbitrary tool selection, background execution, shell access, phone control, remote browser automation, external service writes, delete operations or source-file overwrite. `project-read` is limited to 12 KB of supported UTF-8 text/code. Drafts are bounded to 256 KiB, create-only and stored beneath `NEXUS_Artifacts/`. Checkpoint data is local to the browser origin, is not encrypted/synced, and browser-local SHA-256 is a corruption/change detector rather than an authenticity signature; server-backed Core 0.30.0 checkpoints use HMAC-SHA-256. Use the normal HTTPS origin and keep backups of important work.
