# NEXUS Skydive — Deferred Technology Watchlist

**Recorded:** 2026-12-31 (Asia/Yangon)  
**Status:** Research only. No dependency, runtime, architecture, or milestone change is approved by this record.  
**Purpose:** Preserve useful discoveries without expanding the active Skydive workload.

## Operating rule

Finish and qualify the existing Android foundation before adopting any item below. A candidate moves into implementation only when it closes a demonstrated requirement gap, beats the current approach on a reproducible test, has acceptable licensing and privacy terms, works within the free-first constraints, and receives a scoped implementation decision.

This is a watchlist, not a roadmap commitment. Re-check project health, release state, current versions, model availability, licensing and device support at the time of evaluation.

## Candidate register

| Candidate | What it actually is | Potential future value | Why it is deferred |
|---|---|---|---|
| [Blood](https://github.com/anomalyco/blood) | AnomalyCo's experimental general-purpose programming language. It is not an OpenAI language and not an agent communication protocol. Its Android ARM64 target is a cross-compilation target, not proof of mature Android app integration. | A tightly isolated native library or CPU-bound experiment, only if Kotlin/JNI cannot meet a measured requirement. | Pre-1.0 and not needed for Android lifecycle, permissions, UI, persistence or task authority. Do not place security, cryptography, permission or policy enforcement in an experimental language. |
| [OpenAI Harmony](https://github.com/openai/harmony) | Structured conversation serialization for roles, channels, tool calls/control flow and multimodal content. It is not a programming language or general agent-to-agent protocol. | Correct prompt/response parsing when Skydive directly runs a compatible raw model such as gpt-oss and must construct or inspect Harmony streams. | Current inference adapters should own provider/model-specific formatting. No direct raw Harmony runtime is currently justified. |
| [Model Context Protocol Kotlin SDK](https://github.com/modelcontextprotocol/kotlin-sdk) | Kotlin Multiplatform SDK for MCP clients and servers. MCP exposes tools and resources to AI applications. | A typed, standardized adapter if Skydive later needs to connect to multiple independent tool servers. | The current Android tool surface is small and native. Adding an SDK before there is a real server interoperability requirement adds transport, lifecycle and security surface. Validate Android API 30 compatibility and transport behavior first. |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | On-device speech/audio toolkit with ASR, TTS, VAD and related pipelines, including Android integrations. | Comparative candidate for partial/streaming ASR, VAD and speech capabilities, especially when current chunk-based recognition is insufficient. | Skydive already contains Nara SAR ASR and Nara TTS. Benchmark those first against the same Burmese, English and code-switched samples. Model availability, quality and model-specific licenses must be checked; toolkit support does not prove Burmese quality. |
| [llama.cpp](https://github.com/ggml-org/llama.cpp) | Local inference runtime for GGUF models. | Alternate runtime only if a defined model or hardware requirement cannot be met by the current LiteRT-LM path. | Already part of the Karen exploration. Avoid duplicating model runtimes in Skydive without a comparative device benchmark and a clear maintenance reason. |
| [A2A](https://github.com/a2aproject/A2A) | Agent-to-Agent protocol for separate agent systems to discover capabilities and collaborate. It is distinct from MCP: MCP connects an app to tools/resources; A2A connects agents. | Future federation when Skydive must delegate work to separately deployed assistants with independent identity, capability and task lifecycles. | Skydive's current execution boundary is local Android plus an optional proposal-only Core endpoint. An agent network is unnecessary complexity before one reliable local task loop is complete. |
| [GlossoGen](https://github.com/agencyenterprise/GlossoGen) | Research/evaluation platform for experiments with multi-agent communication under constraints and emergent shorthand. | Offline research into whether constrained communication can reduce token or bandwidth use without harming task correctness. | Research harness, not a production agent protocol. Requires reproducible baselines, human-readable traces and failure analysis before any practical claim. Current repository declares Python 3.14+; verify environment and dependencies at evaluation time. |
| Neuralese / emergent agent shorthand | A broad research idea in which agents develop compressed, non-human-readable communication. It is not an OpenAI standard or a settled interoperability protocol. | Research question for communication efficiency in isolated experiments. | Non-human-readable messages can damage inspectability, debugging, provenance and safety. Never replace human-auditable task/action records with opaque shorthand. |
| [GibberLink](https://github.com/PennyroyalTea/gibberlink) | Demonstration of data exchange over an acoustic channel. | Narrow research into acoustic data transport where ordinary networking is unavailable or undesirable. | Not needed for a phone assistant with structured local/network protocols. Adds noise, reliability, privacy and user-experience costs without solving a current Skydive problem. |

## Adoption gate

Before any candidate enters a Skydive milestone:

1. **Requirement:** Name the existing user-visible requirement that is not met today. “New”, “faster” or “more intelligent” is not sufficient.
2. **Baseline:** Measure the current implementation first, on the exact same workload and device.
3. **Device evidence:** For Android runtime candidates, test on the actual HONOR ALI-AN00 / Android 15 / MagicOS 9. Record latency, peak memory, thermal behavior, battery impact, crashes, binary/download size and offline behavior.
4. **License and cost:** Review the exact runtime, model, dataset and redistribution licenses separately. Confirm free-tier quotas, data handling and whether any account or paid fallback is involved.
5. **Isolation:** Prototype behind a narrow adapter or feature flag. Do not replace Android's permission, approval, task-state, audit or emergency-stop authority.
6. **Correctness:** Compare against a fixed test corpus and acceptance thresholds. Preserve human-readable logs, source/version identifiers and reproducible outputs.
7. **Decision:** Record adopt/reject/defer with evidence, owner approval, rollback plan and measurable acceptance criteria.

## Current Skydive priority

The active priority remains the existing Android implementation: establish one authoritative project/source baseline, complete foundation and architecture audit, fix verified acceptance failures, validate on the physical HONOR device, and only then plan the next capability increments.

No candidate in this list is a current dependency or a reason to delay finishing existing work.

## Research references and version caution

- Blood Android target documentation: https://github.com/anomalyco/blood/blob/dev/docs/targets.md
- OpenAI Harmony format guide: https://github.com/openai/harmony/blob/main/docs/format.md
- MCP Kotlin SDK documentation: https://kotlin.sdk.modelcontextprotocol.io/
- A2A protocol documentation: https://a2a-protocol.org/
- GlossoGen research paper: https://arxiv.org/abs/2609.01491

Repository release tags and model licenses change. This record intentionally avoids locking versions as implementation recommendations. Re-verify official releases and license files before adopting anything.
