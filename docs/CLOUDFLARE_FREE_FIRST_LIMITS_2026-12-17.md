# NEXUS Skydive — Cloudflare Free-tier inference guard

**Decision date:** 2026-12-17  
**Scope:** NEXUS Core Workers AI requests used by the Android client  
**Policy:** zero-spend by default; no paid fallback

## Provider limits verified from official documentation

Cloudflare Workers AI provides **10,000 Neurons per day** on the Free plan. The pricing page states that the allocation resets at **00:00 UTC** and that operations fail after the included Free allocation is exceeded. However, an open Cloudflare Docs issue reports accounts where the 10,000-Neuron allocation continued to reject requests after 00:00 UTC. Treat the provider reset timing as uncertain until verified in the specific account dashboard; do not promise the user that service will resume exactly at midnight. Workers Paid usage above the free allocation is billed at **$0.011 per 1,000 Neurons**. Some catalog models require a paid billing method and must not be selected for NEXUS.

Sources:
- [Workers AI pricing](https://developers.cloudflare.com/workers-ai/platform/pricing/) — last updated Dec 14, 2026.
- [Cloudflare Workers AI model-access changelog, July 28, 2026](https://developers.cloudflare.com/changelog/post/2026-07-28-models-require-workers-paid/) — explicitly lists the NEXUS Core pinned model `@cf/google/gemma-4-26b-a4b-it` among models that remain accessible on Workers Free. The models explicitly moved to requiring Workers Paid are different IDs. Recheck the catalog/changelog before changing the model ID.
- [Gemma 4 26B A4B IT model card](https://developers.cloudflare.com/workers-ai/models/gemma-4-26b-a4b-it/) — current model capability/pricing reference.
- [Cloudflare Docs issue #34137](https://github.com/cloudflare/cloudflare-docs/issues/34137) — open report that the stated 00:00 UTC reset did not restore Free allocation on two accounts.
- [Workers Free limits](https://developers.cloudflare.com/workers/platform/limits/) — 100,000 requests/day and 10 ms CPU time per invocation on Free.
- [Durable Objects pricing](https://developers.cloudflare.com/durable-objects/platform/pricing/) — SQLite-backed Durable Objects are available on Free; 100,000 requests/day, 13,000 GB-s/day, 5 million SQL row reads/day, 100,000 row writes/day, and 5 GB total SQLite storage.
- [Workflows pricing](https://developers.cloudflare.com/workflows/reference/pricing/) — 3,000 Workflow steps/day and 1 GB-month storage on Free; Workflow requests share the Workers request allowance.

The Workers AI model response exposes prompt/completion/total token usage, not the actual Neuron charge. NEXUS therefore **does not claim that a token counter or provider-attempt counter is a Neuron meter**.

The current Cloudflare Workers AI pricing documentation (checked 2026-12-17) lists `@cf/openai/whisper` at **41.14 Neurons per audio minute**. A full 10-second chunk therefore represents approximately **6.86 Neurons** at the published rate (41.14 × 10 / 60), before any other inference calls. Its model page identifies the service as Cloudflare-hosted and lists zero data retention. This model-specific Neuron figure must not be conflated with the number of NEXUS HTTP attempts or app token counters. The current Workers Free limits page separately lists **100,000 Worker requests/day** and **10 ms CPU time per invocation**. Sources: [Workers AI pricing](https://developers.cloudflare.com/workers-ai/platform/pricing/), [Whisper model page](https://developers.cloudflare.com/workers-ai/models/whisper/), [Workers limits](https://developers.cloudflare.com/workers/platform/limits/).

## NEXUS server-side admission control

The existing SQLite Durable Object now owns an atomic daily request-admission counter and reservation table.

- Default maximum: **8 provider-call attempts per UTC day**.
- Configurable maximum: 1–10 attempts/day; values above 10 are clamped to 10.
- Default concurrency: 2 provider calls; configurable maximum is clamped to 2.
- A slot is reserved before invoking the provider.
- A request cancelled or rejected before provider dispatch releases its slot.
- Once provider dispatch begins, the slot is consumed even if the upstream call fails, because the system cannot prove that an upstream error means no usage occurred.
- A reservation left active for more than 15 minutes is conservatively counted as consumed.
- A durable task may make multiple distinct inference calls; each call receives its own reservation and is independently counted.
- Quota and concurrency failures are explicit HTTP 429 responses. No paid model or provider fallback is attempted.

The admission counter is an additional NEXUS safety limit using its own UTC calendar day. It is not synchronized to provider-side consumption or reset. Cloudflare's own Free-plan Neuron enforcement remains the authoritative unit-based quota, and its reset timing is not promised by NEXUS.

## Deployment requirements for zero spend

1. Deploy the Worker under a **Cloudflare Workers Free** account plan.
2. Do not upgrade the Cloudflare account to Workers Paid and do not attach paid inference credits.
3. Do not configure a paid fallback provider, AI Gateway prepaid credits, BYOK provider, or a model that requires a paid billing method.
4. Retain the server-side request and token budgets. Do not raise the NEXUS admission cap beyond the enforced maximum.
5. Verify the Cloudflare AI dashboard reports usage inside the Free daily allocation.
6. Treat provider quota exhaustion, unavailable binding, quota timeout, or control-plane failure as a hard stop. Do not retry through another paid provider.

A Worker environment flag cannot reliably prove the account's Cloudflare billing plan. The deployment plan and billing settings must therefore be checked in Cloudflare itself. NEXUS never upgrades the account or creates a payment method.

## Verification boundary

The Durable Object reservation, daily cap, concurrent cap, idempotent settlement, safe release and conservative failed-attempt accounting are covered by the Core Agent Workflow Node test suite.

This does not establish that a particular user's Cloudflare account is deployed on Free, that its Workers AI binding is enabled, or that account-level usage is below the provider's free quota. Those remain deployment/account checks. The Android Core client is a separate integration task and is not claimed by this change.
