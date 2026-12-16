# NEXUS Core 0.21 — Workspace data and recovery policy

## Local storage layout

Core 0.21 retains the original synchronous `localStorage` keys so earlier application features continue to work:

- `nexus_core_02_state`: projects/missions, notes, research history, reviewed memories, reusable drafts and settings kept in the app state.
- `nexus_core_08_task_runs`: Task Lab runs and checkpoints.
- `nexus_core_09_simulation`: Simulation Lab world state and benchmark state.

A same-origin IndexedDB database named `nexus-workspace` mirrors only those three keys. When the app starts, if an IndexedDB record exists and its corresponding localStorage value is missing, the value is restored. If both values exist, the present localStorage value wins during migration and is copied into IndexedDB. Subsequent synchronous localStorage writes/removals are mirrored asynchronously. The UI reports IndexedDB failures and retains the localStorage fallback.

## Backup format

Schema: `nexus-workspace-backup-0.21`.

The backup contains only the three allowlisted keys. Each record includes its key, raw JSON string, UTF-8 byte length and SHA-256 hash when Web Crypto is available. Import checks the schema, key allowlist, duplicates, per-record and aggregate size limits, valid JSON, key-specific data shape, byte length and record hashes when supplied. Hash status is marked verified only when every record includes a hash and Web Crypto can verify it; otherwise the preview clearly reports that hashes were not verified.

Current limits:

- Maximum records: 3.
- Maximum record size: 5 MiB.
- Maximum aggregate data size: 12 MiB.
- Import file size checked by the UI: 13 MiB.

## Restore behavior

The app previews the backup before restore. Restore is an explicit, confirmation-gated replacement of the three workspace stores. With IndexedDB available, the mirror update is committed in one IndexedDB transaction before localStorage is updated. If the localStorage update fails, NEXUS attempts to roll both stores back to their prior snapshots and reports failure; it does not report success. localStorage itself has no multi-key transaction, so rollback under a persistent quota or browser failure is best-effort, not a mathematical guarantee. Make an external backup before restore.

## Exclusions

The Worker URL and any access token are excluded. The UI does not save the access token. The backup does not contain cloud deployment secrets, remote Worker state, training corpora, native model checkpoints, local files outside the three browser keys, or browser cookies.

## Privacy and durability limits

IndexedDB and localStorage are local to a browser origin/profile. They are not encrypted by NEXUS, do not sync between devices, and may be removed by the user, browser cleanup, storage pressure, app uninstall or profile reset. HTTPS-hosted PWA use provides a stable origin; `file://` storage is browser-dependent. Store downloaded backups privately and separately.

## Future migrations

Database schema changes require an explicit version bump and upgrade path. Never clear existing records automatically. Add a migration test against a copy of each prior schema, and retain the original backup until restore verification is complete.
