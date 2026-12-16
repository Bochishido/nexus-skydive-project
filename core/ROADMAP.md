# NEXUS Major Milestone Roadmap

## 0.27.0 — Local Agent Workspace (software milestone)
- Four explicitly registered browser-local Project Vault tools: list, search, read and create-only draft.
- Policy/permission checks, strict schemas, result budgets and exact approval for the only write.
- IndexedDB run checkpoints, bounded history, interruption recovery and no automatic retry.
- Exact Project Vault source verification before read/search handoffs; committed draft byte readback and SHA-256.
- UI fails closed until checkpoint storage is ready and explains HTTPS requirements.

## 0.27.1 — Real device acceptance and reliability
- On HONOR Android under HTTPS, test 32/128/480 MB OPFS diagnostics, project import, pause/resume, duplicate import, same-size corruption recovery, page reload, Chrome restart, PWA update and backup restore.
- Exercise local Agent Workspace against real imported files: list/search/read; create a draft only after approval; reload history and verify it; test interruption and recovery.
- Record measured quota, import/readback times, errors and thermal conditions; fix any handset-specific defect.

## 0.28 — Live hosted AI acceptance
- Deploy the Cloudflare Worker in the user's account; test real Gemma inference, origin policy, token handling, provider errors, usage, latency and cost controls.
- Keep hosted AI optional; offline Project Vault and local research tools remain usable.

## 0.29 — Model-assisted constrained planning
- Allow the hosted model to propose a plan only against an explicit safe tool registry.
- Validate tool names, schemas, dependencies, permissions and budgets before execution.
- Preserve approval gates; read-only calls can be optionally auto-approved by policy, writes require exact human approval.
- Test prompt injection from imported files, tool output limits, stale evidence and checkpoint recovery.

## 0.30 — Production durable agent execution
- Build a server-side durable queue with authenticated jobs, persisted states, cancellation, idempotency, retries, human approval, audit events and worker-restart recovery.
- Connect only explicitly registered external tool executors. No arbitrary shell/device control or unreviewed external side effect.

## 0.31 — Native model and multilingual data
- Create reviewed Burmese/English corpora with source provenance and verified permitted uses.
- Run reproducible hosted training and held-out evaluation; publish model cards, capability results and compute measurements.
- Integrate native inference into Ask only after useful quality/safety/stability gates are met.

## 0.32+ — Document and multimodal capabilities
- Add isolated PDF/DOCX extraction, image/audio/video understanding, semantic retrieval and privacy controls with size limits, citations and modality-specific tests.
- Assess signed Android packaging, accessibility, security review and independent capability evaluation.

A milestone is complete only when the implementation, tests and external acceptance evidence pass. A plan, UI label or synthetic benchmark is not proof. Overall NEXUS is not 100% complete.
