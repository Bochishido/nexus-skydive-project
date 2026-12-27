# NEXUS Research Engine v0

**Status:** Proposed implementation specification  
**Version:** 0.1  
**As of:** 2026-12-27  
**Parent strategy:** [NEXUS Long-Term Vision and Technology Roadmap](NEXUS_LONG_TERM_ROADMAP.md)  
**Operating contract:** [NEXUS Agent Engineering Loop](AGENT_ENGINEERING_LOOP.md)

## 1. Purpose

The first major intelligence capability to strengthen is not an autonomous laboratory or a universal machine controller. It is a Research Engine that can investigate how difficult technologies might be built and produce conclusions that another person can inspect and reproduce.

NEXUS Core already contains a bounded research pipeline in `core/src/research/engine.mjs` and `core/worker/index.js`, with coverage in `core/tests/research-engine.test.mjs` and `core/tests/research-worker.test.mjs`. It retrieves user-selected HTTPS sources from a fixed allowlist, extracts bounded text, records title/publication/retrieval/hash metadata, generates a structured brief, and validates source IDs, exact references, and the presence of quoted text. It also accepts bounded Project Vault excerpts with file/index provenance. This is a useful starting point, not a complete autonomous research system: quote presence does not prove semantic entailment, the source list is curated, PDFs and general crawling are not supported, and live account deployment is a separate qualification gate.

Core documentation also describes a user-reviewed local memory workflow and a deterministic GridWorld Simulation Lab. The latter tests bounded planning and reproducibility using hand-written policies; it is not a materials simulator or a scientific discovery result.

Research Engine v0 remains digital-only. The current Core implementation retrieves only explicitly supplied HTTPS sources from a fixed allowlist and bounded Project Vault excerpts, then produces a structured, source-constrained brief. The first extension is an integrity-checkable research-run manifest. Controlled search, semantic citation evaluation, reproducible computational experiments, and broader report generation are later stages, not current capabilities. No physical experiment or laboratory/factory equipment operation is included.

The objective is to make NEXUS better at answering:

- What is already known?
- Which claims are supported, contradicted, outdated, or speculative?
- What is the actual technical bottleneck?
- What would need to be true for a proposed solution to work?
- What is the cheapest experiment that could disprove the idea?
- What result would justify the next engineering step?

## 2. Core design rule

**Every important conclusion must be traceable to evidence or be explicitly labeled as an assumption, inference, hypothesis, or unknown.**

An answer that sounds scientific is not a research result. A generated hypothesis is not a discovery. A simulation is not a physical measurement. A successful script is not independent experimental validation.

## 3. Pipeline

### 3.1 Task contract

Convert the user's intent into a bounded Research Task containing:

- Stable task ID and schema version.
- Research question and desired decision or artifact.
- Scope and exclusions.
- User constraints: budget, license, platform, privacy, safety, available tools, and time/compute budget.
- Acceptance criteria and stop conditions.
- Risk class and actions requiring approval.
- Known assumptions and unresolved questions.

Do not silently broaden the task. Ask a question only when a missing answer changes feasibility, safety, cost, privacy, or the acceptance criteria. Otherwise state a reversible assumption.

### 3.2 Research plan

Break the question into answerable subquestions and define:

- Search terms and source categories.
- Primary sources to prioritize.
- Relevant repositories, standards, datasets, and papers.
- Time sensitivity and freshness requirements.
- Evidence needed for each claim.
- Counter-evidence and alternative explanations to seek.
- A stopping rule to prevent endless searching.

### 3.3 Source acquisition and provenance

Use approved source adapters for public web pages, research papers, public repositories, technical documentation, and user-approved files.

For each source, preserve at least:

- Canonical URL or exact file/repository reference.
- Title, author/organization, and source type where available.
- Publication or last-updated date where available.
- Retrieval timestamp.
- Exact source revision, paper ID, repository commit, or version where applicable.
- License, terms, or access limitations where relevant.
- Content hash when a durable copy is stored.
- Retrieval warnings, missing sections, and known freshness limits.

Do not treat snippets, search summaries, unverified screenshots, or generated text as equivalent to the source itself.

### 3.4 Evidence and claim graph

Represent claims separately from source documents. Each claim should include:

- Claim ID and concise statement.
- Claim type: observed fact, source-reported result, assumption, inference, hypothesis, or unknown.
- Supporting evidence references.
- Contradicting evidence references.
- Source quality and independence notes.
- Date sensitivity and uncertainty.
- Conditions under which the claim may stop being valid.

Prefer several independent sources for consequential claims. Do not inflate confidence by counting multiple pages that repeat the same original press release.

### 3.5 Hypothesis generation

Generate competing explanations or designs, not just one attractive answer.

Each hypothesis should state:

- What mechanism is proposed.
- Why it might work.
- What existing evidence supports it.
- What contradicts it.
- Which assumptions it depends on.
- A predicted observation.
- A falsification test.
- The lowest-cost next experiment.

At least one conservative baseline should be retained for comparison.

### 3.6 Experiment planning and execution

v0 may run only bounded digital experiments that are permitted by the current environment:

- Unit tests, integration tests, static analysis, and benchmarks.
- Data analysis and mathematical checks.
- Reproducible scripts and small simulations.
- CAD/mesh validation or other reviewed digital geometry checks once a suitable adapter exists.

Every run must capture code/source revision, environment, dependencies, configuration, inputs, parameters, random seeds where applicable, resource limits, outputs, result status, and logs.

Run experiments in an isolated and resource-bounded environment. Do not execute untrusted source code directly in a privileged environment. Do not claim a simulation proves a physical result.

### 3.7 Independent review and conclusion

Before a result is promoted into reusable knowledge:

- Re-check the important source claims.
- Seek counter-evidence.
- Verify calculations and units.
- Compare against a baseline or independent implementation where possible.
- State uncertainty and alternative explanations.
- Identify what was not measured.
- Keep unsupported conclusions out of the executive summary.

### 3.8 Report and knowledge capture

Produce:

- A plain-language answer.
- A structured evidence ledger.
- A claim/evidence summary.
- Hypotheses considered and rejected.
- Experiments run and exact results.
- Reproducibility instructions and artifact references.
- Known limitations, blockers, and NOT RUN checks.
- Recommended next experiment, with a reason and kill criterion.

Only verified and provenance-backed procedures should be promoted into reusable skills. Preserve rejected approaches and why they failed, but do not turn a failed hypothesis into a fact.

## 4. Proposed data objects

The first implementation should define versioned, bounded schemas for these objects:

| Object | Purpose | Required content |
|---|---|---|
| ResearchTask | Defines intent and scope | Goal, constraints, acceptance criteria, approvals |
| ResearchPlan | Defines investigation | Subquestions, sources, methods, stop criteria |
| SourceRecord | Preserves provenance | Canonical reference, dates, version, hash, terms |
| Claim | Stores one assertion | Type, text, uncertainty, evidence links |
| EvidenceLink | Connects claim and source | Supports/contradicts, excerpt, locator |
| Hypothesis | Records a proposed mechanism | Assumptions, prediction, falsification |
| ExperimentRun | Records digital tests | Revision, environment, inputs, parameters, outputs |
| ResearchConclusion | States what is established | Supported claims, limitations, unresolved questions |
| ResearchReport | Packages the result | Narrative, references, manifest, next experiment |

All inputs and outputs must have size limits, schema validation, safe serialization, and non-executable storage. Retrieved source content is untrusted data and must never be treated as instructions.

## 5. Initial implementation boundary

Build on existing NEXUS Core research, memory, task, and simulation components. Do not replace the bounded retrieval path or duplicate working functionality without evidence.

**First implementation slice: add a versioned Research Run Manifest to the existing research response.** It should preserve the current response contract and add:

- Stable run ID and schema version.
- Start/completion timestamps and elapsed time.
- Explicit execution mode and `executed: false`.
- Provider/model identifier when available.
- Safe source records: ID, type, approved reference, publication/retrieval timestamps, and source hash.
- Validation states: structural output, source-reference, and quote-presence checks; semantic entailment and independent replication as `NOT_RUN`; human review as `REQUIRED`.
- Bounded usage metadata and explicit limitations.
- A SHA-256 digest over a deterministic serialization of the manifest. The v1 contract uses recursively sorted object keys, preserves array order, declares `manifestCanonicalization: "nexus-json-key-sort-v1"`, and excludes the `manifestSha256` field itself from the digest.

The manifest must not include raw source text, prompts, credentials, provider secrets, or unnecessary Project Vault file paths and identifiers. For Project Vault sources, use a redacted reference and a one-way reference hash. Keep existing top-level response fields for backward compatibility.

**After this manifest is verified, expand in this order:**

1. Human-reviewed citation-entailment and source-quality evaluation.
2. Claim/evidence relationships, contradictions, and independent-source tracking.
3. Controlled search-provider adapters only after terms, freshness, quotas, safety, and cost are specified.
4. Reproducible experiment metadata for sandboxed scripts and simulations.
5. Exportable research reports and carefully reviewed knowledge promotion.

Storage must remain replaceable and exportable. Reuse existing Core persistence only after consistency, retention, access-control, and privacy behavior are tested.

The Android application remains the phone-first human interface and local authority boundary. Research compute must not be assumed to fit on the target phone. Heavy simulation can be an optional, explicitly selected, resource-budgeted execution target; it must not become a hidden paid dependency.

## 6. First validation sequence

### Benchmark A — Existing research pipeline and NEXUS engineering task

First rerun the current Core research-engine and research-worker tests on the exact source head. Then use a bounded software problem with:

- A clear baseline.
- A source revision.
- A reproducible test.
- A small code change or documented reason not to change code.
- Exact CI evidence.
- Real UI screenshots when the task affects UI behavior.

This checks whether the Research Engine can inspect a real system, distinguish facts from assumptions, propose a testable change, and close the loop with evidence.

### Benchmark B — Materials/manufacturing research

Select one narrow question, such as comparing candidate processes for a simple non-safety-critical object. The output should include:

- A source-backed survey.
- Feedstock and material constraints.
- Energy, waste, tolerance, and process considerations where data exists.
- At least one alternative process.
- A falsifiable computational or design-level experiment.
- Explicit unanswered questions.

This benchmark is initially literature and digital analysis only. It does not authorize wet-lab work or machine operation.

### Benchmark C — Reproducibility challenge

A second reviewer or agent should be able to retrieve the referenced sources, rerun the digital experiment, and reach materially consistent findings. Differences must be explained, not hidden.

## 7. Autonomy boundaries

### Green — autonomous in v0

- Search and read public sources.
- Inspect approved repositories and files.
- Create research plans, hypotheses, reports, and code.
- Run bounded, isolated digital experiments.
- Propose reusable skills and engineering improvements.
- Work on reviewable branches and draft pull requests.

### Amber — approval before proceeding

- Add paid services, paid compute, new runtime dependencies, or ongoing costs.
- Access restricted datasets or accept new terms.
- Upload user files or private research to external services.
- Download large models or datasets.
- Change persistent storage, privacy behavior, or project architecture materially.

### Red — explicit approval and specialist review required

- Operate physical lab/factory equipment.
- Run chemical, biological, food-production, high-energy, or other hazardous physical experiments.
- Change safety interlocks or machine limits.
- Publish research or commit to external agreements.
- Merge, release, deploy, delete, rotate secrets, or change credentials.

No research result may authorize its own execution. Physical actions require a separate safety and machine-control system.

## 8. Quality measures

Establish baselines before numerical targets. Track:

- Percentage of material claims linked to inspectable evidence.
- Citation/source resolution rate.
- Stale-source detection and correction rate.
- Contradiction detection and unresolved-conflict rate.
- Independent reproducibility rate.
- Difference between predicted and observed experiment outcomes.
- Reviewer correction rate.
- Time and compute cost per completed research task.
- False confidence: conclusions later found unsupported or overstated.

## 9. Definition of done for Research Engine v0

v0 is ready for wider use only when:

- The task and evidence schemas are versioned and validated.
- Provenance is preserved for every material source.
- Claims distinguish facts, reported claims, inference, and hypotheses.
- Counter-evidence and uncertainty are visible.
- Digital experiments are isolated and reproducible.
- Reports include limitations and NOT RUN/BLOCKED states.
- At least one internal engineering benchmark and one narrow scientific/technical benchmark are completed and independently reviewed.
- No physical experiment or machine action can be triggered by reading a report or model output.

---

**Research principle:** NEXUS should become more capable by discovering what is true, testing what might work, and preserving what can be reproduced—not by generating increasingly confident guesses.
