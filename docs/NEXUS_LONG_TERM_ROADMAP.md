# NEXUS Long-Term Vision and Technology Roadmap

**Status:** Proposed strategic direction; not an implementation or delivery promise  
**Version:** 0.1  
**As of:** 2026-12-27  
**Applies to:** NEXUS Skydive, embedded NEXUS Core, future NEXUS public platform, private instance, research systems, and physical-technology programs

## 1. Mission

NEXUS exists to accelerate the conversion of human intent into verified knowledge, useful capabilities, engineered designs, and eventually physical things.

The long-term ambition is a universal adaptive intelligence: an assistant and agent system that can investigate unfamiliar problems, reason across disciplines, create and operate software, coordinate tools and machines, learn systematically from failures, and help people make things that do not yet exist.

The physical-technology ambition is a Universal Matter Engine: a user describes a desired object, material, or food; NEXUS determines what is physically possible, identifies the required elements and feedstocks, designs a suitable process, coordinates compatible equipment, and verifies the result.

The point is not to claim that one model can do everything today. The point is to build a foundation that can acquire additional capabilities through evidence-backed research and controlled engineering.

## 2. Product and governance decisions

The current strategic choices are:

- **Identity:** both an independent research-capable intelligence and a deeply personal assistant aligned to its owner's goals and permissions.
- **Autonomy:** hybrid. NEXUS should autonomously perform reversible, testable work, while people retain control of intent and consequential approvals.
- **Research scope:** broad and interdisciplinary, including AI, software, mathematics, physics, chemistry, biology, materials, robotics, manufacturing, energy, and other relevant fields.
- **Matter vision:** investigate four complementary horizons: a universal household replicator, molecular or atomic-precision assembly, a connected industrial manufacturing network, and programmable matter.
- **Public/private model:** a public NEXUS foundation and ecosystem alongside a private personal instance with separate memory, data, credentials, experiments, and policy.
- **Public benefit:** make useful capabilities and discoveries accessible to ordinary people and help independent creators, researchers, and developers contribute to shared progress.

NEXUS should be the canonical foundation for its ecosystem through stable interfaces, shared formats, reusable tools, and documented standards. It should not depend on coercive lock-in. Data export, interoperability, documented APIs, and the ability to inspect or replace components are trust and adoption advantages, not weaknesses.

## 3. Physics and engineering constraints

The Matter Engine must not be described as creating matter from nothing. It would transform, separate, synthesize, grow, assemble, or recycle matter from real feedstocks using energy. Conservation of mass and energy, thermodynamics, reaction kinetics, material compatibility, and measurable process limits remain binding.

Air and water can supply important elements and feedstocks, but not every element required for every product. For example, gas-fermentation food processes can use carbon dioxide, hydrogen, water, and electricity to grow microbial protein, while still requiring mineral nutrients such as phosphorus, calcium, magnesium, and zinc. Solar Foods describes these inputs for its Solein process and reported Factory 01 reaching a 160-tonne annual design capacity in October 2025. That is evidence for one specific protein-production route, not evidence of a general-purpose matter replicator.

The long-term user experience may feel like magic. The implementation must expose the real resource, energy, safety, quality, cost, and waste requirements.

## 4. Strategic architecture

The following are capability domains, not a demand to create eight independent services immediately.

### 4.1 NEXUS Intelligence

A persistent assistant and agent layer for intent understanding, planning, reasoning, tool selection, communication, task coordination, and adaptation.

### 4.2 NEXUS Research Engine

A reproducible research workflow that decomposes questions, gathers source-backed evidence, maps claims and contradictions, proposes hypotheses, plans experiments, runs approved simulations or code, and records what the results actually establish.

### 4.3 NEXUS Capability and Engineering Engine

A system for turning verified procedures into reusable skills, tools, adapters, and tested software. Improvements must be versioned, evaluated, and reversible. The system may propose changes to itself, but must not silently grant itself new authority or deploy unverified changes.

### 4.4 NEXUS Material Compiler

A future compiler that turns a user-visible product specification into a verified digital manufacturing package. It will need representations for geometry, composition, material properties, tolerances, manufacturing processes, feedstocks, energy, waste, safety constraints, and inspection requirements. The exact intermediate representation should be designed only after a first narrow manufacturing workflow has been demonstrated.

### 4.5 NEXUS Fabrication Network

Adapters and orchestration for compatible printers, CNC systems, laboratory instruments, robots, inspection devices, and eventually industrial equipment. Use existing standards and vendor interfaces where practical instead of inventing a proprietary protocol for every machine.

### 4.6 Safety, provenance, and governance

A shared authority layer for permissions, risk classification, traceability, safety interlocks, versioning, human approval, accountability, privacy, and rollback. A research result or model response is not permission to operate a physical machine.

## 5. Three parallel research tracks

Research should proceed across three connected tracks:

1. **Intelligence and discovery:** agent reasoning, research workflows, experiment selection, uncertainty, memory, verification, and safe adaptation.
2. **Matter, materials, and process science:** feedstocks, material properties, chemistry, biology, energy and mass balances, recycling, and process feasibility.
3. **Fabrication and robotics:** CAD, additive and subtractive manufacturing, multi-material processes, assembly, instrumentation, machine interoperability, and quality inspection.

Parallel research does not mean scattering implementation effort across dozens of unrelated projects. Maintain all three research tracks, but select one concrete, testable implementation slice at a time. Results in one track should inform the others through shared evidence and clearly defined interfaces.

## 6. Roadmap by evidence gates

These horizons are ordered by dependency and technical maturity, not promised calendar dates.

### Horizon 0 — Establish the engineering foundation

**Purpose:** make NEXUS reliable at doing and verifying work before asking it to conduct autonomous science.

- Adopt the eight-stage Agent Engineering Loop.
- Establish task contracts, acceptance criteria, evidence manifests, source-SHA provenance, and bounded repair.
- Inspect the actual Android/Core source and preserve the Android-first, free-first, privacy-bounded product direction.
- Keep CI, emulator, and physical HONOR evidence distinct.
- Build the repository/CI observer and evidence-backed visual QA before adding larger autonomy.

**Exit gate:** NEXUS can complete a bounded software task on an isolated branch, run the relevant checks, identify failures, repair them with regression tests, and report exact evidence without claiming unrun checks passed.

### Horizon 1 — Research Engine v0: extend the existing research foundation

**Purpose:** build on the intelligence and research work already present in NEXUS Core, then extend it into a reproducible scientific and technical investigation system.

**Existing repository baseline:** NEXUS Core already contains a bounded source-retrieval and synthesis prototype under `core/src/research/engine.mjs`, with tests in `core/tests/research-engine.test.mjs` and `core/tests/research-worker.test.mjs`. It supports user-supplied HTTPS URLs on a fixed allowlist, metadata and SHA-256 provenance, structured findings, source-ID validation, and verbatim quote-presence checks. It also accepts bounded Project Vault excerpts with file/index provenance. The current design does not provide general search/crawling, PDF parsing, semantic citation entailment, or autonomous physical experiments. Core documentation also describes a user-reviewed local memory vault and a deterministic grid-world Simulation Lab. These are useful starting components, not a complete autonomous research platform. Source presence and tests do not prove that a live Cloudflare Worker is deployed or qualified for the user's account.

Initial capabilities:

- Structured research task and success criteria.
- Source discovery and retrieval from public web, repositories, documentation, and user-approved files.
- Evidence ledger with authorship, publication date, retrieval date, source type, exact URL or file reference, claims supported or contradicted, and limitations.
- Separation of fact, assumption, hypothesis, inference, and opinion.
- Explicit uncertainty and counter-evidence.
- Research plan, hypothesis register, and falsifiable experiment proposals.
- Sandboxed computational experiments, code prototypes, tests, and reproducible reports.
- Reusable knowledge capture with provenance; uncertain claims must not silently become facts.

**First evaluation:** rerun and inspect the existing research-engine, research-worker, memory, and Simulation Lab tests on the exact source head. Use a bounded NEXUS engineering task with a measurable baseline, then evaluate the same workflow against one materials/manufacturing question using public literature and computational work only.

**Exit gate:** another reviewer can reproduce the research path, inspect the supporting and contradicting evidence, rerun the computational result, and distinguish what is known from what remains unknown.

### Horizon 2 — Scientific workbench and computational materials research

- Add reviewed adapters to open research data, scientific papers, materials databases, chemistry and physics tools, and simulation software.
- Keep each data source's license, access conditions, API requirements, freshness, and provenance explicit.
- Evaluate candidate tools such as pymatgen and Materials Project interfaces through isolated experiments; do not make any particular provider or paid compute service mandatory.
- Support versioned simulation inputs, software versions, parameters, random seeds where applicable, compute budgets, output files, and reproducible comparisons.
- Build a materials/process feasibility dossier before proposing physical experiments.

**Exit gate:** a selected computational study can be reproduced, its model limitations are documented, and predictions are not presented as physical measurements.

### Horizon 3 — Matter Compiler v0: design for existing manufacturing

**Purpose:** prove the digital path from a natural-language request to a manufacturable object before attempting to synthesize new feedstocks.

Initial benchmark: one simple, non-load-bearing, non-safety-critical household object, such as a cable organizer.

The workflow should:

1. Convert the request into a functional specification and dimensions.
2. Ask for or state missing constraints.
3. Generate a parametric CAD design.
4. Select from a small, reviewed catalog of commercially available materials and processes.
5. Check geometry, tolerances, build volume, support requirements, and known process constraints.
6. Generate a traceable manufacturing package, such as an approved 3MF or STEP output and a process dossier.
7. Produce an inspection plan and compare measured results when a compatible machine is available.

The first release is digital design and validation. It does not automatically operate a printer or claim that a physical object has been manufactured.

**Exit gate:** a human can inspect the design, material choice, process plan, machine compatibility, and quality checks before authorizing a real manufacturing run.

### Horizon 4 — Supervised fabrication and metrology

- Integrate selected existing printers or other compatible equipment through documented adapters.
- Start with monitoring and simulation; only later enable narrowly scoped, explicitly approved machine commands.
- Add calibration, material-lot tracking, sensors, dimensional inspection, process logs, and fault handling.
- Close the design-make-measure-improve loop with real measurements.
- Keep each machine class and material process separately qualified.

**Exit gate:** a repeatable, bounded physical workflow passes safety, quality, reliability, and traceability checks on identified equipment.

### Horizon 5 — Modular materials processing and food production research

- Investigate modular feedstock separation, recycling, preparation, and materials processing.
- Research food-from-air pathways, microbial protein, cultivated food, food structuring, and safe household-scale preparation as a separate regulated program.
- Require qualified domain experts, validated contamination controls, quality systems, and applicable food/manufacturing approvals before physical deployment.
- Model mass balance, energy demand, nutrients, water, waste, emissions, yield, and lifecycle cost.

**Exit gate:** a specific process, not a universal claim, demonstrates repeatable quality, safety, resource efficiency, and regulatory readiness.

### Horizon 6 — Industrial manufacturing network

- Connect qualified fabrication cells, laboratories, suppliers, material inventories, and inspection systems.
- Support routing a design to suitable equipment based on capabilities, feedstocks, location, cost, energy, quality, and availability.
- Use industrial interoperability standards where they fit, with adapters for gaps.
- Add production scheduling, traceability, maintenance, waste management, and multi-site validation.

**Exit gate:** multiple independent equipment types can execute compatible jobs with verified provenance and controlled safety boundaries.

### Horizon 7 — Advanced matter technologies

Maintain long-term research programs in molecular/atomic-precision manufacturing and programmable matter. These are scientific frontiers, not near-term product commitments. Track demonstrated capabilities, measurement limits, scale, throughput, defects, energy, environmental requirements, and independent replication.

**Exit gate:** advance only when peer-reviewed and independently replicated physical demonstrations justify a new engineering program.

## 7. Public and private NEXUS

The public foundation should provide documented core interfaces, reusable workflows, reference implementations, contribution paths, and safe extension points. It should make independent projects easier to build and share.

The private instance should allow an owner to keep personal memory, private data, credentials, unpublished research, custom tools, and experimental policies separate. It may use public improvements, but private data must not flow back to public systems by default.

Compatibility should be stable and useful, not coercive. People should be able to contribute, audit, extend, export, and replace components without losing their own work.

## 8. First execution sequence

Do not start by designing a universal physical machine. Start by building the intelligence that can reliably discover and validate how such a machine could be built.

1. Preserve the Agent Engineering Loop, roadmap, and Matter Engine research charter as reviewable documents.
2. Audit the existing Core research endpoint, Project Vault source checks, local memory workflow, and Simulation Lab; rerun their tests on the exact source head.
3. Add a versioned research-run manifest to the existing endpoint so each result carries source, model, timing, validation, and limitation metadata without exposing raw source text or credentials.
4. Establish human-reviewed citation-entailment and reproducibility benchmarks; the current quote-presence validator must not be mistaken for semantic verification.
5. Add a controlled search-provider adapter only after source terms, freshness, quotas, safety, and cost policies are defined.
6. Run one narrow materials/manufacturing literature study and one reproducible digital experiment.
7. Select the first Matter Compiler benchmark and define its geometry, materials, process, inspection, and acceptance criteria.
8. Expand only after each stage passes its exit gate.

## 9. Measures of progress

Track outcomes, not agent activity or generated text volume:

- Evidence provenance completeness and source freshness.
- Claim support, contradiction detection, and correction rate.
- Reproducibility of computational experiments.
- Number of independently validated improvements, not merely generated hypotheses.
- Task success rate and failure recovery quality.
- Time, compute, energy, material use, waste, cost, and defect rate for physical workflows.
- Machine compatibility, calibration, safety events, and inspection results.
- Human approval burden and user ability to understand and override decisions.

Baselines must be measured before setting numerical targets.

## 10. Explicit non-goals for the first milestones

- No claim of artificial general intelligence or guaranteed scientific breakthroughs.
- No claim that the Matter Engine can create atoms or matter from nothing.
- No autonomous wet-lab work, food processing, hazardous chemistry, or industrial machine control in Research Engine v0.
- No mandatory paid APIs, compute plans, model providers, or proprietary fabrication platform.
- No rewrite of the current Android application to chase an unproven technology.
- No autonomous self-deployment, merge, release, credential change, or bypass of safety approval.

## 11. Research basis

The strategy is informed by current work on self-driving laboratories and manufacturing:

- Canty and Abolhasani, [The past, present and future of self-driving laboratories](https://doi.org/10.1038/s41570-026-00847-2), Nature Reviews Chemistry (2026). The review emphasizes scalability, generalizability, and provenance-complete experimentation as requirements for shared scientific infrastructure.
- [Science acceleration and accessibility with self-driving labs](https://doi.org/10.1038/s41467-025-59231-1), Nature Communications (2025), on the combination of computational tools, automated hardware, and collaborative research.
- [Self-driving laboratories: promises and challenges](https://doi.org/10.2533/chimia.2025.600), Chimia (2025), on Design-Make-Test-Analyze automation and the need for robust hardware, interoperable software, and high-quality datasets.
- [OPC UA for Additive Manufacturing](https://reference.opcfoundation.org/specs/OPC-40540/1), an existing information model for identifying, monitoring, and integrating additive-manufacturing equipment.
- [MTConnect and OPC UA](https://opcfoundation.org/markets-collaboration/mtconnect/), existing interoperability work for manufacturing equipment and software.
- [pymatgen](https://pymatgen.org/) and the [Materials Project API](https://docs.materialsproject.org/downloading-data/using-the-api/getting-started), candidate tools/data sources for materials research; access and key requirements must be respected.
- [Solar Foods: science and gas fermentation](https://solarfoods.com/science/) and [Factory 01 production report (20 October 2025)](https://solarfoods.com/solar-foods-factory-01-has-reached-its-productivity-targets/), an example of microbial protein production from CO2, hydrogen, water, electricity, and mineral nutrients.
- Wu et al., [Towards atomic-level manufacturing: evolutions and perspectives](https://doi.org/10.1088/2631-7990/aeabdc), published 24 October 2026, which surveys atomic-level manufacturing methods and the remaining challenges.

These sources establish research directions and examples, not proof that a universal replicator is currently feasible.

---

**Operating principle:** build the intelligence that can discover and verify the next capability. Expand the physical ambition only when the evidence, tools, safety, and measured results justify it.
