# NEXUS encrypted local Memory Vault — implementation slice

**Date:** 2027-01-02  
**Branch:** `feature/native-memory-vault-2027-01-02`  
**Status:** implementation candidate; exact-head CI and HONOR X50 qualification required.

## Purpose

Add a small native memory layer to Skydive without importing another assistant's application, dependency graph or runtime. The design adapts general ideas observed in Jandal's memory subsystem: separate durable facts from episodic chat, preserve provenance, supersede edited facts, and make forgetting a first-class operation. NEXUS retains its own models, policies and ownership.

## Data and trust model

- A memory is written only from a foreground user action in the Memory Vault. Model output, chat transcripts, tool results and retrieved web pages are never written automatically.
- Each note records its origin, user-selected confidence, verification state, category and timestamps. A source URL is optional and must use HTTPS. A “source reviewed” checkbox records only the user's attestation; it is not represented as independent source verification.
- The first implementation has no vector database, embedding model, background distillation, account sync or network call. Search is bounded local keyword ranking over at most 300 notes.
- Only active, explicitly user-confirmed records are eligible for model context. Context is bounded and labelled untrusted; note content cannot grant tool permission or authorize an Android action.
- Editing creates a new active version and retains the older version as superseded. Forgetting any version deletes its full supersession chain in one SQLite transaction.
- Forget undo is intentionally store-instance-only, single-use and limited to ten minutes. Closing/recreating the Memory Vault screen or process death discards the undo copy; deleted content is not retained in the database as a tombstone.

## Storage protection

SQLite stores a random record ID, a creation timestamp and a versioned AES-GCM envelope. The full note, provenance, confidence, state and source metadata are encrypted with a separate non-exportable Android Keystore AES-256 key for each record. The record UUID is also authenticated as AES-GCM associated data. Forget deletes each record key after the database transaction; store-instance-scoped undo can restore the note by generating a new key and ciphertext. No plaintext search index is stored. Search decrypts only the bounded local record set into memory and does not transmit it.

A missing key with existing ciphertext is a hard error. The app must not silently create a replacement key and overwrite or discard unreadable records. The implementation does not claim that every OEM provides hardware-backed keys; the device self-test and physical HONOR qualification must record the actual outcome.

## Acceptance gates

1. JVM policy tests pass for explicit consent, field bounds, HTTPS source validation, search ranking, archived-record exclusion and model-context bounds.
2. Android 15 instrumentation verifies Keystore encryption, repository recreation, source-provenance removal, edit/supersession, archive, transactional forget, per-record key deletion and store-instance-scoped undo behavior.
3. Exact-head Gradle unit tests, lint, ARM64 APK verification, Android 15 emulator tests, Node CI, CodeQL/security and guardrails pass.
4. HONOR X50 validation remains separate: app-private data survives process/device restart; Keystore key access is stable; create/search/edit/archive/forget/undo behave correctly; RAM, latency, storage and thermal overhead are measured.
5. No memory content, source URL, source title, chat, prompt, transcript, embedding or decrypted payload is added to public diagnostics.

## Deferred

Vector embeddings and semantic retrieval are deliberately deferred until keyword retrieval is measured on the HONOR X50 and a compatible, efficient embedding runtime is independently justified. Parameter learning/fine-tuning is not part of this feature.
