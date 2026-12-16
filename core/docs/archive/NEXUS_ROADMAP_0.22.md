# NEXUS Roadmap — Core 0.22

This roadmap separates working software, deployment steps and research objectives. A milestone is complete only when its acceptance checks are backed by reproducible evidence.

## Completed source milestones

- **0.20 — Mobile-first Obsidian Glass app:** approved dark emerald/teal identity, simplified home, responsive navigation, real local research and simulation modules.
- **0.21 — Workspace protection:** local IndexedDB recovery mirror, localStorage compatibility, full-workspace backup/restore with preview and explicit confirmation.
- **0.22 — Cloudflare connector hardening:** active model migrated to Gemma 4, structured function-call output, strict CORS origin allowlist, authenticated no-inference diagnostics, user-confirmed live-inference smoke-test endpoint, no model-selected action execution.

## Immediate deployment acceptance gate

1. Publish PWA site to HTTPS.
2. Deploy the Worker with AI binding.
3. Set a high-entropy `NEXUS_ACCESS_TOKEN` Worker secret.
4. Configure exact `NEXUS_ALLOWED_ORIGINS`.
5. Verify Worker + token from the app.
6. Run the explicit live model smoke test and retain request ID, latency, usage and safe error metadata.
7. Create one planning request and one Research request; human-review the results and citations.

These account-level checks cannot be marked done by unit tests or a mocked AI binding.

## Next engineering milestones

- **0.23 — Durable cloud agent execution:** deployment-backed queue/checkpoint store, ownership/authentication, idempotency, cancellation, tool registry with strict schemas and action-specific consent, audit events, retry budgets, rollback/compensation, operational monitoring.
- **0.24 — Dataset and evaluation program:** build a Burmese/English user-approved corpus, record rights and source metadata, group-disjoint splits, PII review, independent held-out tasks, human rubric and reviewer agreement.
- **0.25 — Native-model capability experiments:** benchmark model size/tokenization/context and compute cost, train on rights-reviewed corpus, measure held-out loss and task quality, compare against baselines; do not claim assistant readiness based on loss alone.
- **0.26 — Native inference and Ask integration:** secure serving, streaming only after test coverage, cancellation, context/memory policies, clear model attribution, fallback routing measured by task/domain.
- **0.27 — Multimodal and advanced tools:** image/audio/video pipelines with clear permissions, sandboxing, deterministic verification and privacy retention controls.
- **0.28 — Release readiness:** real HONOR device test, accessibility, reliability, restore exercise, security review, abuse controls, deployment rollback, documented known limitations.

## Long-term research goal

NEXUS should become a capable, independent AI system. That is a long-term research objective, not a claim about the current base model. Frontier-level competitiveness requires large-scale data, compute, alignment, multilingual quality, tool-use, safety and independent task-matched evaluation. It cannot be guaranteed by this roadmap.
