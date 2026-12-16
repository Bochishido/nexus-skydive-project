# NEXUS Core 0.27.0 — Start Here

**One download. One extracted folder. One app upload.** For normal installation, you only need this guide and `APP_UPLOAD.zip`.

## 1. Install or update on Android

1. Download `NEXUS_Core_0.27.0_One_Pack.zip` and extract it once with ZArchiver.
2. Open the extracted `NEXUS_Core_0.27.0_One_Pack` folder.
3. Open Cloudflare Dashboard → Workers & Pages → Pages.
4. **Updating:** open your existing NEXUS Pages project and deploy `APP_UPLOAD.zip` to that same project. Keep the exact same `pages.dev` or custom-domain hostname. Do not create another project for an update.
5. **First installation:** choose Create application → Get started → Drag and drop files, then upload `APP_UPLOAD.zip`.
6. Open the HTTPS address in Chrome. Use ⋮ → Install app / Add to Home screen when offered.

NEXUS is a PWA, not a signed APK. HTTPS is required for service workers and OPFS. Project Vault files are origin-bound; changing the hostname makes the old local vault inaccessible at the new address. Export important projects and workspace backups before changing domains.

## 2. Import large files, ZIPs or folders

1. Open Studio → Project files.
2. Choose **Add files**, **Add ZIP**, or **Select folder**. On Android, ZIP via ZArchiver is the most reliable folder workflow.
3. For ZIPs, choose **Extract ZIP contents** to preserve the archive folder structure, or turn it off to store the ZIP intact.
4. Review file count, selected size, expanded/stored size and any duplicate/resume match.
5. Start the import. NEXUS streams files to local OPFS, verifies content and reports progress.
6. Pause safely if needed. To resume later, reselect the same files/ZIP/folder. NEXUS verifies existing contents rather than trusting filenames alone.

Limits: 500,000,000 bytes (500 MB decimal) per selected import, 500,000,000 bytes combined expanded/stored payload, and up to 10,000 entries. Actual browser storage quota may be lower. ZIP64, encrypted and multi-disk archives are unsupported. Keep independent backups; browser site data is not an encrypted vault.

## 3. Build and search the local project index

1. Open a fully imported project.
2. Select **Build / refresh local index** and wait for READY.
3. Search using a phrase or multiple terms. Results are ranked by lexical relevance, exact phrase match and file path/name relevance.
4. Each result shows its file path, line range, match type and excerpt.
5. Use **Use this excerpt in Ask** or **Attach to Task Lab**. Before either handoff, NEXUS checks the project index generation, excerpt snapshot and actual stored file SHA-256 again.
6. Review the source path, lines, digest and untrusted-content warning. Ask does not send until you explicitly press Send.

Index bounds: 2,000 files, 1 MiB per file and 32 MiB total indexed text. Supported formats are text/code types listed in the UI. PDFs, DOCX, images, binaries, invalid UTF-8 and likely credential/secret files are skipped. The secret scanner is heuristic. Search is Unicode-aware lexical retrieval with BM25-style ranking, not semantic/vector search; it will not understand synonyms unless they share words.

## 4. Link project evidence to Task Lab

1. Search the indexed project and choose **Attach to Task Lab**, or link an imported project in Task Lab.
2. Attach up to five selected excerpts (8,000 characters total). The saved task retains the relative path, selected excerpt and SHA-256 metadata.
3. Create the task and review its brief/checklist. Selected project material is treated as untrusted source content.
4. **Improve with Ask NEXUS** is a separate, deliberate handoff. It shortens selected excerpts to fit Ask's 2,000-character context limit, identifies omitted material and leaves the complete snapshots in the saved task. Review and send yourself.

This does not execute project code, run shell commands, modify source files or operate the phone.

## 5. Test this phone's actual storage

Open Studio → Project files → **Test this device's real storage capacity**.

1. Run 32 MB first.
2. If it passes, run 128 MB.
3. Run 480 MB only when Chrome shows sufficient free origin quota; allow roughly 512 MB headroom.
4. A valid PASS requires temporary write, full readback digest verification and successful deletion.

Automated 480 MB tests are synthetic storage-adapter tests. The diagnostic above is the physical browser-origin check on your phone.

## 6. Optional hosted AI

NEXUS works locally without a Worker. To enable hosted Gemma inference, deploy `SERVER/nexus-worker.js` as a Cloudflare Worker, configure the `AI` binding, a secret named `NEXUS_ACCESS_TOKEN`, and an exact `NEXUS_ALLOWED_ORIGINS` value. Then open Ask → Connect NEXUS AI, enter the Worker URL and token, verify the connection and run the explicit live model test. Keep the token private. Live provider behavior still needs testing against your account.

## 7. Files in this One Pack

- `APP_UPLOAD.zip` — application deployment.
- `SERVER/nexus-worker.js` — optional hosted AI backend.
- `SOURCE_AND_TESTS.zip` — self-contained editable source, assets, tests and native-model research files.
- `START_HERE.md` — this guide.
- `QA_REPORT.md`, `MILESTONE_STATUS.md`, `ROADMAP.md`, `RECOVERY_PROVENANCE.md` — engineering status and evidence.
- `CHECKSUMS.txt` — component checksums.

The native NEXUS model remains experimental. The independent AI goal is not complete; this release improves the project-file retrieval workflow, not the intelligence level of the native model.
