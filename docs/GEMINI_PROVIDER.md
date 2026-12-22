# Gemini provider for NEXUS Skydive

**Status:** BLOCKED / NOT SHIPPABLE — see [issue #45](https://github.com/Bochishido/nexus-skydive-project/issues/45).  
**Provider:** Google Gemini Developer API, Interactions API  
**Model:** `gemini-helium`  
**Default provider:** on-device LiteRT-LM. Direct Gemini API must remain disabled for NEXUS's personal-companion use until Google region and permitted-use requirements are cleared.

## Behavior

- Gemini is a separate text/image chat provider. It does not replace local LiteRT-LM.
- The provider uses the Interactions API `POST /v1beta/interactions` endpoint with `stream=true`, which returns the documented server-sent event stream. The inline-image request includes the documented `Api-Revision: 2026-05-20` header.
- Each request includes only the current user turn and, when explicitly selected, one bounded image. It never uploads restored chat history or uses a previous interaction ID.
- Requests set `store=false`, preventing server-side retention of an Interaction object for follow-up chaining. The app keeps the conversation transcript locally.
- Only the reviewed stable `gemini-helium` model is admitted. The model is available on both Free and Paid Gemini API tiers. This adapter uses `thinking_level=low` and caps generated output at 4,096 tokens to reduce latency and token use; it does not set `temperature`, `top_p`, or `top_k` because Helium's migration guide directs clients to remove sampling controls. There is no model fallback, automatic retry, grounding, web search, tool declaration, or phone-action dispatch in this slice.
- Text output is streamed incrementally. The REST request uses Google’s documented `Api-Revision: 2026-05-20` header. SSE line, event, total-stream and final-output sizes are bounded. Cancellation disconnects the active HTTP connection; an interaction is not marked complete unless the terminal completion event says `completed`.
- Images are limited to 5 MiB and accepted as JPEG, PNG or WebP data. The text input precedes the image part in the request, and only the image attached to the current Send action is transmitted.
- API key is sent in the `x-goog-api-key` header, never in the URL, request body, logs or diagnostic report.
- Credential storage uses Android Keystore AES-256-GCM encrypted app-private preferences. The key is never stored in source, BuildConfig or resources.

## NEXUS safety boundary

Gemini does not receive Android tool declarations and cannot dispatch phone actions. NEXUS device actions remain controlled by the existing registered-tool policy, fresh target validation, one-shot approval, emergency-stop invalidation and outcome records. The Gemini provider switch does not bypass local model policy or task execution gates.

Live interruptible microphone sessions and durable background tasks are a separate requirement tracked in [issue #28](https://github.com/Bochishido/nexus-skydive-project/issues/28). Cloud chat alone does not satisfy that requirement.

## Credential and cost limits

Google recommends keeping production API keys server-side. Keystore encryption protects a saved key at rest, but a compromised device/runtime can still expose a key while the app uses it.

**This direct BYOK design is not approved for NEXUS's personal-companion use.** Google's Gemini API Additional Terms, effective 23 March 2026, say the API/AI Studio is for developers building with Google AI models for professional or business purposes, not consumer use. Whether a third-party personal-assistant application with a user's own API key satisfies the restriction is not established. BYOK does not remove API Client obligations. Do not enable, merge or ship this integration for the personal NEXUS companion without authoritative written clarification from Google and a compliance review.

**Region gate:** Google's official [Available regions](https://ai.google.dev/gemini-api/docs/available-regions) list was checked on 23 December 2026. Myanmar is not listed. The direct Gemini API must not be called from Myanmar. Do not use a VPN, proxy, alternate egress, spoofed location or other workaround to evade the restriction. Re-check the official list before any future reconsideration.

**Data-use gate:** Unpaid Gemini API quota is an Unpaid Service. Google's terms say submitted content and responses may be used to improve Google products, and human reviewers may read, annotate and process inputs/outputs. The terms explicitly say not to submit sensitive, confidential or personal information to Unpaid Services. `store=false` does not override these terms or change the unpaid-service data-use rules. This is incompatible with treating the service as a private personal assistant backend.

Model pricing pages may show no charge for some Free-tier tokens, but project eligibility, quota, regional access and model availability are not guaranteed. Paid service requires an associated active Cloud Billing account for Gemini API use; usage can incur fees. NEXUS must not activate billing, add credits, silently switch tiers/models, retry quota failures or fall back to paid services. The current feature branch is isolated and unmerged; CI must use mocks/synthetic data only.

## Compliance gate — BLOCKED

Do not merge or expose the Gemini provider in the NEXUS personal companion until [issue #45](https://github.com/Bochishido/nexus-skydive-project/issues/45) is resolved. The issue records the current regional and intended-use restrictions. Keep the provider off; no live API request, user key, personal prompt, image, chat history or diagnostic is allowed in CI or app testing. This branch may be used for offline/mock engineering review only.

## Verification

- JVM policy tests cover key validation, model allowlisting, prompt bounds, stateless single-turn body, image bounds, HTTP error mapping and Interactions SSE events.
- A fake-connection API client test verifies request path, API-key header, `store=false`, streaming and incremental completion. CI never uses a real API key or makes a billable request.
- Android instrumentation uses a synthetic test key only to verify Keystore-backed save/load/forget behavior.
- Source and APK checks must confirm no API key or synthetic key is included in DEX/resources. Emulator success is not physical HONOR qualification.

## References

- [Gemini Helium model and capabilities](https://ai.google.dev/gemini-api/docs/models/gemini-helium)
- [Gemini Helium migration and thinking-level guidance](https://ai.google.dev/gemini-api/docs/whats-new-gemini-helium)
- [Interactions API overview and stateless `store=false`](https://ai.google.dev/gemini-api/docs/interactions)
- [Gemini Developer API pricing](https://ai.google.dev/gemini-api/docs/pricing)
- [API key best practices](https://ai.google.dev/gemini-api/docs/api-key)
- [Gemini API / AI Studio available regions](https://ai.google.dev/gemini-api/docs/available-regions)
- [Gemini API Additional Terms of Service](https://ai.google.dev/gemini-api/terms)
## Secret-scan history note

The branch history contains one synthetic API-key-shaped unit-test fixture in commit `8bfef1155b32aa182391f3291a3b2ee40824024c`. The current test constructs the same non-credential value at runtime. `.gitleaks.toml` permits only that exact commit + test path + exact fixture line under an AND allowlist; all other rules and findings remain enabled. This is a historical false positive, not an exposed user credential.
