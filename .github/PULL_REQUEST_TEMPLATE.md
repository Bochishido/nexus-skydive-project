## Problem and expected behavior

<!-- What is broken or missing? Link the issue, report, or user request. -->

## Scope

### Included
-

### Explicitly not included
-

## Acceptance criteria

- [ ] Criteria are observable and testable.
- [ ] Existing architecture and compatibility constraints were inspected.
- [ ] A regression test reproduces the old failure and passes with this change.

## Implementation notes

<!-- Key files, design decisions, data/privacy boundaries, migration or rollback notes. -->

## Verification evidence

| Gate | Status (PASS / FAIL / BLOCKED / NOT RUN) | Exact evidence |
|---|---|---|
| Static checks / lint | NOT RUN | command + output |
| Unit / regression tests | NOT RUN | command, counts, exact source SHA |
| Integration tests | NOT RUN | workflow run URL |
| Build / package integrity | NOT RUN | artifact name, SHA-256, signer/identity |
| Emulator / simulator | NOT RUN | OS/API, test count, screenshots/log artifact |
| Physical device | NOT RUN | exact device/OS and direct evidence |

- Source branch:
- Source commit SHA:
- Base branch and SHA:
- CI run(s):
- Artifact(s) and checksums:


- [ ] Live multimodal changes include capture permission/foreground-session boundaries, bounded audio/video queues, timestamp alignment, interruption/cancellation, raw-media privacy and exact-model capability proof.

## Security and privacy

- [ ] No credentials or secrets were added to source, tests, reports, logs, artifacts, or APKs.
- [ ] No unreviewed permission, network, data-retention, or tool-authority expansion.
- [ ] Diagnostics are bounded, sanitized, and reviewed before upload.
- [ ] Third-party Actions are pinned to full commit SHAs and permissions are least-privilege.

## Completion boundary

- [ ] No merge, release, deletion, destructive migration, or account-setting change is included.
- [ ] Documentation and milestone/evidence ledger match the exact tested commit.
- [ ] Unverified work is explicitly marked BLOCKED or NOT RUN.
