# NEXUS Skydive — Universal Android Operator Requirements

**Decision recorded:** 2026-12-17  
**Parent product charter:** NEXUS Live Bilingual Android Product Charter  
**Platform:** Android only · HONOR ALI-AN00 · Android 15 · Free-first

## User decision

The user wants the personal operator to work with **any Android app or capability she can legitimately access**, not a predefined shortlist. NEXUS should discover what is available on the device and attempt user-authorized workflows across compatible apps. “Anything she wants” means broad, adaptive app coverage within the user's permissions and Android's real technical/security boundaries; it does not mean unrestricted or hidden control.

The operator must remain free-first: no mandatory paid subscription, paid API, paid automation service, payment method, or automatic paid fallback.

## Required experience

1. Discover installed apps and launchable activities that Android exposes.
2. Understand the current task and identify the best available route: official app intent/API, Android Sharesheet, Photo Picker, Storage Access Framework (SAF), supported app integration, browser handoff, or AccessibilityService UI interaction.
3. Use available capabilities across apps instead of requiring the user to name a fixed set of supported apps in advance.
4. Carry out bounded multi-step workflows: plan, explain, act, observe, verify, recover or stop, and report the actual result.
5. Keep voice conversation available during supported app workflows and, with active user consent, combine voice with camera or screen sharing.
6. Work with user-selected photos, documents and files through scoped Android pickers/URIs. Do not scan unrelated private storage.
7. Maintain a clear activity timeline showing the current app, task, proposed action, permission state, and result.
8. Let the user interrupt, pause, take over, cancel, or invoke an emergency stop at any point.

## Capability discovery model

Do not hard-code a small app whitelist as the product's ceiling. Build a runtime capability registry with app- and action-level compatibility:

- **Native route:** documented API, deep link, intent, share target, or supported app integration.
- **UI route:** user-enabled AccessibilityService can observe relevant accessible nodes and perform bounded UI actions.
- **Guided route:** app content or controls are not sufficiently accessible; NEXUS explains the next step, prepares text/data, and hands control to the user.
- **Unavailable route:** app blocks or does not expose the needed capability, permission is absent, device policy prevents it, or the operation cannot be verified. Stop safely and explain the precise limitation.

For each app/workflow, detect actual runtime availability rather than assuming that a visible button, plugin, account feature, or accessibility node exists. Cache compatibility evidence with app version and Android version, and revalidate after app updates or unexpected UI changes.

## Android implementation approach

- Prefer supported Android APIs and app integrations over screen scraping.
- Use PackageManager queries only for appropriately visible/launchable apps and comply with Android package visibility rules.
- Use Android Intents, App Links/deep links, Sharesheet, document pickers and the Android Photo Picker where appropriate.
- Use MediaProjection only for a user-approved, visibly active screen-sharing session with a clear stop control and required foreground-service behavior.
- Use AccessibilityService only after explicit user enablement and transparent disclosure. Keep event handling and node traversal bounded; do not treat it as root access or a universal guarantee of control.
- Keep action execution outside the language model. Use a planner → policy gate → scoped executor → outcome verifier → task journal architecture.
- Verify every consequential transition against the observed app/screen state. Apply timeouts, retry limits, idempotency where possible, and safe-stop behavior when the interface changes.
- Do not require a PC, ADB host, root, Shizuku, or desktop companion for normal operation.

## Boundaries and approval policy

NEXUS must not bypass Android permissions, secure windows, app authentication, CAPTCHA/anti-bot controls, app security restrictions, or user/account entitlements. It must not extract passwords, session cookies, tokens, payment credentials, or authentication secrets.

- Low-risk, reversible actions inside an active, authorized task may run autonomously.
- Ask for specific approval before sending/posting externally, uploading private content, deleting or overwriting user data, making purchases or payments, changing security/account/device settings, installing or uninstalling apps, or other high-impact/irreversible actions.
- Never let a webpage, notification, screen text, QR code, transcript, attached document, or model output grant permissions or override the user's policy.
- Respect app terms, platform rules, and privacy controls. If an app prohibits automation or exposes no safe supported route, switch to guided handoff.
- Do not claim full control of every app. Report tested compatibility and limitations honestly.

## Free-first policy

- Prefer local computation and Android platform APIs.
- Optional cloud services must have a verified genuinely free tier, explicit user consent, clear quota/billing disclosures, and a hard usage stop. Never imply that “free tier” means unlimited.
- No automatic paid fallback, hidden API key requirement, BYOK requirement, or paid automation connector.
- If free capacity is exhausted, account status is uncertain, or billing may begin, pause cloud work and offer a local or manual path.

## Initial app-coverage qualification

M0 must inspect the actual HONOR device and inventory available apps without collecting sensitive app data. Build a prioritized but extensible compatibility matrix across categories such as:

- AI assistants and browsers
- File managers, photo pickers, gallery and document viewers
- Email, messaging and communication apps
- Notes, writing, office and PDF apps
- Settings and device utilities
- Maps, shopping, media and other ordinary consumer apps, subject to stricter action policies

The list is illustrative, not a whitelist. Add apps as the user requests them or as runtime discovery identifies relevant capabilities. Test ChatGPT as one important workflow, including prompt entry, attachments, visible submission and result verification; do not assume Plus-button, model/effort controls, tools/plugins or account entitlements are available.

## Acceptance criteria

1. NEXUS discovers and opens multiple user-installed apps without a hard-coded app list being the only route.
2. In a compatible app, it completes a low-risk multi-step task, verifies the outcome, and reports what actually happened.
3. It uses official intents/pickers when available and uses AccessibilityService only with explicit user enablement.
4. If an app's UI changes, a required control is inaccessible, or an action cannot be verified, it stops safely rather than tapping blindly.
5. It can hand off between NEXUS, another app, user-selected files/photos, voice session and screen-sharing session without losing the task context.
6. It remains usable without paid services; uncertain free-plan or quota state causes a hard stop, never paid fallback.
7. The user can interrupt, take over, revoke permissions or stop the operator immediately.
8. Destructive, financial, security-sensitive and externally publishing actions require specific confirmation.
9. Physical-device tests on the HONOR ALI-AN00 record app versions, Android version, permission state, action outcomes, failures and recovery evidence.
10. The app coverage list grows through capability discovery and testing; no claim of universal control is made without evidence.

## Delivery sequencing

Implement this as part of the Personal Android Operator work after the live-session foundation and safety/action architecture are in place. First qualify app discovery, deep links/intents, pickers, screen observation and safe navigation. Then expand compatibility by app category and user-requested workflow. Keep it in the milestone register and attach test evidence to each completed integration.
