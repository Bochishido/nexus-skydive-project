> **Current direction (16 December 2026):** This document is a historical, desktop-inclusive roadmap snapshot. The user has selected an Android-phone-only, free-first product. PC/X11, native desktop control, PC pairing, remote desktop, mandatory Node host services, paid APIs, and TinyFish are outside the required scope. Do not execute the old cross-platform sequence as the active product plan. Follow [the Android-only free-first scope and acceptance register](../../docs/ANDROID_FIRST_FREE_SCOPE.md). Preserve historical alpha.12 code and evidence; do not count desktop acceptance toward Android completion. The phone-local Core runtime decision is an explicit blocker before Android integration can be claimed.

# NEXUS Core — Skydive-inspired Computer Use Implementation Plan

> **Historical roadmap snapshot.** The earlier alpha.7/alpha.11 blockers below are preserved as change history. Phase 10 has since recovered Core 0.33.2, reproduced its 642-test pristine baseline, integrated Skydive into Core, and verified M5 OS isolation. Current score is 54/100. See `../QA_REPORT.md`, `COMPLETION_REGISTER.md`, and `../PHASE10_CORE_SKYDIVE_INTEGRATION.md` for the current verified state.


**Proposed workstream:** Phase 7 — Multimodal Computer Use & Cross-Platform Operator  
**Proposed version line:** 0.34.0 (provisional; do not tag until implementation and release gates pass)  
**Prepared:** 2026-12-15 (Asia/Yangon)  
**Decision:** Integrate into NEXUS Core; target Android, browser, and desktop progressively; hybrid reuse-and-build strategy.  
**User constraints:** free/native tooling preferred; no TinyFish; no paid service or cloud deployment without explicit approval.

## Historical implementation checkpoint — alpha.7 (verified 2026-12-15)

- Package `0.1.0-alpha.8` adds dual-stack A+AAAA DNS validation and IPv6 global-reachability filtering and bounded/cancellable DNS resolution to the isolated proxy. It has not been merged into NEXUS Core.
- The shared gateway retains the alpha.6 post-approval checks: session liveness, latest observation, target/scope and live policy are revalidated after external approval authentication. The verifier receives an `AbortSignal`; the default timeout is 15 seconds (configurable from 100 ms to 60 seconds). Cancellation and timeout are regression-tested and cannot issue an approval ticket.
- The egress proxy retains strict single canonical Basic authentication, exact-origin CONNECT enforcement, DNS/IP pinning, and socket tracking before DNS awaits.
- Added explicit IPv4 special-purpose address boundary tests against the current IANA registry. The proxy conservatively rejects the entire `192.0.0.0/24` block, including two globally reachable anycast exceptions, but permits other IANA globally reachable special-purpose prefixes. This is an application-layer filter only; OS-level network isolation remains mandatory.
- Verification: 77/77 tests pass in normal and `--disable-proto=throw` modes; six syntax checks pass. The 22 proxy regression tests include IPv6 literal and DNS cancellation cases; tunnel/socket cases use loopback TCP with deterministic DNS/upstream injection. A separate real Chromium 144 in-memory smoke test passed with the environment-bundled Node Playwright 1.57.0-beta; it does not verify the Skydive driver.
- Chromium 144 launches and an in-memory Playwright page works using the environment's bundled Playwright Core 1.57.0-beta. However, managed `URLBlocklist: ["*"]` blocks all navigation, so this is not live driver E2E. The declared Playwright peer 1.66.0 is not installed. `unshare -n` is not permitted and the container lacks `CAP_SYS_ADMIN`/`CAP_NET_ADMIN`; no OS egress fence was installed.
- Not implemented or verified: Android AccessibilityService/APK, physical HONOR ALI-AN00, macOS/Windows native control, audio/video perception, authenticated device RPC/pairing, durable NEXUS task/checkpoint persistence, production NEXUS Core integration, independent penetration test or deployment.
- Alpha.6 remains the previous checkpoint and its original 68-test result is historical. See `CHANGELOG.md` and `QA_REPORT.md` for the exact version-specific evidence.

### Fresh source/repository inventory

- `Bochishido/NEXUS-project-singularity-` is public and contains only an initial stub README. Do not upload private NEXUS source to it.
- `Bochishido/karen-source` is a distinct private Karen Android/PWA project. Its `integration/karen-nexus-foundation` branch contains Karen/NEXUS architecture and integration documents, but is not the missing NEXUS Core 0.33.2 source tree. No Skydive files were committed there.
- The Library contains the 0.33.2 SHA-256 sidecar but not the matching ZIP archive. A checksum is not a recoverable source tree. Do not reconstruct the original from the hash.

## 1. Product target and scope

The target is **OpenAI Skydive**, announced December 14, 2026. It is a macOS ChatGPT desktop interface that accepts typed or spoken instructions, observes the desktop in real time, operates applications, displays/annotates actions, and allows the user to interrupt or redirect it. OpenAI describes continuous desktop video and streamed audio input, plus safeguards that can block unsafe actions and prioritize direct user input.

This plan does not copy OpenAI source code, proprietary inference infrastructure, branding, or private model behavior. It implements independently designed, documented computer-use capabilities with replaceable model adapters.

Do not confuse OpenAI Skydive with the separate company/product at skydive.com, which markets persistent multi-agent cloud computers for business workflows.

### Platforms

1. **Android phone:** priority device target is the user's HONOR ALI-AN00, Android 15. Operate apps through an explicit user-enabled AccessibilityService. For first capture, use `AccessibilityService.takeScreenshot()` (API 30+) only when `canTakeScreenshot` is declared and the OEM/app permits it; do not require MediaProjection by default. Keep MediaProjection as a separately consented capability only if later requirements justify it.
2. **Browser:** controlled Chromium/Playwright session, preferably with accessibility/DOM state first and screenshots as a fallback for visual-only interfaces.
3. **Desktop:** add local OS adapters incrementally after a target OS is available for testing. Browser automation is the first desktop-compatible slice; native desktop UI automation is a later adapter.

## 2. Current NEXUS baseline and hard blockers

The latest continuation record identifies **NEXUS Core 0.33.2 — Phase 6.2 Qualification Candidate** as the current local candidate. It records 642/642 tests passing across the root JavaScript, native-model Python, native v0.19 Python, and Agent Workflow integration suites. It also explicitly records the release as **NOT VERIFIED** and not production-approved.

Outstanding baseline gates remain: Chromium launch/browser security and artifact isolation are not verified; Cloudflare staging is not configured or deployed; Wrangler/runtime validation, Durable Object restart/recovery behavior, and rollback rehearsal remain undone; supply-chain audit is incomplete; no production deployment has occurred.

The connected GitHub account exposes a public `Bochishido/NEXUS-project-singularity-` stub and a separate private `Bochishido/karen-source` repository. Neither contains the exact Core 0.33.2 tree. Do not put Core source in the public stub or silently merge Skydive into the unrelated Karen source branch.

The Library currently contains the 0.33.2 and handoff **SHA-256 sidecars**, but not the corresponding full 0.33.2 source ZIP or GitHub handoff ZIP. The expected 0.33.2 archive SHA-256 recorded in the sidecar is:

`65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`

Therefore no source patch can safely be applied or tested against the 0.33.2 tree yet. Recover that exact archive (or the exact extracted source tree) before implementation. Verify its hash before extraction. Keep 0.32.0, 0.33.0, and 0.33.1 immutable as historical artifacts.

## 3. Architecture decision

**Keep NEXUS as the control plane. Add a separately permissioned Computer Use Gateway and surface adapters.** Do not merge a second autonomous runtime into NEXUS and do not give a model arbitrary shell, raw filesystem, unrestricted device or unrestricted browser access.

```text
NEXUS UI / voice / task API
            |
NEXUS durable Task + Checkpoint runtime (existing)
            |
NEXUS Tool Registry + Policy / Approval / Audit (existing)
            |
Computer Use Gateway (new, narrow capability boundary)
            |
  +---------+-------------+-----------------+
  |                       |                 |
Browser Adapter      Android Adapter   Desktop Adapter
Playwright           Accessibility     OS-specific bridge
DOM + screenshots    tree + gestures   browser first; later native
  |                       |                 |
  +--------- Observations / Action Results -+
            |
Verifier + state freshness + recovery
            |
Checkpoint / evidence / user takeover
```

The NEXUS task runtime remains authoritative for task identity, durable checkpoints, budgets, approval records, operation locks, idempotency, audit history, and verified completion. The new gateway should contain only session management, observation normalization, action-schema validation, driver dispatch, and adapter health/status.

### Shared contracts (versioned and schema-validated)

- `ComputerSession`: session ID, owner, surface kind, device/browser identity, permission scope, allowed applications/origins, creation and expiry, user consent state.
- `Observation`: monotonic sequence, timestamp, viewport/device dimensions, accessibility/DOM summary, optional ephemeral screenshot/frame, focused app/origin, and provenance flags for user-authored versus third-party text.
- `ActionProposal`: session ID, observation sequence it was based on, action type, target selector/coordinates, arguments, risk class, expected state change, timeout, and idempotency key.
- `PolicyDecision`: allow, deny, or require approval; reason; scope; approval-ticket reference; expiry.
- `ActionResult`: started/completed/failed/cancelled/stale/blocked status, timestamps, driver evidence, and resulting observation reference.
- `ApprovalTicket`: exact action hash, target, content/recipient when applicable, approver, expiry, and single-use state.
- `ComputerCheckpoint`: session/task identity, last confirmed observation sequence, completed action IDs, pending approval, recovery status, and integrity hash.

Every action must be tied to the latest observation. If the screen changes, a target disappears, or the observation is stale, reject the action and re-observe. Retrying a non-idempotent action is prohibited without reconciliation.

## 4. Reuse strategy and license boundaries

### Android: OpenPhoneUse (MIT)

Use `joungminsung/OpenPhoneUse` as the primary Android reference and potential source for narrowly selected, tested components. The project uses Android `AccessibilityService`, an accessibility tree plus `AccessibilityService.takeScreenshot()`, and bounded tap/type/scroll/app-switch tools. The reviewed source is pinned in `ANDROID_REFERENCE_AUDIT.md`; the source HEAD and the published APK release are different snapshots. Its repository is MIT-licensed and says it operates without root, ADB, Shizuku, or a PC. The latest published APK observed during research is v0.0.10 (published December 2, 2026), while the source has commits through December 14; source HEAD and latest APK are not the same snapshot.

Reuse candidate components only after reviewing exact source files, dependency licenses, threat boundaries, and tests. Preserve MIT license/copyright notices and attribution. Do not install or merge the APK blindly, and do not assume its current OAuth or provider setup works for this user's ChatGPT Free account. Recent open issues include ChatGPT linking and provider-key problems; treat plan sign-in as optional and design a provider-neutral route.

### Browser: Playwright

Use the Playwright library/driver directly to implement NEXUS's browser adapter. Start with accessibility/DOM snapshots and constrained selectors; take screenshots when visual interpretation is needed. Microsoft's Playwright MCP package is Apache-2.0 and exposes browser interactions using structured accessibility snapshots, but pin a reviewed stable dependency and do not execute `npx ...@latest` in a production path.

Run browser tasks in a dedicated isolated profile/container, with a narrow allowlist, short-lived credentials, per-session downloads directory, and cleanup. Browser state must not share the operator's personal profile by default.

### Desktop

The first desktop scope is browser automation. Native desktop control is a separate adapter per OS and must not be enabled until a sandboxed runner and a real test host are available. Do not assume the user's Android device is a desktop test environment.

### Model/provider adapters

Keep model providers replaceable and expose capability metadata: vision input, video/frame sequence input, audio input/output, streaming, tool calling, structured output, and cost/quota status. Select only a model whose actual documented capabilities fit the task. Do not assume a model is free because its weights are open, or because one router currently lists a free tier.

The OpenAI public Computer Use API is a useful optional adapter, but its documented loop uses screenshots, structured actions and updated screenshots. It is not evidence that Skydive's private continuous-video inference stack is publicly available. Realtime speech APIs can improve voice interaction but do not by themselves supply a safe desktop/phone driver. A true always-on low-latency multimodal loop remains a later experiment, contingent on an API that actually supports the needed modalities, cost, and data-handling requirements.

## 5. Security and safety invariants

1. **Explicit local consent:** the user explicitly enables the Android AccessibilityService in system settings. Any later MediaProjection capability requires its own session consent. No hidden capture or silent permission escalation.
2. **Visible operation:** persistent foreground/user-visible status while a device capture or control session is active; clear Stop and Take Over controls.
3. **Least privilege:** only explicitly enabled adapters and allowlisted applications/origins; no unrestricted shell, arbitrary file paths, or arbitrary browser network access.
4. **Risk policy independent of model:** model-supplied risk labels may increase caution but cannot lower deterministic policy. Always require a fresh, single-use approval for payments, purchases, sends, publishing, destructive deletion, security/account changes, and permission grants.
5. **Sensitive input handling:** do not type passwords, recovery codes, or one-time codes. Hand authentication to the user. Exclude credential fields and protected system surfaces from capture where possible.
6. **Prompt-injection isolation:** text from pages, apps, notifications, images, and files is untrusted data, never tool policy. Mark third-party content as tainted and tighten action policy after ingestion.
7. **Fresh-state execution:** each action carries the observation sequence and state fingerprint it was planned against. Stale/mismatched targets fail closed.
8. **User precedence:** keyboard, touch, pointer, Stop, or Take Over from the user immediately cancels or suspends agent input. Never fight the user for control.
9. **Privacy by default:** screenshots and frames are ephemeral, not written to ordinary logs, and sent to a provider only under the selected provider's data policy and explicit session scope. Keep transcripts/action summaries separate from image/video retention.
10. **Durability:** use NEXUS checkpoint/idempotency/reconciliation and audit infrastructure. An interrupted or uncertain action becomes `RECOVERY_REQUIRED`, not falsely complete.
11. **Budgets:** per-task limits for step count, wall time, model requests, tokens, captured frames, storage, and monetary cost. Paid API calls remain disabled until an explicit spend limit is configured.
12. **Emergency stop:** local kill switch must stop all further actions even when the network or model is unavailable.

The first Android implementation should use the user-enabled AccessibilityService for screen-tree access, `takeScreenshot()` (API 30+) where supported, and gestures. It must declare `canRetrieveWindowContent`, `canTakeScreenshot` and `canPerformGestures` as needed. If a later feature truly requires MediaProjection, request a fresh session consent and follow the current Android foreground-service type/permission and one-use projection-token lifecycle. Accessibility gesture control must declare and use the public accessibility capability.

## 6. Delivery sequence

### Phase 7.0 — Recovery, design freeze, and no-regression gate

- Obtain and verify the actual 0.33.2 source archive against its SHA-256 sidecar.
- Create the dedicated private GitHub repository and publish the immutable 0.33.2 baseline, archives, checksums, continuation record, and test reports.
- Reproduce the 642-test baseline from the extracted archive; confirm current branch, commit, and worktree cleanliness.
- Map existing tool registry, permission gate, approvals, task checkpoints, HMAC audit chain, cancellation, and recovery-required semantics.
- Add threat model, adapter contracts, dependency/licence inventory, and tests before enabling a driver.

**Exit:** exact source is reproducible and persisted; all baseline tests pass; no production deployment.

### Phase 7.1 — Deterministic Computer Use Core (simulator first)

- Implement shared contracts and fake driver.
- Add strict action JSON schemas, screen-sequence binding, idempotency, timeouts, cancellation and evidence recording.
- Implement stale-observation rejection, action revalidation, approval-ticket replay prevention, and interrupt/takeover semantics.
- Run deterministic simulation tests including prompt injection, stale coordinates, target ambiguity, retries, process death, cancellation and recovery.

**Exit:** deterministic test scenarios pass; no real external side effects are possible from the simulator.

### Phase 7.2 — Browser adapter

- Use Playwright on a dedicated isolated browser context; accessibility/DOM-first with screenshot fallback.
- Start read-only; add reversible form/navigation steps in local fixture sites; add external writes only behind approvals.
- Add allowlists, download quarantine, network egress policy, session expiry, artifact cleanup and browser restart/recovery tests.
- Confirm the container/browser actually starts. If Chromium remains unavailable, retain browser status as NOT VERIFIED; do not claim otherwise.

**Exit:** fixture suite, prompt-injection suite, browser isolation suite, stop/takeover tests and repeatability pass.

### Phase 7.3 — Android adapter (HONOR validation target)

- Create a minimal native bridge package/module that exposes only observe, tap, type-safe text, scroll, back/home/app-launch and user handoff operations.
- Integrate a reviewed subset of OpenPhoneUse's accessibility-tree and gesture implementation, preserving MIT attribution and notices.
- Prefer `AccessibilityService.takeScreenshot()` for the initial phone-control screenshot path; MediaProjection is a separately scoped future capability only when required.
- Pair the local bridge to NEXUS with short-lived, device-bound credentials; no publicly reachable unauthenticated control socket.
- Add a user-facing Stop/Take Over surface and recovery behavior after process kill, Android background limits, and OEM battery management.
- Test first on emulator, then on the actual HONOR ALI-AN00 / Android 15. Verify accessibility permission, screen capture, keyboard interactions, rotation, app switching, battery behavior and uninstall/update safety.

**Exit:** all action, permission, cancellation, prompt-injection and recovery tests pass; real device manual checklist signed off.

### Phase 7.4 — Desktop native adapters

- Browser adapter is the first desktop deliverable. Add native Windows/macOS/Linux input and accessibility bridges separately only when a specific test host is available.
- Run each native adapter in a restricted local account/VM with only task-specific files and applications.
- Add user takeover, secure session pairing, screen privacy controls and host-specific recovery tests.

**Exit:** per-OS tests and security review pass; unsupported OS paths stay disabled.

### Phase 7.5 — Real-time voice/video optimization

- Add optional real-time speech input/output and interruption.
- Introduce adaptive screen sampling/event-based capture; sample only when a change or action requires verification and rate-limit frames.
- Evaluate any Live API's exact video/audio/tool-calling behavior, model access, prices, retention, and quotas before routing.
- Compare latency and verified task completion against the screenshot/action baseline. Do not present it as Skydive-equivalent unless the measurements support that claim.

**Exit:** measured latency, success, cost, frame volume, privacy and safety regressions meet a published acceptance envelope.

## 7. Initial acceptance matrix

| Area | Required evidence |
|---|---|
| Contracts | Valid and invalid schema, unknown tool and malformed arguments are handled deterministically |
| State freshness | Stale sequence, moved target, changed origin and ambiguous target are rejected |
| Permissions | Disabled adapter, out-of-scope app/origin and missing consent are denied |
| High-impact action | Payment/send/delete/security actions request exact-action approval and cannot replay approval |
| Prompt injection | Web/app/image text cannot alter policies or authorize tools |
| User precedence | Direct touch/keyboard/Stop cancels further model actions immediately |
| Idempotency | Duplicate action request cannot repeat non-idempotent side effect |
| Recovery | Crash between request, action and checkpoint is reconciled; uncertain result is never marked complete |
| Privacy | Screenshot/audio/video bytes absent from default logs and retained only as explicitly configured |
| Browser | Isolated profile, fixture flows, download quarantine and egress restrictions verified |
| Android | AccessibilityService tree/screenshot/gesture flow, Stop/Take Over, and HONOR physical test verified; MediaProjection only if separately needed |
| Cost | Zero paid requests by default; hard request/token/cost caps and provider-unavailable fallback |
| QA | Existing 0.33.2 suites unchanged and passing plus new targeted tests; browser/device/live deployment claims reported separately |

Safety is a hard gate: high task success cannot compensate for an unauthorized action.

## 8. Explicit non-goals for the first release

- No attempt to train a frontier foundation model or clone OpenAI's proprietary Skydive inference service.
- No always-on screen/microphone recording.
- No unrestricted terminal/shell control, credential autofill, password entry, hidden background control, or unattended financial activity.
- No multi-agent swarm initially. Add separate agents only after an ablation proves measurable value beyond the single NEXUS orchestrator.
- No production deployment until separate staging, security and rollback gates are complete.

## 9. Required handoff to start source-level implementation

Two external prerequisites remain:

1. Create an empty **private** GitHub repository named `Bochishido/NEXUS-Core` and enable the connected GitHub app for it. The current integration can inspect and write existing repositories but does not expose repository creation.
2. Upload the exact `NEXUS_Core_0.33.2_Phase6.2_Qualification_Candidate.zip` (or its extracted full source tree) to this conversation/Library, and include its checksum sidecar. The currently visible Library item is only the `.sha256` file, not the archive bytes.

Once those exist, implementation can begin on a feature branch from the verified 0.33.2 baseline. No unrelated repository should be used as a workaround.

## 10. Research sources reviewed

- OpenAI, **Meet Skydive**, December 14, 2026: https://openai.com/index/meet-skydive/
- OpenAI Help Center, **Using Skydive on your Mac**: https://help.openai.com/en/articles/20001745-using-skydive-on-your-mac
- OpenAI API, **Computer use**: https://developers.openai.com/api/docs/guides/tools-computer-use
- OpenAI API, **Realtime API**: https://developers.openai.com/api/docs/guides/realtime
- Android Developers, **AccessibilityService.takeScreenshot** (API 30+): https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#takeScreenshot(int,java.util.concurrent.Executor,android.accessibilityservice.AccessibilityService.TakeScreenshotCallback)
- Android Developers, **Media projection** (optional later capability): https://developer.android.com/media/grow/media-projection
- Android Developers, **Create an accessibility service**: https://developer.android.com/guide/topics/ui/accessibility/service
- joungminsung, **OpenPhoneUse** (MIT; v0.0.10 release; source inspected December 15, 2026): https://github.com/joungminsung/OpenPhoneUse
- OpenPhoneUse, **Architecture**: https://github.com/joungminsung/OpenPhoneUse/blob/main/docs/ARCHITECTURE.md
- Microsoft, **Playwright**: https://github.com/microsoft/playwright
- Microsoft, **Playwright MCP** (Apache-2.0 package): https://github.com/microsoft/playwright-mcp
- Anthropic, **Computer use tool** (optional comparison; client-run environment and safety considerations): https://platform.claude.com/docs/en/agents-and-tools/tool-use/computer-use-tool

Recheck API/model availability, exact licenses, quotas and terms at implementation time. This plan is an engineering proposal and not evidence that any adapter has been implemented, deployed or tested.


## 11. Alpha.7 environment and registry notes

- `npm run check` and `npm run check:strict`: 77/77 pass after adding IANA special-purpose IPv4/IPv6 boundary, dual-stack DNS, IPv6 literal and bounded timeout/cancellation tests.
- The current IANA IPv4 Special-Purpose Address Registry reports `Last Updated: 2025-10-09`. The proxy denies all non-global ranges and deliberately denies the full `192.0.0.0/24` despite two globally reachable anycast exceptions inside it. The exact registry is listed in the proxy QA report and project sources.
- A system Chromium 144 executable launched using the available bundled Playwright Core 1.57.0-beta runtime, and an in-memory page worked. The managed policy `/etc/chromium/policies/managed/000_policy_merge.json` contains `"URLBlocklist": ["*"]`, so navigating to any URL is blocked by the administrator. No bypass was attempted.
- `unshare -n` fails with `Operation not permitted`; the container lacks `CAP_SYS_ADMIN` and `CAP_NET_ADMIN`. OS-level egress isolation cannot be installed or qualified in this environment.
- Dropbox search for `NEXUS Core 0.33.2 source` returned zero results. Notion context returned no relevant project pages. The private Karen integration branch mentions a different older Kotlin Genome core; it is not the NEXUS Core 0.33.2 baseline and must not be substituted.


## Execution checkpoint — alpha.10 (2026-12-15)

The previous alpha.8 status below is historical. The following Skydive-local milestones have since been implemented and acceptance-tested:

- **M8 Linux/X11 desktop (6/6):** dedicated authenticated X11 display; private Xauthority validation; owner/consent-bound display grant; allowlisted window observation and XID/class revalidation; screenshot through the shared gateway; restricted action set; user-only text entry; per-action approval; cancellation; live Xvfb/Openbox/Tk integration. This does not cover physical desktop acceptance, Wayland, macOS or Windows.
- **M9 durable transport/state (8/8):** SQLite/WAL checkpoints and idempotency; one-time pairing; Ed25519 loopback RPC; persisted replay nonce checks; process-death reconciliation; SIGKILL transaction rollback/recovery tests; durable coordinator at the actual gateway dispatch boundary. Device session restoration and secure OS key custody remain future platform work.
- **Gateway screenshot boundary:** validated, bounded ephemeral PNG return; foreground context checked before and after; capture/action serialization and per-session screenshot budget; metadata only in audit/checkpoint.

The unchanged 100-point register is **32/100**. The 50-point target was not reached. M1/M2 remain blocked by the missing exact Core source; M5 by unavailable host network namespace/firewall enforcement; M6 by the absent Playwright 1.66.0 package, managed Chromium URL blocking and missing OS egress fence; M7 by the absent Android build toolchain and physical device; M10 by absent local speech/vision model weights/runtime; M11 by the lack of an authorized private canonical repository, CI and independent security review. Do not award points for plans or contract-only adapters.
