# Open-source operator adoption — Gotcha + Box references, Alpha.32

**Review date:** 2026-12-20  
**Target:** NEXUS Skydive Android  
**Integration branch:** `feature/gotcha-observation-adoption`  
**Base:** Alpha.30, `6ab3a9766994f4b031cc41efd26134ae53798735`

## Upstream review

- [samosa-ai-com/Gotcha](https://github.com/samosa-ai-com/Gotcha), release [v2.1.3](https://github.com/samosa-ai-com/Gotcha/releases/tag/v2.1.3)
- Reviewed commit: `77d74f4382310a82778c50e55ec21b5c41373194`
- License: GNU Affero General Public License v3.0 (AGPL-3.0).
- Reviewed components: `GotchaAccessibilityService.kt`, `ScreenSnapshot.kt`, `ForegroundControl.kt`, and `ToolRouter.kt`.

Gotcha is the strongest direct Android operator reference found: native Kotlin, accessibility-backed screen inspection and actions, request-scoped foreground-control consent, and tool routing.

## Reuse decision

Alpha.31 independently implemented the one-shot observation boundary. Alpha.32 adds an independent NEXUS tool broker that uses the already-installed LiteRT-LM 0.20.1 API, not a wholesale copy of either app. No Gotcha Kotlin source, assets, branding, or dependencies are copied. The current NEXUS repository has no root-level license declaring that the complete app may be relicensed as AGPL; importing a coupled AGPL subsystem without resolving that boundary would create avoidable licensing risk.

NEXUS adopts the public architecture ideas in NEXUS-owned code:
1. Accessibility events are ignored unless a user explicitly arms a one-shot request.
2. Only the first eligible external app window can be captured.
3. Extraction is bounded by depth, node count, label length, and total text.
4. Password and editable-field values are omitted before leaving the Android node layer.
5. The observation remains in process memory for at most two minutes; it is never written to disk.
6. Sending the observation to AI requires a separate user action and is prepared as a local-chat draft.
7. This milestone adds no gestures, taps, typing, app launching, screenshots, or autonomous execution.

## Other candidates not copied

- [jegly/Box](https://github.com/jegly/Box), release [3.5.8](https://github.com/jegly/Box/releases/tag/3.5.8), reviewed repository commit `86284bc8a807e83cd1b24f4ce4c4bb01c370b415`: the checked-in `LICENSE` is Apache License 2.0 even though GitHub metadata reports `NOASSERTION`. Reviewed `AgentChatTaskModule.kt`, `AgentTools.kt`, `MobileActionsTools.kt`, `LiveCameraView.kt`, and `LlmChatModelHelper.kt`. No Box source files, assets, model weights, llama.cpp/Whisper/Stable-Diffusion modules, or branding are copied. Its `ToolProvider` / `OpenApiTool` patterns informed NEXUS-owned tools; NEXUS keeps its existing LiteRT-LM dependency.
- [moonoops/Droy](https://github.com/moonoops/Droy): AGPL-3.0 Android agent; its public release documentation does not establish physical HONOR device acceptance.

## Alpha.32 tool architecture

- LiteRT-LM conversation registers five NEXUS-owned tool descriptors and sets `automaticToolCalling=false` plus a persistent approval-focused system instruction.
- The model returns `ToolCall` objects to the Android host; tool calls are not execution results.
- NEXUS validates tool names and arguments, then displays one exact approval card in the Approvals screen.
- Only user-approved `open_installed_app` is dispatched; it requires the separately armed device-action session gate, checks that the target is a launchable installed package, and reports only that Android accepted the launch request. The destination screen is not claimed as independently verified.
- Screen observation request/read/clear and device status are separately approved and remain bounded/local.
- Unknown, malformed or multi-tool batches are rejected. LiteRT-LM's `execute()` fallback is a hard-stop stub and automatic tool calling remains disabled in all Conversation creation/recovery paths.
- Pending approval state is retained in the ViewModel across Activity recreation, but is not serialized to disk. After process restart, interrupted requests are never replayed. If termination occurs after Android accepted a launch but before NEXUS saved the result, the outcome is unknown and the user must check the target app.
- No general tap/swipe/text-entry executor or post-action verification is included yet.

## Conditions before direct source reuse

Any future direct import must carry AGPL-3.0 and copyright notices, mark modifications, provide corresponding source for the covered combined work when conveyed, and pass a project-wide licensing review. The user must explicitly accept the AGPL distribution consequences before Gotcha implementation files are copied or linked into the Skydive APK.

## Alpha.31 implementation and validation boundary

- Added a user-requested one-shot external-window text observation with bounded extraction and input redaction.
- Added an Approvals-screen UI to display the observation and prepare a local-chat draft.
- Screen text is explicitly marked as untrusted input.
- Existing global execution gate remains fail-closed.
- No device action is dispatched. Per-action approval, target rebinding, action verification, durable journaling, screenshot/screen streaming, and model tool orchestration remain incomplete.
- CI/JVM tests do not prove HONOR ALI-AN00 runtime behavior. Physical-device acceptance remains mandatory.

## Verification references

- Base Alpha.30 Android CI: [run 50485318522](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50485318522)
- Base Alpha.30 Node CI: [run 50485318592](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50485318592)
- Alpha.31 exact-head Android CI passed: [run 50569007976](https://github.com/Bochishido/nexus-skydive-project/actions/runs/50569007976). Debug APK artifact `17342188653` and test-report artifact `17342198596`.
- Alpha.32 exact-head CI is required before the new tool broker is CI-qualified.
