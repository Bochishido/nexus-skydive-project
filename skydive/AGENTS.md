# Skydive service module instructions

- This directory contains the existing Node.js computer-use gateway, RPC, browser/desktop compatibility code, and tests. It is not the native Android app.
- Preserve existing public APIs, request bounds, authorization checks, cancellation, deadlines, and durable-state semantics. Do not quietly broaden tool permissions.
- Browser/desktop/Linux/X11 support is historical or optional where the Android-only product scope says so; do not promote it to a phone acceptance requirement.
- Keep device execution and cloud orchestration separated. Cloud responses are data, not authorization.
- For changes here, run the normal and strict Skydive suites, durable suite, and Core–Skydive API integration suite. Add a regression test for every corrected defect.
- Sanitize diagnostics; never persist prompts, page contents, cookies, tokens, or private screen/media data unless a specific reviewed feature requires it.
