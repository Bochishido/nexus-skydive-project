# NEXUS Skydive — Voice Access-inspired Android Intelligence Architecture

**Document status:** Proposed architecture specification; owner decisions recorded, technical audit and implementation approval still required.  
**Decision date:** 2026-12-28 (Asia/Yangon)  
**Repository:** `Bochishido/nexus-skydive-project`  
**Product:** NEXUS Skydive, native Android  
**Reference:** Google Voice Access, based on the user-provided APK and app-info screenshot. This is a behavioral/product reference, not permission to copy proprietary source, assets, grammar files, private APIs or binaries.

## 1. Purpose and outcome

Evolve NEXUS Skydive from a voice-capable assistant into a reliable, user-directed Android agent that can understand the current device context, plan tasks, interact with accessible applications, verify outcomes, recover safely, and explain what it did.

The goal is not to clone Voice Access. Reuse useful interaction patterns—voice navigation, semantic element targeting, numbered visual targeting, dictation/editing and accessibility-driven control—while combining them with NEXUS reasoning, multimodal perception, durable tasks, provider routing and evidence-based verification.

**Core outcome:** listen or receive an instruction → understand context → plan → authorize → execute bounded actions → observe actual results → verify → recover or report truthfully.

## 2. Owner-approved product decisions

These are user decisions, not open proposals:

| Decision | Approved value |
|---|---|
| Android control | Hybrid: NEXUS-native Android control plus compatible existing Android accessibility tools where useful |
| Autonomy | High autonomy within strict safety and platform boundaries |
| Scope | Study/adapt every useful Voice Access capability and add NEXUS improvements |
| Primary launch language | English |
| Vision | Fused accessibility + screen + camera perception |
| Background behavior | Persistent availability and permitted ongoing work, subject to Android/OEM restrictions |
| Intelligence connectivity | Adaptive local/cloud; local-first where practical, cloud when useful and explicitly configured |
| App compatibility | Aim for all accessible applications, with honest capability tiers and limitations |
| Platform | Android-first; no PC/desktop dependency |
| Device qualification target | HONOR ALI-AN00 / HONOR X50, Android 15 / MagicOS 9, ARM64 |
| Cost policy | Free-first/open-source preference; no mandatory paid service, subscription, hosting or automatic paid fallback |
| Implementation status | Discussion/specification only until separately approved |

English is the launch acceptance language. Keep localization interfaces extensible for Burmese and other languages later; Burmese-English code-switching is not a launch blocker.

## 3. Product scope and feature catalogue

### 3.1 Voice interaction
- Natural English commands and follow-up context.
- Voice navigation, command confirmation and spoken task status.
- Dictation, text selection, replacement, deletion and editing where Android/app APIs permit.
- Interruption, cancellation, pause/resume and user takeover.
- Provider-independent speech input/output adapters.
- No claim of continuous low-latency speech until partial ASR, VAD, turn detection, barge-in and echo handling are implemented and measured.

### 3.2 Android UI understanding and control
- Inspect available AccessibilityService events and accessible node trees.
- Identify element role, label, text, bounds, enabled/clickable state and supported actions.
- Semantic targeting by meaning/label before coordinate targeting.
- Supported click, long-click, scroll, text set, focus, back/navigation and gesture operations.
- Optional numbered overlay for ambiguous visual targets.
- App capability registry and app-specific workflow adapters.
- Optional NEXUS IME/voice keyboard investigation; it must not silently replace the user's selected keyboard. Android permits one active IME at a time.
- Never assume every application exposes a complete or truthful accessibility tree.

### 3.3 Fused perception
Three evidence sources:
1. Accessibility tree/events (preferred low-cost semantic source).
2. User-authorized screen capture and visual analysis (fallback/confirmation).
3. CameraX real-world perception (separate physical-world source).

Use event-driven acquisition, not continuous heavy inference. Attach timestamps, source identity, freshness, confidence and provenance to observations. Establish and test a common monotonic time model before claiming synchronized audiovisual reasoning. Do not assume camera, MediaProjection and audio timestamps already share a clock.

Screen capture must use the Android MediaProjection consent flow and supported lifecycle. Camera/microphone access must remain transparent and permission-bound. Secure-window restrictions must be respected.

### 3.4 Autonomous task execution
- Convert user intent into a structured, bounded task graph.
- Declare preconditions, expected postconditions, action class, required permissions and rollback/compensation where possible.
- Execute one bounded action at a time through approved adapters.
- Persist task identity, state, checkpoint, deadlines, retry budget and evidence.
- Support interruption, cancellation, process restart reconciliation and eligible resumption.
- Never blindly replay an uncertain external side effect after process death.
- Use idempotency keys where possible; otherwise choose at-most-once dispatch when outcome is uncertain.
- Maintain an action/task journal with redacted evidence.

### 3.5 Verification and recovery
- Verify the resulting UI/app/device state, not merely that an API call returned success.
- Compare observed postconditions against the task's intended outcome.
- Distinguish COMPLETED, PARTIAL, FAILED, BLOCKED, CANCELLED and UNKNOWN.
- Retry only bounded, safe, repeatable actions.
- Re-plan when observations change; request help when confidence is insufficient.
- Preserve the original failure and every repair/retest result.

### 3.6 Application compatibility tiers
- **Tier 1 — Semantic:** accessible UI tree and supported actions provide reliable control.
- **Tier 2 — Fused fallback:** accessibility plus visual grounding/gestures provide limited or app-specific interaction.
- **Tier 3 — Restricted:** read-only, partial support or user-directed handoff where app/system restrictions prevent reliable interaction.

“All applications” is an interoperability objective, not a guarantee that every app, secure surface, custom canvas or protected workflow can be controlled. The capability registry must report actual support and limitations per app/version.

## 4. Target architecture and module boundaries

1. **Interaction Layer:** voice, text, touch, camera and user-authorized screen sessions.
2. **Perception & Context Engine:** accessibility events/tree, screen observations, camera observations, app identity, freshness and confidence.
3. **Intent & Planning Engine:** language understanding, context resolution, task decomposition and expected postconditions.
4. **Policy & Authorization Engine:** central action classification, permissions, approvals, scope and risk checks.
5. **Execution Adapters:** native Android accessibility/gestures/intents; optional compatible external integrations; no private API dependency.
6. **Task Runtime:** bounded scheduler, durable state, checkpointing, cancellation, interruption and recovery.
7. **Verification Engine:** independent observation and postcondition checking.
8. **Memory & Capability Registry:** user-approved preferences, task history, app capability profiles and provider availability.
9. **Provider Router:** local LiteRT-LM and optional configured cloud providers such as Gemini; explicit consent, budget/rate limits and offline fallback.
10. **Diagnostics & Feedback:** task journal, device self-test, evidence export, voice/visual status and sanitized bug reports.

**Required control flow:** model/provider output is untrusted data. It may propose a plan but cannot grant permission, approve itself, bypass the policy engine or directly invoke arbitrary device actions. Every execution adapter must receive a validated action envelope from the policy gate.

Android owns device permissions, foreground-service lifecycle, emergency stop and local action authorization. NEXUS Core is optional connected intelligence; a cloud plan is a proposal, never an executable phone command until Android validates and authorizes it.

## 5. Autonomy and safety policy

High autonomy means independent completion of eligible tasks, not unrestricted access.

| Class | Examples | Default policy |
|---|---|---|
| L0 — Read-only | Inspect accessible UI, summarize a permitted screen | Execute within privacy/consent rules |
| L1 — Reversible | Open app, navigate, scroll, change a reversible view setting | Execute independently when intent is clear |
| L2 — Sensitive side effect | Send a message, publish content, share private data, install app | Require fresh, action-bound confirmation unless a narrowly scoped user authorization explicitly covers it |
| L3 — High impact/irreversible | Payment, purchase, transfer, account/security change, destructive deletion | Explicit confirmation immediately before action; never infer approval from prior unrelated consent |

Additional invariants:
- Central policy gate is mandatory for every adapter and plugin.
- Approval is scoped to exact action/target/content, expires, is one-shot and cannot be replayed.
- User interruption/takeover outranks the agent.
- Emergency stop disarms execution and cancels eligible pending work.
- No model/provider can approve its own action.
- No bypass of Android permission dialogs, secure-window protections or app authentication.
- No credential/OTP extraction or exposure in logs/prompts.
- Minimize captured data; redact secrets and private content.
- Cloud transmission is opt-in/configurable, visible, bounded and avoidable for sensitive content.
- Preserve an auditable, user-inspectable action history.

## 6. Background and Android lifecycle contract

“Persistent” means persistent availability and recoverable, user-visible, policy-compliant work—not unlimited background execution or hidden surveillance.

- AccessibilityService is enabled explicitly by the user and remains subject to Android/OEM lifecycle.
- Use foreground services only for eligible, user-visible ongoing work with correct service types, notifications and runtime prerequisites.
- WorkManager is for deferrable work, not a substitute for a continuous real-time session.
- Microphone, camera and MediaProjection have distinct permissions, service types and lifecycle constraints.
- MediaProjection requires system consent for each new session; do not silently restart screen capture after process death/reboot.
- Android 15 restrictions on foreground-service starts and BOOT_COMPLETED apply. Do not promise background microphone/camera starts that the platform prohibits.
- Screen sharing and microphone concurrency must be qualified for exact start order and independent stop/revocation paths. Current inspected screen-share work requires Listen before Share screen for the microphone FGS type to be included at session start; late microphone start is rejected.
- On process death, persist safe task metadata, reconcile uncertain operations and never replay an unknown side effect.
- HONOR MagicOS battery/autostart policies require physical-device tests and honest user guidance.

## 7. Candidate technologies and dependency decisions

Candidates only; verify against the active branch, pinned versions, licenses and Android 15 behavior before implementation:
- Kotlin + Jetpack Compose: native app/UI.
- Android AccessibilityService, AccessibilityNodeInfo, GestureDescription: native control.
- Android intents and supported app APIs: preferred integration where available.
- CameraX: physical camera.
- MediaProjection + foreground service: user-authorized screen capture.
- Android SpeechRecognizer / offline ASR (including existing Nara SAR work): speech input.
- Android TTS / existing Nara TTS: speech output.
- Optional IME: advanced text input; investigate only after accessibility text-entry gaps are measured.
- LiteRT-LM Android 0.20.1: local inference candidate already present in project context; verify actual branch/version/device compatibility.
- Gemini API / NEXUS Core Worker: optional configured cloud reasoning; no automatic paid fallback.
- Kotlin coroutines: asynchronous coordination.
- Existing durable task store: inspect current JSON snapshot implementation and ADR target before choosing Room/SQLite migration. Do not introduce a second competing task store.
- WorkManager: deferrable background work.
- Android Keystore: protect locally stored credentials/tokens if any are needed.

Do not add dependencies merely because they are listed here. Reuse audited working components, pin versions, check licenses/security and measure device cost.

## 8. HONOR X50 resource and performance budgets

Preserve existing device constraints:
- Overall NEXUS runtime target below 2.5 GB RAM; measure peak and steady-state, do not infer from model file size.
- Avoid concurrent large-model loads; use single-flight admission and dynamic model residency.
- Existing practical model import/loading ceiling is around 2.8 GB with an absolute observed planning ceiling around 2.9–3.0 GB; this is not a promise that such a model will run.
- ARM64 distribution; Android 15 / MagicOS 9 qualification on HONOR ALI-AN00.
- Event-driven perception, bounded frame/audio buffers, latest-frame semantics, explicit cancellation and deterministic cleanup.
- Record cold/warm initialization, first-token latency, action latency, peak memory, frame cadence/drop rate, thermal state, battery drain and long-duration stability.
- Proposed performance targets are provisional and must be measured under documented conditions: routine command interpretation P95 ≤1.5 s; simple action initiation P95 ≤2 s; verification P95 ≤3 s. Separate local and cloud-assisted measurements.

## 9. Risks and mitigations

| Risk | Severity | Mitigation / evidence |
|---|---|---|
| Android 15/OEM background limits | Critical | Capability-aware lifecycle, explicit UI and HONOR qualification |
| Unsafe or wrong action | Critical | Central policy, action-bound approval, verification and emergency stop |
| Missing/stale accessibility nodes | High | Freshness checks, screen fallback, confidence threshold |
| Vision model misidentification | High | Multi-source corroboration; stop when uncertain |
| Duplicate external side effects | Critical | Idempotency, at-most-once uncertain dispatch, no-replay recovery |
| Privacy leakage | Critical | Data minimization, redaction, local-first routing, explicit cloud consent |
| Device RAM/thermal/battery | High | Bounded workloads, single-flight models, physical measurements |
| App UI/version changes | High | Capability registry, regression fixtures and app-version tracking |
| MediaProjection/mic/camera lifecycle | Critical | Consent, correct FGS types, revoke/stop/process-death instrumentation |
| Unsupported apps/secure screens | High | Tiered compatibility and truthful partial/blocked outcomes |
| Provider outage/free-tier changes | Medium-high | Provider abstraction, quotas, local fallback, no paid fallback |
| Accessibility policy/distribution | High | User-assistance purpose, transparency and policy review |

## 10. Proposed milestone roadmap

These are proposed milestones for the Voice Access-inspired workstream; they do not replace or silently reorder existing M1.x/Alpha work.

- **VAI-M0 — Repository and architecture audit:** inspect current source, active PR stack, ADRs, permission/lifecycle implementation, tests, dependency graph and exact branch SHA. Produce an implementation map and resolve conflicts. Exit: approved specification and traceability.
- **VAI-M1 — Accessibility foundation:** service lifecycle, event/node reader, capability detection, action envelope, semantic targeting, privacy filters and test harness. Exit: representative UI identification/action tests on emulator and device.
- **VAI-M2 — English voice-to-action:** speech adapter, intent schema, context resolution, dictation/editing, cancellation and structured plan generation. Exit: command-to-plan tests and supported device workflows.
- **VAI-M3 — Fused perception:** timestamped accessibility/screen/camera observations, confidence/freshness, event-driven capture and bounded visual fallback. Exit: perception provenance and synchronization tests; no claim of continuous AV until proven.
- **VAI-M4 — App compatibility:** tiered registry, adapters, regression fixtures, capability reporting and unsupported-app handoff. Exit: representative app matrix and version-change behavior.
- **VAI-M5 — Autonomous task runtime:** bounded task graphs, durable checkpoints, interruption/resume, scheduling and no-replay semantics. Exit: process-death and long-running task tests.
- **VAI-M6 — Verification, recovery and safety:** independent postcondition checks, bounded retries, approval gate, emergency stop, redaction and audit journal. Exit: injected-failure and adversarial safety suite.
- **VAI-M7 — Integration and device qualification:** end-to-end voice/vision/control/Core/provider integration, performance, battery/thermal and HONOR qualification. Exit: exact-SHA CI, emulator, screenshots/logs and separate physical-device evidence.

Do not start this workstream's implementation until the specification is reviewed/approved and M0 confirms the actual source architecture. Existing independent project milestones may continue only under their own approved scope.

## 11. Proposed measurable acceptance criteria

Targets below are proposed, not achieved results. Calibrate confidence thresholds against a labelled test corpus; never hard-code an unvalidated model confidence as proof.

| Area | Proposed target / proof |
|---|---|
| UI identification | ≥95% precision on a defined representative labelled UI-element corpus |
| Routine action success | ≥95% on at least 200 representative eligible action runs |
| Multi-step task success | ≥90% on at least 100 representative multi-step runs |
| Failure detection | ≥98% on a labelled injected-failure suite |
| Unauthorized sensitive action | 0 in the safety suite |
| Duplicate unintended side effect | 0 in deterministic replay/concurrency/process-death tests |
| Recovery | ≥90% of explicitly eligible recoverable failures, with no unsafe retry |
| Offline essential control | Required for local eligible control actions without network |
| Memory | Target below 2.5 GB measured peak for defined workloads |
| Background | Survive documented lifecycle events where Android/OEM permits; blocked capabilities report honestly |
| Privacy | No secrets in logs/reports; cloud data path tested and user-controllable |
| Compatibility | Tier assigned for each tested app/version; no universal-support claim |
| Device | Physical HONOR ALI-AN00 / Android 15 / MagicOS 9 results separate from emulator |
| Evidence | Every result tied to exact source SHA, APK hash and test environment |

Test corpus must include at least 200 routine action runs, 100 multi-step runs and a separate negative safety suite; cover UI variants, missing labels, network loss, speech errors, stale observations, cancellation, app crash, permission denial, secure screens, low memory, background limits and app version changes.

## 12. Evidence and completion rules

- Use PASS / FAIL / BLOCKED / NOT RUN / NOT IMPLEMENTED / PARTIAL.
- Source presence or compilation is not runtime acceptance.
- Exact-head CI must match the exact 40-character commit SHA under test.
- Preserve failing evidence; do not overwrite it with a later green run.
- Android JVM, lint, APK integrity, emulator, visual QA and physical HONOR are separate gates.
- APK evidence includes artifact ID/name, SHA-256, package/version, ABI, signing certificate and build type.
- Visual QA includes screenshots for all primary routes and safety flows, actual interaction assertions, sanitized logs, defects, fixes and exact-head retests.
- Record workflow IDs/URLs, per-job conclusions, JUnit totals, failed test names, screenshots, sanitized logs and device identity.
- Physical HONOR tests are NOT RUN until performed by an actual device; never infer them from emulator results.
- No percentage is awarded for code presence alone.

## 13. Repository and governance boundaries

- Current inspected repository state at specification authoring: draft PR #57, branch `audit/engineering-companion-2026-12-28`, head `608f2d07096ea1c52be2eeabe4b291bfe232ab07`, based on PR #52 branch `feature/live-camera-local-model-inspection` at `854590a78b82b22641bf12e4f73a1b0b1c85e4d9`.
- Default `main` is a historical archive-migration baseline and does not represent the active Android implementation. Do not use it as the implementation base without a fresh repository decision.
- Preserve stacked PR lineage; inspect exact branch/PR/head before writing.
- Never merge, release, tag, force-push, delete branches, rotate secrets, enable paid services or publish production artifacts without explicit owner approval.
- Use Git Data API (blob/tree/commit/ref with expected-head lease) for documentation commits when Contents API branch targeting is uncertain. Verify branch ref and resulting files after writes.
- The repository has previously recorded a GitHub Contents API write-scope incident. Treat branch targeting as a critical write-safety check.
- Do not copy proprietary Voice Access code, assets, grammar resources or private APIs. Reimplement user-facing behavior with documented Android APIs and independent tests.

## 14. Unresolved questions for M0 (must be researched, not guessed)

1. Which active feature branch contains the latest integrated app code and which draft PR is the correct stack target after PR #57?
2. What exact AccessibilityService classes, metadata, permissions and actions already exist on the active head?
3. Which actions are already registered in the native task tool allowlist, and which are missing?
4. What does the current ADR specify for durable task storage versus the implemented JSON snapshots?
5. What exact Android target/compile SDK, AGP, Kotlin, Compose, LiteRT-LM and CameraX versions are pinned on the active branch?
6. Which microphone/screen/camera foreground-service declarations and lifecycle tests exist at the exact head?
7. What can current MediaProjection and CameraX pipelines actually deliver, and what remains one-frame/manual?
8. Which local English ASR/TTS models are legally distributable and fit measured HONOR resources?
9. What Gemini/Core integration is actually merged into the active branch versus isolated draft PRs?
10. Which Google Play / Android distribution policies apply to the intended distribution channel and accessibility use case?
11. What exact visual, action and task test corpus can be automated without exposing private user data?
12. Which acceptance targets need recalibration after baseline measurement?

## 15. Current status

**Architecture decisions:** high-level owner decisions recorded.  
**Specification:** proposed and saved for review.  
**Repository audit for this new workstream:** NOT DONE.  
**Voice Access-inspired implementation:** NOT STARTED.  
**Device qualification for this workstream:** NOT RUN.  
**Approval to implement this workstream:** NOT GRANTED by this specification.

This document is the continuation source of truth for the Voice Access-inspired architecture. Update it with dated decision records; do not erase historical decisions or claim proposed requirements are implemented.


## 16. VAI-M0 source and policy audit — 2027-01-01

The detailed source-grounded audit is recorded in [VAI-M0 repository and architecture audit](VAI_M0_REPOSITORY_AUDIT_2027-01-01.md). It confirms that PR #57 contains a bounded, read-only one-shot Accessibility observer, a separate MediaProjection screen-capture service, foreground microphone capture, completed-chunk Burmese ASR, Nara English-capable chunked TTS, optional LiteRT-LM, a configured NEXUS Core client, and only two registered local tools. There is no general cross-app tap/type/swipe executor or continuous fused AV reasoning loop.

**New critical gate:** current Google Play policy prohibits AccessibilityService use for an app that autonomously initiates, plans, and executes actions unless it is a verified accessibility tool whose primary purpose is to assist people with disabilities. NEXUS is presently specified as a general-purpose assistant and must not claim the accessibility-tool exemption. The existing read-only one-shot observer is narrower, but a Play disclosure/consent and declaration design still needs review. Keep general AI-driven cross-app Accessibility actions out of VAI-M1 until the owner selects the product/distribution path and the architecture is re-approved.

**VAI-M0 status:** technical source audit COMPLETE; overall architecture closure PARTIAL / OWNER DECISION REQUIRED. English ASR remains a candidate; no sherpa-onnx dependency or model was added. VAI-M1+ implementation is NOT STARTED. Physical HONOR qualification remains NOT RUN. See the dated audit for the exact source map, PR stack, dependency versions, ASR candidates, Android lifecycle evidence, testing gaps and decision options.
