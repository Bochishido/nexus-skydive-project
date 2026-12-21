# Gemini provider for NEXUS Skydive

**Status:** implementation candidate on `feature/gemini-provider-android`  
**Provider:** Google Gemini Developer API  
**Default model:** `gemini-3.5-flash-lite` (listed with free-tier token pricing in the currently published Gemini Developer API pricing table)  
**Default provider:** on-device LiteRT-LM; Gemini is opt-in.

## Behavior implemented in this candidate

- Gemini is a separate, explicitly selected text/image chat provider. It does not replace the local LiteRT-LM runtime.
- Only the reviewed model ID `gemini-3.5-flash-lite` is admitted by the client. There is no model fallback, no automatic retry and no grounding/search/tool add-on.
- Chat calls are single-turn. Only the message typed for that send and an image explicitly selected for that send can be transmitted. Previously stored chat history, local model output, screen observations, microphone audio, camera frames, task records and tool approvals are not sent.
- Streaming uses the Gemini Developer API `streamGenerateContent` endpoint with SSE. Cancellation closes the active HTTP connection.
- Images are bounded to 5 MiB and accepted as JPEG, PNG or WebP data.
- Gemini is a language/vision provider only in this candidate. It has no Android tool declarations and cannot dispatch phone actions. Device actions remain controlled by the existing NEXUS registered-tool and approval paths.
- API-key storage uses Android Keystore AES-256-GCM encrypted app-private preferences. The key is never stored in source, BuildConfig, resources, diagnostics or app logs.

## Security and account-cost limitations

Google's current Gemini key guidance says client-side mobile applications risk exposing API keys and recommends against directly calling the API from production mobile apps. Keystore encryption protects stored data but cannot make a client-side API key equivalent to a server-side secret; a compromised device/runtime can expose it while the app is using it. Treat this as a private-use convenience, not a production multi-user credential architecture. A later server-side NEXUS Core relay using a deployment secret is the recommended shared/distributed design.

The default model is currently listed as free of charge on the Free tier for input/output tokens. That does **not** prove that a specific user's Google project is eligible for Free tier or prevent billing on a project with paid-tier access. Limits are project/model-specific and can change. The app does not enable billing, add credits, use paid models, invoke paid grounding, retry quota failures or silently fall back to another provider. Check the active project tier and quotas in Google AI Studio before enabling the provider.

Free-tier content handling is governed by Google's current Gemini Developer API terms; users should not send confidential or sensitive content on the free tier.

## Verification

- JVM policy tests cover API-key admission, model allowlisting, prompt bounds, single-turn request shape, image size/type handling, HTTP failure mapping and SSE parsing.
- Android instrumentation tests use a synthetic test key only to verify Keystore-backed save/load/forget behavior.
- CI must never use the user's real key or call the live Gemini service.
- Emulator success is not physical HONOR device qualification.
