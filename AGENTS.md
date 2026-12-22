# Repository engineering instructions

## Identity and source-of-truth rules
- This repository is the canonical NEXUS Skydive monorepo. NEXUS Core source is embedded under `core/`; it is not a separate repository in the current account inventory.
- Do not confuse this project with `karen-source`, the separate Karen Intelligence AI project.
- Before changing code, inspect the current default branch, all relevant open PRs, their base/head branches and exact SHAs, recent commits, workflows, issues, and exact-head CI. The default branch may lag active Android development.
- Select one authoritative implementation line. Do not stack a new branch on an unrelated or superseded PR merely because it is recent.
- Preserve imported Core provenance, source archive checksums, and the canonical history. Do not overwrite `core/` from an unverified upstream source.

## Product constraints
- Android phone-first, free-first and privacy-bounded. No PC, USB/ADB host, desktop agent, paid service or paid model may become a required dependency.
- Local/on-device inference is the default. Optional network providers must be user-selected, visibly disclosed, bounded, and never an automatic paid fallback.
- Phone actions must remain inside the NEXUS allowlisted tool registry and explicit, session-bound user approval. A model/provider response is not authority to execute a device action.
- Preserve the separation between chat, observation, task proposals, approval, execution, and verified outcomes. An accepted intent is not proof that an action succeeded.
- Diagnostic reports must exclude prompts, model output, raw media, clipboard, contacts, notifications, location, credentials, and unique device identifiers unless a separately reviewed requirement explicitly permits a field.

## Implementation and verification
- Add the smallest change that satisfies a defined acceptance criterion. Inspect existing abstractions before introducing new dependencies or parallel implementations.
- Keep Core and Skydive tests distinct. Run the narrow regression suite first, then the relevant full Node/Core/Agent Workflow/integration suites, then Android unit/lint/build/emulator checks for Android changes.
- Bind every result to the exact source SHA and workflow run. Report PASS, FAIL, BLOCKED, or NOT RUN; never turn a source check into a device-pass claim.
- Record emulator and physical HONOR ALI-AN00 / Android 15 / MagicOS 9 results separately. Physical-device tests are NOT RUN until there is direct device evidence.
- Verify APK package identity, version, ABI, permissions, signer, checksum, and producing workflow/commit before calling an APK a candidate. Do not ask for installation while required CI/emulator checks or APK integrity checks remain incomplete.
- Keep logs and screenshots sanitized. Never upload private prompts, raw screen/media, credentials, personal files, or persistent identifiers to public branches.

## GitHub and change safety
- Use isolated, descriptive branches and evidence-rich draft PRs. Do not merge, release, delete, force-push, change secrets, or modify account/repository settings without explicit approval.
- Pin third-party Actions to full commit SHAs; keep workflow permissions minimal; disable checkout credential persistence unless a reviewed workflow genuinely needs it.
- Treat dependency/security scanner output as findings requiring triage, not proof of exploitability or absence of risk.
- Do not claim completion from a passing subset when a required emulator, model, physical-device, privacy, or release gate is still blocked.
