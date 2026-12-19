# Open-source operator adoption — Gotcha reference, Alpha.31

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

This Alpha.31 change is an **independent implementation of a narrow capability**, not a wholesale copy or binary dependency on Gotcha. No Gotcha Kotlin source, assets, branding, or dependencies are copied. The current NEXUS repository has no root-level license declaring that the complete app may be relicensed as AGPL; importing a coupled AGPL subsystem without resolving that boundary would create avoidable licensing risk.

NEXUS adopts the public architecture ideas in NEXUS-owned code:
1. Accessibility events are ignored unless a user explicitly arms a one-shot request.
2. Only the first eligible external app window can be captured.
3. Extraction is bounded by depth, node count, label length, and total text.
4. Password and editable-field values are omitted before leaving the Android node layer.
5. The observation remains in process memory for at most two minutes; it is never written to disk.
6. Sending the observation to AI requires a separate user action and is prepared as a local-chat draft.
7. This milestone adds no gestures, taps, typing, app launching, screenshots, or autonomous execution.

## Other candidates not copied

- [jegly/Box](https://github.com/jegly/Box): repository metadata reports `NOASSERTION` for its license; code reuse remains `REVIEW_REQUIRED`.
- [moonoops/Droy](https://github.com/moonoops/Droy): AGPL-3.0 Android agent; its public release documentation does not establish physical HONOR device acceptance.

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
- New Alpha.31 exact-head CI must pass before this change is CI-qualified.
