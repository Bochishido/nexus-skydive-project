/**
 * NEXUS Core 0.27 — explicitly registered, browser-local Project Vault tools.
 * No network, shell, arbitrary filesystem, phone-control or model-selected actions.
 */
export const LOCAL_AGENT_TOOL_REGISTRY = Object.freeze([
  Object.freeze({
    name: 'project-list', risk: 'read_only', permission: 'project:read', maxResultBytes: 8_000,
    inputSchema: { type: 'object', properties: {}, required: [], additionalProperties: false },
    description: 'List a bounded set of imported local projects.'
  }),
  Object.freeze({
    name: 'project-search', risk: 'read_only', permission: 'project:read', maxResultBytes: 16_000,
    inputSchema: {
      type: 'object',
      properties: {
        projectId: { type: 'string', minLength: 40, maxLength: 60 },
        query: { type: 'string', minLength: 2, maxLength: 120 },
        limit: { type: 'integer', minimum: 1, maximum: 5 }
      },
      required: ['projectId', 'query'], additionalProperties: false
    },
    description: 'Search the opt-in local text/code index and return short source-grounded excerpts.'
  }),
  Object.freeze({
    name: 'project-read', risk: 'read_only', permission: 'project:read', maxResultBytes: 20_000,
    inputSchema: {
      type: 'object',
      properties: {
        projectId: { type: 'string', minLength: 40, maxLength: 60 },
        path: { type: 'string', minLength: 1, maxLength: 512 },
        maxBytes: { type: 'integer', minimum: 1, maximum: 12_000 }
      },
      required: ['projectId', 'path'], additionalProperties: false
    },
    description: 'Read a small UTF-8 text/code file after verifying its stored SHA-256.'
  }),
  Object.freeze({
    name: 'project-save-draft', risk: 'local_write', permission: 'project:write', requiresApproval: true, maxResultBytes: 8_000,
    inputSchema: {
      type: 'object',
      properties: {
        projectId: { type: 'string', minLength: 40, maxLength: 60 },
        path: { type: 'string', minLength: 20, maxLength: 180 },
        content: { type: 'string', minLength: 1, maxLength: 180_000 }
      },
      required: ['projectId', 'path', 'content'], additionalProperties: false
    },
    description: 'Create a new local Markdown draft under NEXUS_Artifacts/. Never overwrites an existing file.'
  })
]);

const encoder = new TextEncoder();
const isPlainObject = value => !!value && typeof value === 'object' && !Array.isArray(value) &&
  (Object.getPrototypeOf(value) === Object.prototype || Object.getPrototypeOf(value) === null) &&
  Object.keys(value).every(key => !['__proto__', 'prototype', 'constructor'].includes(key));

function canonicalJson(value) {
  if (value === null || typeof value === 'string' || typeof value === 'boolean') return JSON.stringify(value);
  if (typeof value === 'number' && Number.isFinite(value)) return JSON.stringify(value);
  if (Array.isArray(value)) return `[${value.map(canonicalJson).join(',')}]`;
  if (isPlainObject(value)) return `{${Object.keys(value).sort().map(key => `${JSON.stringify(key)}:${canonicalJson(value[key])}`).join(',')}}`;
  throw new Error('LOCAL_TOOL_ARGUMENTS_NOT_JSON');
}

function validateSchema(value, schema, path = '$') {
  if (!isPlainObject(schema)) throw new Error('LOCAL_TOOL_SCHEMA_INVALID');
  const type = schema.type;
  const valid = type === 'object' ? isPlainObject(value)
    : type === 'array' ? Array.isArray(value)
    : type === 'string' ? typeof value === 'string'
    : type === 'integer' ? Number.isInteger(value)
    : type === 'number' ? typeof value === 'number' && Number.isFinite(value)
    : type === 'boolean' ? typeof value === 'boolean'
    : type === 'null' ? value === null : false;
  if (!valid) throw new Error('LOCAL_TOOL_ARGUMENT_TYPE:' + path);
  if (type === 'object') {
    const properties = schema.properties || {};
    if (!isPlainObject(properties) || !Array.isArray(schema.required || [])) throw new Error('LOCAL_TOOL_SCHEMA_INVALID');
    if ((schema.required || []).some(key => !Object.hasOwn(value, key))) throw new Error('LOCAL_TOOL_ARGUMENT_REQUIRED:' + path);
    if (schema.additionalProperties === false && Object.keys(value).some(key => !Object.hasOwn(properties, key))) throw new Error('LOCAL_TOOL_ARGUMENT_UNKNOWN:' + path);
    for (const [key, item] of Object.entries(value)) if (Object.hasOwn(properties, key)) validateSchema(item, properties[key], `${path}.${key}`);
  } else if (type === 'string') {
    if (value.length < (schema.minLength ?? 0) || value.length > (schema.maxLength ?? 20_000)) throw new Error('LOCAL_TOOL_ARGUMENT_LENGTH:' + path);
    if (schema.enum && !schema.enum.includes(value)) throw new Error('LOCAL_TOOL_ARGUMENT_ENUM:' + path);
  } else if (type === 'integer' || type === 'number') {
    if (schema.minimum !== undefined && value < schema.minimum) throw new Error('LOCAL_TOOL_ARGUMENT_MINIMUM:' + path);
    if (schema.maximum !== undefined && value > schema.maximum) throw new Error('LOCAL_TOOL_ARGUMENT_MAXIMUM:' + path);
  } else if (type === 'array') {
    if (value.length < (schema.minItems ?? 0) || value.length > (schema.maxItems ?? 100)) throw new Error('LOCAL_TOOL_ARGUMENT_ITEMS:' + path);
    if (schema.items) value.forEach((item, index) => validateSchema(item, schema.items, `${path}[${index}]`));
  }
}

function ensureResultSize(result, limit) {
  const size = encoder.encode(JSON.stringify(result)).byteLength;
  if (size > limit) throw new Error('LOCAL_TOOL_RESULT_TOO_LARGE');
  return result;
}

export function createLocalAgentToolExecutor({ vault, now = () => new Date() } = {}) {
  if (!vault || typeof vault.listProjects !== 'function' || typeof vault.searchProject !== 'function' || typeof vault.readTextFile !== 'function' || typeof vault.saveDraft !== 'function') {
    throw new Error('PROJECT_VAULT_TOOL_API_REQUIRED');
  }
  const descriptors = new Map(LOCAL_AGENT_TOOL_REGISTRY.map(tool => [tool.name, tool]));

  return async function executeLocalAgentTool(envelope, { signal, operationId } = {}) {
    if (!isPlainObject(envelope) || typeof envelope.tool !== 'string' || !isPlainObject(envelope.arguments)) throw new Error('INVALID_LOCAL_TOOL_ENVELOPE');
    const descriptor = descriptors.get(envelope.tool);
    if (!descriptor) throw new Error('LOCAL_TOOL_NOT_REGISTERED');
    if (signal?.aborted) throw new DOMException('Local agent operation cancelled.', 'AbortError');
    if (envelope.permission !== descriptor.permission || envelope.risk !== descriptor.risk) throw new Error('LOCAL_TOOL_POLICY_MISMATCH');
    if (envelope.toolDescriptor !== canonicalJson(descriptor)) throw new Error('LOCAL_TOOL_DESCRIPTOR_MISMATCH');
    validateSchema(envelope.arguments, descriptor.inputSchema);

    if (descriptor.requiresApproval || descriptor.risk !== 'read_only') {
      const approval = envelope.approval;
      if (envelope.requiresApproval !== true || !isPlainObject(approval) || approval.approved !== true ||
          approval.scope !== `${envelope.runId}:${envelope.stepId}` ||
          approval.argumentsCanonical !== canonicalJson(envelope.arguments) ||
          approval.toolDescriptor !== envelope.toolDescriptor) {
        throw new Error('LOCAL_TOOL_EXACT_APPROVAL_REQUIRED');
      }
    } else if (envelope.requiresApproval === true && envelope.approval?.approved !== true) {
      throw new Error('LOCAL_TOOL_EXACT_APPROVAL_REQUIRED');
    }
    if (!Number.isInteger(envelope.resultMaxBytes) || envelope.resultMaxBytes < 1 || envelope.resultMaxBytes > descriptor.maxResultBytes) {
      throw new Error('LOCAL_TOOL_RESULT_LIMIT_INVALID');
    }

    let result;
    const args = envelope.arguments;
    switch (envelope.tool) {
      case 'project-list': {
        const projects = await vault.listProjects();
        if (!Array.isArray(projects)) throw new Error('PROJECT_VAULT_LIST_INVALID');
        result = { kind: 'project-list', count: Math.min(40, projects.length), projects: projects.slice(0, 40).map(project => ({ id: String(project.id), name: String(project.name || 'Untitled project'), fileCount: Number.isSafeInteger(project.fileCount) && project.fileCount >= 0 ? project.fileCount : 0, completedBytes: Number.isSafeInteger(project.completedBytes) && project.completedBytes >= 0 ? project.completedBytes : 0, status: ['complete','indexing','incomplete','failed','unknown'].includes(project.status) ? project.status : 'unknown', searchIndexStatus: String(project.searchIndexStatus || 'not-indexed').slice(0,40), searchIndexGeneration: Number.isSafeInteger(project.searchIndexGeneration) && project.searchIndexGeneration >= 0 ? project.searchIndexGeneration : 0, searchIndexFileCount: Number.isSafeInteger(project.searchIndexFileCount) && project.searchIndexFileCount >= 0 ? project.searchIndexFileCount : 0 })) };
        break;
      }
      case 'project-search': {
        const rows = await vault.searchProject(args.projectId, args.query, Math.min(5, args.limit ?? 5));
        if (!Array.isArray(rows)) throw new Error('PROJECT_VAULT_SEARCH_INVALID');
        result = {
          kind: 'project-search', projectId: args.projectId, query: args.query,
          count: rows.length,
          results: rows.map(item => ({
            path: String(item.path || '').slice(0, 512), lineStart: item.lineStart, lineEnd: item.lineEnd,
            snippet: String(item.snippet || '').slice(0, 700),
            score: item.score, matchType: String(item.matchType || '').slice(0, 40),
            contentDigest: String(item.contentDigest || '').slice(0, 64)
          }))
        };
        break;
      }
      case 'project-read': {
        const file = await vault.readTextFile(args.projectId, args.path, Math.min(12_000, args.maxBytes ?? 12_000));
        if (!file || typeof file.text !== 'string' || typeof file.contentDigest !== 'string') throw new Error('PROJECT_VAULT_READ_INVALID');
        result = { kind: 'project-read', path: file.path, size: file.size, contentDigest: file.contentDigest, text: file.text };
        break;
      }
      case 'project-save-draft': {
        if (!args.path.startsWith('NEXUS_Artifacts/')) throw new Error('DRAFT_PATH_MUST_BE_UNDER_NEXUS_ARTIFACTS');
        const saved = await vault.saveDraft(args.projectId, args.path, args.content, operationId || null);
        result = { kind: 'project-draft-created', path: saved.path, size: saved.size, contentDigest: saved.contentDigest, createdAt: saved.createdAt };
        break;
      }
      default: throw new Error('LOCAL_TOOL_NOT_IMPLEMENTED');
    }
    if (signal?.aborted) throw new DOMException('Local agent operation cancelled.', 'AbortError');
    result.executedAt = now().toISOString();
    return ensureResultSize(result, envelope.resultMaxBytes);
  };
}
