# Final clean-worktree test matrix

All tests below ran against the final local worktree after Core–Skydive integration.

| Suite | Result | Execution mode |
|---|---:|---|
| Core root Worker | 360/360 | `npm run check` |
| Agent Workflow | 160/160 | `npm run check`; 11 isolated serial Node test files |
| Native model | 79/79 | Python unittest suite |
| Native model v0.19 | 46/46 | Python unittest suite |
| Skydive normal | 118/118 | `npm run check` |
| Skydive strict | 118/118 | `npm run check:strict` |
| Skydive durable | 32/32 | `npm run check:durable` |
| Skydive X11 desktop | 4/4 | `npm run check:desktop` |
| Skydive X11 durable | 1/1 | `npm run check:desktop:durable` |
| Core API + live X11 integration | 5/5 | `npm run check:integration`; each test file runs in its own serial Node process |
| Skydive package | 50 files | `npm run pack:check` |

An Agent Workflow multi-file Node runner invocation stalled after reporting 74 tests; no assertion failed. Each of the 11 test files was rerun separately, then the package runner was improved to spawn each file in a fresh serial Node process. The package `npm run check` subsequently passed 160/160.

The previous clean-export combined Skydive integration command stalled at the live X11 lifecycle case. The package now isolates the API and live X11 integration files in fresh serial processes; `npm run check:integration` passes 5/5. No remote or physical device acceptance is implied.

A separate rerun of the Core root suite from the cleanly re-extracted ZIP stalled after test 186 with no reported assertion failure. The Core root suite passed 360/360 from the final integration worktree; the clean-extraction rerun is explicitly inconclusive, not a claimed pass. The same source archive ZIP and inner Core archive integrity checks both passed.

The Skydive package now includes `scripts/run-test-files.mjs`; normal and strict suites pass 115/115, and integration passes 5/5 using isolated Node processes. The refreshed alpha.12 package dry-run reports 50 files / 549.9 kB unpacked. The updated normal and strict suites each pass 118/118, including the three project-layout and archive-integrity assertions.