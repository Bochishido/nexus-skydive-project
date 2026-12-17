# NEXUS Skydive Alpha.17 — Core HTTPS integration QA boundary

**Target:** Android 15 / HONOR ALI-AN00 / ARM64  
**Source line:** `feature/alpha17-free-ai-admission-gate`  
**Scope:** Native Core Worker connection, secure credential storage and proposal-only planning.

## Implemented in source

- HTTPS-only origin validation; reject userinfo, arbitrary path, query, fragment, HTTP and non-standard ports.
- Bearer token is sent only to the configured origin.
- HTTP redirects are disabled so the token is not forwarded to another host.
- AES-GCM encrypted credential record; AES-256 key generated/retained in Android Keystore.
- Connection test calls authenticated `GET /api/connection`, which checks authentication and AI binding but does not call a model.
- User-submitted planning calls authenticated `POST /api/plan`.
- Request and response byte caps and connection/read timeouts.
- The Tasks page presents the response as a **proposal only**. Android has no execution path for the plan.
- Unexpected `executed=true`, missing execution proof, malformed step count or empty step fields are rejected.

## Free-tier safety boundary

- Core Durable Object server-side admission defaults to 8 inference attempts per UTC day (hard maximum 10), at most 2 concurrent calls.
- Each provider attempt has a distinct reservation. A task may call the model more than once.
- Attempts are settled idempotently by reservation ID. Any attempt that reached provider dispatch is conservatively consumed even if the provider errors.
- The attempt cap is not a Neuron meter. Token counts are not converted to Neurons.
- The account must be deployed under Cloudflare Workers Free. No paid model, paid Workers plan, BYOK or prepaid AI Gateway fallback is allowed.
- Android cannot verify the Cloudflare account billing plan or actual Neuron balance. The user must inspect the Cloudflare account dashboard.

## Automated acceptance still required

- Gradle testDebugUnitTest / lintDebug / assembleDebug.
- Manifest package and versionCode 17 / 0.1.0-alpha.17.
- INTERNET permission present for explicit HTTPS Core requests; cleartext remains disabled.
- APK signature and SHA-256 artifact verification.
- Core endpoint policy JVM tests and Alpha.16 model-import regression suite.

## External/device acceptance not claimed

- No Core Worker deployment or live user account credentials are included.
- No authenticated Worker test from the HONOR handset is claimed.
- No account-plan attestation or Neuron-meter reading is claimed.
- No real compatible local model inference is demonstrated on the handset.
- CameraX, AudioRecord, ASR/VAD, video decoding and timestamped A/V fusion remain unimplemented.
