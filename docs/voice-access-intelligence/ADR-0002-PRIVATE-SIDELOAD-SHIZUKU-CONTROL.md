# ADR-0002 — Private sideload distribution and Shizuku-backed device control

**Status:** Accepted for the personal-use product direction; implementation remains unqualified.  
**Decision date:** 2027-01-02 (Asia/Yangon)  
**Repository:** `Bochishido/nexus-skydive-project`  
**Decision owner:** Repository owner  
**Baseline:** PR #57, `fa68b780d4b36e40d55b1b483fcdae4e54974baf`

## 1. Decision

NEXUS Skydive is being developed for the owner's own private use on the HONOR X50. The intended distribution method is a privately installed/sideloaded APK. Google Play publishing is not a current product requirement.

For general-purpose cross-app control, do **not** expand the existing AccessibilityService into an AI-driven action executor. Android's own AccessibilityService API reference says accessibility services should only be used to assist users with disabilities. Private sideloading changes the Google Play distribution requirements; it does not change the Android API's stated purpose or remove Android platform constraints.

The preferred control architecture is:

1. Use public Android intents, deep links, app-specific APIs and App Functions when they can perform the requested operation reliably.
2. Evaluate Shizuku's typed `UserService` model as the private-use system-control bridge for narrowly scoped input operations that cannot be done through public app APIs.
3. Use the already implemented, user-consented MediaProjection path as the primary visual observation mechanism. Screen frames are the evidence used to ground and verify visible UI interactions.
4. Keep native task policy, approvals, emergency stop, bounded execution and no-replay semantics in NEXUS. Shizuku supplies a lower-level adapter; it does not become the planner or authorization authority.

## 2. Android AccessibilityService boundary

The current `SkydiveAccessibilityService` is a read-only, one-shot observer and does not dispatch gestures, clicks or text. Treat it as a legacy implementation while a visual-perception replacement is evaluated.

- Do not add `canPerformGestures`, click, text-entry, scroll or global-action capabilities to this service for the general-purpose assistant.
- Do not set `isAccessibilityTool=true`.
- Do not make future action planning depend on AccessibilityService node trees.
- Keep the current implementation unchanged until the alternative screen-perception path has equivalent privacy and regression coverage. Removal or migration must be a separate source change with tests.
- Do not bypass secure-window, DRM, permission or app authentication boundaries.

Official platform guidance: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService

## 3. Shizuku integration constraints

**Published artifact check (2027-01-02):** Maven Central confirms `dev.rikka.shizuku:api:13.1.5` and `dev.rikka.shizuku:provider:13.1.5` as published AARs under the MIT licence. The API POM declares `aidl:13.1.5`, `shared:13.1.5` and `androidx.annotation:1.3.0`; the provider POM declares the API and AndroidX annotation. The upstream source manifest currently says **13.1.6**, but I could not verify a matching 13.1.6 Maven publication, so do not depend on that version. Use 13.1.5 for the branch-local spike unless a newer published artifact is verified. No dependency has been added yet; the build must still confirm the resolved graph, license metadata and APK/native footprint.

The upstream guide says non-root Shizuku started through Wireless Debugging must be manually restarted after each reboot on supported Android versions. Its `UserService` executes application-supplied code in a separate process under shell UID 2000 (or root UID 0 when started with root). That process is not a normal Android application process; several `Context` APIs, including broadcast registration and ContentResolver access, do not work normally. Implement the read-only service without relying on those APIs, use a typed AIDL contract, and implement the required explicit `destroy` lifecycle method.

Use the supported `UserService` pattern with a typed AIDL interface. Do not build on `Shizuku.newProcess`: upstream marks it for removal in API 14 and directs developers to `UserService` for privileged code.

**Input-injection feasibility check:** AOSP's Android 15 `InputManagerService` checks the caller's `android.permission.INJECT_EVENTS` permission before dispatch. AOSP's security change notes this permission is granted to the system and shell, which supports testing input dispatch under UID 2000. This is not proof that HONOR MagicOS grants or routes every operation identically; physical-device verification remains mandatory. No tap or swipe was executed during this research.

Required constraints:

- Prefer ADB/shell identity (UID 2000) only. Reject root/Sui UID 0 for the initial implementation.
- Require Shizuku to be installed, running and explicitly authorized for the NEXUS package.
- Recheck binder state, server version, permission and UID before each session and after reconnection.
- On an unrooted device, Shizuku started through Android Wireless Debugging must be restarted after reboot. NEXUS must report NOT_READY rather than silently attempting privileged work when the server is unavailable.
- Do not request or retain arbitrary root access.
- Do not expose arbitrary shell strings, `sh -c`, unrestricted process launch, arbitrary paths or generic Binder transaction methods to the model.
- Expose only a small typed AIDL contract with validated arguments, per-operation timeouts, cancellation and explicit result codes.
- Keep privileged code in the isolated UserService process. Never trust a model-generated method name, command, package, path or argument without local policy validation.
- Keep all privileged operations behind the existing task coordinator and ExecutionGate.

Official references:
- Shizuku API: https://github.com/RikkaApps/Shizuku-API
- Shizuku setup / Wireless Debugging: https://shizuku.rikka.app/guide/setup/

## 4. First control surface (proposal, not yet implemented)

Start with a minimal proof of concept; do not attempt full phone automation in the first patch.

| Operation | Initial disposition | Constraints |
|---|---|---|
| Binder status / API version / UID | First | Read-only health probe; must report missing, stopped, denied, outdated and unsupported states distinctly |
| Start or open installed app | Existing native tool first | Keep existing package allowlist and approval checks |
| Tap a visual target | Candidate for POC | Exact fresh screenshot frame, target bounds, active package, display geometry and task step bound together |
| Swipe / scroll | Candidate for POC | Bounded distance/duration; no gesture loops or open-ended exploration |
| Back | Candidate for POC | Explicit navigation action with fresh state and verification |
| Text entry | Deferred | Requires a separate Unicode/IME/clipboard security and reliability investigation |
| Home, Recents, system settings, install/uninstall, force-stop, package/data management | Out of initial scope | High impact or broad system authority; no generic model access |
| Arbitrary shell or file operations | Prohibited | No generic command runner |

The initial POC must not add a tool that accepts a free-form command. The model may request a registered action; the local policy layer validates it and passes a typed request through the one-shot authorization path.

## 5. Action evidence and safety contract

Every UI action must be bound to:

- task ID, step ID and current task revision;
- exact typed action and canonical argument digest;
- active foreground package and display identity;
- the fresh screen-frame/session revision used to identify the target;
- target bounds and a conservative confidence/visibility check;
- one-shot approval state, armed session epoch and short expiry.

Before dispatch, NEXUS must confirm that the target evidence is still fresh and that the active package/display has not changed. After dispatch, NEXUS must capture a new frame and verify the expected postcondition. A successful Shizuku call means only that input dispatch was accepted; it does not prove the app completed the requested operation.

If dispatch or verification outcome is ambiguous, record UNKNOWN and do not automatically repeat the action. Preserve the existing no-replay behavior for uncertain side effects. Emergency stop must revoke pending approvals, cancel the UserService operation when possible and prevent later steps from dispatching.

Sensitive side effects—sending messages, sharing content, purchases, payments, deletion, account/security changes—remain separately classified and require fresh exact-action confirmation. A Shizuku permission grant is not consent to any particular task.

## 6. Privacy and session behavior

- MediaProjection requires fresh Android system consent for each new capture session.
- Screen capture must have a visible active state and immediate Stop control.
- Keep screen frames in bounded memory; wipe them after use, cancellation, failure or stop.
- No screen/audio content is sent to a cloud provider unless the user separately enabled that provider and its transmission path is visible.
- No raw screen frames, text, transcripts, credentials or personal app content go into GitHub diagnostics.
- A Shizuku grant does not authorize hidden monitoring. No always-on screen capture, microphone recording or silent task replay is permitted.
- On reboot or process death, privileged readiness and active sessions must be reacquired explicitly. Never silently resume screen capture or replay an uncertain input action.

## 7. Implementation and qualification sequence

### S0 — dependency and API spike

- Use only the verified published Shizuku API/provider 13.1.5 coordinates in a branch-local evaluation; do not use 13.1.6 unless Maven Central publication is independently verified.
- Confirm the resolved artifact metadata, transitive dependencies and MIT license notices at build time.
- Inspect the upstream demo's UserService, AIDL, binder lifecycle, R8 keep requirements and permission flow.
- Verify the selected device reports shell UID 2000; reject root mode.
- No input injection and no production dependency yet.

### S1 — read-only Shizuku bridge

- Add the provider and minimal UserService binding.
- Expose only `ping`, service version, server UID and a capability report.
- Test binder received/dead, permission granted/denied, server stopped, reconnection, UserService death, Activity recreation and unsupported API versions.
- Keep the existing app usable when Shizuku is absent.

### S2 — isolated UI-input experiment

- Use a synthetic test app/emulator fixture and deterministic display geometry.
- Test only one bounded tap and one bounded swipe via the selected UserService mechanism.
- Ensure argument validation, timeout, cancellation and post-action frame capture.
- Prove that stale target revisions and changed foreground packages are rejected.
- Do not expose the action to the general model tool catalog until these tests pass.

### S3 — HONOR qualification

- Test on HONOR ALI-AN00 / Android 15 / MagicOS 9 with the exact APK SHA.
- Record Shizuku version/server state, start method, UID, grant state, screen resolution/density, action latency, failure rate, thermal and memory effects.
- Test stop, binder death, wireless-debugging loss, reboot/restart and user takeover.
- No CI/emulator result substitutes for this physical-device test.

### S4 — narrowly expand the allowlist

Only after S0–S3 pass, consider additional operations individually: back, more gesture shapes and then text entry after a dedicated Unicode/IME investigation. Every new operation requires an explicit risk classification, tests and evidence.

## 8. Acceptance criteria

The bridge is not accepted until all of the following are true:

- Shizuku is optional; NEXUS remains stable without it.
- The app identifies the server state, permission, API version and UID correctly.
- Only shell UID 2000 is accepted; root is rejected.
- The model cannot submit arbitrary shell commands or invoke arbitrary AIDL operations.
- Stale target evidence, changed foreground apps, expired approvals and disarmed sessions prevent dispatch.
- Each accepted action produces a dispatch receipt and independent post-action verification.
- UNKNOWN outcomes are never auto-replayed.
- Emergency stop and binder loss prevent subsequent operations.
- Synthetic tests and Android 15 emulator tests pass.
- Physical HONOR test evidence is separately recorded before claiming handset support.

## 9. Consequences

**Benefits:** private-use cross-app control can be explored without turning the general-purpose assistant into an AccessibilityService action agent; privileged operations remain isolated and typed; current task/approval architecture is preserved.

**Costs and limits:** Shizuku must be installed, started and explicitly authorized; on an unrooted device it must be restarted after reboot through Wireless Debugging. ADB/shell permissions vary by Android version and OEM. Some operations may be unavailable, hidden APIs may be unstable, secure windows remain inaccessible, and text entry may be unreliable. This is not equivalent to unrestricted system/root control.

## 10. Reconsideration

If the owner later wants Google Play publishing, make a separate distribution ADR and product review. Do not assume the private sideload build can be submitted unchanged. Any future use of AccessibilityService must be reviewed against current Android API guidance and the then-current Play policy; do not claim an accessibility-tool exemption for a general-purpose assistant.
