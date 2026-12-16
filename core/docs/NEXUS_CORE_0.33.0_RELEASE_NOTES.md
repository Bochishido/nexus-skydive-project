# NEXUS Core 0.33.0 — Phase 6 release notes

## Scope

Phase 6 is a production-acceptance and operational-readiness pass over the frozen Phase 1–5 architecture. It does not introduce a new agent capability, executor, Durable Object, database, migration, storage binding or background recovery authority.

## Fixes

- API CORS preflight now permits the implemented `PUT` and `DELETE` memory routes while retaining exact-origin rejection for untrusted and `null` origins.
- Durable Object request handling now counts actual streamed bytes before buffering. Over-limit streams are cancelled and rejected with HTTP 413; the code no longer calls `request.text()` before checking the Durable Object path limit.
- Artifact-version requests can use the same 132 KiB limit already accepted by the Agent API.
- Plan and research request-limit error messages now match their actual byte limits (12,000 and 24,000 bytes respectively).
- API health metadata identifies `NEXUS Core 0.33.0`.

## Added

- Eight focused Phase 6 regression/acceptance tests.
- Standalone read-only-by-default live smoke script.
- Environment inventory, deployment instructions, rollback/incident procedures, and release metadata.

## Preservation

- Root package release: `0.33.0`.
- Agent Workflow integration package: `0.16.1` (unchanged independent version).
- Existing owner Worker, API Worker name, `NexusControlPlane` class and `nexus-control-plane-v1` migration retained.
- No change to Phase 1–5 permission boundaries, human approval model, HMAC format/keying, task state schema, or recovery authority.
- Durable schema marker remains `0.32.0`, since no persistent schema migration was made.

## Verification status

Local regression and build checks passed. Production deployment, staging deployment, live Cloudflare bindings, real secret configuration, production rollback, live provider calls and live Durable Object recovery were not performed. Release status is **NOT VERIFIED** for production.
