# NEXUS Core 0.27.0 — Start Here

**One download. One extracted folder. One app upload.** Normal installation needs only this guide and `APP_UPLOAD.zip`.

## 1. Install or update on Android

1. Download `NEXUS_Core_0.27.0_One_Pack.zip` and extract it once with ZArchiver.
2. Open the extracted `NEXUS_Core_0.27.0_One_Pack` folder.
3. Open Cloudflare Dashboard → Workers & Pages → Pages.
4. **Updating:** open your existing NEXUS Pages project and deploy `APP_UPLOAD.zip` to that same project. Keep the exact same `pages.dev` or custom-domain hostname. Do not create another project for an update.
5. **First installation:** choose Create application → Get started → Drag and drop files, then upload `APP_UPLOAD.zip`.
6. Open the HTTPS address in Chrome. Use ⋮ → Install app / Add to Home screen when offered.

NEXUS is a PWA, not a signed APK. HTTPS is required for service workers, OPFS and reliable IndexedDB. Project Vault and Agent Workspace data are tied to the exact browser origin. Changing the hostname makes old local data unavailable at the new address. Export important projects and workspace backups before changing domains.

## 2. Import large files, ZIPs or folders

1. Open Studio → Project files.
2. Choose **Add files**, **Add ZIP**, or **Select folder**. On Android, create a ZIP with ZArchiver if direct folder selection is unavailable.
3. For ZIPs, choose **Extract ZIP contents** to preserve the archive folder structure, or turn it off to store the ZIP intact.
4. Review file count, selected size, expanded/stored size and any duplicate/resume match.
5. Start the import. NEXUS streams files to local OPFS, verifies content and reports progress.
6. Pause safely if needed. To resume later, reselect the same files/ZIP/folder. NEXUS verifies existing content rather than trusting filenames alone.

Limits: 500,000,000 bytes (500 MB decimal) per selected import, 500,000,000 bytes combined expanded/stored payload, and up to 10,000 entries. Actual browser quota may be lower. ZIP64, encrypted and multi-disk archives are unsupported. Keep independent backups; browser site data is not an encrypted vault.

## 3. Build and search the local project index

1. Open a fully imported project in Studio → Project files.
2. Select **Build / refresh local index** and wait for READY.
3. Search with a phrase or multiple terms. Results are ranked by lexical relevance, exact phrase and file path/name relevance.
4. Use **Use this excerpt in Ask** or **Attach to Task Lab**. Before either handoff, NEXUS rechecks the index generation, excerpt and actual stored-file SHA-256.
5. Review the source path, line range, digest and untrusted-content warning. Ask does not send until you explicitly press Send.

Index bounds: 2,000 files, 1 MiB per file and 32 MiB of total indexed text. Supported files are text/code types listed in the UI. PDFs, DOCX, images, binaries, invalid UTF-8 and likely credential/secret files are skipped. Secret detection is heuristic. Search is Unicode-aware BM25-style lexical retrieval, not semantic/vector search.

## 4. Use the local Agent Workspace

Open Studio → **Agent workspace**. The toolset is deliberately small and runs entirely in your browser:

- **List projects:** refreshes the local Project Vault project list.
- **Search project:** runs a registered, bounded local search and stores the result in an execution checkpoint.
- **Read verified file:** reads a supported text/code file up to 12 KB after checking the source SHA-256. Review it before inserting an excerpt into Ask.
- **Create review draft:** prepares a new Markdown draft under `NEXUS_Artifacts/`. Inspect the exact path and content, tick the approval box and tap **Approve & create file**. It is create-only; it will not overwrite or delete existing source files.

Agent history is saved in this browser's IndexedDB and is limited to 30 runs. Checkpoints are local and not encrypted or synced. Interrupted steps are marked for review and not automatically retried. If actions are disabled, open the deployed HTTPS NEXUS URL in Chrome; a file-manager preview or opaque page preview cannot provide durable IndexedDB checkpoints.

This is a bounded local tool workspace, not a production autonomous agent. It does not run shell commands, execute project code, control the phone, call arbitrary external services or work in the background.

## 5. Link project evidence to Task Lab and Ask

1. Search the indexed project and select **Attach to Task Lab**, or link a project inside Task Lab.
2. Attach up to five selected excerpts (8,000 characters total). The saved task retains paths, selected snapshots and digest metadata.
3. Create the task and review its brief/checklist. Project material remains untrusted source content.
4. **Improve with Ask NEXUS** is a deliberate handoff. It shortens selected excerpts to fit Ask's 2,000-character context limit, identifies omitted material and leaves full snapshots in the saved task. Review and send yourself.

## 6. Test this phone's actual storage

Open Studio → Project files → **Test this device's real storage capacity**.

1. Run 32 MB first.
2. If it passes, run 128 MB.
3. Run 480 MB only when Chrome shows sufficient free origin quota; allow roughly 512 MB headroom.
4. PASS requires temporary write, full readback digest verification and successful deletion.

Automated 480 MB tests use synthetic test storage. The diagnostic above is the physical browser-origin check on your phone.

## 7. Optional hosted AI

NEXUS works locally without a Worker. To enable hosted Gemma inference, deploy `SERVER/nexus-worker.js` as a Cloudflare Worker, configure the `AI` binding, a secret named `NEXUS_ACCESS_TOKEN`, and an exact `NEXUS_ALLOWED_ORIGINS` value. Then open Ask → Connect NEXUS AI, enter the Worker URL and token, verify the connection and run the explicit live model test. Keep the token private. Live provider behavior still needs testing against your account.

## 8. Files in this One Pack

- `APP_UPLOAD.zip` — application deployment.
- `START_HERE.md` — this installation guide.
- `SERVER/nexus-worker.js` — optional hosted AI backend.
- `DEVELOPMENT/` — source archive, QA report, milestone status, roadmap, changelog, provenance, test results, screenshots and clean-build instructions.
- `CHECKSUMS.txt` — component SHA-256 checksums.

The native model remains experimental. The independent AI goal is not complete; this release improves local Project Vault operations and a bounded Agent Workspace, not the intelligence level of NEXUS's native model.
