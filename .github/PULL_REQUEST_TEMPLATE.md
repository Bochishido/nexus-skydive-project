## Change summary

Describe the user-visible or engineering change and why it is needed.

## Scope and provenance

- Branch:
- Base branch:
- Source-head SHA:
- App version / package / build variant (Android changes):
- Linked issue(s):
- Dependencies or stacked PRs:

## Required automated verification

| Gate | Result | Exact workflow/run link | Notes |
|---|---|---|---|
| Node/Core tests | PASS / FAIL / BLOCKED / NOT RUN | | |
| JVM/unit tests | PASS / FAIL / BLOCKED / NOT RUN / N/A | | |
| Android lint | PASS / FAIL / BLOCKED / NOT RUN / N/A | | |
| ARM64 APK build and identity/signature/checksum | PASS / FAIL / BLOCKED / NOT RUN / N/A | | |
| Android 15 emulator instrumentation | PASS / FAIL / BLOCKED / NOT RUN / N/A | | |
| CodeQL (Actions / JS / Kotlin) | PASS / FAIL / BLOCKED / NOT RUN / N/A | | |
| Gitleaks | PASS / FAIL / BLOCKED / NOT RUN / N/A | | |
| Dependency Review | PASS / FAIL / BLOCKED / NOT RUN / N/A | | |

Never label Dependency Review PASS when the repository Dependency Graph is disabled. A skipped, cancelled, queued or still-running check is not a pass.

## Android visual and interaction audit

For Android changes, follow [ANDROID_VISUAL_QA_WORKFLOW.md](../docs/ANDROID_VISUAL_QA_WORKFLOW.md). A successful build or UiAutomator assertion alone is not visual acceptance.

- [ ] Exact PR-head APK installed and launched on Android 15 emulator.
- [ ] Package, version, ABI, signing identity, SHA-256 and artifact ID recorded.
- [ ] Chat inspected (initial, input, send/cancel, error/empty and available media states).
- [ ] Overview inspected (initial, scroll, runtime/capability and safety states).
- [ ] Tasks inspected (proposal form, validation, created state, task status, approvals and scrolled top/bottom boundaries).
- [ ] Activity inspected (empty/populated journal, long content and scroll boundaries).
- [ ] Settings inspected (permissions, model/provider, speech, Core and diagnostics).
- [ ] Safety/Approvals inspected (armed/disarmed, approve once, deny, expiry, emergency stop and recovery).
- [ ] Relevant Android system dialogs/IME/SAF/Sharesheet exercised safely.
- [ ] Screenshots captured before/after meaningful interactions and at scrolled boundaries.
- [ ] Screenshots visually inspected for overlap, clipping, truncation, contrast, spacing, wrong state and hidden controls.
- [ ] App-scoped Logcat, crash/ANR output and instrumentation XML inspected.
- [ ] Uploaded logs/screenshots contain no tokens, credentials, private chat, raw media or unique identifiers.
- [ ] Reproducible defects have GitHub issues with exact SHA, run, steps, screenshot/log artifact, severity and expected/actual behavior.
- [ ] Fixes have regression tests and exact-head retest evidence.

**Visual evidence**
- Android version/API and emulator profile:
- Tested PR head SHA:
- APK artifact ID and SHA-256:
- Screenshot/evidence artifact link:
- Screenshots inspected (route/state/path):
- Sanitized log/test-report artifact link:
- Bug issues and before/after evidence:

**Not tested / blocked**
List any unavailable route, control, permission-granted state, real model, provider, account, device or repository setting. Mark it NOT RUN or BLOCKED; do not imply it passed.

## Physical HONOR qualification (separate from emulator)

- Device model / MagicOS / Android build:
- Exact APK SHA:
- Result:
- Screenshot/diagnostic artifact:
- Performance, memory, thermal, battery and lifecycle evidence:

A hosted emulator result is not HONOR ALI-AN00 acceptance. If no handset evidence is available, explicitly write **NOT RUN**.

## Safety, privacy and cost review

- [ ] No production safety policy or approval boundary weakened to satisfy a test.
- [ ] No automatic paid API/provider fallback or unrequested cloud transmission added.
- [ ] No credentials or private model weights committed.
- [ ] Raw media remains ephemeral unless explicitly saved by the user.
- [ ] Any new cloud/provider data path documents what leaves the phone and requires explicit user action.
- [ ] No real API key or billable request used in CI.

## Defects and retest

| Issue | Severity | Reproduction / evidence | Fix commit | Exact-head retest |
|---|---|---|---|---|
| | | | | |

## Merge readiness

- [ ] Exact-head checks have finished, not merely started.
- [ ] No untriaged instrumentation failure, crash, ANR or high/critical UI defect remains.
- [ ] Required screenshots have been visually inspected.
- [ ] All known limitations are documented.
- [ ] Stacked PR base/head relationship has been checked.
- [ ] Release, merge and milestone completion claims match the evidence.

Do not mark an Android PR ready for merge solely because Gradle builds or an APK exists.