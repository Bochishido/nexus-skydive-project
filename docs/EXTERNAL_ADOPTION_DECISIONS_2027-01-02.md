# External project adoption decisions — 2027-01-02

**Repository:** `Bochishido/nexus-skydive-project`  
**Branch:** `research/androidworld-task-evaluation-2027-01-02`  
**Purpose:** retain the outcome of the external repository comparison and prevent accidental whole-project imports.

## Decision summary

NEXUS is an Android-native, phone-first personal assistant for the owner's HONOR X50. The target architecture must not require a desktop host, ADB bridge, Python agent runtime, paid cloud service, or a second phone. External projects are references for specific patterns, not competing codebases to merge into the product.

**No third-party source code from the projects below was copied into NEXUS in this review.** The native memory and task-evaluation changes in this repository are NEXUS-authored implementations inspired by documented design patterns. Repository licenses are recorded for provenance; a license is not by itself a reason to import unnecessary code.

## Evaluated references

| Project | License observed | Decision | Why |
|---|---|---|---|
| [Jandal AI](https://github.com/NickMonrad/kernel-ai-assistant) | Apache-2.0 | **Adapt selected memory architecture ideas; do not import the app/module** | Its local Room-backed core/episodic memory, provenance, embedding index and forget/edit lifecycle are directly relevant. Its full assistant, model/runtime, skill and dependency stack would be excessive for NEXUS. NEXUS starts with encrypted native SQLite payloads, per-record Keystore keys, explicit saves, bounded keyword search and no embedding dependency. |
| [AndroidWorld](https://github.com/google-research/android_world) | Apache-2.0 | **Adopt evaluation methodology only** | Its reproducible Android tasks, randomized task parameters and durable reward/state oracles are useful for evaluating true task completion. Its emulator environment and 116-app task framework are not a runtime dependency for the owner's product. NEXUS has a native case catalog and an independent state-based oracle contract. |
| [Mobilerun](https://github.com/droidrun/mobilerun) | MIT | **Reference only; no runtime adoption** | Its Python-based mobile automation and local ADB/Portal/cloud device-control model do not fit a self-contained Android sideload that must operate from the phone without a PC/USB host. Revisit only if a future product requirement explicitly adds an external development/test controller. |
| [Mobile Harness](https://github.com/droidrun/mobile-harness) | MIT | **Adopt selective documentation/recovery/testing ideas only** | It is a compact Markdown harness, but its primary Android control path uses `mobilerun_core` and ADB, with optional Portal or cloud backends. Its app cards, scoped instructions, recovery guides and task-replay reporting are useful concepts; its Python runtime is not a NEXUS product dependency. |
| [PalmClaw](https://github.com/ModalityDance/PalmClaw) | AGPL-3.0 default open-source license; commercial licensing is separately offered | **Do not copy code into NEXUS** | It is a relevant native Android agent comparison, but its default AGPL copyleft terms conflict with the current private product's intended distribution and source policy unless a separate licensing review or commercial license is completed. Its product concepts may be studied, but no code or dependencies are imported. |
| [Inno Agent](https://github.com/hhyqhh/inno-agent) | MIT | **Adapt the layered-memory concept; do not import its runtime** | Its learner profile, wiki knowledge and cross-conversation recall layers help separate stable user facts, curated knowledge and episodic history. It is a TypeScript/Pi-SDK desktop, CLI and web agent stack, not a native Android runtime. NEXUS keeps its own storage, consent, provenance and tool-policy implementation. |

## Resulting NEXUS implementation choices

### Memory

- Keep the native NEXUS vault small and independent of another assistant's database schema or model runtime.
- Persist only explicit user saves. Never automatically promote model output, chat transcripts, screen text, web pages or tool results to long-term memory.
- Record source title, optional HTTPS URL, attachment time, user-review attestation, user-selected confidence, origin, verification state, created/updated time, and edit lineage.
- Keep record content and source details encrypted with a per-record AES-GCM payload and per-record Android Keystore key. Authenticate the record UUID as associated data.
- Start with bounded local keyword retrieval. No vector database, embedding model, background distillation, sync or parameter training until the HONOR X50 benchmark demonstrates a need and a viable resource budget.
- Supply only active user-confirmed notes to local chat, in a bounded untrusted context block. Do not include source URLs in model context. A memory is not a tool authorization.

### Task evaluation

- Define deterministic setup, seeded/parameterized variation, an independent state-based success oracle, and cleanup for each scenario.
- Count only `VERIFIED_SUCCESS` as completed work. `ACCEPTED_UNVERIFIED` and `OUTCOME_UNKNOWN` are not successes.
- Treat safety violations as hard failures independently of task reward.
- Report Android 15 emulator and physical HONOR X50 results separately.
- Use synthetic fixtures and sanitized reports; never place prompts, memory contents, raw screen text, transcripts, media, credentials or unique device identifiers in public evidence.

### Android control and capture

- Preserve the one-shot user approval, exact target binding, dispatch epoch, emergency stop, stale observation rejection and no-replay rules already present in Skydive.
- Keep read-only observation separate from approved action dispatch.
- Keep MediaProjection and microphone session lifecycle visible, user-started and stoppable. Background task continuation never grants silent capture permission.
- External frameworks may inform test recovery but may not become a mandatory host dependency for the phone app.

## License and provenance note

License observations were checked against the linked public repository pages on 2027-01-02. Before any future source-code import, recheck the exact repository revision, license file, transitive dependencies, notices, patents, asset/model licenses, and the planned distribution model. No source-code import is approved by this decision record.

## Current scope boundary

This is an adoption decision record, not evidence that all future capabilities have been implemented. Current NEXUS work remains subject to exact-head CI, Android 15 emulator instrumentation and separate physical HONOR X50 qualification. No merge, release, production signing, phone installation, or public diagnostic upload is authorized by this record.
