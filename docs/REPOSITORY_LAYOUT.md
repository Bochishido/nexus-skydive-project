# Repository Layout and Maintenance

## Project naming

The product/repository identity is **NEXUS Skydive Project**. The Skydive distributable package is named `nexus-skydive-project`; the Core package retains its upstream `nexus-core-prototype` identity and version `0.33.2` to keep provenance clear.

## Monorepo boundaries

- `core/` is the upstream Core source snapshot plus explicitly documented Phase 10 Core integration changes.
- `skydive/` is the Skydive gateway, local drivers, durable RPC, and Core client/bridge.
- `qa/` holds evidence and reports; logs are never silently overwritten by later runs.
- `provenance/upstream/` holds the original source archives and exact digest sidecars.
- `release/<version>/` holds immutable release artifacts, manifests and checksums.

## Change discipline

1. Preserve the upstream Core source version and record all changes in the Core integration report.
2. Keep Core authorization authoritative; do not introduce a second policy or approval authority in Skydive.
3. Run the relevant package tests and retain raw logs in `qa/evidence/`.
4. A timeout or interrupted process is `inconclusive`, not a passing test.
5. Update the weighted completion register only when each existing acceptance gate passes.
6. Do not commit credentials, user data, local databases, or production identity material.

## Local verification

Use the root `package.json` scripts for predictable package execution. Optional PyTorch model tests are separate because they need platform-specific wheels and may download substantial dependencies.