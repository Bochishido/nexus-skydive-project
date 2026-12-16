# Task Lab — Quick User Guide

## What it is

Task Lab turns one objective into a structured brief, a practical checklist, a basic quality report and a downloadable JSON task package. It is the first controlled execution layer in NEXUS, but it currently runs only four fixed local preparation operations.

## What it is not

Task Lab is not a general-purpose autonomous agent. It does not contact websites or APIs, invoke an AI model, edit project files, run terminal commands, operate Android, or make purchases. It prepares and verifies the structure of a work package; it does not perform the real-world objective.

## Create a task

1. Open Home → **Run a task**.
2. Enter one clear objective. Prefer a single outcome.
3. Choose the closest task profile.
4. Enter a practical finish line for the task package.
5. Create the task and read its four steps.

Good objective: “Create a simple Android app prototype for recording daily plant-watering observations.”

Less useful objective: “Make everything better.”

Good finish line: “A brief, five-step checklist with acceptance checks and a downloadable JSON file.”

## Approve each step

Only the next step whose dependencies are satisfied can be approved. Every operation runs in the browser and saves a checkpoint. If a step fails or the app closes mid-step, the state is marked Failed or Interrupted. NEXUS does not retry automatically. Inspect the step and approve a retry manually.

## Understand verification

The verification button checks that all four approved operations completed and that the brief, checklist, quality result and export manifest exist. It does not check whether the real-world goal is complete. The human-review checkbox confirms only that you reviewed the generated package.

## Save and move a task elsewhere

- **Download progress** exports a versioned JSON package.
- **Improve with Ask NEXUS** copies the brief/checklist into Ask as an editable draft. It does not submit the Ask request.
- **Delete task** removes the selected task and its checkpoints from this browser.

## Data and limitations

- Storage key: `nexus_core_08_task_runs`.
- Maximum retained runs: 12.
- Maximum events per run: 100.
- Checkpoints are browser-local and may be removed by the browser or user.
- Data is not encrypted or cloud-synced.
- Core 0.30.0 writes local run/checkpoint integrity envelopes with Web Crypto SHA-256. Legacy pre-0.30 records may be verified once during migration; new writes do not use FNV. Local SHA-256 is not an authenticity signature. Server-backed checkpoint/history records use HMAC-SHA-256.
- The JSON export includes user-entered objective and notes. Review it before sharing.

For architecture and QA, see `TASK_RUNTIME.md` and `QA_REPORT.md`.
