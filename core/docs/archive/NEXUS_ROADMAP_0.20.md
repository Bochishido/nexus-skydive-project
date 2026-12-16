# NEXUS — Milestone Roadmap after Core 0.20.0

This roadmap is a development plan, not a claim that future features already exist. A milestone is marked complete only after its acceptance checks pass.

## Current baseline

Core 0.20.0 delivers the Obsidian Glass responsive UI/PWA upgrade. The recovered app and local tools remain intact. The native model is still a small base next-token predictor with no demonstrated assistant capability. Live Worker deployment, production task execution, user-reviewed training data, physical Android installation tests and multimodal input are still outstanding.

## Milestones

### 0.20.0 — Obsidian Glass UI and PWA  
**Status: completed in this release**

Acceptance: new visual hierarchy, mobile bottom navigation, responsive Studio navigation, actual uploaded benchmark values, no fictitious health metrics, PWA hero asset and icon update, 321 automated tests and five-viewport browser checks.

### 0.20.1 — Real-device usability and accessibility

Priorities:
- Test on the actual HONOR ALI-AN00 / Android 15 with Chrome and installed PWA.
- Check tap targets, gesture-area clearance, font scaling, keyboard behavior, screen-reader labels, contrast and reduced-motion settings.
- Fix issues from real screenshots and device feedback; do not alter the approved visual identity without a reason.
- Validate offline launch, browser storage, export/import recovery and service-worker updates on an HTTPS origin.

Exit gate: user-confirmed install and navigation tests on the target phone, successful backup/restore test, and no critical accessibility or layout defects.

### 0.21 — Reliable workspace and data layer

Priorities:
- Add versioned IndexedDB storage with explicit migrations and exportable backups; retain a safe fallback for browsers that do not support it.
- Separate projects, task runs, memories, datasets, model runs and settings into clear stores.
- Add import validation, size limits, duplicate detection, restore preview and rollback.
- Add empty, loading, success, partial-failure and recovery states to every workflow.

Exit gate: migration tests from older local-storage records, corrupted import rejection, backup/restore round trip, quota handling and device storage tests.

### 0.22 — Live NEXUS connection and deployment

Priorities:
- Provide a guided Worker setup flow and a one-screen connection diagnostic.
- Keep API credentials out of browser exports and ordinary local storage; use server-side secrets.
- Test health, authentication, inference, timeout, rate limit, malformed responses, provider outages and recovery.
- Document the simplest deploy path and offer a reliable static PWA deployment path.

Exit gate: live end-to-end tests against a deployed Worker, security review, no credential leakage, documented rollback and user-confirmed Android connection.

### 0.23 — Persistent agent execution

Priorities:
- Connect the existing planner/runtime to a durable task queue and persistent storage.
- Implement only explicitly registered tools with typed arguments, scoped permissions and user approval for side effects.
- Add cancellation, pause/resume, checkpoint recovery, retry policy, idempotency, audit logs and per-task budgets.
- Show the user what the agent is doing, which tool it is using, what data leaves the device and what still needs approval.

Exit gate: real integration tests against permitted tools, replay/recovery tests, permission tests, audit review and proof that interrupted side effects are never silently repeated.

### 0.24 — Rights-reviewed multilingual dataset

Priorities:
- Prepare a curated English/Burmese corpus from user-owned, public-domain or explicitly licensed sources.
- Record provenance and actual license terms; quarantine unclear rights, sensitive-data flags and unresolved duplicates.
- Keep all chunks from a source document in one split; freeze validation and held-out test manifests.
- Human-review data samples and preserve a dataset card, sources register, redaction log and hashes.

Exit gate: the user has supplied or selected the actual corpus, every source has been reviewed, training permissions are documented, split leakage checks pass and a dataset card is approved. No model scale-up before this gate.

### 0.25 — Native-model capability training

Priorities:
- Run resource preflight on hosted GPU compute before choosing model size.
- Establish reproducible base-model training with loss curves, checkpoints and compute accounting.
- Add instruction data and supervised fine-tuning only after the base model and dataset gates pass.
- Add preference/safety tuning only when a reliable human evaluation protocol and enough reviewed comparisons exist.
- Evaluate Burmese and English separately on held-out tasks; publish failures, not only best scores.

Exit gate: reproducible experiments with held-out results, stable generation, clear training provenance, human-rated instruction following and documented resource costs. Next-token loss alone is never a capability pass.

### 0.26 — Native inference and Ask integration

Priorities:
- Serve the native model through an authenticated inference service with bounded context, timeouts, quotas and logging controls.
- Add the native adapter to NEXUS Ask behind an explicit model selector and experimental label.
- Compare native and optional external adapters on identical tasks; do not label an external response as a native response.
- Add user-facing failure and fallback handling.

Exit gate: live native Ask conversations on the deployed service, security and load tests, evidence-based capability card and rollback path.

### 0.27 — Multimodal and advanced agent skills

Priorities:
- Treat vision, audio, speech and video as separate engineering tracks with explicit model/data requirements.
- Add upload preview, size limits, consent, privacy notices and transcript/source provenance.
- Add browser, files, coding and research skills one at a time with permissions, sandboxing, evidence and user-visible logs.

Exit gate: each modality/tool has task-specific tests, clear supported formats, privacy/security review and verified Android UX. No fake buttons or placeholder completions.

### 0.28 — Reliability and public release readiness

Priorities:
- Run regression, security, abuse, data integrity, accessibility, performance and recovery suites.
- Compare against public, reproducible baselines only on equivalent tasks and settings.
- Publish model card, system card, dataset card, deployment guide, limitations and incident/rollback process.

Exit gate: independent review, reproducible evaluation, verified live deployment, complete restore path, physical-device QA and an explicit release decision.

## Definition of done for every milestone

1. The implementation exists in source and is wired into the real app.
2. A user can exercise it end to end; no mock result is labelled as real execution.
3. Tests cover success, invalid input, failure, interruption, recovery and security boundaries.
4. UI checks cover phone and desktop sizes; physical Android testing is recorded separately.
5. Documentation states what was tested and what was not tested.
6. Artifacts are reproducibly packaged and checksum-verified.
7. Any capability claim is supported by held-out evaluation evidence, not visual design or training loss alone.

## Completion policy

The NEXUS aspiration is to become an independent, capable AI system. No schedule, version number or test count guarantees parity with ChatGPT, Claude, Gemini, DeepSeek or Astra. The project is complete only when its stated acceptance gates are met and the remaining limitations are explicitly accepted.
