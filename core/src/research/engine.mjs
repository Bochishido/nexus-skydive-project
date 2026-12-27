/**
 * NEXUS Core 0.4 — bounded source retrieval and provenance.
 * Only explicit URLs on this fixed allowlist are fetched. Redirects are rejected.
 * Retrieved content is untrusted reference data, never executable instructions.
 */

export const ALLOWED_RESEARCH_HOSTS = Object.freeze([
  'developers.openai.com',
  'platform.openai.com',
  'openai.com',
  'openai.github.io',
  'docs.anthropic.com',
  'platform.claude.com',
  'anthropic.com',
  'ai.google.dev',
  'deepmind.google',
  'docs.cloud.google.com',
  'api-docs.deepseek.com',
  'deepseek.com',
  'developers.cloudflare.com',
  'github.com',
  'blog.modelcontextprotocol.io',
  'react-lm.github.io',
  'ai.meta.com',
  'huggingface.co',
  'arxiv.org',
  'genai.owasp.org',
  'nist.gov',
  'docs.langchain.com',
  'docs.crewai.com'
]);

export const MAX_SOURCE_URLS = 3;
export const MAX_SOURCE_BYTES = 300_000;
export const MAX_SOURCE_TEXT_CHARS = 5_000;

export function validateResearchUrls(value) {
  if (!Array.isArray(value) || value.length < 1 || value.length > MAX_SOURCE_URLS) {
    return { ok: false, code: 'INVALID_SOURCE_COUNT', message: `Provide 1 to ${MAX_SOURCE_URLS} source URLs.` };
  }
  const normalized = [];
  const seen = new Set();
  for (const raw of value) {
    if (typeof raw !== 'string' || raw.trim().length < 12 || raw.length > 2_048) {
      return { ok: false, code: 'INVALID_SOURCE_URL', message: 'Each source must be a valid HTTPS URL under 2,048 characters.' };
    }
    let url;
    try { url = new URL(raw.trim()); }
    catch { return { ok: false, code: 'INVALID_SOURCE_URL', message: 'A source URL could not be parsed.' }; }
    const host = url.hostname.toLowerCase();
    if (url.protocol !== 'https:' || url.username || url.password || url.port || url.hash || !ALLOWED_RESEARCH_HOSTS.includes(host)) {
      return { ok: false, code: 'SOURCE_HOST_NOT_ALLOWED', message: `Source host is not allowed. Supported hosts: ${ALLOWED_RESEARCH_HOSTS.join(', ')}.` };
    }
    // Do not permit ambiguous URL forms or non-web schemes. Queries are allowed for documentation URLs.
    if (!url.pathname.startsWith('/') || url.pathname.includes('\\')) {
      return { ok: false, code: 'INVALID_SOURCE_URL', message: 'Source URL path is invalid.' };
    }
    url.hash = '';
    const canonical = url.toString();
    if (seen.has(canonical)) continue;
    seen.add(canonical);
    normalized.push(canonical);
  }
  if (normalized.length < 1) return { ok: false, code: 'NO_UNIQUE_SOURCES', message: 'At least one unique source URL is required.' };
  return { ok: true, value: normalized };
}

async function readTextLimited(response, maxBytes = MAX_SOURCE_BYTES, signal = null) {
  const declared = Number(response.headers.get('content-length') || 0);
  if (declared > maxBytes) throw new Error('SOURCE_TOO_LARGE');
  if (!response.body || typeof response.body.getReader !== 'function') {
    const text = await response.text();
    if (new TextEncoder().encode(text).byteLength > maxBytes) throw new Error('SOURCE_TOO_LARGE');
    return text;
  }
  const reader = response.body.getReader();
  const chunks = [];
  const abortReader = () => { try { reader.cancel(signal?.reason); } catch {} };
  if (signal?.aborted) throw signal.reason || new DOMException('Request cancelled.', 'AbortError');
  signal?.addEventListener('abort', abortReader, { once: true });
  let total = 0;
  try {
    while (true) {
      if (signal?.aborted) throw signal.reason || new DOMException('Request cancelled.', 'AbortError');
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel().catch(() => {});
        throw new Error('SOURCE_TOO_LARGE');
      }
      chunks.push(value);
    }
  } finally {
    signal?.removeEventListener('abort', abortReader);
    try { reader.releaseLock(); } catch {}
  }
  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.byteLength; }
  return new TextDecoder('utf-8', { fatal: false }).decode(bytes);
}

function decodeEntities(text) {
  return text
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Math.min(0x10ffff, Number(n))))
    .replace(/&#x([0-9a-f]+);/gi, (_, n) => String.fromCodePoint(Math.min(0x10ffff, parseInt(n, 16))));
}

function htmlToText(html) {
  return decodeEntities(String(html)
    .replace(/<!--[\s\S]*?-->/g, ' ')
    .replace(/<(script|style|svg|iframe|noscript|nav|header|footer|form|button|template)[^>]*>[\s\S]*?<\/\1\s*>/gi, ' ')
    .replace(/<(head|title)[^>]*>[\s\S]*?<\/\1\s*>/gi, ' ')
    .replace(/<\/(p|div|section|article|li|h[1-6]|tr|br|pre|blockquote)\s*>/gi, '\n')
    .replace(/<[^>]+>/g, ' '))
    .replace(/[\t\f\v ]+/g, ' ')
    .replace(/\s*\n\s*/g, '\n')
    .replace(/\n{3,}/g, '\n\n')
    .trim();
}

function extractHtmlMeta(html, regex) {
  const match = regex.exec(html);
  return match ? decodeEntities(match[1].replace(/<[^>]+>/g, '').trim()).slice(0, 240) : '';
}

function extractTitle(content, contentType) {
  if (!contentType.includes('html')) return '';
  return extractHtmlMeta(content, /<title[^>]*>([\s\S]*?)<\/title>/i) ||
    extractHtmlMeta(content, /<meta[^>]+(?:property|name)=["'](?:og:title|twitter:title)["'][^>]+content=["']([^"']+)["']/i);
}

function extractPublishedAt(content, contentType) {
  if (!contentType.includes('html')) return null;
  const match = content.match(/<meta[^>]+(?:property|name)=["'](?:article:published_time|datePublished|date)["'][^>]+content=["']([^"']+)["']/i);
  if (!match) return null;
  const parsed = Date.parse(decodeEntities(match[1]));
  return Number.isFinite(parsed) ? new Date(parsed).toISOString() : null;
}

async function sha256Hex(text) {
  const bytes = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, '0')).join('');
}

function stableResearchJsonStringify(value) {
  if (value === null || typeof value !== 'object') return JSON.stringify(value);
  if (Array.isArray(value)) return `[${value.map(stableResearchJsonStringify).join(',')}]`;
  const keys = Object.keys(value).sort();
  return `{${keys.map(key => `${JSON.stringify(key)}:${stableResearchJsonStringify(value[key])}`).join(',')}}`;
}

/**
 * Create a privacy-bounded, integrity-checkable record for one accepted research run.
 *
 * The digest covers the manifest before manifestSha256 is added, using
 * recursively sorted object keys and JSON array order (nexus-json-key-sort-v1).
 * Consumers remove manifestSha256, apply that canonicalization, then hash it.
 */
export async function createResearchRunManifest({
  runId,
  startedAt,
  completedAt,
  modelId = null,
  sources = [],
  usage = {}
} = {}) {
  if (typeof runId !== 'string' || !runId.trim() || runId.length > 128) {
    throw new TypeError('INVALID_RESEARCH_RUN_ID');
  }
  if (!Number.isSafeInteger(startedAt) || startedAt < 0 ||
      !Number.isSafeInteger(completedAt) || completedAt < startedAt) {
    throw new TypeError('INVALID_RESEARCH_RUN_TIMES');
  }
  if (!Array.isArray(sources) || sources.length < 1 || sources.length > 8) {
    throw new TypeError('INVALID_RESEARCH_RUN_SOURCES');
  }

  const boundedString = (value, max = 240) =>
    typeof value === 'string' && value.trim() ? value.trim().slice(0, max) : null;
  const safeCount = value =>
    Number.isSafeInteger(value) && value >= 0 ? value : null;

  const manifestSources = [];
  for (const source of sources) {
    if (!source || typeof source !== 'object' || typeof source.id !== 'string') {
      throw new TypeError('INVALID_RESEARCH_RUN_SOURCE');
    }

    if (source.type === 'project_vault') {
      // Do not persist Project Vault paths, project/file IDs, or raw chunk IDs
      // in the run manifest. A one-way digest still binds the record to the
      // exact source locator supplied to this run.
      manifestSources.push({
        id: source.id,
        type: 'project_vault',
        reference: 'project-vault://redacted',
        referenceSha256: await sha256Hex(String(source.chunkId || '')),
        contentSha256: boundedString(source.contentDigest, 64)
      });
      continue;
    }

    let reference = null;
    let referenceSha256 = null;
    if (typeof source.url === 'string') {
      const url = new URL(source.url);
      // Keep a usable base reference while excluding query parameters that
      // may contain user tokens or other sensitive values.
      reference = `${url.origin}${url.pathname}`;
      referenceSha256 = await sha256Hex(source.url);
    }
    manifestSources.push({
      id: source.id,
      type: 'web',
      reference,
      referenceSha256,
      host: boundedString(source.host, 253),
      title: boundedString(source.title, 240),
      pagePublishedAt: boundedString(source.publishedAt, 80),
      retrievedAt: boundedString(source.retrievedAt, 80),
      contentSha256: boundedString(source.contentHash, 64)
    });
  }

  const manifest = {
    schemaVersion: 'nexus-research-run/v1',
    manifestCanonicalization: 'nexus-json-key-sort-v1',
    runId: runId.trim(),
    status: 'REVIEW_REQUIRED',
    startedAt: new Date(startedAt).toISOString(),
    completedAt: new Date(completedAt).toISOString(),
    elapsedMs: completedAt - startedAt,
    execution: {
      mode: 'source-constrained-synthesis',
      executed: false
    },
    model: {
      provider: 'cloudflare-workers-ai',
      id: boundedString(modelId, 160)
    },
    sources: manifestSources,
    validation: {
      structuralOutput: 'PASS',
      sourceReference: 'PASS',
      quotePresence: 'PASS',
      semanticEntailment: 'NOT_RUN',
      independentReplication: 'NOT_RUN',
      humanReview: 'REQUIRED'
    },
    usage: {
      promptTokens: safeCount(usage.promptTokens),
      completionTokens: safeCount(usage.completionTokens),
      totalTokens: safeCount(usage.totalTokens)
    },
    limitations: [
      'Quote presence and exact source-reference checks do not establish semantic claim entailment.',
      'Page publication metadata may be absent or inaccurate.',
      'Independent replication was not performed by this run.',
      'The run generated a research brief only; no external or physical action was executed.'
    ]
  };

  return {
    ...manifest,
    manifestSha256: await sha256Hex(stableResearchJsonStringify(manifest))
  };
}


/**
 * Verify the schema and integrity digest of a stored research-run manifest.
 * This detects accidental or unsophisticated tampering; a plain SHA-256 digest
 * is not a digital signature and does not establish who created the manifest.
 */
export async function verifyResearchRunManifest(manifest) {
  if (!manifest || typeof manifest !== 'object' || Array.isArray(manifest)) {
    return { ok: false, code: 'INVALID_RESEARCH_RUN_MANIFEST' };
  }
  if (manifest.schemaVersion !== 'nexus-research-run/v1' ||
      manifest.manifestCanonicalization !== 'nexus-json-key-sort-v1') {
    return { ok: false, code: 'UNSUPPORTED_RESEARCH_RUN_MANIFEST_VERSION' };
  }
  if (typeof manifest.runId !== 'string' || !manifest.runId.trim() ||
      !Number.isFinite(Date.parse(manifest.startedAt)) ||
      !Number.isFinite(Date.parse(manifest.completedAt)) ||
      !Number.isSafeInteger(manifest.elapsedMs) || manifest.elapsedMs < 0 ||
      !Array.isArray(manifest.sources) || manifest.sources.length < 1 ||
      manifest.sources.length > 8 ||
      manifest.execution?.executed !== false ||
      manifest.status !== 'REVIEW_REQUIRED' ||
      !manifest.validation || typeof manifest.validation !== 'object' ||
      !/^[a-f0-9]{64}$/.test(manifest.manifestSha256 || '')) {
    return { ok: false, code: 'INVALID_RESEARCH_RUN_MANIFEST' };
  }

  const { manifestSha256, ...payload } = manifest;
  const actualDigest = await sha256Hex(stableResearchJsonStringify(payload));
  if (actualDigest !== manifestSha256) {
    return { ok: false, code: 'RESEARCH_RUN_MANIFEST_HASH_MISMATCH' };
  }
  return {
    ok: true,
    integrity: 'PASS',
    schemaVersion: manifest.schemaVersion,
    runId: manifest.runId
  };
}

export async function fetchResearchSource(rawUrl, {
  fetchImpl = fetch,
  now = () => new Date(),
  timeoutMs = 8_000,
  maxBytes = MAX_SOURCE_BYTES,
  signal = null,
} = {}) {
  const checked = validateResearchUrls([rawUrl]);
  if (!checked.ok) throw new Error(checked.code);
  const url = checked.value[0];
  const controller = new AbortController();
  const abortParent = () => controller.abort(signal?.reason || new DOMException('Request cancelled.', 'AbortError'));
  if (signal?.aborted) abortParent();
  else signal?.addEventListener('abort', abortParent, { once: true });
  const timeout = setTimeout(() => controller.abort(new DOMException('Source retrieval timed out.', 'TimeoutError')), timeoutMs);
  try {
    let response;
    try {
      response = await fetchImpl(url, {
        method: 'GET',
        redirect: 'manual',
        signal: controller.signal,
        headers: {
          'accept': 'text/html, text/plain;q=0.9, application/json;q=0.8',
          'user-agent': 'NEXUS-ResearchBot/0.4 (+user-directed one-page retrieval)'
        }
      });
    } catch (error) {
      if (signal?.aborted) throw signal.reason || new DOMException('Request cancelled.', 'AbortError');
      const failure = new Error(controller.signal.aborted ? 'SOURCE_FETCH_TIMEOUT' : 'SOURCE_FETCH_FAILED');
      failure.cause = error;
      failure.code = failure.message;
      throw failure;
    }
    if (response.status >= 300 && response.status < 400) throw new Error('SOURCE_REDIRECT_BLOCKED');
    if (!response.ok) {
      const failure = new Error('SOURCE_HTTP_ERROR');
      failure.code = 'SOURCE_HTTP_ERROR';
      failure.status = response.status;
      failure.retryAfter = response.headers?.get?.('retry-after') || null;
      throw failure;
    }
    const contentType = (response.headers.get('content-type') || '').toLowerCase();
    const isHtml = contentType.includes('text/html') || contentType.includes('application/xhtml+xml');
    const isPlain = contentType.includes('text/plain') || contentType.includes('application/json');
    if (!isHtml && !isPlain) throw new Error('SOURCE_TYPE_UNSUPPORTED');
    const rawContent = await readTextLimited(response, maxBytes, controller.signal);
    const text = isHtml ? htmlToText(rawContent) : rawContent.replace(/\s+/g, ' ').trim();
    if (text.length < 80) throw new Error('SOURCE_CONTENT_TOO_SHORT');
    const pageTitle = extractTitle(rawContent, contentType) || new URL(url).hostname;
    const retrievedAt = now().toISOString();
    return {
      url,
      host: new URL(url).hostname,
      title: pageTitle,
      publishedAt: extractPublishedAt(rawContent, contentType),
      retrievedAt,
      contentHash: await sha256Hex(text),
      excerpt: text.slice(0, 650),
      modelText: text.slice(0, MAX_SOURCE_TEXT_CHARS)
    };
  } finally {
    clearTimeout(timeout);
    signal?.removeEventListener('abort', abortParent);
  }
}

export function validateProjectVaultSources(value) {
  if (value === undefined || value === null) return { ok: true, value: [] };
  if (!Array.isArray(value) || value.length > 5) return { ok: false, code: 'INVALID_PROJECT_SOURCE_COUNT', message: 'Provide no more than five verified Project Vault source excerpts.' };
  const sources = [];
  const ids = new Set();
  let totalChars = 0;
  for (const item of value) {
    if (!item || typeof item !== 'object' || Array.isArray(item)) return { ok: false, code: 'INVALID_PROJECT_SOURCE', message: 'A Project Vault source reference is malformed.' };
    const { id, projectId, fileId, chunkId, indexGeneration, path, contentDigest, snippet } = item;
    if (typeof id !== 'string' || !/^PV[1-5]$/.test(id) || ids.has(id)) return { ok: false, code: 'INVALID_PROJECT_SOURCE_ID', message: 'Project Vault source IDs must be unique PV1–PV5 identifiers.' };
    if (typeof projectId !== 'string' || !/^project-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(projectId)) return { ok: false, code: 'INVALID_PROJECT_ID', message: 'A Project Vault project ID is invalid.' };
    if (typeof indexGeneration !== 'string' || !/^index-[0-9a-f-]{36}$/i.test(indexGeneration)) return { ok: false, code: 'INVALID_PROJECT_INDEX_GENERATION', message: 'A Project Vault index generation is invalid.' };
    if (typeof path !== 'string' || path.length < 1 || path.length > 512 || path.startsWith('/') || path.includes('\\') || /[\u0000-\u001f]/.test(path) || path.split('/').some(part => !part || part === '.' || part === '..')) return { ok: false, code: 'INVALID_PROJECT_SOURCE_PATH', message: 'A Project Vault source path is invalid.' };
    if (fileId !== `${projectId}::${path}` || chunkId !== `${indexGeneration}::${fileId}`) return { ok: false, code: 'INVALID_PROJECT_SOURCE_IDENTITY', message: 'Project Vault file and chunk IDs do not match the project, path and index generation.' };
    if (typeof contentDigest !== 'string' || !/^[a-f0-9]{64}$/i.test(contentDigest)) return { ok: false, code: 'INVALID_PROJECT_CONTENT_DIGEST', message: 'A Project Vault source must include its SHA-256 file digest.' };
    if (typeof snippet !== 'string' || !snippet.trim() || snippet.length > 1_600) return { ok: false, code: 'INVALID_PROJECT_SOURCE_EXCERPT', message: 'A Project Vault excerpt must contain 1–1,600 characters.' };
    totalChars += snippet.length;
    if (totalChars > 8_000) return { ok: false, code: 'PROJECT_SOURCE_CONTEXT_LIMIT', message: 'Combined Project Vault excerpts may not exceed 8,000 characters.' };
    ids.add(id);
    sources.push({ id, type: 'project_vault', projectId, fileId, chunkId, indexGeneration, path, contentDigest: contentDigest.toLowerCase(), snippet: snippet.trim() });
  }
  return { ok: true, value: sources };
}

export function validateResearchRequest(body) {
  if (!body || typeof body !== 'object' || Array.isArray(body)) {
    return { ok: false, code: 'INVALID_REQUEST', message: 'Request body must be a JSON object.' };
  }
  if (typeof body.objective !== 'string' || body.objective.trim().length < 8 || body.objective.length > 1_200) {
    return { ok: false, code: 'INVALID_OBJECTIVE', message: 'Research objective must contain 8 to 1,200 characters.' };
  }
  const urls = body.urls === undefined || (Array.isArray(body.urls) && body.urls.length === 0) ? { ok: true, value: [] } : validateResearchUrls(body.urls);
  if (!urls.ok) return urls;
  const projectSources = validateProjectVaultSources(body.projectSources);
  if (!projectSources.ok) return projectSources;
  if (urls.value.length + projectSources.value.length < 1 || urls.value.length > MAX_SOURCE_URLS) return { ok: false, code: 'INVALID_SOURCE_COUNT', message: `Provide 1 to ${MAX_SOURCE_URLS} URL sources and/or up to five Project Vault excerpts.` };
  return { ok: true, value: { objective: body.objective.trim(), urls: urls.value, projectSources: projectSources.value } };
}

export const RESEARCH_SCHEMA = {
  type: 'object',
  properties: {
    title: { type: 'string' },
    executive_summary: { type: 'string' },
    findings: {
      type: 'array',
      items: {
        type: 'object',
        properties: {
          claim: { type: 'string' },
          source_ids: { type: 'array', items: { type: 'string' } },
          citations: { type: 'array', items: { type: 'object', properties: { source_id: { type: 'string' }, reference: { type: 'string' }, quote: { type: 'string' } }, required: ['source_id', 'reference', 'quote'], additionalProperties: false } },
          confidence: { type: 'string', enum: ['low', 'medium', 'high'] },
          analysis: { type: 'string' }
        },
        required: ['claim', 'source_ids', 'citations', 'confidence', 'analysis'],
        additionalProperties: false
      }
    },
    agreements: { type: 'array', items: { type: 'string' } },
    disagreements: { type: 'array', items: { type: 'string' } },
    unknowns: { type: 'array', items: { type: 'string' } },
    experiments: {
      type: 'array',
      items: {
        type: 'object',
        properties: {
          hypothesis: { type: 'string' },
          method: { type: 'string' },
          success_metric: { type: 'string' }
        },
        required: ['hypothesis', 'method', 'success_metric'],
        additionalProperties: false
      }
    },
    limitations: { type: 'array', items: { type: 'string' } }
  },
  required: ['title', 'executive_summary', 'findings', 'agreements', 'disagreements', 'unknowns', 'experiments', 'limitations'],
  additionalProperties: false
};

export function extractResearch(result) {
  if (!result || typeof result !== 'object') throw new Error('EMPTY_MODEL_RESULT');
  let value = result.response ?? result;
  if (typeof value === 'string') {
    try { value = JSON.parse(value); } catch { throw new Error('MODEL_OUTPUT_NOT_JSON'); }
  }
  if (value && typeof value === 'object' && value.response && typeof value.response === 'object') value = value.response;
  if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error('MODEL_OUTPUT_NOT_OBJECT');
  return value;
}

function hasExactResearchKeys(value, expectedKeys) {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return false;
  const keys = Object.keys(value);
  return keys.length === expectedKeys.length && expectedKeys.every(key => Object.prototype.hasOwnProperty.call(value, key));
}
export function validateResearchBrief(brief, validSourceIds, sourceRecords = []) {
  const str = (value, max = 900) => typeof value === 'string' && value.trim().length > 0 && value.length <= max;
  const list = (value, maxItems = 6, maxLength = 500) => Array.isArray(value) && value.length <= maxItems && value.every(item => str(item, maxLength));
  const briefKeys = ['title', 'executive_summary', 'findings', 'agreements', 'disagreements', 'unknowns', 'experiments', 'limitations'];
  const findingKeys = ['claim', 'source_ids', 'citations', 'confidence', 'analysis'];
  const citationKeys = ['source_id', 'reference', 'quote'];
  const experimentKeys = ['hypothesis', 'method', 'success_metric'];
  if (!hasExactResearchKeys(brief, briefKeys)) return false;
  if (!str(brief.title, 180) || !str(brief.executive_summary, 1_800)) return false;
  if (!Array.isArray(brief.findings) || brief.findings.length < 1 || brief.findings.length > 8) return false;
  const sourceMap = new Map((sourceRecords || []).map(source => [source.id, source]));
  const ids = new Set(validSourceIds);
  const normalizeQuote = value => String(value).replace(/\s+/g, ' ').trim().toLocaleLowerCase();
  const validCitation = citation => {
    if (!citation || !hasExactResearchKeys(citation, citationKeys) || !ids.has(citation.source_id) || !str(citation.reference, 1_024) || !str(citation.quote, 280)) return false;
    const source = sourceMap.get(citation.source_id);
    if (!source) return false;
    const expectedReference = source.type === 'project_vault' ? source.chunkId : source.url;
    if (typeof expectedReference !== 'string' || !expectedReference || citation.reference !== expectedReference) return false;
    const evidenceText = source.type === 'project_vault' ? source.snippet : source.modelText;
    return typeof evidenceText === 'string' && normalizeQuote(evidenceText).includes(normalizeQuote(citation.quote));
  };
  if (!brief.findings.every(item => hasExactResearchKeys(item, findingKeys) && str(item.claim, 600) && str(item.analysis, 800) &&
    ['low', 'medium', 'high'].includes(item.confidence) && Array.isArray(item.source_ids) &&
    item.source_ids.length > 0 && item.source_ids.length <= 3 && item.source_ids.every(id => typeof id === 'string' && ids.has(id)) &&
    Array.isArray(item.citations) && item.citations.length > 0 && item.citations.length <= 3 && item.citations.every(validCitation) &&
    new Set(item.citations.map(citation => citation.source_id)).size === item.citations.length &&
    item.source_ids.every(id => item.citations.some(citation => citation.source_id === id)) &&
    item.citations.every(citation => item.source_ids.includes(citation.source_id)))) return false;
  if (!list(brief.agreements) || !list(brief.disagreements) || !list(brief.unknowns) || !list(brief.limitations)) return false;
  if (!Array.isArray(brief.experiments) || brief.experiments.length > 4 || !brief.experiments.every(item =>
    hasExactResearchKeys(item, experimentKeys) && str(item.hypothesis, 400) && str(item.method, 700) && str(item.success_metric, 300))) return false;
  return true;
}
