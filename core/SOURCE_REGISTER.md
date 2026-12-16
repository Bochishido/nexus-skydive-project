# NEXUS Source Register — Core 0.5

**Reviewed:** 11 December 2026. Links and API details must be rechecked before implementation because provider interfaces and model catalogs change.

| ID | Organization / authors | Source | What NEXUS studies | Review note |
|---|---|---|---|---|
| S01 | OpenAI | [Using tools](https://developers.openai.com/api/docs/guides/tools) | Function calling, built-in tools, programmatic calls and remote MCP | Primary API docs; tool support varies by integration/model |
| S02 | OpenAI | [Agents](https://developers.openai.com/api/docs/guides/agents) | Runtime choices, orchestration and agent workflows | Choose SDK/runtime by control requirements |
| S03 | Anthropic | [How tool use works](https://platform.claude.com/docs/en/agents-and-tools/tool-use/how-tool-use-works) | Tool request/result round trips, client vs server tool execution | Model proposes; client/runtime executes client tools |
| S04 | Google Cloud | [Gemini function calling](https://docs.cloud.google.com/gemini/platform/models/tools/function-calling) | Structured function calls and parallel call/result correlation | Preserve call IDs/names and response ordering |
| S05 | MCP maintainers | [2026-07-28 specification announcement](https://blog.modelcontextprotocol.io/posts/2026-07-28/) | Stateless protocol core, multi-round-trip requests, authorization hardening | Recheck actual spec/SDK versions when integrating |
| S06 | OWASP GenAI Security Project | [Top 10 for Agentic Applications 2026](https://genai.owasp.org/top-10-for-agentic-applications-2026/) | Goal hijack, tool misuse, privilege abuse, supply chain, memory poisoning, cascading failures | Use as a threat-model starting point, not a complete audit |
| S07 | LangChain | [LangGraph persistence](https://docs.langchain.com/oss/python/langgraph/persistence) | Checkpoints and long-term stores | Reference architecture; framework is optional |
| S08 | Yao et al. | [ReAct](https://react-lm.github.io/) | Interleaved reasoning/action/observation | Early agent pattern; compare to simpler baselines |
| S09 | Shinn et al. | [Reflexion](https://arxiv.org/abs/2303.11366) | Feedback-driven episodic memory without weight updates | Replicate on NEXUS tasks; results are task-dependent |
| S10 | Wang et al. | [Voyager](https://arxiv.org/abs/2305.16291) | Automatic curriculum, skill library and feedback-based skill improvement | Useful for virtual environments and procedural memory |
| S11 | Mialon et al. and collaborators | [GAIA](https://ai.meta.com/research/publications/gaia-a-benchmark-for-general-ai-assistants/) | Broad assistant benchmark requiring reasoning, browsing and tool use | Verify current benchmark access and dataset terms |
| S12 | Liu et al. | [AgentBench](https://arxiv.org/abs/2308.03688) | Multi-environment agent evaluation | Historical paper; benchmark implementation and version matter |
| S13 | ggml-org | [llama.cpp Android docs](https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md) | Android inference builds and model loading | No claim that target phone supports a specific model efficiently |
| S14 | Google Cloud | [Gemini Deep Research Agent](https://docs.cloud.google.com/gemini-enterprise-agent-platform/agents/google/deep-research) | Managed multi-step cited research workflow | Official page reviewed as Preview; check terms before use |
| S15 | Qwen | [Qwen3-8B-Base model card](https://huggingface.co/Qwen/Qwen3-8B-Base) | Example of a specific open model release | This exact model card lists Apache-2.0; do not generalize to all Qwen models |
| S16 | Yuan et al. and collaborators | [OSWorld 2.0](https://arxiv.org/abs/2606.29537) | Long-horizon computer-use evaluation, hidden state and verification | Preprint dated 28 June 2026; treat reported scores in paper context |
| S17 | DeepSeek | [API documentation](https://api-docs.deepseek.com/api/deepseek-api/) | API entry point, authentication and service terms | Do not infer model-weight license from API documentation license metadata |
| S18 | DeepSeek | [Models and pricing](https://api-docs.deepseek.com/quick_start/pricing/) | Current API model catalog, feature support and pricing | Recheck model IDs/features/prices before each integration |

## Important license distinctions

- API documentation, an API service, a model checkpoint, training data, and source code can have different terms.
- Never infer that all checkpoints from a model family share one license.
- The DeepSeek API documentation's listed license does not establish the license of every DeepSeek model weight release.
- The Qwen3-8B-Base model card currently lists Apache-2.0 for that exact model artifact. Recheck the card and all dependent assets at the time of redistribution.
- A public API's terms may restrict use, data handling, resale, or automation independently of model-weight licenses.

## Claim discipline

Record source-backed claims separately from NEXUS hypotheses. Do not describe a capability as “best,” “most intelligent,” or “state of the art” without a current, fair, task-matched evaluation. Record source publication date separately from access/review date.


## Core 0.3 connector sources (historical selection basis)

| ID | Organization | Source | What NEXUS uses it for | Review note |
|---|---|---|---|---|
| S19 | Cloudflare | [Workers AI JSON Mode](https://developers.cloudflare.com/workers-ai/features/json-mode/) | Historical Core 0.3 structured-output interface | The retired `@cf/meta/llama-3.1-8b-instruct` + JSON Mode path is preserved only as historical evidence; it is not used by Core 0.22. |
| S20 | Cloudflare | [Workers AI pricing](https://developers.cloudflare.com/workers-ai/platform/pricing/) | Daily free allocation and paid usage boundary | 10,000 Neurons/day free allocation shown on 9 Dec 2026; Neurons are compute, not requests. Recheck before use. |
| S21 | Cloudflare | [Workers AI data usage](https://developers.cloudflare.com/workers-ai/platform/data-usage/) | Prompt/output retention and model-training commitments | Standard inference content is not retained after processing, subject to exceptions; operational metadata may be retained. |
| S22 | Cloudflare | [Workers AI bindings](https://developers.cloudflare.com/workers-ai/configuration/bindings/) | `env.AI` binding API and dashboard/CLI configuration | Binding name in this build is `AI`. |
| S23 | Cloudflare | [Workers secrets](https://developers.cloudflare.com/workers/configuration/secrets/) | Encrypted server-side access token storage | Secret is read as `env.NEXUS_ACCESS_TOKEN`; never store in browser or repository. |
| S24 | Cloudflare | [Create a Worker from Dashboard](https://developers.cloudflare.com/workers/get-started/dashboard/) | Phone-friendly backend deployment path | Dashboard UI labels can change; current guide begins under Workers & Pages > Create application. |
| S25 | Google | [Gemini API / AI Studio available regions](https://ai.google.dev/gemini-api/docs/available-regions) | Regional-access eligibility check for Gemini API provider | Myanmar is not on the page's current supported-country list. This is different from consumer Gemini app availability. |
| S26 | Meta | [Llama 3.1 Community License](https://dev.meta.ai/llama/llama3_1/license) | Exact terms for the first hosted model release | Llama 3.1 is under Meta's Community License and Acceptable Use Policy; do not call it unrestricted open source. |

### Current provider selection decision

Historical Core 0.3 selected Cloudflare Workers AI as a feasibility path and used the then-configured Llama 3.1 + JSON Mode adapter. That specific model identifier has since been retired; it is preserved in the source register for history only. Core 0.22 replaces it with a Gemma 4 structured-function-output adapter. This is still a connector feasibility choice, not a quality ranking: the Worker has not been deployed to the user's account and no live inference has yet been performed. Gemini API/AI Studio is deferred because Myanmar is absent from its current region list; consumer Gemini app availability is a separate product and must not be used to infer API eligibility.

## Core 0.4 research retrieval and agent-security sources

| ID | Organization | Source | NEXUS implementation implication | Reviewed |
|---|---|---|---|---|
| S27 | OpenAI | [Evaluate agent workflows](https://developers.openai.com/api/docs/guides/agent-evals) | Capture traces, convert observed failures into repeatable regression tests, and evaluate intermediate tool/handoff behavior as well as final answers. | 11 Dec 2026 |
| S28 | Cloudflare | [Workers Fetch API](https://developers.cloudflare.com/workers/runtime-apis/fetch/) | Use explicit redirect policy for server-side retrieval. Core 0.4 sets `redirect: 'manual'` and rejects 3xx responses rather than following destination changes. Page lists a 29 Nov 2026 update. | 11 Dec 2026 |
| S29 | OWASP GenAI Security Project | [LLM01:2026 Prompt Injection](https://genai.owasp.org/llm2026/llm012026-prompt-injection/) | Treat retrieved pages and tool outputs as untrusted inputs. Prompt wording alone cannot establish a hard data/instruction boundary; use least privilege, no tools in research mode, output validation and human review. | 11 Dec 2026 |
| S30 | DeepSeek | [Tool Calls](https://api-docs.deepseek.com/guides/tool_calls/) | Tool-call output is a proposal that the client must execute and return; model output itself is not tool execution. Keep tool execution in the runtime policy layer. | 11 Dec 2026 |

### Core 0.4 engineering decisions

- Retrieval begins with user-selected URLs rather than model-generated browsing. This limits the attack surface and makes source selection explicit.
- The research engine has an exact hostname allowlist, HTTPS-only URLs, no redirect following, bounded page sizes and supported text content types.
- Each fetched source receives a per-run ID, retrieval timestamp and SHA-256 hash of extracted text. This supports provenance and change detection; it does not authenticate the publisher or prove factual correctness.
- Output validation requires each finding to cite source IDs fetched in that same run. Citation-ID integrity is not entailment validation. A reviewer must inspect whether the linked source actually supports each claim.
- Source material is not written into persistent NEXUS memory by Core 0.4, and the research model has no callable tools.


## Core 0.5 local-memory and browser-security sources

| ID | Organization | Source | NEXUS implementation implication | Reviewed |
|---|---|---|---|---|
| S31 | MDN Web Docs | [Web Storage API](https://developer.mozilla.org/en-US/docs/Web/API/Web_Storage_API) | `localStorage` is origin-scoped, string-based and synchronous. Keep the prototype's record count/content bounded and avoid large blocking writes. | 11 Dec 2026 |
| S32 | MDN Web Docs | [Window.localStorage](https://developer.mozilla.org/en-US/docs/Web/API/Window/localStorage) | `file:` URL behavior is undefined and may vary by browser/path. The Android local-file workflow must provide a JSON export/backup path and not promise persistence. | 11 Dec 2026 |
| S33 | OWASP | [HTML5 Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/HTML5_Security_Cheat_Sheet.html) | Do not store sensitive data or credentials in localStorage; same-origin JavaScript and access to browser profile data can expose or alter stored values. | 11 Dec 2026 |
| S34 | OWASP GenAI Security Project | [ASI06: Memory and Context Poisoning](https://genai.owasp.org/agentic-applications-2026/asi06-memory-context-poisoning/) | Curate memory sources, retain provenance, prevent automatic ingestion, require review, support rollback/deletion and treat retrieved memories as untrusted context. | 11 Dec 2026 |

### Core 0.5 memory decisions

- Save only when the user explicitly promotes a finding and confirms source review. This records an attestation; it does not independently certify that citations entail the claim.
- Imported memory is untrusted, gets new local IDs, and always enters `needs-review` regardless of incoming approval metadata.
- Only reviewed records can be recalled; keyword scoring is a transparent baseline rather than semantic retrieval.
- The user explicitly selects records and inserts them into a bounded planner context. They are labeled as untrusted notes, not instructions.
- Browser localStorage is not encrypted. The access token is not written there, and the memory export contains no credentials.
- The current application stores only bounded findings and provenance, not fetched source-page bodies. No cloud synchronization, embeddings or automatic model-weight learning are implemented.

## PWA and Android packaging references added for Core 0.6

- **S35 — MDN: Making PWAs installable.** Manifest fields, secure-origin requirement, and install behavior. https://developer.mozilla.org/en-US/docs/Web/Progressive_web_apps/Guides/Making_PWAs_installable
- **S36 — Cloudflare Pages: Direct Upload.** Current dashboard drag-and-drop deployment supports a ZIP or folder; Direct Upload projects cannot later be switched to Git integration. https://developers.cloudflare.com/pages/get-started/direct-upload/
- **S37 — Capacitor: Android environment setup.** Native Android builds require Android Studio and an Android SDK. https://capacitorjs.com/docs/getting-started/environment-setup

## Core 0.9 simulation and native-model references

| ID | Organization | Source | NEXUS implementation implication | Reviewed |
|---|---|---|---|---|
| S38 | PyTorch | [Training with PyTorch](https://docs.pytorch.org/tutorials/beginner/introyt/trainingyt.html) | Model modules, autograd, dataloaders, loss functions and optimizers provide the basis for the native training loop. | 11 Dec 2026 |
| S39 | PyTorch | [TransformerEncoder API](https://docs.pytorch.org/docs/stable/generated/torch.nn.TransformerEncoder.html) | Official Transformer building block reference; NEXUS Tiny implements explicit causal attention to keep autoregressive masking inspectable. | 11 Dec 2026 |
| S40 | PyTorch | [Get Started Locally](https://pytorch.org/get-started/locally/) | Select a compatible Python/PyTorch install for OS and CPU/GPU. The install path depends on available hardware and current stable wheels. | 11 Dec 2026 |
| S41 | Hugging Face | [Datasets streaming](https://huggingface.co/docs/datasets/en/stream) | Future large-corpus ingestion can be streamed rather than downloaded all at once; data access and license still need review. | 11 Dec 2026 |
| S42 | Hugging Face | [Tokenizers](https://huggingface.co/docs/tokenizers/index) | Reference for future BPE/Unigram tokenization work; Core 0.9 intentionally starts with an inspectable character tokenizer. | 11 Dec 2026 |
| S43 | roneneldan / Hugging Face dataset card | [TinyStories dataset card](https://huggingface.co/datasets/roneneldan/TinyStories) | Example of a published synthetic text dataset; its card declares CDLA-Sharing-1.0. NEXUS does not include or train on this dataset. | 11 Dec 2026 |

### Core 0.9 methodology boundary

- The first NEXUS Tiny checkpoint is initialized from random weights and trained for a short CPU smoke test on an original illustrative corpus whose manifest permits only `pipeline-smoke-test` use.
- The sample run validates code execution, checkpointing and provenance capture. Next-character loss on the tiny corpus is not an assistant capability score.
- The simulator compares hand-written policies in a fully defined grid world. It is not a learned policy and does not demonstrate autonomous intelligence.


## Core 0.22 connector migration sources

| ID | Organization | Source | NEXUS implementation implication | Review note |
|---|---|---|---|---|
| S44 | Cloudflare | [Gemma 4 26B A4B model page](https://developers.cloudflare.com/workers-ai/models/gemma-4-26b-a4b-it/) | Current configured Workers AI model; model page lists function calling and reasoning support. | Checked 12 Dec 2026; availability, regional access and allocation still require account verification. |
| S45 | Cloudflare | [Traditional function calling](https://developers.cloudflare.com/workers-ai/features/function-calling/traditional/) | Response shape for one tool call with `name` and `arguments`; NEXUS uses the function as a structured-data envelope only. | Checked 12 Dec 2026; not an external execution capability. |
| S46 | Cloudflare | [Workers AI changelog](https://developers.cloudflare.com/workers-ai/platform/changelog/) | Verify deprecations and supported model identifiers before deployment. | Recheck before future upgrades. |
