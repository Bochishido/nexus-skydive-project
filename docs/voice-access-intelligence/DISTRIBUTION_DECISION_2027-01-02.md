# NEXUS distribution decision — personal sideload

**Decision date:** 2027-01-02  
**Decision source:** owner clarification in the project continuation  
**Current scope:** one owner's personal Android device; private APK sideloading only  
**Google Play distribution:** not planned for this product scope

## Decision

NEXUS is being developed as a private personal assistant for the owner's own Android device. The current project does not target Google Play submission or public distribution. The previous open question about choosing Google Play versus private sideloading is therefore resolved for the current scope.

This is a distribution decision, not permission to weaken Android security or privacy boundaries. It may be revisited only as a new product/distribution decision. A future Play release must receive a separate policy, disclosure, permission and architecture review before any store submission.

## Engineering consequences

1. **Do not treat Play-only rules as current release gates.** In particular, Google Play's AccessibilityService declaration/automation policy and Play's DEX optimization eligibility metrics do not define acceptance for this private APK. R8 and DEX reduction may still be used for performance, package size and startup benefits, but not represented as a Play requirement for this build.
2. **Do not misrepresent the AccessibilityService purpose.** Android's own API documentation describes AccessibilityService as a facility to assist users with disabilities. A sideload does not change that API intent. Gesture dispatch is technically available only when the service declares `android:canPerformGestures="true"` and calls `dispatchGesture()`; this capability is not enabled by the current source. Do not add it as a casual shortcut or imply that sideloading makes the API unrestricted.
3. **Evaluate a bounded private control bridge before choosing the action adapter.** Compare documented Android intents/app APIs, narrowly scoped Accessibility node actions, and an optional Shizuku UserService adapter. Shizuku's ADB-backed identity is shell UID 2000, not root; its permissions vary across Android versions, and the owner must explicitly start Shizuku and grant the app permission. A Shizuku integration must use typed, allowlisted operations and must not accept raw model-generated shell strings.
4. **Preserve the existing execution security model.** Every proposed action remains bound to the active task, step, arguments, target and revision. Keep one-shot approvals, short expiry, emergency-stop revocation, revalidation immediately before dispatch, independent outcome verification, and no automatic replay after an ambiguous side effect. Ambiguous or anonymous targets fail closed.
5. **Preserve Android's user-visible capture controls.** MediaProjection requires fresh system consent for every capture session and the foreground service must use the declared media-projection type. Microphone use remains permission-gated, visibly indicated and constrained by Android foreground-service lifecycle rules. No hidden or automatic recording, no silent restart after process death.
6. **Keep installation non-destructive.** Do not replace the existing installed package or its app data with an ephemeral CI debug signature. A personal release build needs a stable signing key held outside the repository; never commit the key, passwords or tokens. Side-by-side test packages remain preferred until upgrade/signature continuity has been proved.

## Current implementation boundary

The current AccessibilityService remains a user-enabled, read-only, one-shot screen observer. It does not dispatch gestures, click, type, scroll or invoke global actions. The only local task actions remain the existing restricted registered tools. This decision allows the engineering team to evaluate additional private-device control mechanisms; it does **not** mean a general cross-app executor is already implemented or qualified.

The capture-session isolation change is tracked separately in [PR #62](https://github.com/Bochishido/nexus-skydive-project/pull/62). Keep that PR draft until its exact-head unit, lint, ARM64 and Android 15 emulator checks pass.

## References

- Android: [Create an accessibility service](https://developer.android.com/guide/topics/ui/accessibility/service)
- Android: [AccessibilityService API reference](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)
- Android: [Media projection](https://developer.android.com/media/grow/media-projection)
- Shizuku: [Project and architecture](https://github.com/RikkaApps/Shizuku)
- Shizuku: [Developer API and UserService guide](https://github.com/RikkaApps/Shizuku-API)

## Revisit conditions

Re-open this decision if NEXUS is prepared for Google Play, distributed to other users, integrated with a different privileged-control backend, or if Android changes accessibility/foreground-service platform rules. Until then, the private sideload route is the current scope.
