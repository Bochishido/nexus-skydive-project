# NEXUS Core 0.4/0.5 — Research Engine Design

## Objective

Turn user-selected public documents into a traceable, structured research brief without introducing general browsing or arbitrary tool execution.

## Pipeline

1. **Intake:** validate an 8–1,200 character objective and 1–3 unique URLs.
2. **URL policy:** require HTTPS, exact allowlisted hostname, no credentials, custom port, fragment, or nonstandard scheme.
3. **Retrieval:** fetch only the supplied URL; manual redirects; 8-second timeout; 300 KB body cap.
4. **Content gate:** accept HTML, plain text, or JSON. Reject PDFs and binary formats. Strip script/style/navigation-like HTML blocks and cap extracted model input at 5,000 characters per source.
5. **Provenance:** assign `S1...Sn`, retain URL, hostname, title, optional publication metadata, retrieval timestamp, SHA-256 hash and a short preview.
6. **Synthesis:** ask the pinned Workers AI model for structured claims, source IDs, qualitative confidence, agreement/disagreement, unknowns, limitations and up to four follow-up experiments.
7. **Validation:** require at least one finding; every finding must cite 1–3 source IDs from the same retrieval run; enforce list and string bounds.
8. **Review:** display original source links, metadata and excerpts. Require human review before relying on conclusions.

## Trust boundaries

- Browser input is untrusted.
- Public pages are untrusted. Page text is not executed and must not be interpreted as agent instructions.
- The research model has no tools and receives no provider credentials.
- The model's source attribution is not automatically proof of claim entailment.
- Retrieved page content is not persisted as long-term agent memory.
- Output is a research proposal and `executed: false`.

OWASP's 2026 Prompt Injection guidance notes that retrieved content is a prompt-injection surface and that models do not inherently enforce a hard separation between instruction tokens and data tokens. Core 0.4 therefore reduces impact through least privilege and runtime validation; it does not claim prompt injection is solved.

## Limits and known failure modes

- A supported host may still serve stale, low-quality, malformed or malicious page content.
- HTML extraction is intentionally simple and may miss content rendered client-side or stored in complex page structures.
- A source may publish metadata in a format the parser does not recognize.
- Some supported sites may redirect or reject automated fetches; these are intentionally not followed.
- The source list is curated, not exhaustive. Allowlist additions require code review and tests.
- Model-reported confidence is qualitative and uncalibrated.
- Citation IDs are checked syntactically; semantic support needs human review or a separately evaluated verifier.
- Three sources and 5,000 characters each are sufficient for a prototype, not comprehensive literature review.

## Why no autonomous web search yet

General search introduces new questions around API terms, quota, source ranking, crawl policy, result freshness, pagination and hostile redirects. Core 0.4 first validates a narrower retrieval-and-synthesis loop. A later release can add search-provider adapters behind the same policy boundary after a provider, region, terms and cost plan are selected.


## Core 0.5 relationship

The research Worker endpoint remains the Core 0.4 implementation. Core 0.5 adds a browser-only memory vault that can promote one finding only after the user opens and checks cited source links and confirms a review declaration. The memory record stores bounded text and source metadata, not a full source-page snapshot. Imported memory is quarantined as `needs-review`; only explicitly re-reviewed records can be manually selected for planner context. This is not automatic ingestion or independent fact verification.
