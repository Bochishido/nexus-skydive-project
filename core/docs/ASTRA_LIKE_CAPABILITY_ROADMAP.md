# NEXUS — Astra-like capability roadmap

This roadmap translates GPT-6.3 Astra's published themes into an implementation sequence for NEXUS. It is a target architecture, not a claim that NEXUS has those capabilities today.

| Capability area | What Astra demonstrates in its product description | NEXUS position | Required work |
|---|---|---|---|
| Long-running work | Persistent mode, extended time on a problem, iterative attempts | 0.15 state engine and checkpoint format only | Durable queue, worker, checkpoint database, cancellation, restart/recovery, time/token/cost budgets |
| Tool use / action | Agentic coding and professional workflows | Core 0.9 has a narrow local task runtime; 0.15 validates tool proposals | Server-side tool gateway, authenticated scoped executors, browser/search, controlled file access, sandboxed code runner |
| Self-checking | More ability to investigate failures and refine work | 0.15 has bounded retries and evidence-based review primitives | Deterministic validators, test runners, independent verifier, regression suites, artifact review |
| Audio | Direct audio perception rather than transcript-only processing | Not implemented in the native model | Audio upload/stream adapter, speech and sound event evaluation, latency/privacy controls; native audio-token training is much later |
| Video and motion | Joint audio/video understanding and selective revisiting of moments | Not implemented | Video upload, synchronized audio and frame sampling, timestamp alignment, multimodal model/API adapter, motion-aware test set |
| Long-context collaboration | Retains project details and connects information across documents/apps | Browser-local user-reviewed memory exists in earlier platform | Durable episodic and semantic memory, provenance, retrieval, conflict/correction handling and retention controls |
| Strong reasoning/coding | Flagship model capability | NEXUS Tiny 0.9 is a tiny incoherent smoke-test checkpoint | Rebuild full native training pipeline, license large high-quality data, train at suitable scale, evaluate on held-out tasks; keep provider baselines separate |

## Safe sequence

### 0.15 — Agent runtime foundation (current extension)

Validated plans, DAG dependencies, strict tool registry, permissions, exact-action approvals, stable idempotency envelopes, budgets, checkpoint import/export, explicit reviewed retry, interruption handling and evidence-bearing completion review.

### 0.16 — Durable long-running executor

Build the backend around a durable task queue and checkpoint store. Use short-lived workers that save state after each tool call. Enforce wall-clock deadlines, maximum model calls, token and monetary budgets, per-user quotas and a kill switch. A PWA tab must not be responsible for hours-long execution. Add a user-visible activity log and pause/cancel/review controls.

### 0.17 — Controlled tools and coding sandbox

Start with read-only search/retrieval and project-file inspection. Add file writes and code execution only in isolated workspaces with explicit file scopes. Run tests in a sandbox without access to secrets or the user's personal device. External writes remain approval-gated. Do not expose shell, arbitrary filesystem or unrestricted browser controls directly to the model.

### 0.18 — Multimodal input

Add image, audio and video ingestion through replaceable adapters. For video, preserve timestamps and synchronized audio, sample frames adaptively, and let the user ask about events across time. Transcript-plus-frames is a practical first version; it must not be marketed as native audio/video perception. Native multimodal model training is a separate, much larger research project.

### 0.19 — Persistent memory and skill learning

Separate working, episodic, semantic and procedural memory. Save only provenance-bearing summaries and validated skill recipes. Retrieve relevant experiences, measure whether retrieval helps, support correction/deletion, and defend against prompt injection in stored/retrieved material. Do not call retrieval “model training.”

### 0.20+ — Native model capability program

Recover/rebuild the missing 0.10–0.12 training source before scaling. Mature tokenizer, source rights audits, multilingual corpus plan, model architecture research, compute plan, reproducible training, held-out evaluation, red-team tests, multimodal data rights and model release gates. Provider models can be used as temporary optional engines and baselines, but must remain labelled `external_provider`; they are not the native NEXUS model.

## Essential product truth

Astra-like user experience can be assembled from an agent platform plus external model/tool services before NEXUS's own model reaches that quality. That would be a hybrid NEXUS product, not proof the native model is comparable. The native-from-scratch goal remains separate, harder and resource-intensive. Never merge those two claims in UI, model cards or benchmark reports.
