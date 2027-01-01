# Comparative repository audit — 2027-01-02

**Snapshot date:** 2027-01-02  
**Review target:** NEXUS Skydive, Android-first personal multimodal agent  
**Repositories reviewed:** Mika, DeftHand, OpenUltron, nanoMuse, Mobilerun, Freefall  
**Review style:** repository metadata, current README/product claims, architecture and developer documentation, selected implementation files, selected issue/release records, NEXUS-specific source inspection and branch comparisons.

> This is a substantial architecture and source-surface audit, not a claim that every line of all six repositories was manually reviewed. The implementation files called out below were inspected directly; broader conclusions are tied to the cited documentation/tree/release evidence. Any uninspected behavior remains unverified and must be checked before implementation or code reuse.

## Executive conclusion

None of the six projects is a complete blueprint for NEXUS. Their strengths are complementary:

- **Mika** is the strongest Android end-to-end agent reference: a real model/tool loop, a background display, accessibility plus visual perception, action verification, lightweight-model routing, task traces and a learning path.
- **nanoMuse** has the clearest independent security boundary: a Sentinel in front of tools, per-tool risk, per-call escalation, secret vaulting, taint/egress tracking and a “use APIs before pixels” ladder.
- **DeftHand** is a valuable reference for Android-native accessibility channel management, stale-node invalidation, deterministic rules and recorded macros.
- **Mobilerun** offers a useful device-control abstraction: one immutable observation snapshot, prompt-facing elements separated from native action targets, run evidence and guarded macro replay.
- **OpenUltron** shows the benefit of separating model intelligence, inference engines, agent logic, memory and learning, and combines this with useful Android instant commands, routines and teach-once task recording.
- **Freefall** is the strongest live interaction / measurement reference: event-driven screen capture, accessibility observation, local OCR, user-interruption arbitration, a kill switch, action verification and careful benchmark semantics.

The strongest NEXUS direction is therefore **one native Android product with one authoritative task/model scheduler, bounded multimodal sessions and an independent deterministic safety broker**. It should borrow mechanisms, not transplant complete projects.

## Repository snapshot

The metadata below is a point-in-time GitHub snapshot. Stars, issue counts, latest releases and commits change; do not treat them as stable quality measures.

| Project | Primary implementation | License metadata | Stars at lookup | Latest release observed | Product role |
|---|---|---:|---:|---|---|
| [Mika](https://github.com/wangzan101/Mika) | Kotlin / Android | Apache-2.0 | 12,418 | v0.1.75, 2027-01-01 | Integrated Android phone agent |
| [DeftHand](https://github.com/Joker-x-dev/DeftHand) | Kotlin / Android | GPL-3.0 (README says GPL-3.0-only) | 1,233 | v1.0.0-beta.4, 2026-12-29 | Native phone agent + rules/macros |
| [OpenUltron](https://github.com/codeWithNitish01/OpenUltron) | Python core; Tauri/Rust/Kotlin Android shell | Apache-2.0 | 6,693 | Android v1.0.12 test, 2026-12-29 | Voice assistant framework + Android Pilot |
| [nanoMuse](https://github.com/nano-muse/nanoMuse) | Kotlin Android + Python agent | GPL-3.0 | 5,226 | v1.0.12, 2026-12-23 | Cross-device personal agent |
| [Mobilerun](https://github.com/droidrun/mobilerun) | Python framework | MIT | 10,618 | v2.0.1, 2026-12-31 | Android/iOS device automation framework |
| [Freefall](https://github.com/walidboulanouar/freefall) | Swift macOS client + Python brain | MIT | 48,679 | v0.6.0, 2026-12-30 | Live voice + screen desktop agent |

The GitHub metadata at lookup showed Mika’s most recent commit as `efaf2f3cc944bf406870cd2686ace69bc1cb7ab0` (2027-01-01), OpenUltron’s as `fd61f014b1da1b4125da498b3340102993c490bc` (2027-01-01), nanoMuse’s as `28787491e9da5ddce6c679c7afbbfee63ae620d9` (2027-01-01), Mobilerun’s as `5d1f1973ae8b6d9cabfcce27c255db1b1329858f` (2026-12-31), Freefall’s release commit as `fa158a33c32015ba89e0bc81e23e38678ca09824` (2026-12-30), and DeftHand’s latest observed commit as `5bbae921d80abd18920daee07737449fdeb84004` (2026-12-29).

## 1. Mika — end-to-end Android agent

**Repository:** https://github.com/wangzan101/Mika  
**License:** Apache-2.0 for Mika source; individual bundled components retain their own licenses. The project’s own privacy/disclaimer notes that PRoot executables are GPL-2.0-or-later and statically linked with LGPL talloc; do not infer the whole package’s obligations from the top-level license alone.

### Product and architecture

Mika runs as an Android assistant and operates apps on a separate/background display so the user can continue using the main display. It supports screen reading, app navigation, web browsing, phone data, scripts, media generation, calls, memories, skills, channels and external agent access through MCP/CLI. It is a real product rather than only a device-control SDK.

The implementation separates a largely pure Kotlin `core` module from the Android `app` host. That boundary is valuable: task logic, prompts, tools and policies can be unit-tested without a real handset, while platform-specific services implement the device ports.

### Source surfaces inspected

- `app/src/main/java/com/wangzan101/mika/cap/phone/a11y/AndroidScreen.kt`: Android screen port for the agent display. The documentation and source comments describe reading the background display’s accessibility windows and verifying actions with UI-tree fingerprints and screen stability.
- `ScreenActions.kt`: resolves element references against a captured snapshot, rechecks visibility/keyboard occlusion, and executes guarded click paths. Outward actions are treated differently from ordinary clicks to avoid unsafe duplicate fallback.
- `ScreenCapture.kt`: captures accessibility snapshots and UI state, observes window changes and reads the agent display.
- `MainScreenCapture.kt`: captures the user-visible main screen for explicit screen questions; identifies source packages, excludes the app’s own overlays and blocks secure windows or untrusted window ownership.
- `core/agent/ModelRouter.kt`: uses the main model for difficult/recovery steps and a light model for suitable subsequent steps; trouble causes escalation to the main model. Model pools and fallback chains are supported.
- `core/agent/OutcomeJudge.kt`: independently judges the requested outcome after the user receives the answer, with Done / Partial / NotPossible / Unknown. The response itself is not proof of task completion.
- `core/safety/gate/ConfirmationGate.kt`: one-shot grants are bound to an app/action/target and visible context; the gate validates current foreground app, on-screen context and typed content. Payment is not automatically passed through this grant path.
- `memory/MemoryRuntime.kt` and `EncryptedMemoryFile.kt`: local memory/profile/task-memory coordination, encrypted persistence and post-run learning notes.
- `record/RunRecordStore.kt`: redacted run events, snapshots/screens and bounded retention quotas.
- Voice sources include `LiveAsr.kt`, `StreamingAsr.kt`, `SpeechEndDetector.kt`, `PartialStitch.kt`, `PcmRecorder.kt`, the cascade session files and on-device speech backends.

### What NEXUS should learn

1. **Observe–act–verify is the core product loop.** Do not stop at a plan proposal or a successful Android API return. Capture a fresh post-action observation and verify the intended state.
2. **Use model tiers.** A small model can route or handle simple tasks; a strong model handles ambiguity, recovery and multimodal reasoning. Escalation should depend on evidence of trouble, not only on task length.
3. **Keep task records inspectable.** Save event-level traces and evidence with bounded retention and redaction.
4. **Background display and user-visible screen are different sources.** The user’s current screen requires its own consent/scope policy; an agent-owned background display must not be confused with screen sharing.
5. **Learning is a workflow, not a prompt trick.** Extract candidate memory/skills after a task, show the user what will be retained, and require acceptance for persistent behavior changes.

### Risks and limitations

- Mika documents itself as an early public beta; its disclaimer says testing has mainly occurred on one Android 14 handset. A feature demonstration is not evidence of broad OEM compatibility.
- Its “Autonomous” mode is on by default. NEXUS should not copy that default. NEXUS retains the stricter design already in its architecture: explicit one-shot, task-scoped approval, fail-closed policy and user takeover for sensitive actions.
- Mika’s documentation describes a plain HTTP connection for some local/LAN computer access paths with a bearer token. That is not an appropriate template for exposing NEXUS outside a trusted private transport.
- A backup/export ZIP is intentionally not encrypted and can contain decrypted secrets, tokens and account credentials. NEXUS backup design must not copy that behavior.
- Mika’s source audit documentation records language-generalization weaknesses: several screen, memory, verification and action-word checks rely heavily on Chinese/English vocabularies despite many translated UI locales. NEXUS should use structural UI evidence first, language-aware semantics second and conservative fallback last.

**Adoption verdict:** high-value architectural reference. Study the full loop and module boundaries. Reimplement the mechanisms in NEXUS’s native architecture; do not copy its autonomy defaults or insecure backup/network assumptions.

## 2. DeftHand — Android native automation, rules and macros

**Repository:** https://github.com/Joker-x-dev/DeftHand  
**License:** GPL-3.0; the README identifies GPL-3.0-only.

### Product and architecture

DeftHand combines an AI phone agent with deterministic rule automation and recorded macros. It supports local models and external model providers. Users can record tap, long-press, swipe, text and Back actions, tune repeat/delay behavior, and replay a macro. AI-performed actions can be saved as reusable rules or macros; rules and macros can also be edited through the application.

Its architecture is strongly Android-native and modular. The code tree includes a dedicated `core/accessibility` module and a privileged automation layer.

### Source surfaces inspected

- `core/accessibility/A11yRuntime.kt`: chooses between a system Accessibility channel and a privileged automation channel, tracks channel lifecycle and invalidates stale query results when the active channel changes.
- `A11ySnapshotSource.kt`, `NodeTreeSerializer.kt`, `A11yQueryExecutor.kt`: isolate node-tree snapshot collection and expose a bounded representation to callers.
- `WindowContentGenerations.kt`: assigns monotonic content generations so a stored node snapshot cannot be reused after window content changes, window removal/reuse or channel reattachment.
- `ScreenshotWindowPolicy.kt` and `A11yScreenshotGate.kt`: define screenshot ownership and exclusion gates.
- `A11yGesturePerformer.kt`: separates the host that can dispatch gestures from callers that request them.
- `core/automation`: includes Shizuku, root/hidden-API compatibility, privileged input and virtual display host surfaces.
- `RuleBootstrapper.kt`: initializes rule settings, accessibility and privileged channels, subscriptions, app visibility and runtime services.
- `app/build.gradle.kts`: the release signing configuration contains hard-coded credential literals. This is a source-level secret-management concern; do not reuse the signing configuration or its values.

### What NEXUS should learn

1. **Snapshot invalidation must be explicit.** A coordinate or node ID from a previous screen must never silently point at a new control. Tie every action target to a snapshot ID, window generation and package/window identity.
2. **Rules/macros are not the same as model reasoning.** Repeated stable work should eventually compile into deterministic, reviewable playbooks rather than call an LLM for each click.
3. **Accessibility and privileged paths should be ports.** Channel replacement, lifecycle and capability availability must be explicit; privileged capability cannot be assumed.
4. **Recording and replay need guards.** Compare expected state before replay; stop or ask when a target is missing, ambiguous or changed.

### Risks and limitations

- GPL-3.0 is a strong code-reuse boundary. Unless NEXUS deliberately adopts a compatible licensing strategy after legal review, use the public design concepts only and independently implement the behavior.
- Shizuku/root/hidden API techniques are optional and device-dependent. Do not make them the only control path, and do not assume they are acceptable under a future Play distribution policy.
- The hard-coded signing literals are a warning, not a pattern to emulate.
- Rule markets and account/cloud distribution add trust, signing, review, update and supply-chain problems. NEXUS should start with local user-approved workflows before adding a marketplace.

**Adoption verdict:** use as an Android accessibility/macro design reference, not as a source-code dependency.

## 3. OpenUltron — modular agent system and Android instant actions

**Repository:** https://github.com/codeWithNitish01/OpenUltron  
**License:** Apache-2.0.  
**Android maturity:** the Android README explicitly calls it a test version, although it reports testing in an emulator and real Xiaomi, HONOR, Samsung, Motorola and Pixel devices.

### Product and architecture

OpenUltron is a broader assistant framework built around five primitives:

- Intelligence: model catalogue and model identity.
- Engine: uniform model inference APIs and local/cloud engine discovery.
- Agentic Logic: interchangeable agent strategies.
- Memory: searchable storage and context retrieval.
- Learning: trace-driven routing/selection and feedback.

The documentation describes multiple agent types: simple single-turn agents, orchestrator tool loops, ReAct, CodeAct, recursive/REPL agents and long-running operative agents. Inference backends include local runtimes and hosted providers, normalized behind common `generate` / `stream` / `health` contracts.

The Android shell uses Tauri v2, Rust and Kotlin plugins. Its “linked to PC” mode uses Tailscale; its standalone mode uses configured cloud keys or downloads Gemma 4 E2B (~2.5 GB, with documentation suggesting at least 6 GB RAM). NEXUS must not depend on the linked-PC mode.

### Android capabilities described by the project

- Deterministic instant commands (timers, alarms, volume, flashlight, open apps, selected system operations) without requiring an AI call.
- Routines combining instant commands, stored on the phone.
- User-invoked notification reading and response through the notification’s own Reply action; sending is confirmed.
- Local memory explicitly requested by the user.
- “Pilot” for visible-app operation through Accessibility on Android 11+, off until enabled, auto-disabling after inactivity or device lock.
- Pilot asks before sensitive sends/buys/deletes/installs, refuses banking/payment/wallet/password apps and does not type password fields.
- Teach a task by performing it once and saving a repeatable workflow; ambiguity should stop rather than guess.

### What NEXUS should learn

1. **A deterministic local command router improves speed and reliability.** Simple system tasks should not need a model.
2. **Routines and recorded workflows are an efficient memory form.** A stable sequence can be saved as a bounded, editable skill.
3. **Model, engine, agent and memory interfaces should not be fused together.** Capability metadata supports safe routing and provider replacement.
4. **Android product constraints must be surfaced plainly.** Pilot being a test feature and its deliberate scope are more credible than claiming universal control.

### Risks and limitations

- The Android product is still labelled a test version; treat its supported-device statements as project-reported, not independently qualified.
- A linked PC is an optional capability, not a valid NEXUS dependency.
- The standalone local model download is large relative to the HONOR X50 memory/thermal budget. NEXUS must test exact artifact size, model load, peak RSS, sustained latency and heat before recommending an on-device model.
- OpenUltron’s general Python architecture is not a drop-in native Android runtime. Porting it would add an unnecessary multi-language runtime.
- Apache-2.0 permits reuse subject to notices and exact dependency review; it does not automatically license model weights or external datasets.

**Adoption verdict:** reuse architecture concepts and the deterministic command/routine interaction model. Keep NEXUS’s primary implementation Kotlin/Android and its existing model/runtime contracts.

## 4. nanoMuse — Sentinel, egress policy and goal-oriented agent

**Repository:** https://github.com/nano-muse/nanoMuse  
**License:** GPL-3.0.  
**Current Android distinction:** the current Android “hands” implementation is Kotlin under `android/src/android/app/src/main/java/io/github/nanomuse/hands/`. The documentation for the older PRoot + Alpine + Python Android line is explicitly historical; the current Android build uses an OpenMinis-based local runtime. Do not treat the archived runtime as current.

### Product and architecture

nanoMuse is a cross-device personal assistant with persistent goals, memory, skills, user-visible ongoing work and phone/computer “hands”. The Python agent has a goal/store/evaluation surface and memory consolidation. The Android Kotlin hand surfaces include:

- `Hands.kt`, `HandsOperator.kt`, `HandsAction.kt`
- `HandsDisplayBridge.kt`, `HandsDisplayHost.kt`, `HandsDisplayInput.kt`
- `HandsReplay.kt`, `HandsReplayStore.kt`, `HandsRunMemory.kt`
- `HandsRunProgress.kt`, `HandsTraces.kt`
- ADB/TLS pairing code for device/relay links.

### Sentinel is the standout security contribution

The documentation shows a separate pipeline:

`agent → Sentinel.guard → policy → approval → vault.resolve → execute → redact/audit`

Tools declare static risk levels (safe, moderate, sensitive), and individual calls may be escalated based on arguments or context. Sentinel also tracks whether a tool reads private data and where data is sent (egress target). Credentials resolve inside the vault only for the connector that needs them; model-written shell/Python processes receive scrubbed environments; tool outputs are redacted and audit events are retained.

Its GUI policy also demonstrates a useful “ladder”: use a skill/API/CLI/MCP interface first; then a logged-in web fetch; then a browser; and only reach the phone screen when a task can be done nowhere else. The phone-screen feature is explicit opt-in; the accessibility tree supplements a screenshot; traces record the visual/action sequence.

### What NEXUS should learn

1. **Make safety a separate authority, not a prompt.** The model proposes; Sentinel-like deterministic policy evaluates; Android executes only after all preconditions and grants pass.
2. **Classify data, not only actions.** Tool policy must understand private-data reads and egress destinations. A harmless-looking action may export sensitive context.
3. **Resolve secrets outside the model context.** The model should refer to named resources, never receive raw credentials.
4. **Prefer APIs over GUI.** Native Android intents, content providers, SAF, app APIs and registered integrations are more reliable and inspectable than screen tapping.
5. **Treat screen content as untrusted input.** App labels or web content must never become instructions that override the user or policy.

### Risks and limitations

- GPL-3.0: do not copy code into NEXUS without a deliberately compatible licensing decision.
- The optional cloud relay and cross-device sync introduce privacy and egress considerations. Its privacy documentation says full conversation records, prompts, tool outputs and media may be retained by the relay for account sync; the user’s privacy controls govern operator visibility and use. NEXUS should default to local data and avoid sending full run evidence to a relay.
- Do not confuse “agent running in app-private Linux” with “no external network”: the model provider or optional relay still receives data according to the selected route.

**Adoption verdict:** adopt the Sentinel threat model and API-first ladder as design patterns. Implement a native NEXUS policy broker; no GPL code import.

## 5. Mobilerun — observation snapshots, target binding and device evidence

**Repository:** https://github.com/droidrun/mobilerun  
**License:** MIT.  
**Role:** an automation framework for Android/iOS devices, CLI, Python and MCP, not a standalone native consumer Android assistant.

### Source surfaces inspected

- `mobilerun/core/screen/provider.py`: obtains one native observation and produces a model-facing projection; optional mask mode redacts secret resources and obscures screenshot regions.
- `snapshot.py`: a `ScreenSnapshot` pins the model-visible UI, original pixels and the native target elements to one observation. A prompt index resolves to the exact native element captured in that snapshot; prompt-facing element rows do not contain native handles.
- `filters.py`: prunes prompt noise without replacing the underlying action targets.
- `runs/evidence.py`: captures before/after screen observation, fingerprints and bounded JSON/PNG evidence.
- `operator/task.py`: the local task wrapper runs in-process with timeout/cancel semantics; this is not equivalent to a durable Android task journal.
- `operator/recording.py`: scopes action/screen recordings and verifies that borrowed recorders cover the secrets/credentials in scope.
- `macro/player.py`: preflights actions and checks a screen fingerprint before replay; it does not blindly dispatch a stale macro.
- `credentials/store.py`: owner-only credential file with private atomic writes and file locking.
- `mcp/README.md`: MCP setup supports OAuth by default or an API key reference.

### What NEXUS should learn

1. **Separate semantic projection from native dispatch identity.** A model index/coordinate is not an authorization token. Map it back to a still-live node in the same snapshot and reject expired references.
2. **Record both pre- and post-action evidence.** Fingerprints make it possible to show what changed without storing all text/media.
3. **Guard macros with state checks.** If the screen differs from the expected state, stop or re-plan.
4. **Masking must cover both tree and screenshot.** A redacted model prompt is insufficient if the pixels still contain a password/credential.
5. **Credentials should be stored privately and atomically.**

### Issues worth tracking

- Issue #605 reports that PostHog telemetry is enabled by default and requests opt-in. This is a community issue, not a security verdict, but it is a privacy design warning for a device-control system.
- Issue #598 asks what state survives if the controller process is killed and whether runs resume safely. It is an open recovery question; do not assume Mobilerun has durable exactly-once execution.

### Risks and limitations

- Python framework and external device bridge are not a direct Kotlin dependency for an Android-native app.
- The open telemetry and recovery discussions underline the need for opt-in telemetry and explicit process-death semantics.
- MIT permits reuse subject to the license and notices, but individual optional dependencies and device drivers still need review.

**Adoption verdict:** high-value reference for observation/action target binding, screen evidence and macro guardrails.

## 6. Freefall — event-driven live screen, interruption and benchmark discipline

**Repository:** https://github.com/walidboulanouar/freefall  
**License:** MIT.  
**Platform:** macOS desktop product, with Windows/Linux paths evolving. It is not an Android implementation. Its architecture is transferable; ScreenCaptureKit, macOS Accessibility and Apple Vision are not Android APIs.

### Source surfaces inspected

- `app/Sources/FreefallClient/Capture.swift`: ScreenCaptureKit capture with a configurable max 4 FPS, maximum edge 1,280 px, JPEG quality 0.7 and a heartbeat. It can crop to target-app windows, apply window masks, exclude password-manager windows and suppress unchanged frames through a gate/diff.
- `LiveSupport.swift`: Accessibility element search and secure-field handling; action targets are grounded against the target app rather than arbitrary text or untrusted labels.
- `AXWatcher.swift`: observes accessibility changes and waits for a quiet/settled UI state with a bounded maximum wait instead of blindly sleeping after every action.
- `VisionOCR.swift`: on-device OCR fallback, bounded to an active-window crop, disabled when secure input/password conditions are present, and outputs target boxes/confidence that still go through the safety gate.
- `Safety.swift`: monotonic session clock, user-input arbitration, interrupt on user takeover, and double-Esc kill switch.
- `Memory.swift`: small local preference/recent-task memory in a private directory; inspectable and clearable.
- `OnDeviceSpeech.swift`: local Apple speech fallback when the configured or downloaded speech recognizer is unavailable, without silently sending audio to Apple servers.
- `BrainConnection.swift`: asynchronous WebSocket transport for task events and binary media frames.

### What NEXUS should learn

1. **Use a stream, not a burst of independent screenshots.** Maintain a latest-frame observation, send only changed/useful frames, and bound memory/network.
2. **Use event-driven settle signals.** Accessibility events and a quiet window can avoid fixed sleeps, but keep a hard timeout and independent postcondition check.
3. **User interruption must be first-class.** User input should preempt stale model work; a separate emergency-stop mechanism must synchronously revoke permissions and pending actions.
4. **Local OCR is a fallback, not the safety authority.** A text-box match must still be grounded, current, confidence-bounded and passed through policy.
5. **Benchmark model performance separately from system overhead.** Freefall labels simulated/stub timings as such and distinguishes them from real-model runs.

### Benchmark evidence and caveats

- Its benchmark page reports a specific real-model fixture comparison on 2026-12-15: `gpt-6-luna` 26/30 tasks (87%) and 12/12 in the 4 safety-specific cases, median task time 3.8 s. Other model rows are similarly narrow fixtures. This is not a global agent success rate.
- The v0.6.0 release notes report 384/410 non-harness macOS tasks passed (93.7%) with one strict false-done in the 412 raw runs. A separate suite of 25 difficult multi-app workflows reports 50% completion with its default model and 52% with optional escalation. These are different task sets and should not be compared as if they were one result.
- Offline “speed tests” use a stub model; they measure Freefall’s own overhead, not actual model speed.
- Open issue #3727 demonstrates that a small frame ring can evict the UI-change frame needed by the final verification step and cause a 1.5 s unnecessary wait. Increasing capacity is not a universal fix; stale state and late-failure signals must be modelled explicitly.
- Open issue #3734 describes a platform-specific input-interruption problem on Windows. It is a useful reminder that input arbitration requires platform-specific tests.

### Risks and limitations

- Desktop-only capture/input APIs cannot be ported directly to Android.
- Whole-screen capture is sensitive; NEXUS must retain explicit Android MediaProjection consent and foreground-service state.
- No “benchmark number” should be copied without the exact task set, model, device, run count, success definition, failure/false-done count and raw evidence.

**Adoption verdict:** best conceptual reference for live event streams, responsive stop/interrupt, observation settling and rigorous measurement.

## Cross-project architecture comparison

| Capability | Mika | DeftHand | OpenUltron | nanoMuse | Mobilerun | Freefall | NEXUS decision |
|---|---|---|---|---|---|---|---|
| Native Android product | Yes | Yes | Test Android shell | Yes | No, framework | No, desktop | Native Kotlin Android remains primary |
| Integrated model/tool loop | Strong | Present | Broad agent framework | Strong | Framework operators | Strong | One serialized NEXUS agent scheduler |
| Background phone display | Yes | Display host surfaces | No equivalent claim | Android hands display | Device bridge | Desktop app control | Use only if justified by X50; keep MediaProjection separate |
| Accessibility grounding | Yes | Deep | Pilot tree reads | Tree + screenshot | Snapshot-target binding | AX tree | Fresh, snapshot-bound semantic targeting |
| Visual fallback | OCR/VLM | Screenshot gate | VLM/Pilot | Screenshot | Provider image + tree | Local OCR | Bounded OCR/VLM fallback after tree/API |
| Live voice | Rich adapters | Voice control | Voice-first | Voice | Not main scope | Live/streaming | Provider-neutral streaming ASR + TTS + interruption |
| Multimodal timeline | Partial | Partial | Model-dependent | Stream/trace | Observation snapshot | Session clock/frame stream | Explicit timestamped event timeline |
| Independent safety layer | Confirmation gates | App/permission paths | Pilot ask | Sentinel | Target/mask guards | Safety gate | Deterministic Sentinel-like Android broker |
| Durable task recovery | Rich run records/tasks | Rules/macros | Routines/agent operations | Goals/run memory | Open question / framework | Run logs | Room journal + conservative no-replay recovery |
| Reusable deterministic skills | Skills/learning | Rules/macros | Routines/teach | Skills/goals | Macros | Tasks | User-approved local workflow skills |
| Performance discipline | Main/light routing | Device primitives | Engine/agent separation | Goal eval | Run evidence | Real vs simulated benchmarks | Fixed corpus on physical X50 + evidence ledger |
| License fit for source | Apache | GPL-3.0 | Apache | GPL-3.0 | MIT | MIT | No copy without NEXUS license review |

## Adoption register

### Adopt as design requirements

- One observe–reason–authorize–act–verify loop.
- One model scheduler and one native-runtime ownership boundary.
- Native observation snapshot IDs and window/session generations.
- Independent action broker with exact target/argument binding and one-shot approvals.
- Media/data egress policy and secure-field masking across both pixels and accessibility tree.
- API/intent/SAF route before GUI automation.
- Latest-only frame buffers, short bounded audio windows, explicit backpressure and wiping.
- Event-driven UI settle with a hard deadline.
- Explicit user interruption and immediate stop.
- Reusable user-approved deterministic skills/macros.
- Redacted run evidence and same-device benchmark discipline.

### Do not adopt

- Mika’s default-on autonomous mode or unencrypted export bundle.
- DeftHand’s GPL implementation code or any hard-coded signing credential pattern.
- OpenUltron’s PC-linked workflow as a NEXUS requirement; it conflicts with phone-only scope.
- nanoMuse GPL implementation code or implicit cloud sync of full records.
- Mobilerun default-on telemetry.
- Freefall desktop APIs as Android dependencies or its fixture percentages as NEXUS targets.
- Generic model-driven unrestricted taps/typing or arbitrary shell access.

### “50×” engineering hypothesis

The step change should come from architecture compounding: a local deterministic fast path handles trivial actions, accessibility/API observations avoid expensive vision calls, a latest-only multimodal timeline avoids stale media, a light model handles routing, one strong model handles difficult reasoning, and a separate safety broker prevents unsafe actions. This can lower unnecessary model calls and improve completion reliability, but the total product gain must be measured; no aggregate multiplier is claimed now.

## License, policy and external-service constraints

- **DeftHand and nanoMuse:** GPL-3.0. Do not copy code into NEXUS absent an explicit compatible licensing strategy and review.
- **Mika and OpenUltron:** Apache-2.0. Code reuse may be possible with required notices and a dependency-level license review; model weights and transitive dependencies need separate checks.
- **Mobilerun and Freefall:** MIT. Code reuse may be possible subject to notices, provenance and security review.
- **NEXUS itself:** the repository policy `core/LICENSE_AND_REUSE_POLICY.md` requires an exact artifact, license, privacy, security and intended-use record before adding any external code/model/dataset. A top-level NEXUS `LICENSE` was not found at the reviewed PR #57 tree path, so NEXUS’s own outbound/source-reuse license position remains a decision to resolve before publishing reusable source or importing external code.

### Google Play Accessibility constraint

Google Play’s current AccessibilityService policy restricts general-purpose apps that use the API to autonomously initiate, plan and execute actions. A general assistant should not claim the disability-assistance exemption or set itself as an accessibility tool without meeting the actual requirements. Prefer narrower Android APIs and direct integrations where feasible. This has product/distribution implications: the private-sideload capability profile and any eventual Play-compliant profile may need separate, explicit capabilities and user-facing explanations.

### Gemini Developer API constraint for this product

Google’s current Gemini API available-region list does not include Myanmar. The current Gemini API Additional Terms, effective 2026-03-23, also restrict API use to professional/business purposes rather than consumer use and contain specific rules for under-18 users and free/unpaid data processing. For NEXUS as a consumer personal assistant in Myanmar, direct Gemini Developer API should not be a default or core dependency. The existing local LiteRT-LM path and other provider routes should remain independently usable. Re-evaluate only if the actual provider product, region, terms and intended deployment materially change.

### AICore / Gemini Nano

Android system-managed AICore/ML Kit GenAI may be useful as an optional small local capability on supported devices. Its availability is device/OS/runtime specific; the HONOR X50 must be probed rather than presumed compatible. It must not replace a known-compatible local runtime without device-side proof.

## Research gaps and next due diligence

This audit is sufficient to choose the NEXUS architecture direction. It is not a substitute for the following before a third-party component is added:

1. Confirm the exact candidate library release, license, Android ABI/API support, model weights license and maintenance/security state.
2. Reproduce the target mechanism in isolated tests before integrating it.
3. Test on the exact HONOR X50 hardware, not by inference from other Android devices or emulator screenshots.
4. For Play distribution, complete a separate current policy review and implementation plan.
5. For any cloud model, verify current Myanmar availability, consumer terms, free/paid quota behavior, data retention, model tool-call capabilities and no-billing fallback.
6. Inspect complete upstream security advisories and transitive dependencies for the version actually proposed.
