/** NEXUS Core 0.33.2 controlled tool / artifact / transparency contracts (Phase 4 safeguards retained).
 * Model output is data only. This module contains no dynamic registration or dispatch.
 */
const encoder = new TextEncoder();

export const TOOL_REGISTRY_VERSION = 'nexus-tool-registry-0.31';
export const CONTROLLED_TOOL_REGISTRY = Object.freeze({
  'project-list': Object.freeze({
    id: 'project-list', permission: 'project:read', classification: 'read_only', requiresApproval: false,
    maxRequestBytes: 128, maxResultBytes: 8_000, timeoutMs: 15_000, idempotency: 'read_safe', audit: 'PROJECT_LIST',
    inputSchema: { type: 'object', properties: {}, required: [], additionalProperties: false },
    resultSchema: { type: 'object', properties: { kind: { type: 'string', enum: ['project-list'] }, count: { type: 'integer', minimum: 0, maximum: 40 }, executedAt: { type: 'string', maxLength: 40 }, projects: { type: 'array', maxItems: 40, items: { type: 'object', properties: { id: { type: 'string', minLength: 1, maxLength: 160 }, name: { type: 'string', maxLength: 240 }, fileCount: { type: 'integer', minimum: 0 }, completedBytes: { type: 'integer', minimum: 0 }, status: { type: 'string', enum: ['complete', 'indexing', 'incomplete', 'failed', 'unknown'] }, searchIndexStatus: { type: 'string', maxLength: 40 }, searchIndexGeneration: { type: 'integer', minimum: 0 }, searchIndexFileCount: { type: 'integer', minimum: 0 } }, required: ['id', 'name', 'fileCount', 'completedBytes', 'status', 'searchIndexStatus', 'searchIndexGeneration', 'searchIndexFileCount'], additionalProperties: false } } }, required: ['kind', 'count', 'projects', 'executedAt'], additionalProperties: false },
  }),
  'project-search': Object.freeze({
    id: 'project-search', permission: 'project:read', classification: 'read_only', requiresApproval: false,
    maxRequestBytes: 512, maxResultBytes: 16_000, timeoutMs: 20_000, idempotency: 'read_safe', audit: 'PROJECT_SEARCH',
    inputSchema: { type: 'object', properties: { projectId: { type: 'string', minLength: 40, maxLength: 60 }, query: { type: 'string', minLength: 2, maxLength: 120 }, limit: { type: 'integer', minimum: 1, maximum: 5 } }, required: ['projectId', 'query'], additionalProperties: false },
    resultSchema: { type: 'object', properties: { kind: { type: 'string', enum: ['project-search'] }, projectId: { type: 'string', minLength: 1, maxLength: 160 }, query: { type: 'string', minLength: 2, maxLength: 120 }, count: { type: 'integer', minimum: 0, maximum: 5 }, executedAt: { type: 'string', maxLength: 40 }, results: { type: 'array', maxItems: 5, items: { type: 'object', properties: { path: { type: 'string', minLength: 1, maxLength: 512 }, lineStart: { type: 'integer', minimum: 1 }, lineEnd: { type: 'integer', minimum: 1 }, snippet: { type: 'string', maxLength: 700 }, score: { type: 'number', minimum: 0 }, matchType: { type: 'string', maxLength: 40 }, contentDigest: { type: 'string', pattern: '^[a-f0-9]{64}$' } }, required: ['path', 'snippet', 'score', 'matchType', 'contentDigest'], additionalProperties: false } } }, required: ['kind', 'projectId', 'query', 'count', 'results', 'executedAt'], additionalProperties: false },
  }),
  'project-read': Object.freeze({
    id: 'project-read', permission: 'project:read', classification: 'read_only', requiresApproval: false,
    maxRequestBytes: 768, maxResultBytes: 20_000, timeoutMs: 20_000, idempotency: 'read_safe', audit: 'PROJECT_READ',
    inputSchema: { type: 'object', properties: { projectId: { type: 'string', minLength: 40, maxLength: 60 }, path: { type: 'string', minLength: 1, maxLength: 512 }, maxBytes: { type: 'integer', minimum: 1, maximum: 12_000 } }, required: ['projectId', 'path'], additionalProperties: false },
    resultSchema: { type: 'object', properties: { kind: { type: 'string', enum: ['project-read'] }, projectId: { type: 'string', minLength: 1, maxLength: 160 }, path: { type: 'string', minLength: 1, maxLength: 500 }, size: { type: 'integer', minimum: 0, maximum: 12_000 }, contentDigest: { type: 'string', pattern: '^[a-f0-9]{64}$' }, text: { type: 'string', maxLength: 12_000 }, executedAt: { type: 'string', maxLength: 40 } }, required: ['kind', 'path', 'size', 'contentDigest', 'text', 'executedAt'], additionalProperties: false },
  }),
  'project-save-draft': Object.freeze({
    id: 'project-save-draft', permission: 'project:write', classification: 'local_write', requiresApproval: true,
    maxRequestBytes: 260 * 1024, maxResultBytes: 8_000, timeoutMs: 30_000, idempotency: 'create_only_reconcile', audit: 'PROJECT_DRAFT_CREATE',
    inputSchema: { type: 'object', properties: { projectId: { type: 'string', minLength: 40, maxLength: 60 }, path: { type: 'string', minLength: 20, maxLength: 180 }, content: { type: 'string', minLength: 1, maxLength: 180_000 } }, required: ['projectId', 'path', 'content'], additionalProperties: false },
    resultSchema: { type: 'object', properties: { kind: { type: 'string', enum: ['project-draft-created'] }, path: { type: 'string', minLength: 1, maxLength: 500 }, size: { type: 'integer', minimum: 1, maximum: 256 * 1024 }, contentDigest: { type: 'string', pattern: '^[a-f0-9]{64}$' }, createdAt: { type: 'string', maxLength: 40 }, executedAt: { type: 'string', maxLength: 40 } }, required: ['kind', 'path', 'size', 'contentDigest', 'createdAt', 'executedAt'], additionalProperties: false },
  }),
});

function isPlainObject(value) { return value !== null && typeof value === 'object' && !Array.isArray(value) && (Object.getPrototypeOf(value) === Object.prototype || Object.getPrototypeOf(value) === null); }
function hasLoneSurrogate(value) {
  for (let i = 0; i < value.length; i += 1) {
    const c = value.charCodeAt(i);
    if (c >= 0xD800 && c <= 0xDBFF) { const next = value.charCodeAt(i + 1); if (!(next >= 0xDC00 && next <= 0xDFFF)) return true; i += 1; }
    else if (c >= 0xDC00 && c <= 0xDFFF) return true;
  }
  return false;
}
/** RFC 8785-compatible JSON canonicalization for I-JSON data (rejects non-I-JSON values). */
export function rfc8785CanonicalJson(value) {
  const seen = new Set();
  const serialize = (input, depth = 0) => {
    if (depth > 32) throw new Error('CANONICAL_JSON_TOO_DEEP');
    if (input === null || typeof input === 'boolean') return JSON.stringify(input);
    if (typeof input === 'string') { if (hasLoneSurrogate(input)) throw new Error('CANONICAL_JSON_INVALID_UNICODE'); return JSON.stringify(input); }
    if (typeof input === 'number') { if (!Number.isFinite(input)) throw new Error('CANONICAL_JSON_NON_FINITE_NUMBER'); return JSON.stringify(Object.is(input, -0) ? 0 : input); }
    if (Array.isArray(input)) {
      if (seen.has(input)) throw new Error('CANONICAL_JSON_CYCLE'); seen.add(input);
      const result = `[${input.map(item => serialize(item, depth + 1)).join(',')}]`; seen.delete(input); return result;
    }
    if (!isPlainObject(input)) throw new Error('CANONICAL_JSON_NON_IJSON_VALUE');
    if (seen.has(input)) throw new Error('CANONICAL_JSON_CYCLE'); seen.add(input);
    const keys = Object.keys(input).sort();
    if (keys.some(key => ['__proto__', 'prototype', 'constructor'].includes(key) || hasLoneSurrogate(key))) throw new Error('CANONICAL_JSON_INVALID_KEY');
    const pairs = keys.map(key => {
      const item = input[key];
      if (item === undefined || typeof item === 'function' || typeof item === 'symbol' || typeof item === 'bigint') throw new Error('CANONICAL_JSON_NON_IJSON_VALUE');
      return `${JSON.stringify(key)}:${serialize(item, depth + 1)}`;
    });
    seen.delete(input); return `{${pairs.join(',')}}`;
  };
  return serialize(value);
}

function validateAgainst(value, schema, path = '$') {
  const fail = message => ({ ok: false, error: `${path}:${message}` });
  if (schema.type === 'object') {
    if (!isPlainObject(value)) return fail('expected_object');
    const keys = Object.keys(value);
    if (schema.additionalProperties === false && keys.some(key => !Object.prototype.hasOwnProperty.call(schema.properties || {}, key))) return fail('unexpected_property');
    for (const required of schema.required || []) if (!Object.prototype.hasOwnProperty.call(value, required)) return fail(`missing_${required}`);
    for (const [key, item] of Object.entries(value)) if (schema.properties?.[key]) { const result = validateAgainst(item, schema.properties[key], `${path}.${key}`); if (!result.ok) return result; }
  } else if (schema.type === 'array') {
    if (!Array.isArray(value) || (schema.maxItems !== undefined && value.length > schema.maxItems)) return fail('invalid_array');
    for (let i = 0; i < value.length; i += 1) { const result = validateAgainst(value[i], schema.items || {}, `${path}[${i}]`); if (!result.ok) return result; }
  } else if (schema.type === 'string') {
    if (typeof value !== 'string' || (schema.minLength !== undefined && value.length < schema.minLength) || (schema.maxLength !== undefined && value.length > schema.maxLength)) return fail('invalid_string');
    if (schema.pattern && !(new RegExp(schema.pattern)).test(value)) return fail('pattern_mismatch');
    if (schema.enum && !schema.enum.includes(value)) return fail('invalid_enum');
  } else if (schema.type === 'integer') {
    if (!Number.isSafeInteger(value) || (schema.minimum !== undefined && value < schema.minimum) || (schema.maximum !== undefined && value > schema.maximum)) return fail('invalid_integer');
  } else if (schema.type === 'number') {
    if (typeof value !== 'number' || !Number.isFinite(value) || (schema.minimum !== undefined && value < schema.minimum) || (schema.maximum !== undefined && value > schema.maximum)) return fail('invalid_number');
  } else if (schema.type === 'boolean' && typeof value !== 'boolean') return fail('invalid_boolean');
  else if (!['object', 'array', 'string', 'integer', 'number', 'boolean'].includes(schema.type)) return fail('unsupported_schema_type');
  return { ok: true };
}

export function validateToolProposal(toolName, args) {
  const descriptor = CONTROLLED_TOOL_REGISTRY[toolName];
  if (!descriptor) return { ok: false, code: 'TOOL_NOT_REGISTERED' };
  let canonical;
  try { canonical = rfc8785CanonicalJson(args); } catch { return { ok: false, code: 'INVALID_TOOL_ARGUMENTS' }; }
  if (encoder.encode(canonical).byteLength > descriptor.maxRequestBytes) return { ok: false, code: 'TOOL_REQUEST_TOO_LARGE' };
  const checked = validateAgainst(args, descriptor.inputSchema);
  if (!checked.ok) return { ok: false, code: 'INVALID_TOOL_ARGUMENTS', detail: checked.error };
  if (toolName === 'project-save-draft') {
    const parts = args.path.split('/');
    const safePath = args.path.startsWith('NEXUS_Artifacts/') &&
      !args.path.includes('\\') && args.path.normalize('NFC') === args.path &&
      !/[\u0000-\u001f\u007f]/.test(args.path) &&
      parts.length >= 2 && parts[0] === 'NEXUS_Artifacts' &&
      parts.every(part => part.length > 0 && part !== '.' && part !== '..' && !part.endsWith('.') && !part.endsWith(' '));
    if (!safePath) return { ok: false, code: 'WRITE_PATH_NOT_ALLOWED' };
  }
  return { ok: true, descriptor, canonicalArguments: canonical };
}

export function validateToolResult(toolName, result) {
  const descriptor = CONTROLLED_TOOL_REGISTRY[toolName];
  if (!descriptor) return { ok: false, code: 'TOOL_NOT_REGISTERED' };
  let canonical;
  try { canonical = rfc8785CanonicalJson(result); } catch { return { ok: false, code: 'INVALID_TOOL_RESULT' }; }
  if (encoder.encode(canonical).byteLength > descriptor.maxResultBytes) return { ok: false, code: 'TOOL_RESULT_TOO_LARGE' };
  const checked = validateAgainst(result, descriptor.resultSchema);
  return checked.ok ? { ok: true, canonicalResult: canonical } : { ok: false, code: 'INVALID_TOOL_RESULT', detail: checked.error };
}

const ARTIFACT_TYPES = new Set(['markdown', 'code', 'diff', 'html', 'documentation']);
const ARTIFACT_FORMATS = new Set(['text/markdown', 'text/plain', 'text/x-diff', 'text/html']);
export const MAX_ARTIFACT_BYTES = 128 * 1024;
export function validateArtifactInput(input) {
  const allowed = ['taskId', 'type', 'title', 'content', 'contentFormat', 'checkpointVersion', 'provenance'];
  if (!isPlainObject(input) || Object.keys(input).some(key => !allowed.includes(key)) || allowed.some(key => !Object.prototype.hasOwnProperty.call(input, key))) return { ok: false, code: 'INVALID_ARTIFACT_SCHEMA' };
  if (typeof input.taskId !== 'string' || !/^[a-zA-Z0-9_-]{3,160}$/.test(input.taskId) || !ARTIFACT_TYPES.has(input.type) || !ARTIFACT_FORMATS.has(input.contentFormat)) return { ok: false, code: 'INVALID_ARTIFACT_METADATA' };
  if (typeof input.title !== 'string' || !input.title.trim() || input.title.length > 160 || typeof input.content !== 'string' || !input.content.trim() || encoder.encode(input.content).byteLength > MAX_ARTIFACT_BYTES) return { ok: false, code: 'ARTIFACT_CONTENT_LIMIT' };
  if (!Number.isSafeInteger(input.checkpointVersion) || input.checkpointVersion < 1) return { ok: false, code: 'INVALID_ARTIFACT_CHECKPOINT' };
  if (!isPlainObject(input.provenance) || Object.keys(input.provenance).some(key => !['source', 'operationId', 'sourceRefs'].includes(key)) || !['agent_task_output', 'project_vault', 'user_created'].includes(input.provenance.source)) return { ok: false, code: 'INVALID_ARTIFACT_PROVENANCE' };
  if (input.provenance.operationId !== undefined && (typeof input.provenance.operationId !== 'string' || input.provenance.operationId.length > 160)) return { ok: false, code: 'INVALID_ARTIFACT_PROVENANCE' };
  if (input.provenance.sourceRefs !== undefined && (!Array.isArray(input.provenance.sourceRefs) || input.provenance.sourceRefs.length > 30 || !input.provenance.sourceRefs.every(item => typeof item === 'string' && item.length <= 500))) return { ok: false, code: 'INVALID_ARTIFACT_PROVENANCE' };
  const formatByType = { markdown: 'text/markdown', code: 'text/plain', diff: 'text/x-diff', html: 'text/html', documentation: 'text/markdown' };
  if (formatByType[input.type] !== input.contentFormat) return { ok: false, code: 'ARTIFACT_FORMAT_MISMATCH' };
  return { ok: true, bytes: encoder.encode(input.content).byteLength };
}

const DROP_CONTENT_TAGS = new Set(['script', 'style', 'iframe', 'frame', 'frameset', 'object', 'embed', 'svg', 'math', 'form', 'input', 'button', 'textarea', 'select', 'option', 'video', 'audio', 'source', 'link', 'meta', 'base', 'template', 'noscript']);
const ALLOWED_HTML_TAGS = new Set(['html', 'head', 'body', 'title', 'main', 'article', 'section', 'header', 'footer', 'div', 'span', 'p', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'ul', 'ol', 'li', 'table', 'thead', 'tbody', 'tfoot', 'tr', 'th', 'td', 'pre', 'code', 'blockquote', 'hr', 'br', 'strong', 'em', 'b', 'i', 'a', 'figure', 'figcaption']);
const VOID_TAGS = new Set(['hr', 'br']);
function escapeHtml(text) { return text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;').replaceAll("'", '&#39;'); }
/** A conservative tokenizer: malformed tags are escaped and active-content elements are dropped with their contents. */
export function sanitizeStaticHtml(html) {
  if (typeof html !== 'string' || encoder.encode(html).byteLength > MAX_ARTIFACT_BYTES) throw new Error('ARTIFACT_CONTENT_LIMIT');
  let output = ''; let index = 0; const lower = html.toLowerCase(); const blocked = [];
  while (index < html.length) {
    if (html[index] !== '<') {
      const next = html.indexOf('<', index);
      const text = html.slice(index, next < 0 ? html.length : next);
      if (blocked.length === 0) output += escapeHtml(text);
      index = next < 0 ? html.length : next;
      continue;
    }
    if (html.startsWith('<!--', index)) {
      const end = html.indexOf('-->', index + 4);
      index = end < 0 ? html.length : end + 3;
      continue;
    }
    if (html.startsWith('<!', index) || html.startsWith('<?', index)) {
      const end = html.indexOf('>', index + 2);
      index = end < 0 ? html.length : end + 1;
      continue;
    }
    const tagMatch = /^<\s*(\/?)\s*([A-Za-z][A-Za-z0-9:-]*)/.exec(html.slice(index));
    if (!tagMatch) {
      if (blocked.length === 0) output += '&lt;';
      index += 1;
      continue;
    }
    const closing = tagMatch[1] === '/';
    const tag = tagMatch[2].toLowerCase();
    let cursor = index + tagMatch[0].length; let quote = null; let end = -1;
    for (let i = cursor; i < html.length; i += 1) {
      const char = html[i];
      if (quote) { if (char === quote) quote = null; }
      else if (char === '"' || char === "'") quote = char;
      else if (char === '>') { end = i; break; }
      else if (char === '<') break;
    }
    if (end < 0) {
      if (blocked.length === 0) output += '&lt;';
      index += 1;
      continue;
    }
    const rawAttributes = html.slice(cursor, end);
    index = end + 1;
    if (DROP_CONTENT_TAGS.has(tag)) {
      if (!closing && !VOID_TAGS.has(tag)) blocked.push(tag);
      else if (closing && blocked.at(-1) === tag) blocked.pop();
      else if (closing && blocked.includes(tag)) blocked.splice(blocked.lastIndexOf(tag), 1);
      continue;
    }
    if (blocked.length > 0 || !ALLOWED_HTML_TAGS.has(tag)) continue;
    if (closing) { if (!VOID_TAGS.has(tag)) output += `</${tag}>`; continue; }
    const attrs = []; let p = 0;
    while (p < rawAttributes.length) {
      while (p < rawAttributes.length && /\s|\//.test(rawAttributes[p])) p += 1;
      const nameMatch = /^[A-Za-z_:][-A-Za-z0-9_:.]*/.exec(rawAttributes.slice(p));
      if (!nameMatch) { p += 1; continue; }
      const name = nameMatch[0].toLowerCase(); p += nameMatch[0].length;
      while (/\s/.test(rawAttributes[p] || '')) p += 1;
      let raw = '';
      if (rawAttributes[p] === '=') {
        p += 1; while (/\s/.test(rawAttributes[p] || '')) p += 1;
        const delimiter = rawAttributes[p];
        if (delimiter === '"' || delimiter === "'") {
          p += 1; const valueStart = p;
          while (p < rawAttributes.length && rawAttributes[p] !== delimiter) p += 1;
          raw = rawAttributes.slice(valueStart, p); if (rawAttributes[p] === delimiter) p += 1;
        } else {
          const valueStart = p; while (p < rawAttributes.length && !/\s|>/.test(rawAttributes[p])) p += 1;
          raw = rawAttributes.slice(valueStart, p);
        }
      }
      if (['class', 'id', 'title', 'alt', 'role', 'aria-label'].includes(name) && raw.length <= 200 && !/[<>]/.test(raw)) attrs.push(`${name}="${escapeHtml(raw)}"`);
      if (tag === 'a' && name === 'href' && /^#[A-Za-z0-9_.:-]{1,120}$/.test(raw)) attrs.push(`href="${escapeHtml(raw)}"`);
    }
    output += `<${tag}${attrs.length ? ` ${attrs.join(' ')}` : ''}>`;
  }
  return output;
}

function inlineMarkdown(value) {
  const safe = escapeHtml(value);
  return safe.replace(/`([^`]+)`/g, '<code>$1</code>').replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>').replace(/\*([^*]+)\*/g, '<em>$1</em>');
}
export function renderMarkdownToSafeHtml(markdown) {
  if (typeof markdown !== 'string' || encoder.encode(markdown).byteLength > MAX_ARTIFACT_BYTES) throw new Error('ARTIFACT_CONTENT_LIMIT');
  const lines = markdown.replace(/\r\n?/g, '\n').split('\n');
  const out = []; let inCode = false; let code = []; let list = null;
  const closeList = () => { if (list) { out.push(`</${list}>`); list = null; } };
  for (const line of lines) {
    if (line.startsWith('```')) { closeList(); if (inCode) { out.push(`<pre><code>${escapeHtml(code.join('\n'))}</code></pre>`); code = []; inCode = false; } else inCode = true; continue; }
    if (inCode) { code.push(line); continue; }
    const heading = /^(#{1,6})\s+(.+)$/.exec(line);
    const item = /^\s*[-*+]\s+(.+)$/.exec(line);
    if (heading) { closeList(); const n = heading[1].length; out.push(`<h${n}>${inlineMarkdown(heading[2])}</h${n}>`); }
    else if (item) { if (list !== 'ul') { closeList(); out.push('<ul>'); list = 'ul'; } out.push(`<li>${inlineMarkdown(item[1])}</li>`); }
    else if (!line.trim()) closeList();
    else if (/^---+$/.test(line.trim())) { closeList(); out.push('<hr>'); }
    else { closeList(); out.push(`<p>${inlineMarkdown(line)}</p>`); }
  }
  if (inCode) out.push(`<pre><code>${escapeHtml(code.join('\n'))}</code></pre>`);
  closeList(); return out.join('\n');
}
export function buildStaticArtifactDocument(html) {
  const safe = sanitizeStaticHtml(html);
  return `<!doctype html><html><head><meta charset="utf-8"><meta name="referrer" content="no-referrer"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'none'; connect-src 'none'; img-src data:; style-src 'unsafe-inline'; font-src 'none'; media-src 'none'; object-src 'none'; frame-src 'none'; form-action 'none'; base-uri 'none';"><style>body{font:15px/1.55 system-ui,sans-serif;padding:16px;color:#18212d;background:#fff}pre{white-space:pre-wrap;overflow-wrap:anywhere;background:#f3f5f8;padding:12px;border-radius:8px}table{border-collapse:collapse}td,th{border:1px solid #bbb;padding:5px}</style></head><body>${safe}</body></html>`;
}
export function buildMarkdownArtifactDocument(markdown) {
  const safe = renderMarkdownToSafeHtml(markdown);
  return `<!doctype html><html><head><meta charset="utf-8"><meta name="referrer" content="no-referrer"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'none'; connect-src 'none'; img-src 'none'; style-src 'unsafe-inline'; font-src 'none'; media-src 'none'; object-src 'none'; frame-src 'none'; form-action 'none'; base-uri 'none';"><style>body{font:15px/1.55 system-ui,sans-serif;padding:16px;color:#18212d;background:#fff}pre{white-space:pre-wrap;overflow-wrap:anywhere;background:#f3f5f8;padding:12px;border-radius:8px}code{background:#f3f5f8;padding:2px 4px}</style></head><body>${safe}</body></html>`;
}

const EVENT_TYPES = new Set(['TASK_RECEIVED', 'PLAN_PRODUCED', 'RESEARCH_SYNTHESIZED', 'TOOL_PROPOSED', 'TOOL_VALIDATED', 'APPROVAL_REQUESTED', 'APPROVAL_VERIFIED', 'APPROVAL_REJECTED', 'OPERATION_STARTED', 'OPERATION_COMPLETED', 'OPERATION_FAILED', 'OPERATION_RECOVERY_REQUIRED', 'OPERATION_RECOVERED', 'CHECKPOINT_SAVED', 'ARTIFACT_CREATED', 'ARTIFACT_VERSION_CREATED', 'FINAL_RESPONSE_PRODUCED', 'SELF_HEALING_TRANSITION']);
export function validateExecutionEvent(event) {
  const allowed = ['eventType', 'status', 'summary', 'operationId', 'toolName', 'artifactId', 'checkpointVersion', 'metadata', 'sequence', 'createdAt', 'integrity', 'selfHealingState', 'stepId', 'repairId', 'failureId', 'repairAttempt', 'iteration', 'checkpointDigest'];
  if (!isPlainObject(event) || Object.keys(event).some(key => !allowed.includes(key))) return { ok: false, code: 'INVALID_EVENT_SCHEMA' };
  if (!EVENT_TYPES.has(event.eventType) || !['proposed', 'pending', 'approved', 'rejected', 'running', 'succeeded', 'failed', 'recovered', 'committed'].includes(event.status)) return { ok: false, code: 'INVALID_EVENT_TYPE_OR_STATUS' };
  if (typeof event.summary !== 'string' || !event.summary.trim() || event.summary.length > 300 || /(?:Bearer\s+[A-Za-z0-9._~-]{16,}|(?:api[_-]?key|password|secret|token)\s*[:=])/i.test(event.summary)) return { ok: false, code: 'INVALID_EVENT_SUMMARY' };
  for (const key of ['operationId', 'toolName', 'artifactId']) if (event[key] !== undefined && event[key] !== null && (typeof event[key] !== 'string' || event[key].length > 160)) return { ok: false, code: 'INVALID_EVENT_REFERENCE' };
  if (event.checkpointVersion !== undefined && event.checkpointVersion !== null && (!Number.isSafeInteger(event.checkpointVersion) || event.checkpointVersion < 1)) return { ok: false, code: 'INVALID_EVENT_CHECKPOINT' };
  if (event.selfHealingState !== undefined && !['CREATED', 'PLANNING', 'READY', 'EXECUTING', 'INSPECTING', 'REPAIR_PROPOSED', 'REPAIR_VALIDATED', 'REPAIR_EXECUTING', 'VERIFYING', 'SUCCEEDED', 'FAILED', 'RECOVERY_REQUIRED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'].includes(event.selfHealingState)) return { ok: false, code: 'INVALID_EVENT_SELF_HEALING_STATE' };
  for (const key of ['stepId', 'repairId', 'failureId']) if (event[key] !== undefined && event[key] !== null && (typeof event[key] !== 'string' || event[key].length > 160)) return { ok: false, code: 'INVALID_EVENT_SELF_HEALING_REFERENCE' };
  for (const key of ['repairAttempt', 'iteration']) if (event[key] !== undefined && event[key] !== null && (!Number.isSafeInteger(event[key]) || event[key] < 1 || event[key] > 100)) return { ok: false, code: 'INVALID_EVENT_SELF_HEALING_COUNT' };
  if (event.checkpointDigest !== undefined && (typeof event.checkpointDigest !== 'string' || !/^[a-f0-9]{64}$/.test(event.checkpointDigest))) return { ok: false, code: 'INVALID_EVENT_CHECKPOINT_DIGEST' };
  if (event.sequence !== undefined && (!Number.isSafeInteger(event.sequence) || event.sequence < 1)) return { ok: false, code: 'INVALID_EVENT_SEQUENCE' };
  if (event.createdAt !== undefined && !Number.isSafeInteger(event.createdAt)) return { ok: false, code: 'INVALID_EVENT_TIMESTAMP' };
  if (event.integrity !== undefined && event.integrity !== 'verified') return { ok: false, code: 'INVALID_EVENT_INTEGRITY' };
  if (event.metadata !== undefined) {
    if (!isPlainObject(event.metadata) || Object.keys(event.metadata).some(key => !['permission', 'classification', 'attempt', 'resultBytes', 'checkpointVersion', 'reasonCode', 'contentFormat', 'failureClassification', 'repairAction', 'iteration', 'stepId', 'repairAttempt', 'modelCalls', 'workflowSteps', 'counterKind'].includes(key))) return { ok: false, code: 'INVALID_EVENT_METADATA' };
    for (const value of Object.values(event.metadata)) if (!(typeof value === 'string' && value.length <= 80) && !(Number.isSafeInteger(value) && value >= 0)) return { ok: false, code: 'INVALID_EVENT_METADATA' };
  }
  return { ok: true };
}


/** Strict user-visible execution envelope. It contains summaries and observable events only, never private model reasoning. */
export function validateTransparencyEnvelope(value) {
  const allowed = ['thought_summary', 'execution_trace', 'decision_summary', 'tool_proposals', 'tool_results', 'checkpoint_events', 'artifact_references', 'final_answer'];
  if (!isPlainObject(value) || Object.keys(value).some(key => !allowed.includes(key))) return { ok: false, code: 'INVALID_TRANSPARENCY_SCHEMA' };
  for (const key of ['thought_summary', 'decision_summary', 'final_answer']) {
    if (value[key] !== undefined && (typeof value[key] !== 'string' || value[key].length > 2_000 || /(?:Bearer\s+[A-Za-z0-9._~-]{16,}|(?:api[_-]?key|password|secret|token)\s*[:=])/i.test(value[key]))) return { ok: false, code: 'INVALID_TRANSPARENCY_SUMMARY' };
  }
  for (const key of ['execution_trace', 'checkpoint_events']) {
    if (value[key] !== undefined && (!Array.isArray(value[key]) || value[key].length > 200 || !value[key].every(event => validateExecutionEvent(event).ok))) return { ok: false, code: 'INVALID_TRANSPARENCY_EVENTS' };
  }
  if (value.tool_proposals !== undefined && (!Array.isArray(value.tool_proposals) || value.tool_proposals.length > 6 || !value.tool_proposals.every(item => {
    const keys = ['operationId','toolName','status','requiresApproval','checkpointVersion'];
    return isPlainObject(item) && Object.keys(item).length === keys.length && keys.every(key => Object.hasOwn(item,key)) &&
      typeof item.operationId === 'string' && item.operationId.length <= 160 && Object.hasOwn(CONTROLLED_TOOL_REGISTRY,item.toolName) &&
      ['PENDING','AUTHORIZED','RUNNING','SUCCEEDED','FAILED','RECOVERY_REQUIRED'].includes(item.status) && typeof item.requiresApproval === 'boolean' && Number.isSafeInteger(item.checkpointVersion) && item.checkpointVersion >= 1;
  }))) return { ok: false, code: 'INVALID_TRANSPARENCY_PROPOSALS' };
  if (value.tool_results !== undefined && (!Array.isArray(value.tool_results) || value.tool_results.length > 20 || !value.tool_results.every(item => {
    const keys=['operationId','toolName','status','resultDigest','checkpointVersion'];
    return isPlainObject(item) && Object.keys(item).length===keys.length && keys.every(key=>Object.hasOwn(item,key)) &&
      typeof item.operationId==='string' && item.operationId.length<=160 && Object.hasOwn(CONTROLLED_TOOL_REGISTRY,item.toolName) && item.status==='SUCCEEDED' &&
      typeof item.resultDigest==='string' && /^[a-f0-9]{64}$/.test(item.resultDigest) && Number.isSafeInteger(item.checkpointVersion) && item.checkpointVersion>=1;
  }))) return { ok: false, code: 'INVALID_TRANSPARENCY_RESULTS' };
  if (value.artifact_references !== undefined && (!Array.isArray(value.artifact_references) || value.artifact_references.length > 20 || !value.artifact_references.every(item => {
    const keys=['artifactId','title','type','version','digest','validationStatus'];
    return isPlainObject(item) && Object.keys(item).length===keys.length && keys.every(key=>Object.hasOwn(item,key)) &&
      typeof item.artifactId==='string' && /^[a-zA-Z0-9_-]{8,120}$/.test(item.artifactId) && typeof item.title==='string' && item.title.length<=160 &&
      ['markdown','code','diff','html','documentation'].includes(item.type) && Number.isSafeInteger(item.version) && item.version>=1 && typeof item.digest==='string' && /^[a-f0-9]{64}$/.test(item.digest) && item.validationStatus==='verified';
  }))) return { ok: false, code: 'INVALID_TRANSPARENCY_ARTIFACTS' };
  return { ok: true };
}
