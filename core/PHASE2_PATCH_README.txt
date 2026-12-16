NEXUS Core 0.29.0 — Phase 2 consolidated patch

Apply this archive's PATCH/NEXUS_CORE_0.29.0_PHASE2.patch to the supplied NEXUS Core 0.27.0 source tree.
The patch includes the supplied Phase 1 security patch plus Phase 2 because the uploaded source itself is 0.27.0, not a verified 0.28.0 tree. See PATCH/NEXUS_CORE_0.29.0_PHASE2_VERIFICATION.md for source provenance, exact test counts, known limits and the Project Vault investigation.

Deployment and migration steps: PATCH/integrations/agent-workflow-0.16.1/docs/NEXUS_CORE_0.29.0_PHASE2_DEPLOYMENT.md

Patch was verified using git apply --check against a clean export of the exact 0.27.0 source commit used for this build. The source tree is not remotely deployed.
