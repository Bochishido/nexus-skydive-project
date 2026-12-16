# NEXUS Core 0.21.0 — Start here

## Open it on Android

1. Download and extract `NEXUS_Core_0.21.0_Android_Preview.zip` with ZArchiver.
2. Keep `index.html`, `assets/` and `icons/` together in the extracted folder.
3. Open `index.html` in Chrome. This local-file preview is useful for a first look, but `file://` storage and PWA installation behavior varies by browser.
4. For reliable origin-scoped storage and home-screen installation, upload the contents of `pwa-site/` to an HTTPS static host, then open that HTTPS address in Chrome and use **Install app** / **Add to Home screen**.

This is a Progressive Web App package, not a signed Android APK. No physical HONOR ALI-AN00 test was performed during this build.

## Protect your work

Open **Memory → Workspace backup & recovery**.

- **Download full workspace backup** creates one JSON file with saved application projects/drafts/research logs and reviewed memories, Task Lab checkpoints, and Simulation Lab state.
- **Choose a backup to restore** first validates the file and shows which sections it contains. Review the preview before choosing **Restore selected backup**.
- Restore replaces the matching local NEXUS stores. Export your current workspace first if you may need it.
- Invalid files are rejected before any local data is changed.
- The backup excludes the Worker URL and access token, cloud secrets, training corpora and model checkpoints.

The app keeps local browser data in localStorage for synchronous compatibility and mirrors supported records into IndexedDB where available. This is not cloud sync or encryption. The operating system or browser can still clear site data; keep a downloaded backup in a separate location.

## What is included

The Studio tab contains AI model research, Simulation Lab, evaluation and technical controls.


- Home, Ask, Research, Memory and Studio.
- Source-reviewed memory, Task Lab checkpoints, Simulation Lab and the experimental native-model workbench.
- Portable whole-workspace backup/restore.

The native model is not yet a capable assistant; it remains an experimental base next-token predictor.

## What is not included

- No live AI provider is connected by default.
- No Worker is deployed for you.
- No real external tools, phone-control or background agent execution is enabled.
- The native model is not a capable conversational assistant and is not integrated into Ask.
- Audio, video and production multimodal inference are not implemented.

## First-use recommendation

Before putting important work into NEXUS, create a test backup, confirm it downloads, then import it into an empty test browser profile or folder/origin. Verify the preview and restore behavior before relying on backups for valuable data. Do not use the app to store passwords, API keys or sensitive personal records.
