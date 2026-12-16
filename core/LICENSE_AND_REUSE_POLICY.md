# NEXUS Reuse and License Review Policy

NEXUS may learn from public technical work, but lawful reuse must be checked at the level of the exact artifact and intended use.

## Allowed research activity

- Read and summarize public research papers and official documentation.
- Study publicly accessible repositories and architectural patterns.
- Reimplement an idea independently from its public description, subject to applicable law and license constraints.
- Integrate open-source code when the exact license permits the intended use and all notices/obligations are met.
- Use model weights when the exact model release terms permit the intended use, modification, deployment and redistribution.

## Do not do

- Do not seek, scrape or reproduce confidential internal source code, private model weights, internal system prompts, trade secrets or access-controlled datasets.
- Do not copy provider branding or imply endorsement.
- Do not assume a paper, model card, repository or API is permissively licensed merely because it is publicly viewable.
- Do not merge model weights or redistribute model derivatives until architecture compatibility and license obligations are reviewed.

## Required review record

Before adding any external dependency, model, tool or dataset, record:

1. exact version, commit, checkpoint or dataset revision;
2. canonical source URL and access date;
3. license and terms text, including commercial-use and redistribution conditions;
4. attribution and notice requirements;
5. privacy and data-processing terms;
6. security status and known vulnerabilities;
7. whether the intended NEXUS use is covered;
8. reviewer decision and date.

If any field is unclear, mark `REVIEW_REQUIRED` and do not make it a production dependency.


## First hosted model — Llama 3.1

Historical Core 0.3 used the hosted model `@cf/meta/llama-3.1-8b-instruct`. That model family was governed by Meta's Llama 3.1 Community License and Acceptable Use Policy, not Apache-2.0 or an unrestricted public-domain grant. The old identifier is retired and must not be used by current deployments. Core 0.22 configures hosted inference through Cloudflare Workers AI using `@cf/google/gemma-4-26b-a4b-it`; verify the exact current model terms and provider service terms before use. The NEXUS package does not include or redistribute either model's weights. Keep the model name, provider and license/terms source in release metadata.

Source: https://dev.meta.ai/llama/llama3_1/license

Cloudflare also states that it does not create or train third-party models served through Workers AI; the upstream model's own license and acceptable-use conditions continue to matter. Source: https://developers.cloudflare.com/workers-ai/platform/data-usage/

## Core 0.4 retrieval content and web materials

Core 0.4 retrieves user-selected public pages only for a bounded, transient research synthesis request. It does not redistribute the fetched pages or bundle their full content in the project package. Page access does not grant permission to reproduce, train on, redistribute or commercially exploit that content. The user must review applicable website terms, API terms, robots/crawl policies and copyright limits before using sources or expanding automated collection. The research engine stores only source metadata and a short excerpt in the response; the current backend does not persist page bodies.


## Core 0.5 user memory and imported research notes

NEXUS stores only a user-selected finding, an editable note and source metadata in its local browser memory. It does not bundle full source pages or claim that public accessibility grants reuse rights. Users remain responsible for the sources they choose to preserve and any later use of their notes. Imported memory JSON is untrusted user-provided data; all records are re-reviewed before recall, and source links must pass the current allowlist policy. Do not store personal secrets, credentials, private keys, confidential data or sensitive personal information in the browser memory vault. Local storage is not encrypted.
