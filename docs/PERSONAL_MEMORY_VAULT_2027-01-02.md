# Android Personal Memory Vault — 2027-01-02

## Decision

Add a bounded, app-private personal-memory vault to NEXUS Skydive. The design borrows architectural ideas from Jandal AI's provenance-aware memory lifecycle, but no Jandal source code or dependency module is copied. The implementation remains native to the current NEXUS Android stack.

## Admission and provenance

- A memory is created only when the user types it and presses Save.
- Origin is fixed as `USER_ENTERED`; model output, chat history, screen observations, microphone capture, transcripts, clipboard, notifications and Core responses have no write path.
- Categories are FACT, PREFERENCE, GOAL and PROJECT.
- Content is trimmed and bounded to 2,000 UTF-16 code units; malformed surrogate sequences, blank content and duplicate text are rejected.
- The store is capped at 300 records.
- Creation, update and last-confirmed timestamps are retained. Editing is an explicit user confirmation.
- Confidence is fixed at 1,000 permille because the entry is user-authored; this is not a truth guarantee and notes can become stale.

## Storage and recovery

- Data is written under app-private `filesDir/memory/personal-memory.v1`.
- Writes use a temporary file, fsync and atomic replacement where supported.
- A SHA-256 envelope detects accidental corruption. It is not encryption and is not an authentication boundary.
- Corrupt, oversized or unsupported files fail closed; existing bytes are preserved and never overwritten with an empty default.
- The application has `allowBackup=false`; the vault is not exported or uploaded.
- No Room, Hilt, KSP, new runtime permission or external provider dependency is introduced.
- Search is deterministic local keyword matching; no embeddings or network requests are made.

## Chat context

- Adding memory context to local model chat is off by default and requires the user to turn on the explicit Settings switch.
- When enabled, up to five relevant records and at most 3,000 characters are added to the on-device LiteRT chat prompt.
- The added block labels records as user-saved data, potentially outdated, not instructions and not authorization.
- This switch does not route memories to NEXUS Core or any cloud provider.
- A corrupt memory file causes context to be skipped; the local chat can continue without saved context.

## Forget and undo

- Forget removes the selected note from the active persisted vault.
- One in-memory undo ticket is held by the active store instance for less than ten minutes. It is never serialized and cannot restore after process restart or Activity/store recreation.
- Undo is one-shot and fails closed on expiry, capacity or duplicate conflict.

## Privacy limitation

The current file is app-private but **not encrypted at rest**. Do not store passwords, tokens, recovery codes or other secrets. Keystore-backed encryption would require a separate reviewed migration and tests; it is not claimed in this implementation.

## Verification

Required before any install: Gradle JVM tests, lint, ARM64 build, Android 15 emulator UI tests, Node/Core CI, security analysis and repository guardrails against the exact source commit. Physical HONOR ALI-AN00 / Android 15 / MagicOS 9 behavior is a separate not-run gate until the owner installs a reviewed candidate.
