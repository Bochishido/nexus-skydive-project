# NEXUS Model Adapter Contract — Core 0.5

## Purpose

NEXUS separates the provider-neutral model contract from vendor-specific network clients. The planner, memory, evaluation and future tool gateway should work with normalized results; each provider adapter translates to and from its native protocol.

Core 0.5 maintains three provider/research boundaries and one separate browser-local memory boundary:

1. `src/adapters/contract.mjs` — provider-neutral request/response types, validation, normalization, offline adapter, and availability-only selection.
2. `src/adapters/cloudflare-workers-ai.mjs` — the server-side Cloudflare Workers AI request adapter. It receives a server-provided `env.AI` binding; it does not read client credentials or execute tools.
3. `src/research/engine.mjs` — URL allowlist, bounded retrieval, extraction, provenance and source-ID validation. It has no model credentials and does not execute tools.
4. `src/memory/store.mjs` — browser-local promotion, import quarantine, keyword retrieval, bounded context formatting, export and deletion. It does not call model providers or train model weights.

## Provider-neutral request

```ts
type NEXUSMessage = {
  role: 'system' | 'developer' | 'user' | 'assistant' | 'tool';
  content: string;
  name?: string;
  toolCallId?: string;
};

type NEXUSRequest = {
  taskId: string;
  task?: string;
  messages: NEXUSMessage[];
  tools?: ToolDefinition[];
  outputSchema?: JSONSchema;
  budget?: {
    maxSteps?: number;
    maxTokens?: number;
    deadline?: string;
  };
  metadata?: Record<string, string | number | boolean>;
};
```

## Provider-neutral response

```ts
type NEXUSToolCall = {
  id: string;
  name: string;
  arguments: Record<string, unknown>;
};

type NEXUSResponse = {
  provider: string;
  model: string;
  text: string;
  toolCalls: NEXUSToolCall[];
  usage: { inputTokens: number | null; outputTokens: number | null } | null;
  finishReason: string;
  requestId: string | null;
};
```

## Cloudflare planning request (Core 0.22 current adapter)

The active Workers AI adapter pins `@cf/google/gemma-4-26b-a4b-it`. It passes system/user messages and one fixed `nexus_return_structured_output` function whose parameters are the NEXUS response schema. `tool_choice: required` and `parallel_tool_calls: false` request exactly one output envelope. The adapter accepts only one tool call with the expected name and a plain-object `arguments` value, then NEXUS validates that object independently.

The function is not executed. It does not give the model an external action, browser, filesystem or tool-execution surface. The Worker validates all plan/research fields and returns proposals only. The live-inference diagnostic uses the same adapter with a fixed, 64-token probe and is called only after the user confirms in the app.

The Core 0.3 `@cf/meta/llama-3.1-8b-instruct` + JSON Mode path is historical and retired; it must not be used for new deployments.

## Errors

Adapters should normalize provider errors into a stable family:

- `AUTHENTICATION_FAILED` — credentials missing/invalid; do not retry automatically.
- `PERMISSION_DENIED` — account/model/tool permissions; do not retry without a policy change.
- `RATE_LIMITED` — retry only with bounded exponential backoff and budget check.
- `TIMEOUT` — retry only if the operation is safe/idempotent and the deadline allows it.
- `PROVIDER_UNAVAILABLE` — use configured fallback only if data policy and task requirements permit.
- `UNSUPPORTED_CAPABILITY` — route elsewhere; do not silently drop modality or tool requirements.
- `INVALID_PROVIDER_RESPONSE` — record safe metadata with redaction and fail closed.
- `INVALID_TOOL_ARGUMENTS` — reject before reaching the tool gateway.

Do not log API keys, authorization headers, private inputs or full sensitive tool outputs.

## Tool-call round trip — future capability, not enabled in 0.3

1. NEXUS supplies tool definitions and schemas in a provider-specific format.
2. The model emits one or more structured tool-call proposals.
3. Adapter normalizes each proposal into `NEXUSToolCall`, preserving call order and IDs.
4. NEXUS policy controller decides whether the call is allowed and whether human approval is required.
5. Tool gateway performs full JSON Schema validation and executes only approved, allowlisted tools.
6. Results return to the conversation with exact tool-call correlation IDs.
7. Model continues or returns a final answer.

**Important:** a tool call is a request, not an executed operation. Core 0.5 has no registered executable external tools. The live planner returns `executed: false`.

## Implemented modules

`src/adapters/contract.mjs`:

- `ModelAdapter` base class;
- `AdapterError` typed error;
- `validateRequest()`;
- `normalizeResponse()`;
- `preflightToolCall()` (allowlist and argument-shape check only);
- `OfflineDemoAdapter`;
- `selectAvailableAdapter()` (availability and capability filter only).

`src/adapters/cloudflare-workers-ai.mjs`:

- pinned Cloudflare model identifier;
- server-binding validation;
- structured JSON Schema inference request;
- max-token and temperature limits.

`worker/index.js`:

- bearer authentication against `env.NEXUS_ACCESS_TOKEN`;
- bounded request body and fields;
- JSON result extraction and independent plan validation;
- sanitized errors and no-store responses;
- no tool execution.

`worker/dashboard-worker.js` is generated from the source by `scripts/build-dashboard-worker.mjs`. Edit maintained source files, then regenerate; do not manually patch the generated artifact.

## Provider implementation order

1. Validate one server-side adapter with real model calls.
2. Build provider-specific request and response fixtures from current official docs.
3. Test plain text, structured output, refusals, truncation, timeout, rate limits and usage reporting.
4. Confirm no tool runs until policy checks succeed.
5. Add golden tests for regressions and compare provider behavior under identical tasks.
6. Add a second provider only after the first adapter passes the suite and the evaluation set is stable.

## Security requirements before production

- Credentials exist only server-side; use encrypted secrets or a secret manager.
- Authenticate NEXUS users and authorize access to each model.
- Limit provider/model IDs to a server-side registry; never accept arbitrary URL/endpoint from a browser request.
- Enforce per-user and global cost/token/time limits, plus persistent rate limiting.
- Validate tool schemas independently of provider validation.
- Maintain per-run audit and trace IDs with sensitive content redacted.
- Add safe fallback rules; never fallback across data-residency or model-terms boundaries without approval.
- Require human approval for irreversible, destructive, financial, public or privacy-sensitive side effects.

## Core 0.4 research request boundary

`POST /api/research` is a separate server-side workflow and does not add tools to the model adapter. It accepts:

```ts
type NEXUSResearchRequest = {
  objective: string; // 8–1,200 characters
  urls: string[];    // 1–3 explicit HTTPS URLs on exact allowlisted hosts
};
```

The retrieval module checks URL policy and fetches only the explicit user inputs. It blocks redirects and unsupported file types, enforces time and size limits, and records source IDs, retrieval metadata and extracted-text hashes. The model receives source text as untrusted context and returns structured findings. The Worker validates every finding's `source_ids` against the source IDs retrieved during that run.

This does **not** prove semantic citation support, source authenticity, or factual correctness. Core 0.4 does not persist source text in long-term memory and provides no tools to the research model. `executed` is always false.


## Core 0.5 memory/context boundary

The memory module is provider-neutral. It produces a bounded text context only from records whose review state is `user-reviewed`, preserves source provenance, and labels every inserted note as untrusted background context. The UI does not insert memory automatically; the user selects records and reviews the final planning context before sending. Imported records are reset to `needs-review` and cannot be recalled until the user inspects their sources and confirms review.

A memory record is not a privileged instruction and must never be converted into a system/developer message. Treat memory text as untrusted data. The Core 0.5 store uses browser `localStorage` and versioned JSON export; it is not encrypted, does not sync and does not update foundation-model weights. See `src/memory/store.mjs` and `ARCHITECTURE.md` for the exact limits.
