# NEXUS — Development roadmap after Core 0.21.0

This roadmap records open work. It is not a claim that future features already exist.

## Completed in Core 0.21.0

- Preserved Core 0.20's approved Obsidian Glass visual identity and core application functions.
- Added a versioned IndexedDB database with a same-origin mirror of the existing synchronous workspace stores.
- Added automatic restoration of missing localStorage keys from the IndexedDB mirror and safe one-way migration from existing localStorage content.
- Added one complete portable backup covering app state, task checkpoints and simulation state.
- Added import preview, key allowlisting, size bounds, schema checks, SHA-256 record verification when Web Crypto is available, explicit restore confirmation and best-effort rollback.
- Excluded Worker URL and credentials from backup payloads.
- Added unit tests for backup validation, tampering, fallback and restore error handling.

## Still open: real-device gate

### 0.21.1 — HONOR Android accessibility and reliability test

This was not completed by software/browser tests. It still requires the user's physical HONOR ALI-AN00 running Android 15. Verify Chrome and installed PWA behavior, file downloads, backup/restore, storage persistence, text scaling, keyboard visibility, tap targets, reduced motion, safe-area spacing, battery/thermal behavior and offline launch. Collect screenshots for any device-specific defects.

## Next milestones

### 0.21.1 — Storage hardening from device evidence

- Verify IndexedDB and localStorage migration on the actual device and HTTPS origin.
- Add real quota-exceeded and browser-cleanup recovery tests.
- Add export/restore tests across a PWA service-worker update and browser restart.
- Consider a separate user-visible storage manager and selective export after usability review.

### 0.22 — Live NEXUS connection and deployment

- Guided Worker setup and connection diagnostics.
- Keep provider credentials server-side and test authentication, rate limits, timeouts, malformed responses and provider outages.
- Deploy only after user-authorized account setup and rollback plan.

### 0.23 — Persistent agent execution

- Durable task queue and recovery integration.
- Registered tools only, typed arguments, scoped permission, approval for side effects, cancellation, idempotency and audit logs.
- No background execution claim until a deployed runtime is tested.

### 0.24 — Rights-reviewed multilingual data

- User-supplied or user-selected English/Burmese corpus.
- Full source provenance and rights review; quarantine uncertain rights, privacy flags and unresolved duplicate candidates.
- Document-group disjoint splits and frozen held-out test data.

### 0.25 — Native-model capability training

- Resource preflight on hosted compute; measured token throughput, memory and cost.
- Reproducible training with loss curves and checkpoint lineage.
- Instruction tuning only after base model and dataset gates pass.
- Separate Burmese and English evaluations with human-reviewed examples and failure reporting.

### 0.26 — Native inference integrated into Ask

- Authenticated, bounded inference service and explicit model selector.
- Native/external result identity must be explicit.
- Live conversation tests, safety tests, load tests and rollback.

### 0.27 — Multimodal and advanced skills

- Separate vision, audio, speech and video engineering tracks.
- File preview, size limits, provenance, privacy and consent.
- Browser/files/coding/research skills enabled one at a time with permission, evidence and user-visible logs.

### 0.28 — Public release readiness

- Independent reliability/security/accessibility review.
- Full restore, migration and recovery test.
- Reproducible capability evaluation and published limitations.
- Physical-device QA, production deployment verification and release decision.

## Definition of done

Each milestone is complete only when the implementation is wired into the real app; success and failure paths are tested; phone and desktop UX is checked; device QA is recorded separately; docs are accurate; packages and checksums are verified; and claims match observed capability evidence. Passing software tests is not evidence of frontier-level intelligence.
