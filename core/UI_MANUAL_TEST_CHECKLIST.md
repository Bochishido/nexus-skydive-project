# NEXUS Core 0.8 — Android manual QA checklist

Automated tests and a Chromium mobile viewport test cover the task runner and main interface. A physical HONOR Android test is still required before declaring device compatibility.

## Browser E2E checks completed

At a 390 × 844 Chromium viewport, automated interactions confirmed:

- Task Lab opens from the Home **Run a task** card without adding a sixth navigation tab.
- Example objective/profile/finish-line fields populate and remain editable.
- Creating a task produces four fixed local steps.
- A step runs only after explicit approval; the next step remains blocked until its dependency completes.
- Pause and resume update the task state; resume does not skip the next approval.
- Task state restores after a simulated page restart from a persisted test fixture.
- Completing all four operations enables package verification and human-review recording.
- The JSON export downloads with a scope warning.
- The tested sequence produced zero page JavaScript errors.

The restart test used a test-only storage shim because the browser harness cannot navigate to an origin-backed deployed PWA. It does not replace the real on-device HTTPS-origin persistence test. The app-internal test panel also passed 24/24 control-plane checks.

## Task Lab — manual steps

- [ ] Open Home → **Run a task**. Confirm Task Lab expands and no sixth navigation tab appears.
- [ ] Tap **Use example**. Edit the objective and finish line.
- [ ] Create a task; confirm that no step executes automatically.
- [ ] Try to approve step 2 before step 1; confirm the UI does not permit bypassing dependencies.
- [ ] Approve step 1 and confirm progress updates.
- [ ] Pause the task. Confirm no background work continues. Resume and approve the next step manually.
- [ ] Finish all four steps and tap **Check task package**.
- [ ] Confirm the verification says it checks package structure only, not the real-world goal.
- [ ] Tick the review checkbox and record the review; confirm the wording does not say the objective is complete.
- [ ] Download progress and inspect the JSON. Confirm it includes the warning and the objective you entered.
- [ ] Reload the app with a saved task; confirm it restores. Test an interrupted running checkpoint and confirm it is marked Interrupted without automatic retry.
- [ ] Delete a task and confirm it disappears from the saved task list.
- [ ] Tap **Improve with Ask NEXUS** and confirm the content is copied to an editable Ask draft without auto-submit.

## Home, starters and saved templates

- [ ] Confirm five main navigation destinations and eight starter cards.
- [ ] Tap each starter and verify the intended Ask or Research fields are filled.
- [ ] Confirm selecting a starter does not send a request.
- [ ] Save, load, update and delete personal Ask and Research templates.
- [ ] Confirm capability labels distinguish available, setup-required and not-built features.

## Ask, Research and Memory

- [ ] Try Ask without a Worker; confirm connection setup appears.
- [ ] Confirm the returned AI plan is described as a proposal, not executed work.
- [ ] Try Research with 1–3 supported HTTPS URLs and confirm unsupported hosts are rejected.
- [ ] Open cited sources before saving a finding to Memory.
- [ ] Search reviewed memory and insert selected notes into Ask context.
- [ ] Export a memory backup; confirm imported records return to needs-review.

## Android and PWA

- [ ] Test on the target HONOR ALI-AN00, Android 15 device.
- [ ] Check 360px, 390px and 412px widths and the device's display scaling.
- [ ] Confirm bottom navigation and fixed actions are not covered by the software keyboard.
- [ ] Confirm all Task Lab buttons and selects are easy to tap.
- [ ] Deploy the PWA over HTTPS, install from Chrome and reopen it from its icon.
- [ ] Confirm local task runs and personal templates persist after reload on the HTTPS origin.
- [ ] Confirm app shell opens offline after first load and Ask/Research clearly require internet.

## Device record

- Android version: ______
- Browser/version: ______
- Display scaling: ______
- PWA installed: Yes / No
- Task checkpoints persist after reload: Yes / No
- Task export opens: Yes / No
- Keyboard/navigation clear: Yes / No
- Notes/screenshots: ______
