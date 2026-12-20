# Open-source operator adoption — Gotcha + Box references, Alpha.33

**Review date:** 2026-12-20  
**Target:** NEXUS Skydive Android  
**Integration branch:** `feature/gotcha-observation-adoption`  
**Base line:** Alpha.30, followed by Alpha.31–33 implementation commits.

## Upstream review

- [samosa-ai-com/Gotcha](https://github.com/samosa-ai-com/Gotcha), release [v2.1.3](https://github.com/samosa-ai-com/Gotcha/releases/tag/v2.1.3), commit `77d74f4382310a82778c50e55ec21b5c41373194`, AGPL-3.0.
- [jegly/Box](https://github.com/jegly/Box), release [3.5.8](https://github.com/jegly/Box/releases/tag/3.5.8), reviewed commit `86284bc8a807e83cd1b24f4ce4c4bb01c370b415`; checked-in license is Apache-2.0 despite GitHub metadata reporting `NOASSERTION`.
- [moonoops/Droy](https://github.com/moonoops/Droy): AGPL-3.0 Android agent; its public release documentation does not establish physical HONOR device acceptance.

## Reuse decisions

No Gotcha or Box source files, assets, model weights, branding or extra inference engines are copied. Their public architecture patterns informed independent NEXUS-owned code, preserving Skydive's LiteRT-LM runtime, Nara SAR/TTS, CameraX, Core client and Nocturne UI.

Gotcha informed the request-scoped one-shot AccessibilityService observation and foreground user-consent approach. Box informed the LiteRT-LM `ToolProvider` / `OpenApiTool` architecture, but Skydive keeps automatic tool execution disabled and routes ToolCall proposals through its Android approval UI.

The NEXUS repository has no root-level license declaring that the entire application may be relicensed as AGPL. Direct reuse of Gotcha application source remains prohibited until a project-wide licensing review and an explicit decision on the AGPL distribution consequences are recorded. Apache-2.0 Box source could be reused only when exact files, notices, attribution and third-party licenses are reviewed individually.

## Alpha.31 — external screen observation

- One explicitly requested external app window is observed once.
- Tree traversal is bounded by depth, node count, label length and total text.
- Password and editable values are withheld before candidate text leaves the Android node layer.
- The result remains in process memory and expires.
- It can be prepared as an untrusted local-chat draft; no automatic network submission.
- No screenshots, gestures or general phone control.

## Alpha.32 — local LiteRT tool broker

- Uses Skydive's existing LiteRT-LM 0.20.1 runtime; no duplicate model engine or weights.
- Registers five bounded tool descriptors and sets `automaticToolCalling=false` for initial and replacement Conversations.
- The model returns ToolCall proposals to the host; it cannot directly dispatch a tool.
- Every request requires an individual approval card. App launch additionally requires the separately armed gate and an exact installed-package lookup.
- Only app launch is currently dispatched as a device action. NEXUS reports Android request acceptance, not verified destination-screen success.
- Unsupported, malformed, repeated-denied and oversized multi-tool batches are rejected.

## Alpha.33 — crash-safe action journal

- Persists a bounded 100-entry event history atomically inside app-private storage.
- Stores action UUID, allowlisted tool name, optional package identifier, state and timestamp only.
- Does not store prompts, screen text, reason strings, model responses, credentials, photos, audio or video.
- Writes a dispatch-start record before any approved tool side effect.
- A dispatch-start record without a terminal result becomes `OUTCOME_UNKNOWN` after process restart. A proposal/approval with no dispatch-start becomes `CANCELLED_AFTER_RESTART`.
- Neither state is replayed. The user must check the target app when an outcome is unknown.
- Activity displays recent action events; this is an action journal, not yet a full task planner/checkpoint engine.

## Remaining engineering boundaries

No generic tap/swipe/text entry, screenshot/MediaProjection sharing, target re-verification, task idempotency, multi-step task checkpoint/recovery, live duplex voice, VAD, streaming ASR/TTS, continuous video/A/V fusion or physical HONOR acceptance is claimed.

## Licensing obligations

For any future direct source import, preserve the upstream license and copyright/NOTICE files, mark modifications, include all transitive notices, and check license compatibility for the complete distributed APK. Gotcha AGPL source reuse requires a project-wide AGPL review and corresponding-source compliance. Box Apache-2.0 reuse requires its NOTICE/attribution and third-party notices.

## Validation boundary

CI/JVM tests establish source buildability and policy behavior only. They do not prove AccessibilityService reliability, OEM app visibility, local model output or target-device performance. HONOR ALI-AN00 installation and instrumentation remain mandatory.
