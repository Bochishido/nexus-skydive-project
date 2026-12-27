# NEXUS Matter Engine Research Charter

**Status:** Long-term research charter; not a claim of current feasibility  
**Version:** 0.1  
**As of:** 2026-12-27  
**Parent strategy:** [NEXUS Long-Term Vision and Technology Roadmap](NEXUS_LONG_TERM_ROADMAP.md)  
**Initial intelligence foundation:** [NEXUS Research Engine v0](NEXUS_RESEARCH_ENGINE_V0.md)

## 1. Vision

The Matter Engine is a long-term NEXUS research program for turning a human description into a physically realized object, material, or food product.

The current NEXUS foundation already includes bounded source-based research, provenance capture, user-reviewed memory, and a deterministic GridWorld simulator. These can support research workflow development and controlled planning tests, but they are not a materials-science simulator, a molecular assembler, or a manufacturing controller. The Matter Engine must advance through separately tested scientific and hardware milestones.

The user-facing goal is simple:The user-facing goal is simple: describe what should exist; NEXUS determines whether and how it can be made, obtains or identifies the necessary feedstocks, designs the process, coordinates suitable machines, and verifies the result.

The internal system will not be one magical physical mechanism. A single household appliance could eventually hide several process modules, material cartridges, robotic stages, energy systems, sensors, and safety controls behind one interface. Industrial production may use a network of specialized machines instead of one device.

## 2. The four horizons

The four requested forms are complementary research horizons. They should not be treated as one near-term prototype.

### A. Universal Replicator

A household-facing system that makes a broad range of useful objects and foods from available feedstocks. The first practical interpretation is a modular appliance that selects from compatible process modules, stocked and recovered materials, and validated manufacturing routes.

### B. Molecular or atomic-precision assembler

A long-term research frontier involving increasingly precise control of atoms, molecules, and nanoscale structures. Present atomic-level manufacturing research includes specialized methods and applications; it does not establish a general-purpose molecular assembler that can build arbitrary everyday objects. Measurement, positioning, chemistry, throughput, reliability, and scale remain major challenges.

### C. Universal Industrial Manufacturing Network

A distributed network of qualified factories, laboratories, robotic cells, and inspection systems. NEXUS routes a validated design to equipment that actually has the materials, process capability, precision, capacity, and safety qualification to make it.

This horizon is more actionable than a universal home replicator because it can combine existing specialized equipment before a single appliance can do everything.

### D. Programmable Matter

Materials or systems that can change structure, shape, or function in response to controlled input. This remains an experimental research direction. It must be evaluated by demonstrated reversibility, energy, speed, durability, control, and scale—not by science-fiction imagery.

## 3. Non-negotiable physical constraints

### 3.1 Matter is conserved

The machine cannot create matter from nothing. It must source and transform atoms from feedstocks, recovered materials, or supplied ingredients. It must track input and output mass, waste, emissions, contamination, and material losses.

### 3.2 Air and water are not a complete periodic table

Air and water can supply important elements, but many products require elements that are not available in useful quantities from those sources. Mineral nutrients, metal salts, polymers, ceramics, and other feedstocks may need to be supplied, extracted, separated, or recycled.

A future appliance may feel as though it makes an object from air, but its actual material inventory and energy use must remain measurable and disclosed.

### 3.3 Energy and thermodynamics matter

Every separation, chemical transformation, temperature change, phase transition, and manufacturing step has an energy requirement and efficiency limit. NEXUS must calculate or estimate energy demand, heat rejection, cycle time, and energy source. A design that is chemically possible but energetically or economically absurd is not a viable design.

### 3.4 Manufacturing is process-specific

Metals, ceramics, polymers, foods, semiconductors, biological materials, and composites require different process conditions and quality controls. A single machine interface must not imply that one process can manufacture every material.

### 3.5 Measurement is part of manufacture

The output is not verified merely because a machine reports that a job completed. The system needs suitable inspection: dimensional measurement, composition or purity checks, mechanical or electrical tests, food-safety checks where applicable, and process traceability.

## 4. Food-from-feedstock is a separate process family

The sandwich example is a useful design target, but it should be decomposed into safe, validated ingredients and processing steps rather than treated as atom-by-atom synthesis of a finished meal.

One demonstrated direction is gas fermentation. Solar Foods describes a process in which microorganisms use carbon dioxide as a carbon source and hydrogen as an energy source, with water, electricity, and mineral nutrients. The company reported Factory 01 reaching a 160-tonne annual design capacity in October 2025. The process still requires mineral inputs such as phosphorus, calcium, magnesium, and zinc. This illustrates a real food ingredient route, not arbitrary food creation.

A future food-capable Matter Engine would need separate validated modules for:
- Ingredient production or sourcing.
- Nutrient and mineral balancing.
- Food-safe separation and purification.
- Texture, structure, fat, flavor, and cooking or finishing processes.
- Allergen, microbiological, chemical-contamination, and shelf-life controls.
- Traceability, labeling, and applicable food approvals.

No home food-synthesis hardware or biological process should be attempted as part of the first Matter Compiler milestone.

## 5. Matter Compiler: the digital bridge

Before manufacturing anything new, NEXUS should prove it can compile a natural-language object request into a valid digital manufacturing package for an existing, understood process.

A future NEXUS Material Intermediate Representation (Material IR) may need to carry:

- User-facing functional specification.
- Geometry, units, dimensions, and tolerances.
- Material identity, composition, properties, and source/lot.
- Internal structure and multi-material regions.
- Manufacturing process and compatible machine capabilities.
- Feedstock, expected yield, energy, cycle time, and waste.
- Environmental, safety, and regulatory constraints.
- Quality inspection method and acceptance thresholds.
- Provenance of design data, simulations, and approvals.

Do not freeze a large schema prematurely. Start with the smallest representation required for one real, end-to-end digital manufacturing workflow; extend it only when a demonstrated process needs additional fields.

## 6. First prototype: Matter Compiler v0

**Target:** a simple, non-load-bearing, non-safety-critical object, such as a cable organizer, using one commercially available material and an existing additive-manufacturing process.

### Required path

1. **Intent:** interpret the request and extract dimensions, function, environment, and constraints.
2. **Specification:** ask for essential missing information or state explicit assumptions.
3. **Design:** generate a parametric CAD model with editable dimensions.
4. **Material choice:** select only from a reviewed material catalog with real process data and usage constraints.
5. **Feasibility checks:** geometry, wall thickness, overhangs, tolerances, build volume, process limits, and known failure modes.
6. **Simulation and validation:** run suitable mesh, geometry, and manufacturing checks; state what was not simulated.
7. **Job package:** produce a traceable design and manufacturing dossier, with formats such as 3MF or STEP where supported by the selected process.
8. **Human inspection:** show design, material, expected time, cost, energy, limitations, and inspection criteria.
9. **Physical execution:** only after a compatible machine and safe operating conditions are separately qualified and explicitly authorized.
10. **Verification:** compare the physical result against dimensional and functional acceptance criteria, then feed defects into the next design iteration.

The first release ends at a reviewable digital package. It does not silently send machine instructions, operate equipment, or claim that a physical object exists.

### Initial success criteria

- A second person can inspect and edit the generated design.
- Units and dimensions are explicit.
- Material and process choices have traceable sources.
- Automated geometry/manufacturability checks pass.
- The output imports into at least one verified downstream tool.
- Limitations and untested assumptions are visible.
- No machine action occurs without separate authorization.

## 7. Industrial and machine interoperability

NEXUS should use existing machine interfaces where they fit, and create adapters where they do not. Relevant starting points include:

- [OPC UA for Additive Manufacturing](https://reference.opcfoundation.org/specs/OPC-40540/1), which defines an information model for additive-manufacturing equipment, jobs, feedstock, and monitoring.
- [MTConnect](https://www.mtconnect.org/about) and [OPC UA/MTConnect collaboration](https://opcfoundation.org/markets-collaboration/mtconnect/), which provide shared semantics and interoperability for manufacturing equipment.
- Existing geometry and manufacturing file formats such as STEP and 3MF, with process-specific exports selected only after compatibility is checked.

These are interfaces and standards to evaluate, not proof that every machine can be remotely controlled or that every vendor exposes the necessary commands. Machine control must use documented, authenticated, qualified interfaces and independent safety interlocks.

## 8. Parallel research workstreams

### Workstream 1 — Feedstock and food pathways

Map which products or ingredients can be produced from air, water, minerals, recovered matter, and external feedstocks. Start with literature, process data, and mass/energy balances. Reuse the existing bounded Core research pipeline as the source-grounding baseline, then improve its provenance and claim verification before expanding. Separate food, non-food materials, and hazardous chemical routes.Separate food, non-food materials, and hazardous chemical routes.

### Workstream 2 — Material discovery and simulation

Evaluate open scientific databases, materials representations, simulation tools, and uncertainty. Candidate starting tools include pymatgen and the Materials Project API, subject to access requirements, data licenses, and reproducibility checks.

### Workstream 3 — CAD and manufacturing compilation

Evaluate CAD generation, parametric design, geometry checking, slicing, multi-material design, inspection, and existing manufacturing standards. Build a digital compiler before physical machine control.

### Workstream 4 — Robotics, process control, and metrology

Research how to coordinate sensors, actuators, robotic cells, calibration, fault detection, machine state, and independent inspection. Begin with simulated or read-only integrations.

### Workstream 5 — Advanced matter

Track atomic/close-to-atomic-scale manufacturing and programmable matter as a frontier research portfolio. Require clear evidence of precision, reproducibility, throughput, material scope, and scale before proposing any product claim.

Research may proceed in parallel. Implementation remains focused on one low-risk benchmark at a time.

## 9. Safety, ethics, and public access

The Matter Engine must expand what people can make without providing an unrestricted path to harm others or living systems.

Requirements include:
- Human approval for physical production jobs and any consequential machine command.
- Machine-local emergency stop and fail-safe behavior independent of the AI.
- Material, chemical, biological, food, thermal, pressure, radiation, and mechanical hazard classification as relevant to each process.
- No bypass of machine guards, sensor limits, safety interlocks, or legal restrictions.
- Traceable feedstock lots, process parameters, outputs, inspection, and waste.
- Privacy and ownership controls for designs and manufacturing history.
- Environmental impact, material scarcity, recyclability, and waste treatment in process selection.
- Clear public contribution and review rules; private user data and unpublished experiments remain private by default.

A universal manufacturing system cannot guarantee zero harm. It can, however, be designed to identify hazards, restrict dangerous operations, demand qualified review, and fail safely.

## 10. Research tickets to open in sequence

| ID | Research task | First expected artifact | Stop condition |
|---|---|---|---|
| MTR-01 | Survey existing manufacturing processes and their feedstock/material limits | Evidence-backed process matrix | Stop when claims cannot be sourced or compared reliably |
| MTR-02 | Study one food-from-feedstock pathway | Mass/energy/nutrient balance report | No physical biology or food experiment |
| MTR-03 | Define the first Matter Compiler benchmark object | Functional spec and acceptance tests | Object must remain non-safety-critical |
| MTR-04 | Evaluate CAD, mesh, and manufacturing interchange formats | Small compatibility test | Do not select a format without a working import/export test |
| MTR-05 | Draft a minimal Material IR from the benchmark | Versioned schema proposal | Do not generalize beyond demonstrated requirements |
| MTR-06 | Map machine monitoring/control standards | Adapter capability and safety matrix | No live machine-control commands |
| MTR-07 | Map atomic-precision and programmable-matter frontiers | Critical research landscape | Do not convert speculative claims into roadmap commitments |

## 11. Research references and maturity notes

- Solar Foods, [Science: gas fermentation and feedstock](https://solarfoods.com/science/). The company explains the use of carbon dioxide, hydrogen, water, electricity, and mineral nutrients in its protein process.
- Solar Foods, [Factory 01 reaches productivity targets](https://solarfoods.com/solar-foods-factory-01-has-reached-its-productivity-targets/), 20 October 2025. The 160-tonne annual capacity is a company-reported production target, not evidence of home-scale replication.
- Wu et al., [Towards atomic-level manufacturing: evolutions and perspectives](https://doi.org/10.1088/2631-7990/aeabdc), published 24 October 2026. This review surveys atomic-level machining, construction, assembly, and characterization alongside unresolved technical challenges.
- [OPC UA for Additive Manufacturing](https://reference.opcfoundation.org/specs/OPC-40540/1), the OPC Foundation's machine information model.
- [MTConnect Institute](https://www.mtconnect.org/about), an industry standards organization for structured manufacturing equipment data.
- [pymatgen](https://pymatgen.org/) and [Materials Project data access](https://docs.materialsproject.org/downloading-data/using-the-api/getting-started), candidate software and data sources for computational materials research. Materials Project API use requires account/API-key setup.
- Canty and Abolhasani, [The past, present and future of self-driving laboratories](https://doi.org/10.1038/s41570-026-00847-2), Nature Reviews Chemistry (2026). Its focus on scalability, generalizability, and complete experimental provenance is relevant to any future NEXUS laboratory network.

The research references establish specific methods and present research progress. They do not establish that a universal matter replicator or general-purpose molecular assembler is currently available.

---

**Matter Engine principle:** one simple user experience may eventually conceal many specialized scientific and manufacturing processes. NEXUS must prove each process, account for every feedstock and unit of energy, and verify every physical result.
