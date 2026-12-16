# NEXUS Core 0.27.0 — Agent Workspace guide

## What it does

Agent Workspace runs a small, fixed set of real operations on the local Project Vault. It does not pretend that the native model is a frontier assistant or that a cloud agent runs in the background.

## Four registered tools

| Tool | Behavior | Permission | Approval |
|---|---|---|---|
| `project-list` | List up to 40 imported projects | `project:read` | No additional step approval |
| `project-search` | Search an already-built local text/code index; return up to five verified short excerpts | `project:read` | No additional step approval |
| `project-read` | Read a supported UTF-8 text/code file up to 12 KB after source SHA-256 verification | `project:read` | No additional step approval |
| `project-save-draft` | Create a new Markdown draft under `NEXUS_Artifacts/`, at most 256 KiB | `project:write` | Exact human approval required |

The write tool cannot overwrite or delete source files. It acquires the Vault write lock, commits the new file, reads the committed bytes back, verifies SHA-256 and then updates Vault metadata/index state. A failed verification removes the staged output and reports failure.

## How to use it

1. Open the deployed NEXUS HTTPS address in Chrome.
2. Open Studio → Project files and import a project.
3. Build the optional local text/code index.
4. Open Studio → Agent workspace and refresh the project list.
5. Search. Select **Read verified file** to inspect the full supported text file (up to 12 KB).
6. Only insert an excerpt into Ask after reviewing it. Ask will not send until you press Send.
7. To create a draft, choose a project, write the new draft under `NEXUS_Artifacts/`, select **Prepare approved write**, inspect the exact path/content, tick the approval checkbox and press **Approve & create file**.
8. Check Execution history. Export checkpoint files when you need a portable record.

## Checkpoint and recovery behavior

- Up to 30 local Agent Runs are retained in IndexedDB.
- Plans, step state, approval metadata, results and review status are validated before checkpoint storage/load.
- In-flight steps are marked interrupted after recovery. They are never automatically retried.
- A write approved but not yet dispatched is returned to a fresh approval prompt after reload.
- Deleting an execution record does not remove a draft already written to Project Vault.
- Checkpoint export is portable evidence, not a cryptographic signature or an encrypted cloud backup.

## Restrictions

No shell, imported-code execution, arbitrary filesystem, phone control, background task execution, model-directed unrestricted tool invocation, external-service access, source-file overwrite or deletion. The application treats project data as untrusted. The native NEXUS model is not yet connected as a capable conversational planner.

Agent history requires browser IndexedDB and therefore the deployed HTTPS origin. A file-manager preview or opaque `page.set_content` test context may deny IndexedDB; in that case the UI disables agent actions and explains the HTTPS requirement. This is expected fail-closed behavior, not a test of real phone storage.
