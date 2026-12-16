# NEXUS Core 0.33.2 — Phase 10 Skydive integration record

**Disposition:** local integration verified; not a new Core public release.  
**Source base:** exact `NEXUS_Core_0.33.2_Phase6.2_Qualification_Candidate.zip`.  
**Original ZIP size:** 3,493,622 bytes.  
**Original ZIP SHA-256:** `65d50f981c4f56ce7a888178efbd48362827a5e8a6e6a1f6b3838394a4fa026d`.

## Scope

This working tree adds an authenticated computer-use task boundary to the existing NEXUS Core control plane and connects the separate NEXUS Skydive gateway to that boundary. Core remains the policy and authorization authority. Skydive is a driver/gateway client; it is not a second policy engine.

## Core changes

- `src/gateway/controlled-tool-gateway.mjs` registers the computer-use session and action tools using strict schemas.
- `integrations/agent-workflow-0.16.1/worker/index.js` exposes authenticated, bounded task bootstrap and cancellation routes.
- `integrations/agent-workflow-0.16.1/worker/nexus-control-plane.js` binds computer-use calls to Core's existing proposal, policy, single-use HMAC approval, start, commit, idempotency, chained event audit and durable checkpoint pathways.
- Core verifies the signed task/scope digest and checks session-open proof, current observation sequence, target membership, platform/origin/app allowlists and action budget at proposal, approval, dispatch start and commit.
- Fresh observation changes invalidate previously approved actions before dispatch. Duplicate idempotency keys return the durable prior result rather than dispatching a second action. Uncertain actions remain quarantined and are never auto-replayed.
- `tests/computer-use-api.test.mjs` covers authenticated bootstrap/cancellation, scope tampering, origin/surface restrictions, action budgets, freshness and target binding.

## Skydive changes

`../skydive/src/integration/` contains the HTTPS Core API client and Core–Skydive bridge. The bridge submits observations, proposals, approvals, action lifecycle and commits to Core. Skydive retains local user consent, driver dispatch and driver-specific verification, while Core owns final policy/approval and durable task state. An interrupted action does not cause an automatic repeat after recovery.

## Verification

### Pristine Core 0.33.2 baseline (before integration edits)

| Suite | Result |
|---|---:|
| Core root Worker suite | 359/359 |
| Agent Workflow 0.16.1 | 158/158 |
| Native model | 79/79 |
| Native model v0.19 | 46/46 |
| **Total** | **642/642** |

### Integrated Core tree

| Suite | Result |
|---|---:|
| Core root Worker suite | 360/360 |
| Agent Workflow 0.16.1 (serial runner) | 160/160 |
| Native model | 79/79 |
| Native model v0.19 | 46/46 |
| **Total** | **645/645** |

The native suites were unchanged and rerun separately. The Agent Workflow package scripts now run Node tests serially to avoid resource contention/timeouts. One concurrent npm test attempt timed out after test 122 without reporting an assertion failure; the exact test selection reran serially and passed 160/160.

The companion Skydive integration suite passes 5/5: four Core API/security cases plus one live Xvfb/Openbox/Tk desktop action through Core approval/start/commit, idempotency replay, interruption recovery and cancellation handling.

## Important limits

- This is a local integrated working tree, not a new Core release or a remote production deployment.
- Core's original source ZIP was recovered exactly, but its pre-existing commit history was not included in that archive. The new local Git history is explicitly a reconstructed source snapshot history, not a claim to restore original Git commits.
- The canonical private GitHub repository has not been established because the connected GitHub actions do not expose repository creation. The public archive-holder repository was not used to publish this source. The unrelated `karen-source` repository was not touched.
- Remote Cloudflare deployment, multi-device production transport, Android acceptance, multimodal model integration and independent penetration testing remain open.