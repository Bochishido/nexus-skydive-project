# NEXUS Core 0.27.0 — QA Report

## Release summary

Core 0.27.0 is built from the recovered, user-supplied and checksum-verified Core 0.23.0 application source carried forward through the Core 0.26.0 integration. This release retains the 500 MB Project Vault and verified local project retrieval, and adds a browser-local Agent Workspace with real registered Project Vault operations and persisted checkpoints.

This is a platform and local-execution milestone. It is not a native-model capability milestone or a production autonomous agent release.

## Implemented behavior

### Project Vault and retrieval
- Decimal 500,000,000-byte selected-input and expanded/stored-payload software caps, subject to the actual browser-origin quota.
- Individual files, multiple files, browser-selected folders where supported, and ZIP archives; ZIPs can be extracted or retained intact.
- Bounded OPFS streaming, IndexedDB metadata/checkpoints, ZIP32 Store/Deflate validation, path-safety checks, CRC-32 checks and chunked SHA-256 readback.
- Resume, same-size corruption detection/repair, duplicate project reuse, quota preflight and cross-tab coordination where Web Locks are supported.
- Device-side OPFS diagnostic for 32 MB, 128 MB and 480 MB temporary write/read/hash/cleanup tests.
- Opt-in text/code indexing bounded to 2,000 files, 1 MiB per file and 32 MiB total indexed text. Credential-like paths, likely secret patterns, invalid UTF-8, binary and unsupported files are skipped with heuristic detection.
- Unicode-aware tokenization with fallback, programming-identifier splitting, BM25-style lexical relevance, exact-phrase/path boosts, partial-term matching and line-level snippets.
- Before an excerpt is sent to Ask or attached to Task Lab, the app revalidates the project/index generation, metadata, canonical excerpt and actual OPFS source digest.
- Task Lab stores up to five selected excerpt snapshots as untrusted content. Ask handoff is explicit and fits within 2,000 characters; users review and send themselves.

## Project-to-task handoff

The project-to-task handoff preserves selected project excerpts as untrusted source evidence and verifies the source before the user inserts them into Ask. The separate Task Lab handoff retains selected project excerpts, shortens them to the Ask context budget when necessary, and does not send until the user presses Send.

### Local Agent Workspace

Four browser-local tools are registered with strict argument schemas and result-size limits:

1. `project-list` — list bounded imported projects (read-only).
2. `project-search` — query the verified local text/code index (read-only).
3. `project-read` — read a small supported UTF-8 text/code file after source SHA-256 verification (read-only; maximum 12 KB).
4. `project-save-draft` — create a new Markdown file under `NEXUS_Artifacts/` (local write; exact-step user approval required; create-only, never overwrite or delete source files).

Agent run states are stored in a separate browser-origin IndexedDB repository. The repository validates checkpoints, limits history to 30 runs, serializes mutations and marks in-flight steps interrupted on recovery. It does not automatically retry an interrupted operation. A previously approved but undispatched write is returned to fresh approval review after reload.

The UI disables agent actions until checkpoint storage is ready. In restricted/file-manager/opaque preview contexts it explains that the secure HTTPS app is required. The local Agent Workspace has no network, shell, arbitrary filesystem, phone control, background executor or external-service access.

The 0.27.0 automated integration test runs a registered read-only search, saves and reloads the checkpoint, then separately proves that a create-only Markdown write does not touch the Vault before exact user approval. The Vault suite separately exercises committed-file readback SHA-256 verification using its test OPFS adapter.

## Automated verification

- `npm test`: **331 passed, 0 failed**. This builds the dashboard Worker, self-contained `index.html`, PWA site, and runs the JavaScript application/Worker/UI/source-build/Vault/Agent test suites.
- `npm run test:native-model`: **79 passed, 0 failed**.
- `npm run test:native-v019`: **46 passed, 0 failed**.
- **456 distinct automated tests passed**. The 75 Project Vault tests and Agent-focused tests are already included in the 331 JavaScript total; do not add them again.
- `python -m compileall -q native_model`: passed.
- `node --check worker/index.js` and `node --check worker/dashboard-worker.js`: passed.

The local Agent integration tests use a controlled mock Project Vault API and in-memory checkpoint backend. The underlying Project Vault operations are separately tested against a fake OPFS adapter; this does not equal a physical Android storage run.

## Browser / UI test boundary

Chromium smoke at 360×800, 390×844, 412×915, 768×1024 and 1440×900 showed no horizontal overflow, page errors or console errors. Studio navigation and Agent Workspace controls are present. The test uses `page.set_content` and a localStorage shim; this opaque preview context denies IndexedDB, so the app correctly disables Agent actions and displays the HTTPS requirement. It does not certify real-origin IndexedDB/OPFS persistence.

## Limitations / not verified

- The 500 MB value is a software ceiling, not a guarantee of handset quota, write speed or thermal behavior. Automated 480 MB tests use synthetic/fake storage. The physical HONOR Android test remains required.
- The Project Vault's local index is lexical BM25-style retrieval, not semantic/vector search. PDFs, DOCX, images, audio/video and binaries are stored/downloadable but not parsed by this index.
- Secret detection is heuristic, not a guarantee. Imported project files are untrusted and are never executed.
- Browser-local Agent Workspace tools are a deliberately narrow set. The hosted model does not dynamically select and execute arbitrary tools. There is no production durable server queue or background task service.
- Live Cloudflare deployment, real Gemma inference and account-specific usage/latency were not tested.
- Native NEXUS remains experimental, not a capable assistant, and not integrated into Ask as a useful conversational model.
- No signed Android APK, audio/video intelligence or independent frontier-model comparison is delivered.

## Clean-source and package acceptance

For this release, the exact `SOURCE_AND_TESTS.zip` was extracted into a new clean directory. From that extracted copy:

- `npm test` rebuilt the dashboard Worker, single-file application and PWA and passed **331/331 JavaScript tests**.
- The historical native-model suite passed **79/79** and the v0.19 suite passed **46/46** when run separately with CPU thread caps.
- Python compileall and both Worker syntax checks passed.
- Rebuilt `index.html` and `worker/dashboard-worker.js` matched the release build byte-for-byte.
- The PWA file tree matched `APP_UPLOAD.zip`; outer and nested archives passed integrity checks; all standard SHA-256 entries verified.

This confirms source/build/package reproducibility. It does not replace physical Android storage acceptance, live Cloudflare inference, production autonomous-agent acceptance or native-model capability testing; those remain outstanding.
