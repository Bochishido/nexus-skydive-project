# Corpus input schema for NEXUS 0.19

Use UTF-8 JSON Lines (one JSON object per line). Required fields:

| Field | Requirement |
|---|---|
| `id` | Unique record/chunk ID across the entire corpus. |
| `group_id` | Stable document-level ID. Keep every chunk from a source document in the same group. |
| `source_id` | Must match a source entry in `sources.json`. |
| `text` | Non-empty text content. |

Example:

```json
{"id":"book-a-chapter-01-chunk-01","group_id":"book-a-chapter-01","source_id":"my-original-notes","text":"Text from the first chunk."}
{"id":"book-a-chapter-01-chunk-02","group_id":"book-a-chapter-01","source_id":"my-original-notes","text":"Text from the next chunk of the same chapter."}
{"id":"book-b-chapter-01-chunk-01","group_id":"book-b-chapter-01","source_id":"my-original-notes","text":"A different document and group."}
```

Do not assign a new `group_id` to each paragraph when they come from the same document. Otherwise near-duplicate or chapter-level leakage can cross splits. Keep source text outside the report artifacts; the split JSONL files are the actual training data and must be handled as sensitive user content.

Every source declaration must explicitly list `model-training` under `allowed_uses`. NEXUS records this as a user declaration and cannot decide whether the user actually owns the material or whether a license permits training. Never use books, websites, private messages, paid content or third-party datasets unless the applicable terms and permissions allow the intended use.
