import { canonicalJson, sha256Hex, hmacSha256Hex, verifyHmacSha256 } from '../../../src/crypto/integrity.mjs';
import { rfc8785CanonicalJson, validateToolProposal, validateToolResult, validateArtifactInput, validateExecutionEvent } from '../../../src/gateway/controlled-tool-gateway.mjs';
import { SELF_HEALING_LIMITS, SELF_HEALING_STATES, SELF_HEALING_TRANSITIONS, validateRepairProposal } from '../../../src/runtime/self-healing-engine.mjs';

/**
 * NEXUS Core 0.33.2 — SQLite-backed, single-shard control plane with bounded self-healing history.
 * All global task, budget, circuit-breaker and emergency-stop mutations are
 * serialized by the Durable Object and committed synchronously in SQLite.
 */
const JSON_HEADERS = { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' };
const CONTROL_OBJECT_NAME = 'nexus-global-control-plane';
const DEFAULT_TASK_TOKEN_BUDGET = 12_000;
const DEFAULT_GLOBAL_TOKEN_BUDGET = 100_000;
const DEFAULT_GLOBAL_CONCURRENCY = 2;
const DEFAULT_PRINCIPAL_CONCURRENCY = 2;
const DEFAULT_TASK_TIMEOUT_MS = 10 * 60_000;
const DEFAULT_TASK_LEASE_MS = 30 * 60_000;
const DEFAULT_BUDGET_WINDOW_MS = 24 * 60 * 60_000;

function numberEnv(value, fallback, { min = 1, max = Number.MAX_SAFE_INTEGER } = {}) {
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed >= min && parsed <= max ? Math.floor(parsed) : fallback;
}
function moneyEnv(value) {
  if (value === undefined || value === null || value === '') return null;
  const parsed = Number(value);
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : null;
}
function json(data, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: JSON_HEADERS });
}
function sqlRows(cursor) {
  return typeof cursor?.toArray === 'function' ? cursor.toArray() : Array.from(cursor || []);
}
function safeTaskId(value) {
  return typeof value === 'string' && /^[a-zA-Z0-9_-]{3,160}$/.test(value);
}
function sqlNumber(value, fallback = 0) {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : fallback;
}

const DURABLE_TASK_SCHEMA = 'nexus-durable-task-0.30';
const MAX_DURABLE_TASKS = 100;
const MAX_TASK_PAYLOAD_BYTES = 16 * 1024;
const MAX_CHECKPOINT_BYTES = 32 * 1024;
const MAX_CHECKPOINTS_PER_TASK = 48;
const MAX_HISTORY_PER_TASK = 500;
const MAX_OPERATIONS_PER_TASK = 24;
const MAX_MEMORY_AUDIT_EVENTS = 5_000;
const DURABLE_TASK_RETENTION_MS = 30 * 24 * 60 * 60_000;
const MAX_MEMORY_ENTRIES = 80;
const MAX_MEMORY_ITEM_BYTES = 2 * 1024;
const MAX_MEMORY_TOTAL_BYTES = 12 * 1024;
const MAX_MEMORY_CONTEXT_TOKENS = 600;
const MAX_MEMORY_CONTEXT_BYTES = MAX_MEMORY_CONTEXT_TOKENS;
const ALLOWED_MEMORY_SOURCE_HOSTS = new Set([
  'developers.openai.com', 'platform.openai.com', 'openai.com', 'openai.github.io',
  'docs.anthropic.com', 'platform.claude.com', 'anthropic.com', 'ai.google.dev',
  'deepmind.google', 'docs.cloud.google.com', 'api-docs.deepseek.com', 'deepseek.com',
  'developers.cloudflare.com', 'github.com', 'blog.modelcontextprotocol.io',
  'react-lm.github.io', 'ai.meta.com', 'huggingface.co', 'arxiv.org',
  'genai.owasp.org', 'nist.gov', 'docs.langchain.com', 'docs.crewai.com',
]);
const encoder = new TextEncoder();

function byteLength(value) { return encoder.encode(typeof value === 'string' ? value : canonicalJson(value)).byteLength; }
function parseJson(value, fallback = null) { try { return JSON.parse(value); } catch { return fallback; } }
function validMemoryKind(value) { return ['preference', 'context', 'memory'].includes(value); }
function safeOperationKey(value) { return typeof value === 'string' && /^[a-zA-Z0-9._:-]{1,128}$/.test(value); }
function safeDurableTaskId(value) { return safeTaskId(value); }

async function readBoundedRequestText(request, maxBytes) {
  if (!Number.isSafeInteger(maxBytes) || maxBytes < 1) return { ok: false, status: 500, code: 'INVALID_BODY_LIMIT' };
  const declared = request.headers.get('content-length');
  if (declared !== null) {
    const trimmed = declared.trim();
    if (!/^\d+$/.test(trimmed)) {
      try { await request.body?.cancel('INVALID_CONTENT_LENGTH'); } catch {}
      return { ok: false, status: 400, code: 'INVALID_CONTENT_LENGTH' };
    }
    const declaredBytes = Number(trimmed);
    if (!Number.isSafeInteger(declaredBytes) || declaredBytes > maxBytes) {
      try { await request.body?.cancel('REQUEST_BODY_TOO_LARGE'); } catch {}
      return { ok: false, status: 413, code: 'REQUEST_BODY_TOO_LARGE' };
    }
  }
  if (!request.body) return { ok: true, text: '' };
  let reader;
  try { reader = request.body.getReader(); }
  catch { return { ok: false, status: 400, code: 'INVALID_BODY' }; }
  const chunks = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (!(value instanceof Uint8Array)) {
        try { await reader.cancel('INVALID_BODY'); } catch {}
        return { ok: false, status: 400, code: 'INVALID_BODY' };
      }
      total += value.byteLength;
      if (total > maxBytes) {
        try { await reader.cancel('REQUEST_BODY_TOO_LARGE'); } catch {}
        return { ok: false, status: 413, code: 'REQUEST_BODY_TOO_LARGE' };
      }
      chunks.push(value);
    }
  } catch {
    return { ok: false, status: 400, code: 'INVALID_BODY' };
  } finally {
    try { reader.releaseLock(); } catch {}
  }
  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.byteLength; }
  try { return { ok: true, text: new TextDecoder('utf-8', { fatal: true }).decode(bytes) }; }
  catch { return { ok: false, status: 400, code: 'INVALID_BODY_ENCODING' }; }
}

async function signedPayload(env, payload) {
  const digest = await sha256Hex(payload);
  const signature = await hmacSha256Hex({ digest, payload }, env.NEXUS_CHECKPOINT_HMAC_SECRET);
  return { digest, signature };
}
async function verifySignedPayload(env, payload, row) {
  try {
    const digest = await sha256Hex(payload);
    if (digest !== row.digest_sha256) return false;
    return await verifyHmacSha256({ digest, payload }, row.signature_hmac, env.NEXUS_CHECKPOINT_HMAC_SECRET);
  } catch { return false; }
}

export class NexusControlPlane {
  constructor(ctx, env) {
    this.ctx = ctx;
    this.env = env;
    this.sql = ctx.storage.sql;
    this.watchers = new Map();
    this.ready = ctx.blockConcurrencyWhile(async () => {
      this.sql.exec(`
        CREATE TABLE IF NOT EXISTS nexus_meta (
          key TEXT PRIMARY KEY,
          value TEXT NOT NULL
        );
        CREATE TABLE IF NOT EXISTS nexus_tasks (
          task_id TEXT PRIMARY KEY,
          principal TEXT NOT NULL,
          status TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          deadline_at INTEGER NOT NULL,
          lease_expires_at INTEGER NOT NULL,
          input_tokens INTEGER NOT NULL DEFAULT 0,
          output_tokens INTEGER NOT NULL DEFAULT 0,
          total_tokens INTEGER NOT NULL DEFAULT 0,
          cost_usd REAL,
          cancel_reason TEXT
        );
        CREATE INDEX IF NOT EXISTS nexus_tasks_status_idx ON nexus_tasks(status, lease_expires_at);
        CREATE TABLE IF NOT EXISTS nexus_circuits (
          name TEXT PRIMARY KEY,
          state TEXT NOT NULL,
          failures INTEGER NOT NULL DEFAULT 0,
          opened_at INTEGER,
          open_until INTEGER,
          probe_token TEXT,
          updated_at INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS nexus_reservations (
          reservation_id TEXT PRIMARY KEY,
          task_id TEXT NOT NULL,
          token_count INTEGER NOT NULL,
          cost_estimate_usd REAL,
          created_at INTEGER NOT NULL
        );
        CREATE INDEX IF NOT EXISTS nexus_reservations_task_idx ON nexus_reservations(task_id);
        CREATE TABLE IF NOT EXISTS nexus_ai_daily_admission (
          utc_day TEXT PRIMARY KEY,
          committed_calls INTEGER NOT NULL DEFAULT 0,
          updated_at INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS nexus_ai_call_reservations (
          reservation_id TEXT PRIMARY KEY,
          task_id TEXT NOT NULL,
          utc_day TEXT NOT NULL,
          status TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL
        );
        CREATE INDEX IF NOT EXISTS nexus_ai_call_reservations_day_idx
          ON nexus_ai_call_reservations(utc_day,status,created_at);
        CREATE TABLE IF NOT EXISTS nexus_idempotency (
          key_hash TEXT PRIMARY KEY,
          request_hash TEXT NOT NULL,
          task_id TEXT NOT NULL,
          created_at INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS nexus_durable_tasks (
          task_id TEXT PRIMARY KEY,
          principal TEXT NOT NULL,
          user_id TEXT,
          schema_version TEXT NOT NULL,
          status TEXT NOT NULL,
          payload_json TEXT NOT NULL,
          payload_digest TEXT NOT NULL,
          payload_signature TEXT NOT NULL,
          latest_checkpoint_version INTEGER NOT NULL DEFAULT 0,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          retention_expires_at INTEGER NOT NULL,
          workflow_instance_id TEXT
        );
        CREATE INDEX IF NOT EXISTS nexus_durable_tasks_owner_idx ON nexus_durable_tasks(principal, updated_at DESC);
        CREATE INDEX IF NOT EXISTS nexus_durable_tasks_retention_idx ON nexus_durable_tasks(retention_expires_at);
        CREATE TABLE IF NOT EXISTS nexus_task_checkpoints (
          task_id TEXT NOT NULL,
          version INTEGER NOT NULL,
          phase TEXT NOT NULL,
          operation_id TEXT,
          operation_key TEXT,
          payload_json TEXT NOT NULL,
          digest_sha256 TEXT NOT NULL,
          signature_hmac TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          PRIMARY KEY(task_id, version)
        );
        CREATE TABLE IF NOT EXISTS nexus_task_operations (
          task_id TEXT NOT NULL,
          operation_id TEXT NOT NULL,
          operation_key TEXT NOT NULL,
          status TEXT NOT NULL,
          input_json TEXT NOT NULL,
          input_digest TEXT NOT NULL,
          result_json TEXT,
          result_digest TEXT,
          before_version INTEGER NOT NULL,
          after_version INTEGER,
          replay_prepared INTEGER NOT NULL DEFAULT 0,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          PRIMARY KEY(task_id, operation_id),
          UNIQUE(task_id, operation_key)
        );
        CREATE INDEX IF NOT EXISTS nexus_task_operations_status_idx ON nexus_task_operations(task_id, status);
        CREATE TABLE IF NOT EXISTS nexus_task_history (
          task_id TEXT NOT NULL,
          sequence INTEGER NOT NULL,
          event_json TEXT NOT NULL,
          previous_digest TEXT NOT NULL,
          digest_sha256 TEXT NOT NULL,
          signature_hmac TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          PRIMARY KEY(task_id, sequence)
        );
        CREATE TABLE IF NOT EXISTS nexus_memories (
          principal TEXT NOT NULL,
          memory_id TEXT NOT NULL,
          kind TEXT NOT NULL,
          title TEXT NOT NULL,
          content TEXT NOT NULL,
          tags_json TEXT NOT NULL,
          sources_json TEXT NOT NULL DEFAULT '[]',
          include_in_context INTEGER NOT NULL DEFAULT 1,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          PRIMARY KEY(principal, memory_id)
        );
        CREATE INDEX IF NOT EXISTS nexus_memories_owner_idx ON nexus_memories(principal, updated_at DESC);
        CREATE TABLE IF NOT EXISTS nexus_memory_events (
          principal TEXT NOT NULL,
          sequence INTEGER NOT NULL,
          event_json TEXT NOT NULL,
          digest_sha256 TEXT NOT NULL,
          signature_hmac TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          PRIMARY KEY(principal, sequence)
        );
        CREATE TABLE IF NOT EXISTS nexus_tool_operations (
          operation_id TEXT PRIMARY KEY,
          task_id TEXT NOT NULL,
          principal TEXT NOT NULL,
          idempotency_key TEXT NOT NULL,
          operation_key TEXT NOT NULL,
          tool_name TEXT NOT NULL,
          arguments_json TEXT NOT NULL,
          arguments_hash TEXT NOT NULL,
          checkpoint_version INTEGER NOT NULL,
          requires_approval INTEGER NOT NULL,
          status TEXT NOT NULL,
          approval_id TEXT,
          result_json TEXT,
          result_digest TEXT,
          error_code TEXT,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          lease_expires_at INTEGER,
          UNIQUE(task_id,idempotency_key)
        );
        CREATE INDEX IF NOT EXISTS nexus_tool_operations_task_idx ON nexus_tool_operations(task_id,created_at DESC);
        CREATE TABLE IF NOT EXISTS nexus_tool_approvals (
          approval_id TEXT PRIMARY KEY,
          operation_id TEXT NOT NULL,
          task_id TEXT NOT NULL,
          principal TEXT NOT NULL,
          user_id TEXT,
          tool_name TEXT NOT NULL,
          arguments_hash TEXT NOT NULL,
          checkpoint_version INTEGER NOT NULL,
          expires_at INTEGER NOT NULL,
          nonce_hash TEXT NOT NULL UNIQUE,
          approval_json TEXT NOT NULL,
          digest_sha256 TEXT NOT NULL,
          signature_hmac TEXT NOT NULL,
          status TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          consumed_at INTEGER
        );
        CREATE INDEX IF NOT EXISTS nexus_tool_approvals_operation_idx ON nexus_tool_approvals(operation_id,status);
        CREATE TABLE IF NOT EXISTS nexus_execution_events (
          task_id TEXT NOT NULL,
          sequence INTEGER NOT NULL,
          event_json TEXT NOT NULL,
          previous_digest TEXT NOT NULL,
          digest_sha256 TEXT NOT NULL,
          signature_hmac TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          PRIMARY KEY(task_id,sequence)
        );
        CREATE TABLE IF NOT EXISTS nexus_artifacts (
          artifact_id TEXT NOT NULL,
          task_id TEXT NOT NULL,
          principal TEXT NOT NULL,
          version INTEGER NOT NULL,
          type TEXT NOT NULL,
          title TEXT NOT NULL,
          content TEXT NOT NULL,
          content_format TEXT NOT NULL,
          checkpoint_version INTEGER NOT NULL,
          provenance_json TEXT NOT NULL,
          record_json TEXT NOT NULL,
          digest_sha256 TEXT NOT NULL,
          signature_hmac TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          PRIMARY KEY(artifact_id,version)
        );
        CREATE TABLE IF NOT EXISTS nexus_self_healing_runs (
          task_id TEXT PRIMARY KEY,
          state_json TEXT NOT NULL,
          revision INTEGER NOT NULL,
          digest_sha256 TEXT NOT NULL,
          signature_hmac TEXT NOT NULL,
          lease_holder_id TEXT,
          lease_fencing_token INTEGER NOT NULL DEFAULT 0,
          lease_expires_at INTEGER NOT NULL DEFAULT 0,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS nexus_self_healing_history (
          task_id TEXT NOT NULL,
          revision INTEGER NOT NULL,
          checkpoint_json TEXT NOT NULL,
          previous_digest TEXT NOT NULL,
          digest_sha256 TEXT NOT NULL,
          signature_hmac TEXT NOT NULL,
          created_at INTEGER NOT NULL,
          PRIMARY KEY(task_id,revision)
        );
        CREATE TABLE IF NOT EXISTS nexus_task_execution_counters (
          task_id TEXT PRIMARY KEY,
          tool_calls INTEGER NOT NULL DEFAULT 0
        );
        CREATE TRIGGER IF NOT EXISTS nexus_self_healing_history_immutable_update
        BEFORE UPDATE ON nexus_self_healing_history BEGIN
          SELECT RAISE(ABORT, 'NEXUS_SELF_HEALING_HISTORY_IS_APPEND_ONLY');
        END;
        CREATE INDEX IF NOT EXISTS nexus_artifacts_task_idx ON nexus_artifacts(principal,task_id,created_at DESC);
        CREATE TRIGGER IF NOT EXISTS nexus_task_history_immutable_update
        BEFORE UPDATE ON nexus_task_history BEGIN
          SELECT RAISE(ABORT, 'NEXUS_TASK_HISTORY_IS_APPEND_ONLY');
        END;
        CREATE TRIGGER IF NOT EXISTS nexus_memory_events_immutable_update
        BEFORE UPDATE ON nexus_memory_events BEGIN
          SELECT RAISE(ABORT, 'NEXUS_MEMORY_AUDIT_IS_APPEND_ONLY');
        END;
      `);
      // Additive compatibility for a partially initialized 0.30 schema.
      for (const statement of [
        'ALTER TABLE nexus_durable_tasks ADD COLUMN workflow_instance_id TEXT',
        'ALTER TABLE nexus_task_operations ADD COLUMN replay_prepared INTEGER NOT NULL DEFAULT 0',
        "ALTER TABLE nexus_memories ADD COLUMN sources_json TEXT NOT NULL DEFAULT '[]'",
      ]) {
        try { this.sql.exec(statement); }
        catch (error) { if (!/duplicate column/i.test(String(error?.message || error))) throw error; }
      }
      this.sql.exec("INSERT OR IGNORE INTO nexus_meta(key,value) VALUES('emergency_stop','false')");
      this.sql.exec("INSERT OR IGNORE INTO nexus_meta(key,value) VALUES('budget_window_start','0')");
      this.sql.exec("INSERT OR IGNORE INTO nexus_meta(key,value) VALUES('global_used_tokens','0')");
      this.sql.exec("INSERT OR IGNORE INTO nexus_meta(key,value) VALUES('global_cost_usd','0')");
      this.sql.exec("INSERT INTO nexus_meta(key,value) VALUES('durable_schema_version','0.32.0') ON CONFLICT(key) DO UPDATE SET value=excluded.value");
      this.sql.exec("INSERT OR IGNORE INTO nexus_meta(key,value) VALUES('memory_event_sequence','0')");
      if (typeof this.ctx.storage.setAlarm === 'function') {
        await this.ctx.storage.setAlarm(Date.now() + 24 * 60 * 60_000);
      }
    });
  }

  meta(key) {
    const row = sqlRows(this.sql.exec('SELECT value FROM nexus_meta WHERE key = ?', key))[0];
    return row?.value ?? null;
  }
  setMeta(key, value) {
    this.sql.exec('INSERT INTO nexus_meta(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value', key, String(value));
  }
  atomic(callback) {
    // Cloudflare SQLite forbids transaction SQL through sql.exec().
    // transactionSync is the supported API and keeps each read/modify/write atomic.
    if (typeof this.ctx.storage.transactionSync !== 'function') {
      throw new Error('SQLITE_TRANSACTION_SYNC_UNAVAILABLE');
    }
    return this.ctx.storage.transactionSync(callback);
  }
  isEmergencyStopped() { return this.meta('emergency_stop') === 'true'; }
  broadcast(taskId, payload) {
    const message = `data: ${JSON.stringify(payload)}\n\n`;
    for (const [key, entries] of this.watchers) {
      if (key !== '*' && key !== taskId) continue;
      for (const entry of [...entries]) {
        try { entry.controller.enqueue(new TextEncoder().encode(message)); }
        catch { entries.delete(entry); }
      }
      if (!entries.size) this.watchers.delete(key);
    }
  }
  watch(taskId) {
    let entry;
    const stream = new ReadableStream({
      start: controller => {
        const key = taskId || '*';
        if (!this.watchers.has(key)) this.watchers.set(key, new Set());
        entry = { controller };
        this.watchers.get(key).add(entry);
        controller.enqueue(new TextEncoder().encode(`data: ${JSON.stringify({ type: 'ready', taskId: taskId || null })}\n\n`));
      },
      cancel: () => {
        const key = taskId || '*';
        const entries = this.watchers.get(key);
        if (entries && entry) entries.delete(entry);
        if (entries && !entries.size) this.watchers.delete(key);
      }
    });
    return new Response(stream, { status: 200, headers: { 'content-type': 'text/event-stream; charset=utf-8', 'cache-control': 'no-store', connection: 'keep-alive' } });
  }

  async ensureTask(body) {
    if (!safeTaskId(body.taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    const now = Date.now();
    const principal = 'primary';
    const globalLimit = numberEnv(this.env.NEXUS_MAX_CONCURRENCY, DEFAULT_GLOBAL_CONCURRENCY, { min: 1, max: 100 });
    const principalLimit = numberEnv(this.env.NEXUS_MAX_USER_CONCURRENCY, DEFAULT_PRINCIPAL_CONCURRENCY, { min: 1, max: 100 });
    const timeout = numberEnv(body.taskTimeoutMs ?? this.env.NEXUS_TASK_TIMEOUT_MS, DEFAULT_TASK_TIMEOUT_MS, { min: 1000, max: 24 * 60 * 60_000 });
    const lease = numberEnv(this.env.NEXUS_TASK_LEASE_MS, DEFAULT_TASK_LEASE_MS, { min: 30_000, max: 24 * 60 * 60_000 });
    try {
      return this.atomic(() => {
        if (this.isEmergencyStopped()) return json({ ok: false, error: 'EMERGENCY_STOP_ACTIVE' }, 503);
        // Match the Workflow's configured three-day terminal-instance retention.
        this.sql.exec(`DELETE FROM nexus_tasks WHERE status IN ('complete','failed','cancelled','expired') AND updated_at < ?
          AND NOT EXISTS (SELECT 1 FROM nexus_durable_tasks d WHERE d.task_id=nexus_tasks.task_id AND d.retention_expires_at>?)`, now - 3 * 24 * 60 * 60_000, now);
        this.sql.exec('DELETE FROM nexus_idempotency WHERE created_at < ?', now - 3 * 24 * 60 * 60_000);
        const existing = sqlRows(this.sql.exec('SELECT task_id,status,deadline_at,total_tokens,cost_usd FROM nexus_tasks WHERE task_id = ?', body.taskId))[0];
        if (existing) return json({ ok: true, existing: true, task: existing });
        this.sql.exec("UPDATE nexus_tasks SET status='expired', updated_at=? WHERE status='running' AND lease_expires_at < ?", now, now);
        const counts = sqlRows(this.sql.exec("SELECT COUNT(*) AS total, SUM(CASE WHEN principal = ? THEN 1 ELSE 0 END) AS principal_total FROM nexus_tasks WHERE status='running' AND lease_expires_at >= ?", principal, now))[0] || {};
        if (sqlNumber(counts.total) >= globalLimit) return json({ ok: false, error: 'GLOBAL_CONCURRENCY_LIMIT' }, 429);
        if (sqlNumber(counts.principal_total) >= principalLimit) return json({ ok: false, error: 'PRINCIPAL_CONCURRENCY_LIMIT' }, 429);
        const deadlineAt = now + timeout;
        this.sql.exec(`INSERT INTO nexus_tasks(task_id,principal,status,created_at,updated_at,deadline_at,lease_expires_at)
          VALUES(?,?,'running',?,?,?,?)`, body.taskId, principal, now, now, deadlineAt, now + lease);
        return json({ ok: true, existing: false, task: { task_id: body.taskId, deadline_at: deadlineAt, status: 'running' } }, 201);
      });
    } catch (error) {
      return json({ ok: false, error: 'CONTROL_PLANE_STORAGE_ERROR' }, 500);
    }
  }

  async checkTask(taskId) {
    if (!safeTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    const now = Date.now();
    if (this.isEmergencyStopped()) return json({ ok: false, error: 'EMERGENCY_STOP_ACTIVE' }, 503);
    const row = sqlRows(this.sql.exec('SELECT status,deadline_at,lease_expires_at,cancel_reason FROM nexus_tasks WHERE task_id = ?', taskId))[0];
    if (!row) return json({ ok: false, error: 'TASK_NOT_REGISTERED' }, 404);
    if (row.status !== 'running') return json({ ok: false, error: row.cancel_reason || (row.status === 'cancelled' ? 'TASK_CANCELLED' : 'TASK_NOT_RUNNING') }, 409);
    if (sqlNumber(row.deadline_at) <= now) {
      this.finishTask(taskId, 'failed', 'TASK_DEADLINE_EXCEEDED');
      this.broadcast(taskId, { type: 'cancel', reason: 'TASK_DEADLINE_EXCEEDED' });
      return json({ ok: false, error: 'TASK_DEADLINE_EXCEEDED' }, 408);
    }
    const lease = numberEnv(this.env.NEXUS_TASK_LEASE_MS, DEFAULT_TASK_LEASE_MS, { min: 30_000, max: 24 * 60 * 60_000 });
    this.sql.exec('UPDATE nexus_tasks SET updated_at=?, lease_expires_at=? WHERE task_id=?', now, now + lease, taskId);
    return json({ ok: true, deadlineAt: row.deadline_at });
  }

  finishTask(taskId, status, reason = null) {
    const now = Date.now();
    this.atomic(() => {
      this.sql.exec("UPDATE nexus_tasks SET status=?, updated_at=?, lease_expires_at=?, cancel_reason=? WHERE task_id=? AND status IN ('running','waiting')", status, now, now, reason, taskId);
      this.sql.exec('DELETE FROM nexus_reservations WHERE task_id=?', taskId);
    });
  }

  markTaskWaiting(taskId) {
    if (!safeTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    this.sql.exec("UPDATE nexus_tasks SET status='waiting',updated_at=?,lease_expires_at=? WHERE task_id=? AND status='running'", Date.now(), Date.now() + 7 * 24 * 60 * 60_000, taskId);
    return json({ ok: true, taskId, status: 'waiting' });
  }

  async cancelTask(taskId, reason = 'TASK_CANCELLED') {
    if (!safeTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    const row = sqlRows(this.sql.exec('SELECT status FROM nexus_tasks WHERE task_id=?', taskId))[0];
    if (!row) return json({ ok: false, error: 'TASK_NOT_REGISTERED' }, 404);
    this.finishTask(taskId, 'cancelled', reason);
    this.broadcast(taskId, { type: 'cancel', reason });
    return json({ ok: true, taskId, cancelled: true });
  }

  async setEmergencyStop(body) {
    const enabled = body.enabled === true;
    const active = this.atomic(() => {
      this.setMeta('emergency_stop', enabled ? 'true' : 'false');
      return sqlRows(this.sql.exec("SELECT task_id FROM nexus_tasks WHERE status='running'"));
    });
    if (enabled) {
      for (const row of active) this.broadcast(row.task_id, { type: 'cancel', reason: 'EMERGENCY_STOP_ACTIVE' });
      this.broadcast('*', { type: 'cancel', reason: 'EMERGENCY_STOP_ACTIVE' });
    }
    return json({ ok: true, emergencyStop: enabled, activeTasks: active.length });
  }

  async circuit(body, action) {
    return this.atomic(() => {
    const name = typeof body.name === 'string' && /^[a-z0-9:_-]{1,80}$/i.test(body.name) ? body.name : null;
    if (!name) return json({ ok: false, error: 'INVALID_CIRCUIT_NAME' }, 400);
    const now = Date.now();
    const threshold = numberEnv(body.failureThreshold ?? this.env.NEXUS_CIRCUIT_FAILURE_THRESHOLD, 3, { min: 1, max: 20 });
    const cooldown = numberEnv(body.cooldownMs ?? this.env.NEXUS_CIRCUIT_COOLDOWN_MS, 30_000, { min: 1000, max: 15 * 60_000 });
    const row = sqlRows(this.sql.exec('SELECT * FROM nexus_circuits WHERE name=?', name))[0];
    if (!row) this.sql.exec("INSERT INTO nexus_circuits(name,state,failures,updated_at) VALUES(?,'closed',0,?)", name, now);
    const current = row || { state: 'closed', failures: 0, open_until: null, probe_token: null };
    if (action === 'acquire') {
      if (current.state === 'open') {
        if (sqlNumber(current.open_until) > now) return json({ ok: false, error: 'CIRCUIT_OPEN', retryAt: current.open_until }, 503);
        const probe = crypto.randomUUID();
        this.sql.exec("UPDATE nexus_circuits SET state='half_open',probe_token=?,updated_at=? WHERE name=?", probe, now, name);
        return json({ ok: true, state: 'half_open', probeToken: probe });
      }
      if (current.state === 'half_open') return json({ ok: false, error: 'CIRCUIT_PROBE_IN_PROGRESS', retryAt: current.open_until || now + 1000 }, 503);
      return json({ ok: true, state: 'closed', probeToken: null });
    }
    if (action === 'success') {
      if (current.state === 'half_open' && body.probeToken !== current.probe_token) return json({ ok: false, error: 'CIRCUIT_PROBE_LEASE_MISMATCH' }, 409);
      this.sql.exec("UPDATE nexus_circuits SET state='closed',failures=0,opened_at=NULL,open_until=NULL,probe_token=NULL,updated_at=? WHERE name=?", now, name);
      return json({ ok: true, state: 'closed' });
    }
    if (action === 'failure') {
      if (body.transient !== true) return json({ ok: true, ignored: true, state: current.state });
      const failures = sqlNumber(current.failures) + 1;
      const opened = current.state === 'half_open' || failures >= threshold;
      this.sql.exec(`UPDATE nexus_circuits SET state=?,failures=?,opened_at=?,open_until=?,probe_token=NULL,updated_at=? WHERE name=?`, opened ? 'open' : 'closed', failures, opened ? now : null, opened ? now + cooldown : null, now, name);
      return json({ ok: true, state: opened ? 'open' : 'closed', failures, retryAt: opened ? now + cooldown : null });
    }
    if (action === 'abandon') {
      if (current.state !== 'half_open' || !body.probeToken || body.probeToken !== current.probe_token) {
        return json({ ok: true, ignored: true, state: current.state });
      }
      const retryAt = now + cooldown;
      this.sql.exec("UPDATE nexus_circuits SET state='open',open_until=?,probe_token=NULL,updated_at=? WHERE name=?", retryAt, now, name);
      return json({ ok: true, state: 'open', retryAt, probeAbandoned: true });
    }
    return json({ ok: false, error: 'UNKNOWN_CIRCUIT_ACTION' }, 404);
    });
  }


  /**
   * Reserve one provider-call slot before Workers AI is invoked. This is a
   * request admission cap, not a Neuron meter: Cloudflare's Free-plan daily
   * Neuron enforcement remains the authoritative provider limit.
   */
  async reserveAiCall(body) {
    return this.atomic(() => {
      const taskId = body.taskId;
      if (!safeTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
      const now = Date.now();
      const utcDay = new Date(now).toISOString().slice(0, 10);
      const dailyLimit = numberEnv(this.env.NEXUS_AI_MAX_CALLS_PER_UTC_DAY, 8, { min: 1, max: 10 });
      const concurrentLimit = numberEnv(this.env.NEXUS_AI_MAX_CONCURRENT_CALLS, 2, { min: 1, max: 2 });
      this.sql.exec(
        'INSERT OR IGNORE INTO nexus_ai_daily_admission(utc_day,committed_calls,updated_at) VALUES(?,0,?)',
        utcDay, now,
      );

      // Expired reservations are counted as consumed because the Worker may
      // have been terminated after dispatching a provider request.
      const stale = sqlRows(this.sql.exec(
        "SELECT reservation_id,utc_day FROM nexus_ai_call_reservations WHERE status='reserved' AND created_at<?",
        now - 15 * 60_000,
      ));
      for (const row of stale) {
        this.sql.exec(
          "UPDATE nexus_ai_call_reservations SET status='committed',updated_at=? WHERE reservation_id=? AND status='reserved'",
          now, row.reservation_id,
        );
        this.sql.exec(
          'INSERT OR IGNORE INTO nexus_ai_daily_admission(utc_day,committed_calls,updated_at) VALUES(?,0,?)',
          row.utc_day, now,
        );
        this.sql.exec(
          'UPDATE nexus_ai_daily_admission SET committed_calls=committed_calls+1,updated_at=? WHERE utc_day=?',
          now, row.utc_day,
        );
      }

      const committed = sqlNumber(sqlRows(this.sql.exec(
        'SELECT committed_calls FROM nexus_ai_daily_admission WHERE utc_day=?',
        utcDay,
      ))[0]?.committed_calls);
      const reservedToday = sqlNumber(sqlRows(this.sql.exec(
        "SELECT COUNT(*) AS total FROM nexus_ai_call_reservations WHERE utc_day=? AND status='reserved'",
        utcDay,
      ))[0]?.total);
      const activeReservations = sqlNumber(sqlRows(this.sql.exec(
        "SELECT COUNT(*) AS total FROM nexus_ai_call_reservations WHERE status='reserved'",
      ))[0]?.total);
      if (committed + reservedToday >= dailyLimit) return json({
        ok: false,
        error: 'AI_DAILY_ADMISSION_LIMIT',
        utcDay,
        dailyLimit,
        usedCalls: committed,
        reservedCalls: reservedToday,
        retryAtUtc: new Date(now + (86_400_000 - (now % 86_400_000))).toISOString(),
      }, 429);
      if (activeReservations >= concurrentLimit) return json({
        ok: false, error: 'AI_CONCURRENCY_LIMIT', concurrentLimit, reservedCalls: activeReservations,
      }, 429);

      const reservationId = crypto.randomUUID();
      this.sql.exec(
        "INSERT INTO nexus_ai_call_reservations(reservation_id,task_id,utc_day,status,created_at,updated_at) VALUES(?,?,?,'reserved',?,?)",
        reservationId, taskId, utcDay, now, now,
      );
      return json({
        ok: true, reservationId, utcDay, dailyLimit, usedCalls: committed,
        reservedCalls: reservedToday + 1,
        activeCalls: activeReservations + 1,
        remainingCalls: Math.max(0, dailyLimit - committed - reservedToday - 1),
        concurrentLimit,
      });
    });
  }

  async settleAiCall(body) {
    return this.atomic(() => {
      if (typeof body.reservationId !== 'string' || !/^[0-9a-f-]{36}$/i.test(body.reservationId)) {
        return json({ ok: false, error: 'INVALID_AI_RESERVATION' }, 400);
      }
      const row = sqlRows(this.sql.exec(
        'SELECT utc_day,status FROM nexus_ai_call_reservations WHERE reservation_id=?',
        body.reservationId,
      ))[0];
      if (!row) return json({ ok: false, error: 'AI_RESERVATION_NOT_FOUND' }, 404);
      if (row.status === 'committed') return json({ ok: true, settled: true, alreadySettled: true, utcDay: row.utc_day });
      if (row.status !== 'reserved') return json({ ok: false, error: 'AI_RESERVATION_NOT_ACTIVE' }, 409);
      const now = Date.now();
      this.sql.exec(
        "UPDATE nexus_ai_call_reservations SET status='committed',updated_at=? WHERE reservation_id=? AND status='reserved'",
        now, body.reservationId,
      );
      this.sql.exec(
        'UPDATE nexus_ai_daily_admission SET committed_calls=committed_calls+1,updated_at=? WHERE utc_day=?',
        now, row.utc_day,
      );
      const usedCalls = sqlNumber(sqlRows(this.sql.exec(
        'SELECT committed_calls FROM nexus_ai_daily_admission WHERE utc_day=?',
        row.utc_day,
      ))[0]?.committed_calls);
      return json({ ok: true, settled: true, alreadySettled: false, utcDay: row.utc_day, usedCalls });
    });
  }

  async releaseAiCall(body) {
    return this.atomic(() => {
      if (typeof body.reservationId !== 'string' || !/^[0-9a-f-]{36}$/i.test(body.reservationId)) {
        return json({ ok: false, error: 'INVALID_AI_RESERVATION' }, 400);
      }
      const row = sqlRows(this.sql.exec(
        'SELECT status FROM nexus_ai_call_reservations WHERE reservation_id=?',
        body.reservationId,
      ))[0];
      if (!row) return json({ ok: true, released: false, missing: true });
      if (row.status === 'committed') return json({ ok: true, released: false, alreadyCommitted: true });
      if (row.status === 'released') return json({ ok: true, released: false, alreadyReleased: true });
      this.sql.exec(
        "UPDATE nexus_ai_call_reservations SET status='released',updated_at=? WHERE reservation_id=? AND status='reserved'",
        Date.now(), body.reservationId,
      );
      return json({ ok: true, released: true });
    });
  }

  async reserveUsage(body) {
    return this.atomic(() => {
    const taskId = body.taskId;
    if (!safeTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    const task = sqlRows(this.sql.exec("SELECT status,total_tokens,cost_usd FROM nexus_tasks WHERE task_id=?", taskId))[0];
    if (!task || task.status !== 'running') return json({ ok: false, error: 'TASK_NOT_RUNNING' }, 409);
    const prompt = numberEnv(body.estimatedPromptTokens, 0, { min: 0, max: 1_000_000 });
    const completion = numberEnv(body.reservedCompletionTokens, 0, { min: 0, max: 1_000_000 });
    const reserve = prompt + completion;
    const taskBudget = numberEnv(body.taskTokenBudget ?? this.env.NEXUS_TASK_TOKEN_BUDGET, DEFAULT_TASK_TOKEN_BUDGET, { min: 1, max: 10_000_000 });
    const globalBudget = numberEnv(body.globalTokenBudget ?? this.env.NEXUS_GLOBAL_TOKEN_BUDGET, DEFAULT_GLOBAL_TOKEN_BUDGET, { min: 1, max: 100_000_000 });
    const windowMs = numberEnv(this.env.NEXUS_BUDGET_WINDOW_MS, DEFAULT_BUDGET_WINDOW_MS, { min: 60_000, max: 31 * 24 * 60 * 60_000 });
    const now = Date.now();
    let windowStart = sqlNumber(this.meta('budget_window_start'));
    if (!windowStart || now - windowStart >= windowMs) {
      windowStart = now;
      this.setMeta('budget_window_start', now);
      this.setMeta('global_used_tokens', 0);
      this.setMeta('global_cost_usd', 0);
    }
    const taskReserved = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(SUM(token_count),0) AS total FROM nexus_reservations WHERE task_id=?', taskId))[0]?.total);
    const globalReserved = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(SUM(token_count),0) AS total FROM nexus_reservations'))[0]?.total);
    if (sqlNumber(task.total_tokens) + taskReserved + reserve > taskBudget) return json({ ok: false, error: 'TASK_TOKEN_BUDGET_EXCEEDED', budget: taskBudget }, 429);
    if (sqlNumber(this.meta('global_used_tokens')) + globalReserved + reserve > globalBudget) return json({ ok: false, error: 'GLOBAL_TOKEN_BUDGET_EXCEEDED', budget: globalBudget }, 429);
    const inputRate = moneyEnv(body.inputCostPerToken ?? this.env.NEXUS_INPUT_COST_PER_TOKEN);
    const outputRate = moneyEnv(body.outputCostPerToken ?? this.env.NEXUS_OUTPUT_COST_PER_TOKEN);
    const costEstimate = inputRate === null || outputRate === null ? null : (prompt * inputRate + completion * outputRate);
    const taskCostBudget = moneyEnv(body.taskCostBudget ?? this.env.NEXUS_TASK_COST_BUDGET);
    const globalCostBudget = moneyEnv(body.globalCostBudget ?? this.env.NEXUS_GLOBAL_COST_BUDGET);
    const usedCost = sqlNumber(task.cost_usd, 0);
    const taskReservedCost = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(SUM(cost_estimate_usd),0) AS total FROM nexus_reservations WHERE task_id=?', taskId))[0]?.total);
    const globalReservedCost = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(SUM(cost_estimate_usd),0) AS total FROM nexus_reservations'))[0]?.total);
    const globalUsedCost = sqlNumber(this.meta('global_cost_usd'));
    if (taskCostBudget !== null && costEstimate !== null && usedCost !== null && usedCost + taskReservedCost + costEstimate > taskCostBudget) return json({ ok: false, error: 'TASK_COST_BUDGET_EXCEEDED', budget: taskCostBudget }, 429);
    if (globalCostBudget !== null && costEstimate !== null && globalUsedCost + globalReservedCost + costEstimate > globalCostBudget) return json({ ok: false, error: 'GLOBAL_COST_BUDGET_EXCEEDED', budget: globalCostBudget }, 429);
    const reservationId = crypto.randomUUID();
    this.sql.exec('INSERT INTO nexus_reservations(reservation_id,task_id,token_count,cost_estimate_usd,created_at) VALUES(?,?,?,?,?)', reservationId, taskId, reserve, costEstimate, now);
    return json({ ok: true, reservationId, reservedTokens: reserve, estimatedPromptTokens: prompt, reservedCompletionTokens: completion, inputCostPerToken: inputRate, outputCostPerToken: outputRate, costEstimateUsd: costEstimate, globalCostBudget, taskCostBudget });
    });
  }

  async commitUsage(body) {
    return this.atomic(() => {
    const reservationId = body.reservationId;
    const reservation = sqlRows(this.sql.exec('SELECT * FROM nexus_reservations WHERE reservation_id=?', reservationId))[0];
    if (!reservation) return json({ ok: false, error: 'RESERVATION_NOT_FOUND' }, 404);
    const input = numberEnv(body.inputTokens, 0, { min: 0, max: 1_000_000 });
    const output = numberEnv(body.outputTokens, 0, { min: 0, max: 1_000_000 });
    const total = input + output;
    const actualInputRate = moneyEnv(body.inputCostPerToken ?? this.env.NEXUS_INPUT_COST_PER_TOKEN);
    const actualOutputRate = moneyEnv(body.outputCostPerToken ?? this.env.NEXUS_OUTPUT_COST_PER_TOKEN);
    const cost = actualInputRate === null || actualOutputRate === null ? null : input * actualInputRate + output * actualOutputRate;
    const task = sqlRows(this.sql.exec('SELECT * FROM nexus_tasks WHERE task_id=?', reservation.task_id))[0];
    if (!task) { this.sql.exec('DELETE FROM nexus_reservations WHERE reservation_id=?', reservationId); return json({ ok: false, error: 'TASK_NOT_FOUND' }, 404); }
    const taskBudget = numberEnv(this.env.NEXUS_TASK_TOKEN_BUDGET, DEFAULT_TASK_TOKEN_BUDGET, { min: 1, max: 10_000_000 });
    const globalBudget = numberEnv(this.env.NEXUS_GLOBAL_TOKEN_BUDGET, DEFAULT_GLOBAL_TOKEN_BUDGET, { min: 1, max: 100_000_000 });
    const tokenBudgetExceeded = sqlNumber(task.total_tokens) + total > taskBudget ||
      sqlNumber(this.meta('global_used_tokens')) + total > globalBudget;
    const taskCostBudget = moneyEnv(this.env.NEXUS_TASK_COST_BUDGET);
    const globalCostBudget = moneyEnv(this.env.NEXUS_GLOBAL_COST_BUDGET);
    const taskCostAfter = sqlNumber(task.cost_usd, 0) + (cost ?? 0);
    const globalCostAfter = sqlNumber(this.meta('global_cost_usd')) + (cost ?? 0);
    const costBudgetExceeded = cost !== null && (
      (taskCostBudget !== null && taskCostAfter > taskCostBudget) ||
      (globalCostBudget !== null && globalCostAfter > globalCostBudget)
    );
    // Usage has already happened. Always record it, even when actual usage exceeds
    // a reservation estimate, so accounting cannot silently lose billable tokens.
    this.sql.exec('UPDATE nexus_tasks SET input_tokens=input_tokens+?,output_tokens=output_tokens+?,total_tokens=total_tokens+?,cost_usd=CASE WHEN ? IS NULL THEN cost_usd ELSE COALESCE(cost_usd,0)+? END,updated_at=? WHERE task_id=?', input, output, total, cost, cost, Date.now(), reservation.task_id);
    this.setMeta('global_used_tokens', sqlNumber(this.meta('global_used_tokens')) + total);
    if (cost !== null) this.setMeta('global_cost_usd', sqlNumber(this.meta('global_cost_usd')) + cost);
    this.sql.exec('DELETE FROM nexus_reservations WHERE reservation_id=?', reservationId);
    return json({ ok: true, inputTokens: input, outputTokens: output, totalTokens: total, costUsd: cost, estimated: body.estimated === true, tokenBudgetExceeded, costBudgetExceeded });
    });
  }

  async claimIdempotency(body) {
    return this.atomic(() => {
    if (typeof body.keyHash !== 'string' || !/^[a-f0-9]{64}$/.test(body.keyHash) ||
        typeof body.requestHash !== 'string' || !/^[a-f0-9]{64}$/.test(body.requestHash) || !safeTaskId(body.taskId)) {
      return json({ ok: false, error: 'INVALID_IDEMPOTENCY_CLAIM' }, 400);
    }
    const now = Date.now();
    // Match the Workflow's three-day retention and prevent an unbounded key table.
    this.sql.exec('DELETE FROM nexus_idempotency WHERE created_at < ?', now - 3 * 24 * 60 * 60_000);
    const existing = sqlRows(this.sql.exec('SELECT request_hash,task_id FROM nexus_idempotency WHERE key_hash=?', body.keyHash))[0];
    if (existing) {
      if (existing.request_hash !== body.requestHash) return json({ ok: false, error: 'IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST' }, 409);
      return json({ ok: true, existing: true, taskId: existing.task_id });
    }
    this.sql.exec('INSERT INTO nexus_idempotency(key_hash,request_hash,task_id,created_at) VALUES(?,?,?,?)', body.keyHash, body.requestHash, body.taskId, now);
    return json({ ok: true, existing: false, taskId: body.taskId });
    });
  }

  taskRecordSignaturePayload(row) {
    return {
      schema: row.schema_version,
      taskId: row.task_id,
      principal: row.principal,
      userId: row.user_id ?? null,
      payload: parseJson(row.payload_json, null),
      createdAt: sqlNumber(row.created_at),
    };
  }

  checkpointSignaturePayload(row, payload = parseJson(row.payload_json, null)) {
    return {
      schema: 'nexus-task-checkpoint-0.30',
      taskId: row.task_id,
      version: sqlNumber(row.version),
      phase: row.phase,
      operationId: row.operation_id ?? null,
      operationKey: row.operation_key ?? null,
      payload,
      createdAt: sqlNumber(row.created_at),
    };
  }

  historySignaturePayload(record) {
    return {
      schema: 'nexus-task-history-0.30',
      taskId: record.taskId,
      sequence: record.sequence,
      event: record.event,
      previousDigest: record.previousDigest,
      createdAt: record.createdAt,
    };
  }

  async cleanupExpiredDurableData(now = Date.now()) {
    return this.atomic(() => {
      const expired = sqlRows(this.sql.exec('SELECT task_id FROM nexus_durable_tasks WHERE retention_expires_at <= ?', now)).map(row => row.task_id);
      for (const taskId of expired) {
        this.sql.exec('DELETE FROM nexus_task_checkpoints WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_task_operations WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_task_history WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_tool_operations WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_tool_approvals WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_execution_events WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_self_healing_history WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_self_healing_runs WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_task_execution_counters WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_artifacts WHERE task_id=?', taskId);
        this.sql.exec('DELETE FROM nexus_durable_tasks WHERE task_id=?', taskId);
      }
      this.sql.exec("DELETE FROM nexus_tool_approvals WHERE expires_at<=? AND status IN ('issued','consumed')", now - 7 * 24 * 60 * 60_000);
      this.sql.exec('DELETE FROM nexus_memory_events WHERE created_at < ?', now - 365 * 24 * 60 * 60_000);
      return { expiredTasks: expired.length };
    });
  }

  async alarm() {
    await this.ready;
    await this.cleanupExpiredDurableData();
    if (typeof this.ctx.storage.setAlarm === 'function') {
      await this.ctx.storage.setAlarm(Date.now() + 24 * 60 * 60_000);
    }
  }

  async createDurableTask(body) {
    if (!safeDurableTaskId(body.taskId) || !body.payload || typeof body.payload !== 'object' || Array.isArray(body.payload)) {
      return json({ ok: false, error: 'INVALID_DURABLE_TASK' }, 400);
    }
    const payloadJson = canonicalJson(body.payload);
    if (byteLength(payloadJson) > MAX_TASK_PAYLOAD_BYTES) return json({ ok: false, error: 'DURABLE_TASK_PAYLOAD_TOO_LARGE' }, 413);
    const now = Date.now();
    const principal = 'primary';
    const createdAt = now;
    const expiresAt = now + DURABLE_TASK_RETENTION_MS;
    const taskSignaturePayload = { schema: DURABLE_TASK_SCHEMA, taskId: body.taskId, principal, userId: null, payload: body.payload, createdAt };
    let taskIntegrity;
    try { taskIntegrity = await signedPayload(this.env, taskSignaturePayload); }
    catch { return json({ ok: false, error: 'CHECKPOINT_SIGNING_NOT_CONFIGURED' }, 503); }
    const checkpoint = {
      schema: 'nexus-task-checkpoint-0.30', taskId: body.taskId, version: 1,
      phase: 'initial', operationId: null, operationKey: null, payload: body.payload, createdAt: now,
    };
    const historyRecord = {
      taskId: body.taskId, sequence: 1,
      event: { type: 'TASK_CREATED', status: 'ready', schema: DURABLE_TASK_SCHEMA },
      previousDigest: 'GENESIS', createdAt: now,
    };
    let checkpointIntegrity, historyIntegrity;
    try {
      checkpointIntegrity = await signedPayload(this.env, checkpoint);
      historyIntegrity = await signedPayload(this.env, this.historySignaturePayload(historyRecord));
    } catch { return json({ ok: false, error: 'CHECKPOINT_SIGNING_NOT_CONFIGURED' }, 503); }
    await this.cleanupExpiredDurableData(now);
    let didCreate = false;
    const created = this.atomic(() => {
      const existing = sqlRows(this.sql.exec(`SELECT t.task_id,t.status,t.latest_checkpoint_version,t.created_at,t.updated_at,t.retention_expires_at,t.workflow_instance_id,c.payload_json AS initial_payload_json
        FROM nexus_durable_tasks t LEFT JOIN nexus_task_checkpoints c ON c.task_id=t.task_id AND c.version=1 WHERE t.task_id=?`, body.taskId))[0];
      if (existing) {
        if (existing.initial_payload_json !== payloadJson) return json({ ok: false, error: 'DURABLE_TASK_ID_REUSED_WITH_DIFFERENT_PAYLOAD' }, 409);
        delete existing.initial_payload_json;
        return json({ ok: true, existing: true, task: existing }, 200);
      }
      const count = sqlNumber(sqlRows(this.sql.exec('SELECT COUNT(*) AS total FROM nexus_durable_tasks'))[0]?.total);
      if (count >= MAX_DURABLE_TASKS) return json({ ok: false, error: 'DURABLE_TASK_CAP_REACHED' }, 429);
      this.sql.exec(`INSERT INTO nexus_durable_tasks(task_id,principal,user_id,schema_version,status,payload_json,payload_digest,payload_signature,latest_checkpoint_version,created_at,updated_at,retention_expires_at,workflow_instance_id)
        VALUES(?,? ,NULL,?,'ready',?,?,?,?,?,?,?,?)`, body.taskId, principal, DURABLE_TASK_SCHEMA, payloadJson, taskIntegrity.digest, taskIntegrity.signature, 1, now, now, expiresAt, body.workflowInstanceId || body.taskId);
      this.sql.exec(`INSERT INTO nexus_task_checkpoints(task_id,version,phase,operation_id,operation_key,payload_json,digest_sha256,signature_hmac,created_at)
        VALUES(?,1,'initial',NULL,NULL,?,?,?,?)`, body.taskId, canonicalJson(body.payload), checkpointIntegrity.digest, checkpointIntegrity.signature, now);
      const eventJson = canonicalJson(historyRecord);
      this.sql.exec(`INSERT INTO nexus_task_history(task_id,sequence,event_json,previous_digest,digest_sha256,signature_hmac,created_at)
        VALUES(?,1,?,?,?,?,?)`, body.taskId, eventJson, 'GENESIS', historyIntegrity.digest, historyIntegrity.signature, now);
      didCreate = true;
      return json({ ok: true, existing: false, task: { task_id: body.taskId, status: 'ready', latest_checkpoint_version: 1, created_at: now, retention_expires_at: expiresAt, workflow_instance_id: body.workflowInstanceId || body.taskId } }, 201);
    });
    if (didCreate) await this.appendExecutionEvent(body.taskId, { eventType: 'TASK_RECEIVED', status: 'pending', summary: 'The authenticated application registered a validated durable task.' });
    return created;
  }

  async beginDurableOperation(body, internalOptions = null) {
    const { taskId, operationKey } = body;
    const isToolOperationKey = typeof operationKey === 'string' && operationKey.startsWith('tool:');
    if (isToolOperationKey && internalOptions?.toolGateway !== true) return json({ ok: false, error: 'TOOL_OPERATION_REQUIRES_CONTROLLED_GATEWAY' }, 403);
    if (internalOptions?.toolGateway === true && !isToolOperationKey) return json({ ok: false, error: 'INVALID_INTERNAL_TOOL_OPERATION_KEY' }, 400);
    if (!safeDurableTaskId(taskId) || !safeOperationKey(operationKey) || !body.snapshot || typeof body.snapshot !== 'object' || Array.isArray(body.snapshot)) {
      return json({ ok: false, error: 'INVALID_OPERATION_CHECKPOINT' }, 400);
    }
    const snapshotJson = canonicalJson(body.snapshot);
    const inputValue = body.input === undefined ? {} : body.input;
    if (!inputValue || typeof inputValue !== 'object' || Array.isArray(inputValue)) return json({ ok: false, error: 'INVALID_OPERATION_INPUT' }, 400);
    const inputJson = canonicalJson(inputValue);
    if (byteLength(snapshotJson) > MAX_CHECKPOINT_BYTES || byteLength(inputJson) > 8 * 1024) return json({ ok: false, error: 'OPERATION_INPUT_TOO_LARGE' }, 413);
    const inputDigest = await sha256Hex(inputValue);
    const task = sqlRows(this.sql.exec('SELECT * FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
    if (!task) return json({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
    const existing = sqlRows(this.sql.exec('SELECT * FROM nexus_task_operations WHERE task_id=? AND operation_key=?', taskId, operationKey))[0];
    if (existing) {
      if (existing.input_digest !== inputDigest) return json({ ok: false, error: 'OPERATION_KEY_REUSED_WITH_DIFFERENT_INPUT' }, 409);
      if (existing.status === 'committed') {
        const result = parseJson(existing.result_json, null);
        if (await sha256Hex(result) !== existing.result_digest) return json({ ok: false, error: 'OPERATION_RESULT_INTEGRITY_FAILED' }, 409);
        return json({ ok: true, alreadyCommitted: true, operationId: existing.operation_id, operationKey, result, checkpointVersion: existing.after_version });
      }
      return json({ ok: true, alreadyPrepared: true, operationId: existing.operation_id, operationKey, beforeCheckpointVersion: existing.before_version, status: existing.status, replayPrepared: existing.replay_prepared === 1 });
    }
    if (body.replayOnly === true) return json({ ok: false, error: 'DURABLE_OPERATION_REPLAY_NOT_FOUND' }, 409);
    const version = sqlNumber(task.latest_checkpoint_version) + 1;
    const operationId = typeof body.operationId === 'string' && /^[a-zA-Z0-9_-]{3,160}$/.test(body.operationId) ? body.operationId : crypto.randomUUID();
    const now = Date.now();
    const checkpoint = { schema: 'nexus-task-checkpoint-0.30', taskId, version, phase: 'before', operationId, operationKey, payload: body.snapshot, createdAt: now };
    const historyRow = sqlRows(this.sql.exec('SELECT sequence,digest_sha256 FROM nexus_task_history WHERE task_id=? ORDER BY sequence DESC LIMIT 1', taskId))[0];
    const historyRecord = { taskId, sequence: sqlNumber(historyRow?.sequence) + 1, event: { type: 'OPERATION_PREPARED', operationId, operationKey, beforeCheckpointVersion: version, inputDigest }, previousDigest: historyRow?.digest_sha256 || 'GENESIS', createdAt: now };
    let cpIntegrity, historyIntegrity;
    try {
      cpIntegrity = await signedPayload(this.env, checkpoint);
      historyIntegrity = await signedPayload(this.env, this.historySignaturePayload(historyRecord));
    } catch { return json({ ok: false, error: 'CHECKPOINT_SIGNING_NOT_CONFIGURED' }, 503); }
    return this.atomic(() => {
      const fresh = sqlRows(this.sql.exec('SELECT latest_checkpoint_version,status,retention_expires_at FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
      if (!fresh || fresh.retention_expires_at <= now) return json({ ok: false, error: 'DURABLE_TASK_EXPIRED' }, 410);
      const duplicate = sqlRows(this.sql.exec('SELECT operation_id,operation_key,status,input_digest,before_version,after_version FROM nexus_task_operations WHERE task_id=? AND operation_key=?', taskId, operationKey))[0];
      if (duplicate) {
        if (duplicate.input_digest !== inputDigest) return json({ ok: false, error: 'OPERATION_KEY_REUSED_WITH_DIFFERENT_INPUT' }, 409);
        const replay = sqlRows(this.sql.exec('SELECT replay_prepared FROM nexus_task_operations WHERE task_id=? AND operation_key=?', taskId, operationKey))[0];
        return json({ ok: true, alreadyPrepared: true, operationId: duplicate.operation_id, operationKey, beforeCheckpointVersion: duplicate.before_version, status: duplicate.status, replayPrepared: replay?.replay_prepared === 1 });
      }
      if (['complete','failed','cancelled','expired'].includes(fresh.status)) return json({ ok: false, error: 'DURABLE_TASK_NOT_RESUMABLE' }, 409);
      if (sqlNumber(fresh.latest_checkpoint_version) + 1 !== version) return json({ ok: false, error: 'CHECKPOINT_VERSION_CONFLICT' }, 409);
      const checkpointCount = sqlNumber(sqlRows(this.sql.exec('SELECT COUNT(*) AS total FROM nexus_task_checkpoints WHERE task_id=?', taskId))[0]?.total);
      if (checkpointCount >= MAX_CHECKPOINTS_PER_TASK) return json({ ok: false, error: 'TASK_CHECKPOINT_CAP_REACHED' }, 429);
      const operationCount = sqlNumber(sqlRows(this.sql.exec('SELECT COUNT(*) AS total FROM nexus_task_operations WHERE task_id=?', taskId))[0]?.total);
      if (operationCount >= MAX_OPERATIONS_PER_TASK) return json({ ok: false, error: 'TASK_OPERATION_CAP_REACHED' }, 429);
      if (sqlNumber(sqlRows(this.sql.exec('SELECT COUNT(*) AS total FROM nexus_task_history WHERE task_id=?', taskId))[0]?.total) >= MAX_HISTORY_PER_TASK) return json({ ok: false, error: 'TASK_HISTORY_CAP_REACHED' }, 429);
      const sequenceNow = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(MAX(sequence),0) AS total FROM nexus_task_history WHERE task_id=?', taskId))[0]?.total);
      if (sequenceNow + 1 !== historyRecord.sequence) return json({ ok: false, error: 'TASK_HISTORY_CONFLICT' }, 409);
      this.sql.exec(`INSERT INTO nexus_task_checkpoints(task_id,version,phase,operation_id,operation_key,payload_json,digest_sha256,signature_hmac,created_at)
        VALUES(?,?,?,?,?,?,?,?,?)`, taskId, version, 'before', operationId, operationKey, snapshotJson, cpIntegrity.digest, cpIntegrity.signature, now);
      this.sql.exec(`INSERT INTO nexus_task_operations(task_id,operation_id,operation_key,status,input_json,input_digest,result_json,result_digest,before_version,after_version,replay_prepared,created_at,updated_at)
        VALUES(?,?,?,'prepared',?,?,NULL,NULL,?,NULL,?,?,?)`, taskId, operationId, operationKey, inputJson, inputDigest, version, body.replayPrepared === true ? 1 : 0, now, now);
      this.sql.exec("UPDATE nexus_durable_tasks SET status='running',latest_checkpoint_version=?,updated_at=? WHERE task_id=?", version, now, taskId);
      this.sql.exec(`INSERT INTO nexus_task_history(task_id,sequence,event_json,previous_digest,digest_sha256,signature_hmac,created_at)
        VALUES(?,?,?,?,?,?,?)`, taskId, historyRecord.sequence, canonicalJson(historyRecord), historyRecord.previousDigest, historyIntegrity.digest, historyIntegrity.signature, now);
      return json({ ok: true, alreadyPrepared: false, operationId, operationKey, beforeCheckpointVersion: version, status: 'prepared' }, 201);
    });
  }

  async commitDurableOperation(body, internalOptions = null) {
    const { taskId, operationKey, operationId } = body;
    // Tool commits are finalized in the same SQLite transaction as the durable
    // checkpoint. This in-process capability is supplied only by commitTool();
    // it is never read from a caller-controlled HTTP field.
    const toolCommit = internalOptions?.toolCommit || null;
    if (internalOptions !== null && (!toolCommit || typeof toolCommit !== 'object' ||
        typeof toolCommit.toolName !== 'string' || typeof toolCommit.canonicalResult !== 'string' ||
        !/^[a-f0-9]{64}$/.test(toolCommit.resultDigest) || typeof toolCommit.recovered !== 'boolean' ||
        body.result?.toolName !== toolCommit.toolName || body.result?.recovered !== toolCommit.recovered ||
        canonicalJson(body.result?.result) !== toolCommit.canonicalResult)) {
      return json({ ok: false, error: 'INVALID_INTERNAL_TOOL_COMMIT' }, 400);
    }
    const expectedToolStatus = toolCommit ? (toolCommit.recovered ? 'RECOVERY_REQUIRED' : 'RUNNING') : null;
    if (!safeDurableTaskId(taskId) || !safeOperationKey(operationKey) || typeof operationId !== 'string' || !/^[a-zA-Z0-9_-]{3,160}$/.test(operationId) || !body.snapshot || typeof body.snapshot !== 'object' || Array.isArray(body.snapshot) || !body.result || typeof body.result !== 'object' || Array.isArray(body.result)) {
      return json({ ok: false, error: 'INVALID_OPERATION_COMMIT' }, 400);
    }
    const isToolOperationKey = operationKey.startsWith('tool:');
    if (isToolOperationKey && !toolCommit) return json({ ok: false, error: 'TOOL_OPERATION_COMMIT_REQUIRES_CONTROLLED_GATEWAY' }, 403);
    if (toolCommit && !isToolOperationKey) return json({ ok: false, error: 'INVALID_INTERNAL_TOOL_OPERATION_KEY' }, 400);
    const snapshotJson = canonicalJson(body.snapshot);
    const resultJson = canonicalJson(body.result);
    if (byteLength(snapshotJson) > MAX_CHECKPOINT_BYTES || byteLength(resultJson) > MAX_CHECKPOINT_BYTES) return json({ ok: false, error: 'OPERATION_RESULT_TOO_LARGE' }, 413);
    const resultDigest = await sha256Hex(body.result);
    const op = sqlRows(this.sql.exec('SELECT * FROM nexus_task_operations WHERE task_id=? AND operation_id=? AND operation_key=?', taskId, operationId, operationKey))[0];
    if (!op) return json({ ok: false, error: 'OPERATION_NOT_PREPARED' }, 409);
    if (op.status !== 'committed' && op.status !== 'prepared') return json({ ok: false, error: 'OPERATION_NOT_COMMITTABLE' }, 409);
    if (op.status === 'committed' && op.result_digest !== resultDigest) return json({ ok: false, error: 'OPERATION_ALREADY_COMMITTED_WITH_DIFFERENT_RESULT' }, 409);
    if (op.status === 'committed' && !toolCommit) {
      return json({ ok: true, alreadyCommitted: true, operationId, operationKey, afterCheckpointVersion: op.after_version, result: parseJson(op.result_json, null) });
    }

    const task = sqlRows(this.sql.exec('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
    if (!task && op.status === 'prepared') return json({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
    const version = op.status === 'prepared' ? sqlNumber(task.latest_checkpoint_version) + 1 : sqlNumber(op.after_version);
    const now = Date.now();
    const checkpoint = { schema: 'nexus-task-checkpoint-0.30', taskId, version, phase: 'after', operationId, operationKey, payload: body.snapshot, createdAt: now };
    const historyRow = sqlRows(this.sql.exec('SELECT sequence,digest_sha256 FROM nexus_task_history WHERE task_id=? ORDER BY sequence DESC LIMIT 1', taskId))[0];
    const historyRecord = { taskId, sequence: sqlNumber(historyRow?.sequence) + 1, event: { type: 'OPERATION_COMMITTED', operationId, operationKey, beforeCheckpointVersion: op.before_version, afterCheckpointVersion: version, resultDigest }, previousDigest: historyRow?.digest_sha256 || 'GENESIS', createdAt: now };
    let cpIntegrity, historyIntegrity;
    if (op.status === 'prepared') {
      try {
        cpIntegrity = await signedPayload(this.env, checkpoint);
        historyIntegrity = await signedPayload(this.env, this.historySignaturePayload(historyRecord));
      } catch { return json({ ok: false, error: 'CHECKPOINT_SIGNING_NOT_CONFIGURED' }, 503); }
    }

    return this.atomic(() => {
      const freshTask = sqlRows(this.sql.exec('SELECT latest_checkpoint_version,status FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
      const freshOp = sqlRows(this.sql.exec('SELECT status,result_digest,result_json,after_version FROM nexus_task_operations WHERE task_id=? AND operation_id=? AND operation_key=?', taskId, operationId, operationKey))[0];
      if (!freshTask || !freshOp) return json({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);

      let freshTool = null;
      if (toolCommit) {
        freshTool = sqlRows(this.sql.exec('SELECT status,result_digest,tool_name,operation_key FROM nexus_tool_operations WHERE task_id=? AND operation_id=? AND principal=?', taskId, operationId, 'primary'))[0];
        if (!freshTool || freshTool.tool_name !== toolCommit.toolName || freshTool.operation_key !== operationKey) return json({ ok: false, error: 'TOOL_OPERATION_COMMIT_CONFLICT' }, 409);
        if (freshTool.status === 'SUCCEEDED') {
          if (freshTool.result_digest !== toolCommit.resultDigest) return json({ ok: false, error: 'TOOL_RESULT_CONFLICT' }, 409);
          if (freshOp.status !== 'committed' || freshOp.result_digest !== resultDigest || freshOp.result_json !== resultJson) return json({ ok: false, error: 'DURABLE_OPERATION_COMMIT_CONFLICT' }, 409);
          return json({ ok: true, alreadyCommitted: true, toolCommitApplied: false, toolCommitReplayed: true, operationId, operationKey, afterCheckpointVersion: freshOp.after_version, result: parseJson(freshOp.result_json, null) });
        }
        if (freshTool.status !== expectedToolStatus || freshTool.result_digest) return json({ ok: false, error: 'TOOL_COMMIT_STATE_CONFLICT' }, 409);
      }

      if (freshOp.status === 'committed') {
        if (freshOp.result_digest !== resultDigest || freshOp.result_json !== resultJson) return json({ ok: false, error: 'OPERATION_ALREADY_COMMITTED_WITH_DIFFERENT_RESULT' }, 409);
        if (!toolCommit) return json({ ok: true, alreadyCommitted: true, operationId, operationKey, afterCheckpointVersion: freshOp.after_version });
        this.sql.exec("UPDATE nexus_tool_operations SET status='SUCCEEDED',result_json=?,result_digest=?,updated_at=?,lease_expires_at=NULL,error_code=NULL WHERE task_id=? AND operation_id=? AND principal=? AND status=?", toolCommit.canonicalResult, toolCommit.resultDigest, now, taskId, operationId, 'primary', expectedToolStatus);
        if (sqlNumber(sqlRows(this.sql.exec('SELECT changes() AS value'))[0]?.value) !== 1) throw new Error('ATOMIC_TOOL_COMMIT_UPDATE_FAILED');
        return json({ ok: true, alreadyCommitted: true, toolCommitApplied: true, toolCommitReplayed: false, operationId, operationKey, afterCheckpointVersion: freshOp.after_version, result: parseJson(freshOp.result_json, null) });
      }

      if (freshOp.status !== 'prepared' || sqlNumber(freshTask.latest_checkpoint_version) + 1 !== version) return json({ ok: false, error: 'CHECKPOINT_VERSION_CONFLICT' }, 409);
      const checkpointCount = sqlNumber(sqlRows(this.sql.exec('SELECT COUNT(*) AS total FROM nexus_task_checkpoints WHERE task_id=?', taskId))[0]?.total);
      if (checkpointCount >= MAX_CHECKPOINTS_PER_TASK) return json({ ok: false, error: 'TASK_CHECKPOINT_CAP_REACHED' }, 429);
      if (sqlNumber(sqlRows(this.sql.exec('SELECT COUNT(*) AS total FROM nexus_task_history WHERE task_id=?', taskId))[0]?.total) >= MAX_HISTORY_PER_TASK) return json({ ok: false, error: 'TASK_HISTORY_CAP_REACHED' }, 429);
      const sequenceNow = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(MAX(sequence),0) AS total FROM nexus_task_history WHERE task_id=?', taskId))[0]?.total);
      if (sequenceNow + 1 !== historyRecord.sequence) return json({ ok: false, error: 'TASK_HISTORY_CONFLICT' }, 409);

      this.sql.exec(`INSERT INTO nexus_task_checkpoints(task_id,version,phase,operation_id,operation_key,payload_json,digest_sha256,signature_hmac,created_at)
        VALUES(?,?,?,?,?,?,?,?,?)`, taskId, version, 'after', operationId, operationKey, snapshotJson, cpIntegrity.digest, cpIntegrity.signature, now);
      this.sql.exec(`UPDATE nexus_task_operations SET status='committed',result_json=?,result_digest=?,after_version=?,updated_at=? WHERE task_id=? AND operation_id=?`, resultJson, resultDigest, version, now, taskId, operationId);
      this.sql.exec("UPDATE nexus_durable_tasks SET status='running',latest_checkpoint_version=?,updated_at=? WHERE task_id=?", version, now, taskId);
      this.sql.exec(`INSERT INTO nexus_task_history(task_id,sequence,event_json,previous_digest,digest_sha256,signature_hmac,created_at)
        VALUES(?,?,?,?,?,?,?)`, taskId, historyRecord.sequence, canonicalJson(historyRecord), historyRecord.previousDigest, historyIntegrity.digest, historyIntegrity.signature, now);
      if (toolCommit) {
        this.sql.exec("UPDATE nexus_tool_operations SET status='SUCCEEDED',result_json=?,result_digest=?,updated_at=?,lease_expires_at=NULL,error_code=NULL WHERE task_id=? AND operation_id=? AND principal=? AND status=?", toolCommit.canonicalResult, toolCommit.resultDigest, now, taskId, operationId, 'primary', expectedToolStatus);
        if (sqlNumber(sqlRows(this.sql.exec('SELECT changes() AS value'))[0]?.value) !== 1) throw new Error('ATOMIC_TOOL_COMMIT_UPDATE_FAILED');
      }
      return json({ ok: true, alreadyCommitted: false, toolCommitApplied: toolCommit !== null, toolCommitReplayed: false, operationId, operationKey, afterCheckpointVersion: version, result: body.result }, 201);
    });
  }

  async updateDurableTaskStatus(body) {
    const { taskId, status } = body;
    const allowed = new Set(['ready', 'running', 'waiting', 'complete', 'failed', 'cancelled', 'expired']);
    if (!safeDurableTaskId(taskId) || !allowed.has(status)) return json({ ok: false, error: 'INVALID_DURABLE_TASK_STATUS' }, 400);
    const reason = typeof body.reason === 'string' ? body.reason.slice(0, 160) : null;
    const current = sqlRows(this.sql.exec('SELECT status FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
    if (!current) return json({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
    const transitions = {
      ready: ['running', 'failed', 'cancelled'],
      running: ['waiting', 'complete', 'failed', 'cancelled'],
      waiting: ['running', 'failed', 'cancelled'],
      complete: [], failed: [], cancelled: [], expired: []
    };
    if (current.status === status) return json({ ok: true, taskId, status, unchanged: true });
    if (!transitions[current.status]?.includes(status)) return json({ ok: false, error: 'INVALID_DURABLE_TASK_TRANSITION', from: current.status, to: status }, 409);
    const historyRow = sqlRows(this.sql.exec('SELECT sequence,digest_sha256 FROM nexus_task_history WHERE task_id=? ORDER BY sequence DESC LIMIT 1', taskId))[0];
    const sequence = sqlNumber(historyRow?.sequence) + 1;
    const previousDigest = historyRow?.digest_sha256 || 'GENESIS';
    const now = Date.now();
    const record = { taskId, sequence, event: { type: 'TASK_STATUS_CHANGED', from: current.status, to: status, reason }, previousDigest, createdAt: now };
    let integrity;
    try { integrity = await signedPayload(this.env, this.historySignaturePayload(record)); }
    catch { return json({ ok: false, error: 'CHECKPOINT_SIGNING_NOT_CONFIGURED' }, 503); }
    return this.atomic(() => {
      const latest = sqlRows(this.sql.exec('SELECT status FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
      if (!latest) return json({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
      if (latest.status !== current.status) return json({ ok: false, error: 'DURABLE_TASK_STATUS_CONFLICT' }, 409);
      const sequenceNow = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(MAX(sequence),0) AS total FROM nexus_task_history WHERE task_id=?', taskId))[0]?.total);
      if (sequenceNow + 1 !== sequence || sequenceNow >= MAX_HISTORY_PER_TASK) return json({ ok: false, error: 'TASK_HISTORY_CONFLICT_OR_CAP' }, 409);
      this.sql.exec('UPDATE nexus_durable_tasks SET status=?,updated_at=? WHERE task_id=?', status, now, taskId);
      this.sql.exec(`INSERT INTO nexus_task_history(task_id,sequence,event_json,previous_digest,digest_sha256,signature_hmac,created_at)
        VALUES(?,?,?,?,?,?,?)`, taskId, sequence, canonicalJson(record), previousDigest, integrity.digest, integrity.signature, now);
      return json({ ok: true, taskId, status, sequence });
    });
  }

  async durableTaskResume(taskId) {
    if (!safeDurableTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    const task = sqlRows(this.sql.exec('SELECT * FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
    if (!task) return json({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
    const taskPayload = this.taskRecordSignaturePayload(task);
    if (!await verifySignedPayload(this.env, taskPayload, { digest_sha256: task.payload_digest, signature_hmac: task.payload_signature })) {
      return json({ ok: false, error: 'DURABLE_TASK_INTEGRITY_FAILED' }, 409);
    }
    const historyRows = sqlRows(this.sql.exec('SELECT * FROM nexus_task_history WHERE task_id=? ORDER BY sequence ASC', taskId));
    let previousDigest = 'GENESIS';
    const verifiedEvents = [];
    for (let index = 0; index < historyRows.length; index += 1) {
      const row = historyRows[index];
      const record = parseJson(row.event_json, null);
      if (!record || record.sequence !== index + 1 || record.previousDigest !== previousDigest || row.previous_digest !== previousDigest || !await verifySignedPayload(this.env, this.historySignaturePayload(record), row)) {
        return json({ ok: false, error: 'EXECUTION_HISTORY_INTEGRITY_FAILED', sequence: row.sequence }, 409);
      }
      previousDigest = row.digest_sha256;
      verifiedEvents.push(record.event);
    }
    const checkpointRows = sqlRows(this.sql.exec('SELECT * FROM nexus_task_checkpoints WHERE task_id=? ORDER BY version DESC', taskId));
    let lastVerifiedCheckpoint = null;
    const invalidCheckpointVersions = [];    for (const row of checkpointRows) {
      const payload = parseJson(row.payload_json, null);
      if (payload === null || !await verifySignedPayload(this.env, this.checkpointSignaturePayload(row, payload), row)) {
        invalidCheckpointVersions.push(sqlNumber(row.version));
        continue;
      }
      lastVerifiedCheckpoint = { version: sqlNumber(row.version), phase: row.phase, operationId: row.operation_id, operationKey: row.operation_key, payload, createdAt: sqlNumber(row.created_at) };
      break;
    }
    if (!lastVerifiedCheckpoint) return json({ ok: false, error: 'NO_VERIFIED_CHECKPOINT' }, 409);
    const committedEvents = new Map(verifiedEvents.filter(item => item.type === 'OPERATION_COMMITTED').map(item => [item.operationKey, item.resultDigest]));
    const operations = sqlRows(this.sql.exec('SELECT * FROM nexus_task_operations WHERE task_id=? ORDER BY created_at ASC', taskId));
    const committedOperations = [];
    const pendingOperations = [];
    for (const operation of operations) {
      const operationInput = parseJson(operation.input_json, null);
      if (!operationInput || await sha256Hex(operationInput) !== operation.input_digest) {
        return json({ ok: false, error: 'OPERATION_INPUT_INTEGRITY_FAILED', operationKey: operation.operation_key }, 409);
      }
      if (operation.status === 'committed') {
        const result = parseJson(operation.result_json, null);
        if (committedEvents.get(operation.operation_key) !== operation.result_digest || result === null || await sha256Hex(result) !== operation.result_digest) {
          return json({ ok: false, error: 'OPERATION_COMMIT_INTEGRITY_FAILED', operationKey: operation.operation_key }, 409);
        }
        committedOperations.push({ operationId: operation.operation_id, operationKey: operation.operation_key, result, beforeCheckpointVersion: operation.before_version, afterCheckpointVersion: operation.after_version });
      } else pendingOperations.push({ operationId: operation.operation_id, operationKey: operation.operation_key, status: operation.status, beforeCheckpointVersion: operation.before_version, replayPrepared: operation.replay_prepared === 1 });
    }
    return json({ ok: true, task: { taskId, principal: task.principal, userId: task.user_id ?? null, status: task.status, createdAt: task.created_at, updatedAt: task.updated_at, expiresAt: task.retention_expires_at, workflowInstanceId: task.workflow_instance_id || taskId, payload: parseJson(task.payload_json, null) }, lastVerifiedCheckpoint, committedOperations, pendingOperations, invalidCheckpointVersions, historyCount: historyRows.length, resumable: !['complete','cancelled','expired'].includes(task.status) });
  }

  async startDurableTaskResume(body) {
    const taskId = body.taskId;
    const workflowInstanceId = body.workflowInstanceId;
    if (!safeDurableTaskId(taskId) || !safeDurableTaskId(workflowInstanceId) || workflowInstanceId.length > 100) {
      return json({ ok: false, error: 'INVALID_RESUME_REQUEST' }, 400);
    }
    if (this.isEmergencyStopped()) return json({ ok: false, error: 'EMERGENCY_STOP_ACTIVE' }, 503);
    const recoveredResponse = await this.durableTaskResume(taskId);
    if (!recoveredResponse.ok) return recoveredResponse;
    const recovered = await recoveredResponse.json();
    if (!recovered.resumable || !['failed', 'running'].includes(recovered.task.status)) {
      return json({ ok: false, error: 'DURABLE_TASK_NOT_RESUMABLE', status: recovered.task.status }, 409);
    }
    const unsafe = recovered.pendingOperations.filter(operation => !operation.replayPrepared);
    if (unsafe.length) return json({ ok: false, error: 'DURABLE_OPERATION_REQUIRES_RECONCILIATION', operationKeys: unsafe.map(item => item.operationKey) }, 409);
    if (!recovered.task.payload || typeof recovered.task.payload !== 'object') return json({ ok: false, error: 'DURABLE_TASK_PAYLOAD_UNAVAILABLE' }, 409);

    const now = Date.now();
    const timeout = numberEnv(this.env.NEXUS_TASK_TIMEOUT_MS, DEFAULT_TASK_TIMEOUT_MS, { min: 1000, max: 24 * 60 * 60_000 });
    const lease = numberEnv(this.env.NEXUS_TASK_LEASE_MS, DEFAULT_TASK_LEASE_MS, { min: 30_000, max: 24 * 60 * 60_000 });
    const control = sqlRows(this.sql.exec('SELECT status,lease_expires_at FROM nexus_tasks WHERE task_id=?', taskId))[0];
    if (control?.status === 'running' && sqlNumber(control.lease_expires_at) > now) return json({ ok: false, error: 'DURABLE_TASK_STILL_ACTIVE' }, 409);
    if (control?.status === 'waiting') return json({ ok: false, error: 'DURABLE_TASK_WAITING_FOR_INPUT' }, 409);
    if (control?.status === 'cancelled' || control?.status === 'complete') return json({ ok: false, error: 'CONTROL_TASK_NOT_RESUMABLE' }, 409);

    const globalLimit = numberEnv(this.env.NEXUS_MAX_CONCURRENCY, DEFAULT_GLOBAL_CONCURRENCY, { min: 1, max: 100 });
    const principalLimit = numberEnv(this.env.NEXUS_MAX_USER_CONCURRENCY, DEFAULT_PRINCIPAL_CONCURRENCY, { min: 1, max: 100 });
    const historyRow = sqlRows(this.sql.exec('SELECT sequence,digest_sha256 FROM nexus_task_history WHERE task_id=? ORDER BY sequence DESC LIMIT 1', taskId))[0];
    const sequence = sqlNumber(historyRow?.sequence) + 1;
    if (sequence > MAX_HISTORY_PER_TASK) return json({ ok: false, error: 'TASK_HISTORY_CAP_REACHED' }, 429);
    const record = {
      taskId, sequence,
      event: { type: 'TASK_RESUME_STARTED', previousWorkflowInstanceId: recovered.task.workflowInstanceId || taskId, workflowInstanceId, checkpointVersion: recovered.lastVerifiedCheckpoint.version },
      previousDigest: historyRow?.digest_sha256 || 'GENESIS', createdAt: now,
    };
    let integrity;
    try { integrity = await signedPayload(this.env, this.historySignaturePayload(record)); }
    catch { return json({ ok: false, error: 'CHECKPOINT_SIGNING_NOT_CONFIGURED' }, 503); }

    return this.atomic(() => {
      const current = sqlRows(this.sql.exec('SELECT status,workflow_instance_id,retention_expires_at FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
      if (!current || current.retention_expires_at <= now) return json({ ok: false, error: 'DURABLE_TASK_EXPIRED' }, 410);
      if (!['failed', 'running'].includes(current.status)) return json({ ok: false, error: 'DURABLE_TASK_NOT_RESUMABLE', status: current.status }, 409);
      const controlNow = sqlRows(this.sql.exec('SELECT status,lease_expires_at FROM nexus_tasks WHERE task_id=?', taskId))[0];
      if (controlNow?.status === 'running' && sqlNumber(controlNow.lease_expires_at) > now) return json({ ok: false, error: 'DURABLE_TASK_STILL_ACTIVE' }, 409);
      if (controlNow?.status === 'waiting' || controlNow?.status === 'cancelled' || controlNow?.status === 'complete') return json({ ok: false, error: 'CONTROL_TASK_NOT_RESUMABLE' }, 409);
      const activeCounts = sqlRows(this.sql.exec("SELECT COUNT(*) AS total,SUM(CASE WHEN principal='primary' THEN 1 ELSE 0 END) AS principal_total FROM nexus_tasks WHERE status='running' AND lease_expires_at>? AND task_id<>?", now, taskId))[0] || {};
      if (sqlNumber(activeCounts.total) >= globalLimit) return json({ ok: false, error: 'GLOBAL_CONCURRENCY_LIMIT' }, 429);
      if (sqlNumber(activeCounts.principal_total) >= principalLimit) return json({ ok: false, error: 'PRINCIPAL_CONCURRENCY_LIMIT' }, 429);
      const historyNow = sqlRows(this.sql.exec('SELECT COALESCE(MAX(sequence),0) AS total FROM nexus_task_history WHERE task_id=?', taskId))[0];
      if (sqlNumber(historyNow?.total) + 1 !== sequence) return json({ ok: false, error: 'TASK_HISTORY_CONFLICT' }, 409);
      if (controlNow) {
        this.sql.exec("UPDATE nexus_tasks SET status='running',updated_at=?,deadline_at=?,lease_expires_at=?,cancel_reason=NULL WHERE task_id=?", now, now + timeout, now + lease, taskId);
      } else {
        this.sql.exec(`INSERT INTO nexus_tasks(task_id,principal,status,created_at,updated_at,deadline_at,lease_expires_at) VALUES(?,'primary','running',?,?,?,?)`, taskId, now, now, now + timeout, now + lease);
      }
      this.sql.exec("UPDATE nexus_durable_tasks SET status='running',workflow_instance_id=?,updated_at=? WHERE task_id=?", workflowInstanceId, now, taskId);
      this.sql.exec(`INSERT INTO nexus_task_history(task_id,sequence,event_json,previous_digest,digest_sha256,signature_hmac,created_at)
        VALUES(?,?,?,?,?,?,?)`, taskId, sequence, canonicalJson(record), record.previousDigest, integrity.digest, integrity.signature, now);
      return json({ ok: true, taskId, workflowInstanceId, status: 'running', payload: recovered.task.payload, checkpoint: recovered.lastVerifiedCheckpoint, committedOperations: recovered.committedOperations, replayablePendingOperations: recovered.pendingOperations });
    });
  }

  async durableTaskHistory(taskId) {
    const result = await this.durableTaskResume(taskId);
    if (!result.ok) return result;
    const rows = sqlRows(this.sql.exec('SELECT event_json FROM nexus_task_history WHERE task_id=? ORDER BY sequence ASC', taskId));
    const body = await result.json();
    return json({ ok: true, taskId, history: rows.map(row => parseJson(row.event_json, null)?.event).filter(Boolean), integrity: { verified: true, entries: rows.length }, checkpoint: body.lastVerifiedCheckpoint });
  }

  async appendExecutionEvent(taskId, event) {
    if (!safeDurableTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    const checked = validateExecutionEvent(event);
    if (!checked.ok) return json({ ok: false, error: checked.code }, 400);
    for (let attempt = 0; attempt < 3; attempt += 1) {
      const task = sqlRows(this.sql.exec('SELECT task_id FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
      if (!task) return json({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
      const previous = sqlRows(this.sql.exec('SELECT sequence,digest_sha256 FROM nexus_execution_events WHERE task_id=? ORDER BY sequence DESC LIMIT 1', taskId))[0];
      const sequence = sqlNumber(previous?.sequence) + 1;
      const now = Date.now();
      const record = { schema: 'nexus-execution-event-0.31', taskId, principal: 'primary', sequence, event, previousDigest: previous?.digest_sha256 || 'GENESIS', createdAt: now };
      let integrity;
      try { integrity = await signedPayload(this.env, record); }
      catch { return json({ ok: false, error: 'EXECUTION_EVENT_SIGNING_UNAVAILABLE' }, 503); }
      const response = this.atomic(() => {
        const latest = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(MAX(sequence),0) AS value FROM nexus_execution_events WHERE task_id=?', taskId))[0]?.value);
        if (latest + 1 !== sequence) return null;
        const count = sqlNumber(sqlRows(this.sql.exec('SELECT COUNT(*) AS value FROM nexus_execution_events WHERE task_id=?', taskId))[0]?.value);
        if (count >= 500) return json({ ok: false, error: 'EXECUTION_EVENT_CAP_REACHED' }, 429);
        this.sql.exec(`INSERT INTO nexus_execution_events(task_id,sequence,event_json,previous_digest,digest_sha256,signature_hmac,created_at) VALUES(?,?,?,?,?,?,?)`, taskId, sequence, canonicalJson(record), record.previousDigest, integrity.digest, integrity.signature, now);
        return json({ ok: true, taskId, sequence, digest: integrity.digest }, 201);
      });
      if (response) return response;
    }
    return json({ ok: false, error: 'EXECUTION_EVENT_SEQUENCE_CONFLICT' }, 409);
  }

  async listExecutionEvents(taskId) {
    if (typeof taskId !== 'string' || !safeDurableTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    const rows = sqlRows(this.sql.exec('SELECT * FROM nexus_execution_events WHERE task_id=? ORDER BY sequence ASC LIMIT 500', taskId));
    let previousDigest = 'GENESIS';
    const events = [];
    for (let index = 0; index < rows.length; index += 1) {
      const row = rows[index]; const record = parseJson(row.event_json, null);
      if (!record || record.sequence !== index + 1 || record.previousDigest !== previousDigest || row.previous_digest !== previousDigest || !await verifySignedPayload(this.env, record, row)) {
        return json({ ok: false, error: 'EXECUTION_EVENT_INTEGRITY_FAILED', sequence: index + 1 }, 409);
      }
      const checked = validateExecutionEvent(record.event);
      if (!checked.ok) return json({ ok: false, error: 'EXECUTION_EVENT_SCHEMA_INVALID', sequence: index + 1 }, 409);
      previousDigest = row.digest_sha256;
      events.push({ sequence: record.sequence, createdAt: record.createdAt, ...record.event, integrity: 'verified' });
    }
    return json({ ok: true, taskId, events, integrity: { verified: true, entries: events.length } });
  }

  async readSelfHealingState(taskId) {
    if (!safeDurableTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    const current = sqlRows(this.sql.exec('SELECT * FROM nexus_self_healing_runs WHERE task_id=?', taskId))[0];
    if (!current) return json({ ok: false, error: 'SELF_HEALING_STATE_NOT_FOUND' }, 404);
    const history = sqlRows(this.sql.exec('SELECT * FROM nexus_self_healing_history WHERE task_id=? ORDER BY revision ASC', taskId));
    if (!history.length || history.length > 256) return json({ ok: false, error: 'SELF_HEALING_HISTORY_INTEGRITY_FAILED' }, 409);
    let previousDigest = 'GENESIS';
    let lastCheckpoint = null;
    for (let index = 0; index < history.length; index += 1) {
      const row = history[index];
      const checkpoint = parseJson(row.checkpoint_json, null);
      if (!checkpoint || checkpoint.revision !== index + 1 || sqlNumber(row.revision) !== index + 1 || checkpoint.previousDigest !== previousDigest || row.previous_digest !== previousDigest || !await verifySignedPayload(this.env, checkpoint, row)) {
        return json({ ok: false, error: 'SELF_HEALING_HISTORY_INTEGRITY_FAILED', revision: index + 1 }, 409);
      }
      previousDigest = row.digest_sha256;
      lastCheckpoint = checkpoint;
    }
    const currentCheckpoint = parseJson(current.state_json, null);
    if (!currentCheckpoint || sqlNumber(current.revision) !== history.length || currentCheckpoint.revision !== history.length || current.digest_sha256 !== previousDigest || canonicalJson(currentCheckpoint) !== canonicalJson(lastCheckpoint) || !await verifySignedPayload(this.env, currentCheckpoint, current)) {
      return json({ ok: false, error: 'SELF_HEALING_HEAD_INTEGRITY_FAILED' }, 409);
    }
    const eventResponse = await this.listExecutionEvents(taskId);
    if (!eventResponse.ok) return json({ ok: false, error: 'EXECUTION_EVENT_INTEGRITY_FAILED' }, 409);
    const eventBody = await eventResponse.json();
    const durableResponse = await this.durableTaskResume(taskId);
    if (!durableResponse.ok) return json({ ok: false, error: 'DURABLE_CHECKPOINT_INTEGRITY_FAILED' }, 409);
    const durableBody = await durableResponse.json();
    if (!durableBody.lastVerifiedCheckpoint) return json({ ok: false, error: 'DURABLE_CHECKPOINT_MISSING' }, 409);
    if (Array.isArray(durableBody.invalidCheckpointVersions) && durableBody.invalidCheckpointVersions.length > 0) return json({ ok: false, error: 'DURABLE_CHECKPOINT_INTEGRITY_FAILED', invalidCheckpointVersions: durableBody.invalidCheckpointVersions }, 409);
    const boundTransitionEvents = new Set((eventBody.events || []).filter(item => item.eventType === 'SELF_HEALING_TRANSITION' && typeof item.checkpointDigest === 'string').map(item => `${item.checkpointDigest}:${item.selfHealingState}`));
    for (const row of history) {
      const checkpoint = parseJson(row.checkpoint_json, null);
      if (!boundTransitionEvents.has(`${row.digest_sha256}:${checkpoint?.state}`)) return json({ ok: false, error: 'SELF_HEALING_EVENT_BINDING_MISSING', revision: row.revision }, 409);
    }
    return json({
      ok: true,
      taskId,
      state: {
        ...currentCheckpoint,
        counters: { ...currentCheckpoint.counters, toolCalls: sqlNumber(sqlRows(this.sql.exec('SELECT tool_calls FROM nexus_task_execution_counters WHERE task_id=?', taskId))[0]?.tool_calls) },
      },
      lease: { holderId: current.lease_holder_id || null, fencingToken: sqlNumber(current.lease_fencing_token), expiresAt: sqlNumber(current.lease_expires_at) },
      integrity: { selfHealingHistoryVerified: true, selfHealingEntries: history.length, executionEventsVerified: eventBody.integrity?.verified === true, executionEvents: eventBody.events?.length || 0, durableHistoryVerified: true, durableHistoryEntries: durableBody.historyCount, durableCheckpointVersion: durableBody.lastVerifiedCheckpoint.version },
    });
  }

  async initializeSelfHealing(taskId) {
    if (!safeDurableTaskId(taskId)) return json({ ok: false, error: 'INVALID_TASK_ID' }, 400);
    const durable = sqlRows(this.sql.exec('SELECT task_id FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
    if (!durable) return json({ ok: false, error: 'DURABLE_TASK_NOT_FOUND' }, 404);
    const existing = sqlRows(this.sql.exec('SELECT task_id FROM nexus_self_healing_runs WHERE task_id=?', taskId))[0];
    if (existing) return this.readSelfHealingState(taskId);
    const eventPrevious = sqlRows(this.sql.exec('SELECT sequence,digest_sha256 FROM nexus_execution_events WHERE task_id=? ORDER BY sequence DESC LIMIT 1', taskId))[0];
    const now = Date.now();
    const checkpoint = {
      schema: 'nexus-self-healing-state-0.32', taskId, principal: 'primary', revision: 1, integrityKeyVersion: String(this.env.NEXUS_CHECKPOINT_HMAC_KEY_VERSION || 'v1').slice(0, 32),
      previousDigest: 'GENESIS', state: 'CREATED',
      counters: { iterations: 0, repairAttempts: 0, repairAttemptsByStep: {}, modelCalls: 0, workflowSteps: 0 },
      lastStepId: null, lastFailureId: null, lastRepairId: null, lastFailureClassification: null, lastReasonCode: null,
      eventAnchor: { sequence: sqlNumber(eventPrevious?.sequence), digest: eventPrevious?.digest_sha256 || 'GENESIS' },
      transition: { from: null, to: 'CREATED', summary: 'The bounded self-healing controller initialized with immutable server-enforced limits.' },
      limits: { maxRepairsPerStep: SELF_HEALING_LIMITS.maxRepairsPerStep, maxRepairsPerTask: SELF_HEALING_LIMITS.maxRepairsPerTask, maxIterationsPerTask: SELF_HEALING_LIMITS.maxIterationsPerTask, maxToolCallsPerTask: SELF_HEALING_LIMITS.maxToolCallsPerTask, maxWorkflowSteps: SELF_HEALING_LIMITS.maxWorkflowSteps },
      createdAt: now, updatedAt: now,
    };
    const integrity = await signedPayload(this.env, checkpoint);
    const seq = sqlNumber(eventPrevious?.sequence) + 1;
    const event = { eventType: 'SELF_HEALING_TRANSITION', status: 'running', summary: checkpoint.transition.summary, selfHealingState: 'CREATED', checkpointDigest: integrity.digest };
    const eventRecord = { schema: 'nexus-execution-event-0.32', taskId, principal: 'primary', sequence: seq, event, previousDigest: eventPrevious?.digest_sha256 || 'GENESIS', integrityKeyVersion: String(this.env.NEXUS_CHECKPOINT_HMAC_KEY_VERSION || 'v1').slice(0, 32), createdAt: now };
    const eventIntegrity = await signedPayload(this.env, eventRecord);
    const committed = this.atomic(() => {
      if (sqlRows(this.sql.exec('SELECT task_id FROM nexus_self_healing_runs WHERE task_id=?', taskId))[0]) return false;
      const latestEvent = sqlRows(this.sql.exec('SELECT sequence,digest_sha256 FROM nexus_execution_events WHERE task_id=? ORDER BY sequence DESC LIMIT 1', taskId))[0];
      if (sqlNumber(latestEvent?.sequence) !== sqlNumber(eventPrevious?.sequence) || (latestEvent?.digest_sha256 || 'GENESIS') !== (eventPrevious?.digest_sha256 || 'GENESIS')) return null;
      this.sql.exec('INSERT INTO nexus_self_healing_history(task_id,revision,checkpoint_json,previous_digest,digest_sha256,signature_hmac,created_at) VALUES(?,?,?,?,?,?,?)', taskId, 1, canonicalJson(checkpoint), 'GENESIS', integrity.digest, integrity.signature, now);
      this.sql.exec('INSERT INTO nexus_self_healing_runs(task_id,state_json,revision,digest_sha256,signature_hmac,lease_fencing_token,created_at,updated_at) VALUES(?,?,?,?,?,0,?,?)', taskId, canonicalJson(checkpoint), 1, integrity.digest, integrity.signature, now, now);
      this.sql.exec('INSERT INTO nexus_task_execution_counters(task_id,tool_calls) VALUES(?,0)', taskId);
      this.sql.exec('INSERT INTO nexus_execution_events(task_id,sequence,event_json,previous_digest,digest_sha256,signature_hmac,created_at) VALUES(?,?,?,?,?,?,?)', taskId, seq, canonicalJson(eventRecord), eventRecord.previousDigest, eventIntegrity.digest, eventIntegrity.signature, now);
      return true;
    });
    if (committed === null) return json({ ok: false, error: 'SELF_HEALING_INIT_CONFLICT' }, 409);
    return this.readSelfHealingState(taskId);
  }

  async acquireSelfHealingLease(body) {
    if (!body || typeof body !== 'object' || Object.keys(body).some(key => !['taskId', 'holderId'].includes(key)) || !safeDurableTaskId(body.taskId) || typeof body.holderId !== 'string' || !/^[a-zA-Z0-9._:-]{3,160}$/.test(body.holderId)) return json({ ok: false, error: 'INVALID_SELF_HEALING_LEASE' }, 400);
    const verified = await this.readSelfHealingState(body.taskId);
    if (!verified.ok) return verified;
    const current = await verified.json();
    const now = Date.now();
    const result = this.atomic(() => {
      const row = sqlRows(this.sql.exec('SELECT lease_holder_id,lease_fencing_token,lease_expires_at FROM nexus_self_healing_runs WHERE task_id=?', body.taskId))[0];
      if (!row) return { error: 'SELF_HEALING_STATE_NOT_FOUND', status: 404 };
      if (row.lease_holder_id && row.lease_holder_id !== body.holderId && sqlNumber(row.lease_expires_at) > now) return { error: 'SELF_HEALING_LEASE_HELD', status: 409 };
      // Every explicit acquisition fences every older worker, including duplicate
      // deliveries carrying the same workflow-instance holder ID.
      const fencingToken = sqlNumber(row.lease_fencing_token) + 1;
      this.sql.exec('UPDATE nexus_self_healing_runs SET lease_holder_id=?,lease_fencing_token=?,lease_expires_at=?,updated_at=? WHERE task_id=?', body.holderId, fencingToken, now + SELF_HEALING_LIMITS.leaseMs, now, body.taskId);
      return { fencingToken, expiresAt: now + SELF_HEALING_LIMITS.leaseMs };
    });
    if (result.error) return json({ ok: false, error: result.error }, result.status);
    return json({ ok: true, state: current.state, fencingToken: result.fencingToken, expiresAt: result.expiresAt });
  }

  async checkSelfHealing(body) {
    if (!body || !safeDurableTaskId(body.taskId) || !Number.isSafeInteger(body.fencingToken) || body.fencingToken < 1) return json({ ok: false, error: 'INVALID_SELF_HEALING_CHECK' }, 400);
    if (this.isEmergencyStopped()) return json({ ok: false, error: 'EMERGENCY_STOP_ACTIVE' }, 503);
    const task = sqlRows(this.sql.exec('SELECT status,deadline_at,cancel_reason FROM nexus_tasks WHERE task_id=?', body.taskId))[0];
    if (!task) return json({ ok: false, error: 'TASK_NOT_REGISTERED' }, 404);
    if (task.status === 'cancelled' || task.cancel_reason) return json({ ok: false, error: 'TASK_CANCELLED' }, 409);
    if (task.status === 'expired') return json({ ok: false, error: 'TASK_DEADLINE_EXCEEDED' }, 408);
    if (task.status !== 'running') return json({ ok: false, error: `TASK_${String(task.status).toUpperCase()}` }, 409);
    if (sqlNumber(task.deadline_at) <= Date.now()) return json({ ok: false, error: 'TASK_DEADLINE_EXCEEDED' }, 408);
    const verified = await this.readSelfHealingState(body.taskId);
    if (!verified.ok) return verified;
    const now = Date.now();
    const lease = this.atomic(() => {
      const row = sqlRows(this.sql.exec('SELECT lease_holder_id,lease_fencing_token,lease_expires_at FROM nexus_self_healing_runs WHERE task_id=?', body.taskId))[0];
      if (!row || sqlNumber(row.lease_fencing_token) !== body.fencingToken || sqlNumber(row.lease_expires_at) <= now) return false;
      this.sql.exec('UPDATE nexus_self_healing_runs SET lease_expires_at=?,updated_at=? WHERE task_id=? AND lease_fencing_token=?', now + SELF_HEALING_LIMITS.leaseMs, now, body.taskId, body.fencingToken);
      return true;
    });
    if (!lease) return json({ ok: false, error: 'SELF_HEALING_STALE_FENCING_TOKEN' }, 409);
    return json({ ok: true, state: (await verified.json()).state, leaseExpiresAt: now + SELF_HEALING_LIMITS.leaseMs });
  }

  async persistSelfHealingCheckpoint({ taskId, fencingToken, expectedRevision, nextState, summary, stepId = null, failureClassification = null, repairProposal = null, reasonCode = null, repairAttempt = null, iteration = null, counterDelta = null }) {
    if (!safeDurableTaskId(taskId) || !SELF_HEALING_STATES.includes(nextState) || typeof summary !== 'string' || !summary.trim() || summary.length > 300) return json({ ok: false, error: 'INVALID_SELF_HEALING_TRANSITION' }, 400);
    const verified = await this.readSelfHealingState(taskId);
    if (!verified.ok) return verified;
    const before = (await verified.json()).state;
    if (before.revision !== expectedRevision) return json({ ok: false, error: 'SELF_HEALING_REVISION_CONFLICT', currentRevision: before.revision }, 409);
    if (!Number.isSafeInteger(fencingToken) || fencingToken < 1) return json({ ok: false, error: 'INVALID_SELF_HEALING_FENCING_TOKEN' }, 400);
    if (nextState !== before.state && !(SELF_HEALING_TRANSITIONS[before.state] || []).includes(nextState)) return json({ ok: false, error: 'SELF_HEALING_TRANSITION_NOT_ALLOWED', from: before.state, to: nextState }, 409);
    if (repairProposal) {
      const check = validateRepairProposal(repairProposal, { taskId, stepId: stepId || repairProposal.parentStepId, repairAttempt });
      if (!check.ok) return json({ ok: false, error: check.code }, 400);
    }
    const eventPrevious = sqlRows(this.sql.exec('SELECT sequence,digest_sha256 FROM nexus_execution_events WHERE task_id=? ORDER BY sequence DESC LIMIT 1', taskId))[0];
    const now = Date.now();
    const counters = {
      iterations: before.counters.iterations + (counterDelta?.iterations || 0),
      repairAttempts: before.counters.repairAttempts + (counterDelta?.repairAttempts || 0),
      repairAttemptsByStep: { ...before.counters.repairAttemptsByStep },
      modelCalls: before.counters.modelCalls + (counterDelta?.modelCalls || 0),
      workflowSteps: before.counters.workflowSteps + (counterDelta?.workflowSteps || 0),
    };
    if (counterDelta?.repairAttempts && stepId) counters.repairAttemptsByStep[stepId] = (counters.repairAttemptsByStep[stepId] || 0) + counterDelta.repairAttempts;
    const transition = { from: before.state, to: nextState, summary };
    const retainedProposal = repairProposal || (['REPAIR_PROPOSED', 'REPAIR_VALIDATED', 'REPAIR_EXECUTING', 'VERIFYING'].includes(nextState) ? before.transition?.repairProposal : null);
    const retainedFailureClassification = failureClassification || before.transition?.failureClassification || before.lastFailureClassification || null;
    const retainedReasonCode = reasonCode || before.transition?.reasonCode || before.lastReasonCode || null;
    if (retainedProposal) transition.repairProposal = retainedProposal;
    if (retainedFailureClassification) transition.failureClassification = retainedFailureClassification;
    if (retainedReasonCode) transition.reasonCode = retainedReasonCode;
    const checkpoint = {
      schema: 'nexus-self-healing-state-0.32', taskId, principal: 'primary', revision: before.revision + 1, integrityKeyVersion: String(this.env.NEXUS_CHECKPOINT_HMAC_KEY_VERSION || before.integrityKeyVersion || 'v1').slice(0, 32),
      previousDigest: before.digest || before.previousDigest || (sqlNumber(before.revision) === 1 ? 'GENESIS' : ''),
      state: nextState, counters, lastStepId: stepId || before.lastStepId || null,
      lastFailureId: repairProposal?.originalFailureId || before.lastFailureId || null,
      lastRepairId: repairProposal?.repairId || before.lastRepairId || null,
      lastFailureClassification: failureClassification || before.lastFailureClassification || null,
      lastReasonCode: reasonCode || before.lastReasonCode || null,
      eventAnchor: { sequence: sqlNumber(eventPrevious?.sequence), digest: eventPrevious?.digest_sha256 || 'GENESIS' },
      transition, limits: before.limits, createdAt: before.createdAt, updatedAt: now,
    };
    // The history row's previous_digest, rather than an embedded prior hash, is authoritative.
    const previousHistory = sqlRows(this.sql.exec('SELECT digest_sha256 FROM nexus_self_healing_history WHERE task_id=? ORDER BY revision DESC LIMIT 1', taskId))[0];
    checkpoint.previousDigest = previousHistory?.digest_sha256 || 'GENESIS';
    const integrity = await signedPayload(this.env, checkpoint);
    const eventStatus = nextState === 'REPAIR_PROPOSED' ? 'proposed' : ['FAILED', 'RECOVERY_REQUIRED', 'CANCELLED', 'BUDGET_EXHAUSTED', 'EMERGENCY_STOPPED'].includes(nextState) ? 'failed' : nextState === 'SUCCEEDED' ? 'succeeded' : 'running';
    const event = {
      eventType: 'SELF_HEALING_TRANSITION', status: eventStatus, summary,
      selfHealingState: nextState, checkpointDigest: integrity.digest,
      ...(stepId ? { stepId } : {}), ...(repairProposal ? { repairId: repairProposal.repairId, failureId: repairProposal.originalFailureId } : {}),
      ...(Number.isSafeInteger(repairAttempt) && repairAttempt > 0 ? { repairAttempt } : {}),
      ...(Number.isSafeInteger(iteration) && iteration > 0 ? { iteration } : {}),
      ...(failureClassification || reasonCode ? { metadata: { ...(failureClassification ? { failureClassification } : {}), ...(reasonCode ? { reasonCode } : {}), ...(counterDelta?.modelCalls ? { modelCalls: counterDelta.modelCalls } : {}), ...(counterDelta?.workflowSteps ? { workflowSteps: counterDelta.workflowSteps } : {}) } } : {}),
    };
    const eventCheck = validateExecutionEvent(event);
    if (!eventCheck.ok) return json({ ok: false, error: eventCheck.code }, 400);
    const sequence = sqlNumber(eventPrevious?.sequence) + 1;
    const eventRecord = { schema: 'nexus-execution-event-0.32', taskId, principal: 'primary', sequence, event, previousDigest: eventPrevious?.digest_sha256 || 'GENESIS', integrityKeyVersion: String(this.env.NEXUS_CHECKPOINT_HMAC_KEY_VERSION || before.integrityKeyVersion || 'v1').slice(0, 32), createdAt: now };
    const eventIntegrity = await signedPayload(this.env, eventRecord);
    const commit = this.atomic(() => {
      const run = sqlRows(this.sql.exec('SELECT revision,lease_fencing_token,lease_expires_at FROM nexus_self_healing_runs WHERE task_id=?', taskId))[0];
      const historyHead = sqlRows(this.sql.exec('SELECT revision,digest_sha256 FROM nexus_self_healing_history WHERE task_id=? ORDER BY revision DESC LIMIT 1', taskId))[0];
      const eventHead = sqlRows(this.sql.exec('SELECT sequence,digest_sha256 FROM nexus_execution_events WHERE task_id=? ORDER BY sequence DESC LIMIT 1', taskId))[0];
      if (!run || sqlNumber(run.revision) !== expectedRevision || sqlNumber(historyHead?.revision) !== expectedRevision || historyHead?.digest_sha256 !== checkpoint.previousDigest || sqlNumber(eventHead?.sequence) !== sqlNumber(eventPrevious?.sequence) || (eventHead?.digest_sha256 || 'GENESIS') !== (eventPrevious?.digest_sha256 || 'GENESIS')) return false;
      if (sqlNumber(run.lease_fencing_token) !== fencingToken || sqlNumber(run.lease_expires_at) <= now) return 'STALE_LEASE';
      if (!['CANCELLED', 'EMERGENCY_STOPPED', 'FAILED', 'RECOVERY_REQUIRED', 'BUDGET_EXHAUSTED'].includes(nextState)) {
        if (this.isEmergencyStopped()) return 'EMERGENCY_STOP_ACTIVE';
        const control = sqlRows(this.sql.exec('SELECT status,deadline_at,cancel_reason FROM nexus_tasks WHERE task_id=?', taskId))[0];
        if (!control || control.status === 'cancelled' || control.cancel_reason) return 'TASK_CANCELLED';
        if (control.status === 'expired' || sqlNumber(control.deadline_at) <= now) return 'TASK_DEADLINE_EXCEEDED';
        if (control.status !== 'running') return 'TASK_NOT_RUNNING';
      }
      if (sqlNumber(eventHead?.sequence) >= 500) return 'EVENT_CAP';
      this.sql.exec('INSERT INTO nexus_self_healing_history(task_id,revision,checkpoint_json,previous_digest,digest_sha256,signature_hmac,created_at) VALUES(?,?,?,?,?,?,?)', taskId, checkpoint.revision, canonicalJson(checkpoint), checkpoint.previousDigest, integrity.digest, integrity.signature, now);
      this.sql.exec('UPDATE nexus_self_healing_runs SET state_json=?,revision=?,digest_sha256=?,signature_hmac=?,updated_at=? WHERE task_id=? AND revision=?', canonicalJson(checkpoint), checkpoint.revision, integrity.digest, integrity.signature, now, taskId, expectedRevision);
      this.sql.exec('INSERT INTO nexus_execution_events(task_id,sequence,event_json,previous_digest,digest_sha256,signature_hmac,created_at) VALUES(?,?,?,?,?,?,?)', taskId, sequence, canonicalJson(eventRecord), eventRecord.previousDigest, eventIntegrity.digest, eventIntegrity.signature, now);
      return true;
    });
    if (commit === 'STALE_LEASE') return json({ ok: false, error: 'SELF_HEALING_STALE_FENCING_TOKEN' }, 409);
    if (commit === 'EVENT_CAP') return json({ ok: false, error: 'EXECUTION_EVENT_CAP_REACHED' }, 429);
    if (commit === 'EMERGENCY_STOP_ACTIVE') return json({ ok: false, error: 'EMERGENCY_STOP_ACTIVE' }, 503);
    if (commit === 'TASK_CANCELLED') return json({ ok: false, error: 'TASK_CANCELLED' }, 409);
    if (commit === 'TASK_DEADLINE_EXCEEDED') return json({ ok: false, error: 'TASK_DEADLINE_EXCEEDED' }, 408);
    if (commit === 'TASK_NOT_RUNNING') return json({ ok: false, error: 'TASK_NOT_RUNNING' }, 409);
    if (!commit) return json({ ok: false, error: 'SELF_HEALING_CONCURRENT_UPDATE' }, 409);
    this.broadcast(taskId, { type: 'self_healing', state: nextState, revision: checkpoint.revision });
    return json({ ok: true, state: checkpoint, digest: integrity.digest, eventSequence: sequence });
  }

  async transitionSelfHealing(body) {
    const allowed = ['taskId', 'fencingToken', 'expectedRevision', 'toState', 'stepId', 'summary', 'failureClassification', 'repairProposal', 'reasonCode', 'repairAttempt', 'iteration'];
    if (!body || typeof body !== 'object' || Array.isArray(body) || Object.keys(body).some(key => !allowed.includes(key)) || !safeDurableTaskId(body.taskId) || !SELF_HEALING_STATES.includes(body.toState) || typeof body.summary !== 'string') return json({ ok: false, error: 'INVALID_SELF_HEALING_TRANSITION_SCHEMA' }, 400);
    const current = await this.readSelfHealingState(body.taskId);
    if (!current.ok) return current;
    const state = (await current.json()).state;
    if (state.revision !== body.expectedRevision) return json({ ok: false, error: 'SELF_HEALING_REVISION_CONFLICT', currentRevision: state.revision }, 409);
    return this.persistSelfHealingCheckpoint({ ...body, nextState: body.toState });
  }

  async admitSelfHealing(body) {
    const allowed = ['taskId', 'fencingToken', 'kind', 'stepId'];
    if (!body || typeof body !== 'object' || Array.isArray(body) || Object.keys(body).some(key => !allowed.includes(key)) || !safeDurableTaskId(body.taskId) || !['iteration', 'repair', 'model', 'workflow_steps'].includes(body.kind) || (body.stepId !== undefined && (typeof body.stepId !== 'string' || !/^[a-zA-Z0-9._:-]{1,100}$/.test(body.stepId)))) return json({ ok: false, error: 'INVALID_SELF_HEALING_ADMISSION' }, 400);
    const checked = await this.checkSelfHealing({ taskId: body.taskId, fencingToken: body.fencingToken });
    if (!checked.ok) return checked;
    const response = await this.readSelfHealingState(body.taskId);
    if (!response.ok) return response;
    const state = (await response.json()).state;
    const stepKey = body.stepId || 'task';
    const delta = { iterations: 0, repairAttempts: 0, modelCalls: 0, workflowSteps: 0 };
    let reasonCode = null;
    if (body.kind === 'iteration') {
      if (state.counters.iterations >= SELF_HEALING_LIMITS.maxIterationsPerTask) reasonCode = 'SELF_HEALING_ITERATION_LIMIT';
      else delta.iterations = 1;
    } else if (body.kind === 'repair') {
      if ((state.counters.repairAttemptsByStep[stepKey] || 0) >= SELF_HEALING_LIMITS.maxRepairsPerStep || state.counters.repairAttempts >= SELF_HEALING_LIMITS.maxRepairsPerTask) reasonCode = 'SELF_HEALING_REPAIR_LIMIT';
      else delta.repairAttempts = 1;
    } else if (body.kind === 'model') {
      if (state.counters.modelCalls >= 100) reasonCode = 'MODEL_CALL_LIMIT_EXCEEDED';
      else delta.modelCalls = 1;
    } else if (body.kind === 'workflow_steps') {
      if (state.counters.workflowSteps >= SELF_HEALING_LIMITS.maxWorkflowSteps) reasonCode = 'WORKFLOW_STEP_LIMIT_EXCEEDED';
      else delta.workflowSteps = 1;
    }
    if (reasonCode) return json({ ok: false, error: reasonCode }, 429);
    return this.persistSelfHealingCheckpoint({ taskId: body.taskId, fencingToken: body.fencingToken, expectedRevision: state.revision, nextState: state.state, summary: `The server admitted one bounded ${body.kind.replace('_', ' ')} action under the task's durable limits.`, stepId: body.stepId || null, reasonCode: null, counterDelta: delta });
  }

  async selfHealingHistory(taskId) {
    const response = await this.readSelfHealingState(taskId);
    if (!response.ok) return response;
    const stateBody = await response.json();
    const rows = sqlRows(this.sql.exec('SELECT revision,checkpoint_json,previous_digest,digest_sha256,created_at FROM nexus_self_healing_history WHERE task_id=? ORDER BY revision ASC LIMIT 256', taskId));
    return json({ ok: true, taskId, state: stateBody.state, history: rows.map(row => ({ revision: sqlNumber(row.revision), checkpoint: parseJson(row.checkpoint_json, null), previousDigest: row.previous_digest, digest: row.digest_sha256, createdAt: sqlNumber(row.created_at) })), integrity: stateBody.integrity });
  }

  async validateComputerUseTaskBinding(taskId, toolName, args, operationId = null, forCommit = false) {
    if (!String(toolName || '').startsWith('computer-use-')) return { ok: true };
    const task = sqlRows(this.sql.exec('SELECT * FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
    if (!task || sqlNumber(task.retention_expires_at) <= Date.now()) return { ok: false, code: 'DURABLE_TASK_NOT_FOUND_OR_EXPIRED' };
    const signedPayload = this.taskRecordSignaturePayload(task);
    if (!signedPayload.payload || !await verifySignedPayload(this.env, signedPayload, { digest_sha256: task.payload_digest, signature_hmac: task.payload_signature })) {
      return { ok: false, code: 'COMPUTER_USE_TASK_INTEGRITY_FAILED' };
    }
    const scope = signedPayload.payload;
    if (scope.schema !== 'nexus-computer-use-task-0.33.2' || !['browser', 'android', 'desktop'].includes(scope.surface) ||
      !Array.isArray(scope.allowlist) || !scope.allowlist.length || typeof scope.scope !== 'string' ||
      !Number.isSafeInteger(scope.maxActions) || !Number.isSafeInteger(scope.maxDurationMs)) return { ok: false, code: 'COMPUTER_USE_TASK_SCOPE_INVALID' };
    const expectedScopeDigest = await sha256Hex(JSON.stringify({ surface: scope.surface, allowlist: scope.allowlist, scope: scope.scope, maxActions: scope.maxActions, maxDurationMs: scope.maxDurationMs }));
    if (scope.scopeDigest !== expectedScopeDigest) return { ok: false, code: 'COMPUTER_USE_TASK_SCOPE_INVALID' };

    if (toolName === 'computer-use-session-open') {
      if (args.surface !== scope.surface || args.scope !== scope.scope || args.maxActions !== scope.maxActions || args.maxDurationMs !== scope.maxDurationMs ||
        canonicalJson(args.allowlist) !== canonicalJson(scope.allowlist)) return { ok: false, code: 'COMPUTER_USE_TASK_SCOPE_MISMATCH' };
      const otherOpen = sqlRows(this.sql.exec(`SELECT operation_id,status FROM nexus_tool_operations
        WHERE task_id=? AND tool_name='computer-use-session-open' AND status IN ('PENDING','AUTHORIZED','RUNNING','SUCCEEDED')
        ORDER BY created_at DESC LIMIT 2`, taskId)).find(row => row.operation_id !== operationId);
      if (otherOpen) return { ok: false, code: 'COMPUTER_USE_SESSION_ALREADY_OPENED' };
      return { ok: true, scope };
    }

    const open = sqlRows(this.sql.exec(`SELECT operation_id,result_json FROM nexus_tool_operations
      WHERE task_id=? AND tool_name='computer-use-session-open' AND status='SUCCEEDED'
      ORDER BY created_at DESC LIMIT 1`, taskId))[0];
    const opened = parseJson(open?.result_json, null);
    if (!open || !opened || typeof opened.sessionId !== 'string' || opened.surface !== scope.surface) return { ok: false, code: 'COMPUTER_USE_SESSION_NOT_OPEN' };
    if (args.sessionId !== opened.sessionId) return { ok: false, code: 'COMPUTER_USE_SESSION_MISMATCH' };
    const closeRows = sqlRows(this.sql.exec(`SELECT status,arguments_json,operation_id FROM nexus_tool_operations
      WHERE task_id=? AND tool_name='computer-use-session-close'
      ORDER BY created_at DESC LIMIT 50`, taskId));
    const matchingClose = closeRows.find(row => row.operation_id !== operationId && parseJson(row.arguments_json, null)?.sessionId === opened.sessionId);
    if (matchingClose && ['PENDING', 'AUTHORIZED', 'RUNNING', 'SUCCEEDED'].includes(matchingClose.status)) return { ok: false, code: 'COMPUTER_USE_SESSION_CLOSED_OR_CLOSING' };
    if (toolName !== 'computer-use-session-close' && sqlNumber(opened.expiresAt) <= Date.now()) return { ok: false, code: 'COMPUTER_USE_SESSION_EXPIRED' };

    if (toolName === 'computer-use-action') {
      if (!forCommit) {
        const actionCount = sqlNumber(sqlRows(this.sql.exec(`SELECT COUNT(*) AS value FROM nexus_tool_operations
          WHERE task_id=? AND tool_name='computer-use-action' AND status IN ('RUNNING','SUCCEEDED','RECOVERY_REQUIRED')`, taskId))[0]?.value);
        if (actionCount >= scope.maxActions) return { ok: false, code: 'COMPUTER_USE_ACTION_BUDGET_EXCEEDED' };
      }
      const latest = sqlRows(this.sql.exec(`SELECT tool_name,result_json FROM nexus_tool_operations
        WHERE task_id=? AND tool_name IN ('computer-use-session-open','computer-use-observe','computer-use-action') AND status='SUCCEEDED'
        ORDER BY created_at DESC,rowid DESC LIMIT 1`, taskId))[0];
      const lastResult = parseJson(latest?.result_json, null);
      if (!lastResult || lastResult.sessionId !== opened.sessionId || !Number.isSafeInteger(lastResult.observationSequence ?? lastResult.sequence) || !Array.isArray(lastResult.targetIds)) {
        return { ok: false, code: 'COMPUTER_USE_OBSERVATION_REQUIRED' };
      }
      const latestSequence = lastResult.observationSequence ?? lastResult.sequence;
      if (args.action.observationSequence !== latestSequence) return { ok: false, code: 'COMPUTER_USE_OBSERVATION_STALE' };
      const allowedBySurface = {
        browser: new Set(['click', 'keypress', 'scroll', 'navigate', 'back']),
        android: new Set(['tap', 'keypress', 'scroll', 'back', 'home', 'launch_app']),
        desktop: new Set(['click', 'keypress', 'scroll', 'back']),
      }[scope.surface];
      if (!allowedBySurface.has(args.action.type)) return { ok: false, code: 'COMPUTER_USE_ACTION_NOT_ALLOWED_FOR_SURFACE' };
      if (['click', 'tap'].includes(args.action.type) && !lastResult.targetIds.includes(args.action.targetId)) return { ok: false, code: 'COMPUTER_USE_TARGET_NOT_OBSERVED' };
      if (args.action.type === 'scroll' && args.action.targetId && !lastResult.targetIds.includes(args.action.targetId)) return { ok: false, code: 'COMPUTER_USE_TARGET_NOT_OBSERVED' };
      if (args.action.type === 'navigate') {
        let destination;
        try { destination = new URL(args.action.url); } catch { return { ok: false, code: 'COMPUTER_USE_ORIGIN_NOT_ALLOWED' }; }
        if (destination.protocol !== 'https:' || !scope.allowlist.includes(destination.origin)) return { ok: false, code: 'COMPUTER_USE_ORIGIN_NOT_ALLOWED' };
      }
      if (args.action.type === 'launch_app' && !scope.allowlist.includes(args.action.packageName)) return { ok: false, code: 'COMPUTER_USE_APP_NOT_ALLOWED' };
    }
    return { ok: true, scope, session: opened };
  }

  async validateComputerUseCommit(taskId, operationId, toolName, args, result) {
    const binding = await this.validateComputerUseTaskBinding(taskId, toolName, args, operationId, true);
    if (!binding.ok) return binding;
    if (!String(toolName || '').startsWith('computer-use-')) return { ok: true };
    if (toolName === 'computer-use-session-open') {
      const { scope } = binding;
      if (result.surface !== scope.surface || result.status !== 'active' || result.expiresAt <= Date.now() ||
        result.expiresAt > Date.now() + scope.maxDurationMs + 30_000) return { ok: false, code: 'COMPUTER_USE_SESSION_RESULT_SCOPE_MISMATCH' };
      return { ok: true };
    }
    if (toolName === 'computer-use-observe') {
      const previous = sqlRows(this.sql.exec(`SELECT result_json FROM nexus_tool_operations
        WHERE task_id=? AND tool_name IN ('computer-use-session-open','computer-use-observe','computer-use-action') AND status='SUCCEEDED'
        ORDER BY created_at DESC,rowid DESC LIMIT 1`, taskId))[0];
      const prior = parseJson(previous?.result_json, null);
      const priorSequence = prior?.observationSequence ?? prior?.sequence;
      if (!prior || prior.sessionId !== result.sessionId || !Number.isSafeInteger(priorSequence) || result.sequence <= priorSequence) return { ok: false, code: 'COMPUTER_USE_OBSERVATION_SEQUENCE_INVALID' };
    }
    if (toolName === 'computer-use-action') {
      if (result.sessionId !== args.sessionId || result.actionType !== args.action.type || result.observationSequence <= args.action.observationSequence) return { ok: false, code: 'COMPUTER_USE_ACTION_RESULT_BINDING_MISMATCH' };
    }
    if (toolName === 'computer-use-session-close' && (result.sessionId !== args.sessionId || result.status !== 'closed')) return { ok: false, code: 'COMPUTER_USE_SESSION_CLOSE_BINDING_MISMATCH' };
    return { ok: true };
  }

  async proposeTool(body) {
    if (!body || typeof body !== 'object' || Array.isArray(body) || Object.keys(body).some(key => !['taskId','operationId','idempotencyKey','toolName','arguments'].includes(key))) return json({ ok: false, error: 'INVALID_TOOL_PROPOSAL_SCHEMA' }, 400);
    const taskId = body.taskId;
    if (!safeDurableTaskId(taskId) || typeof body.idempotencyKey !== 'string' || !/^[a-zA-Z0-9._:-]{8,100}$/.test(body.idempotencyKey) ||
      (body.operationId !== undefined && (typeof body.operationId !== 'string' || !/^[a-zA-Z0-9_-]{3,160}$/.test(body.operationId)))) return json({ ok: false, error: 'INVALID_TOOL_OPERATION_IDENTITY' }, 400);
    const checked = validateToolProposal(body.toolName, body.arguments);
    if (!checked.ok) return json({ ok: false, error: checked.code, detail: checked.detail }, checked.code === 'TOOL_NOT_REGISTERED' ? 403 : 400);
    const task = sqlRows(this.sql.exec('SELECT latest_checkpoint_version,status,retention_expires_at FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
    if (!task || task.retention_expires_at <= Date.now()) return json({ ok: false, error: 'DURABLE_TASK_NOT_FOUND_OR_EXPIRED' }, 404);
    const argumentsHash = await sha256Hex(checked.canonicalArguments);
    const existing = sqlRows(this.sql.exec('SELECT * FROM nexus_tool_operations WHERE task_id=? AND idempotency_key=?', taskId, body.idempotencyKey))[0];
    if (existing) {
      if (existing.arguments_hash !== argumentsHash || existing.tool_name !== body.toolName) return json({ ok: false, error: 'TOOL_IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_INPUT' }, 409);
      const result = existing.result_json ? parseJson(existing.result_json, null) : null;
      return json({ ok: true, existing: true, operation: { operationId: existing.operation_id, taskId, toolName: existing.tool_name, status: existing.status, requiresApproval: existing.requires_approval === 1, checkpointVersion: existing.checkpoint_version, result } });
    }
    const computerBinding = await this.validateComputerUseTaskBinding(taskId, body.toolName, body.arguments);
    if (!computerBinding.ok) return json({ ok: false, error: computerBinding.code }, 409);
    if (['complete', 'cancelled', 'expired'].includes(task.status)) return json({ ok: false, error: 'DURABLE_TASK_NOT_ACTIVE' }, 409);
    let operationId = body.operationId || crypto.randomUUID();
    const operationKey = `tool:${body.idempotencyKey}`;
    const begin = await this.beginDurableOperation({
      taskId, operationKey, operationId, input: { toolName: body.toolName, argumentsHash, idempotencyKey: body.idempotencyKey },
      snapshot: { phase: 'tool-proposed', taskId, operationId, toolName: body.toolName, argumentsHash, checkpointVersion: task.latest_checkpoint_version },
      replayPrepared: false,
    }, { toolGateway: true });
    const beginBody = await begin.json();
    if (!begin.ok || beginBody.ok !== true) return json({ ok: false, error: beginBody.error || 'TOOL_CHECKPOINT_PREPARE_FAILED' }, begin.status || 409);
    // beginDurableOperation is the serialization point for concurrent duplicate
    // idempotency keys. Always use the operation identity it actually committed.
    operationId = beginBody.operationId;
    const checkpointVersion = sqlNumber(beginBody.beforeCheckpointVersion);
    const now = Date.now();
    const inserted = this.atomic(() => {
      const duplicate = sqlRows(this.sql.exec('SELECT * FROM nexus_tool_operations WHERE task_id=? AND idempotency_key=?', taskId, body.idempotencyKey))[0];
      if (duplicate) {
        if (duplicate.arguments_hash !== argumentsHash || duplicate.tool_name !== body.toolName) return json({ ok: false, error: 'TOOL_IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_INPUT' }, 409);
        return json({ ok: true, existing: true, operation: { operationId: duplicate.operation_id, taskId, toolName: duplicate.tool_name, status: duplicate.status, requiresApproval: duplicate.requires_approval === 1, checkpointVersion: duplicate.checkpoint_version } });
      }
      this.sql.exec(`INSERT INTO nexus_tool_operations(operation_id,task_id,principal,idempotency_key,operation_key,tool_name,arguments_json,arguments_hash,checkpoint_version,requires_approval,status,created_at,updated_at,lease_expires_at)
        VALUES(?,?,?,?,?,?,?,?,?,?, 'PENDING',?,?,NULL)`, operationId, taskId, 'primary', body.idempotencyKey, operationKey, body.toolName, checked.canonicalArguments, argumentsHash, checkpointVersion, checked.descriptor.requiresApproval ? 1 : 0, now, now);
      return json({ ok: true, existing: false, operation: { operationId, taskId, toolName: body.toolName, status: 'PENDING', requiresApproval: checked.descriptor.requiresApproval, permission: checked.descriptor.permission, classification: checked.descriptor.classification, checkpointVersion } }, 201);
    });
    if (inserted.status < 300 && inserted.status !== 200) {
      await this.appendExecutionEvent(taskId, { eventType: 'CHECKPOINT_SAVED', status: 'committed', summary: `Saved the before-operation checkpoint for ${body.toolName}.`, operationId, toolName: body.toolName, checkpointVersion });
      await this.appendExecutionEvent(taskId, { eventType: 'TOOL_VALIDATED', status: 'succeeded', summary: `The ${body.toolName} proposal passed the server-side allowlist and strict argument schema.`, operationId, toolName: body.toolName, checkpointVersion, metadata: { permission: checked.descriptor.permission, classification: checked.descriptor.classification } });
      await this.appendExecutionEvent(taskId, { eventType: 'TOOL_PROPOSED', status: 'proposed', summary: `Proposed ${body.toolName}; no local operation has executed.`, operationId, toolName: body.toolName, checkpointVersion, metadata: { permission: checked.descriptor.permission, classification: checked.descriptor.classification } });
    }
    return inserted;
  }

  async approveTool(body) {
    if (!body || typeof body !== 'object' || Array.isArray(body) || Object.keys(body).some(key => !['taskId','operationId','arguments','checkpointVersion'].includes(key))) return json({ ok: false, error: 'INVALID_APPROVAL_SCHEMA' }, 400);
    const { taskId, operationId } = body;
    if (!safeDurableTaskId(taskId) || typeof operationId !== 'string' || !/^[a-zA-Z0-9_-]{3,160}$/.test(operationId)) return json({ ok: false, error: 'INVALID_APPROVAL_REFERENCE' }, 400);
    const op = sqlRows(this.sql.exec('SELECT * FROM nexus_tool_operations WHERE task_id=? AND operation_id=? AND principal=?', taskId, operationId, 'primary'))[0];
    if (!op) return json({ ok: false, error: 'TOOL_OPERATION_NOT_FOUND' }, 404);
    const computerBinding = await this.validateComputerUseTaskBinding(taskId, op.tool_name, parseJson(op.arguments_json, null), operationId);
    if (!computerBinding.ok) return json({ ok: false, error: computerBinding.code }, 409);
    if (op.requires_approval !== 1 || op.status !== 'PENDING') return json({ ok: false, error: 'TOOL_OPERATION_NOT_AWAITING_APPROVAL' }, 409);
    const checked = validateToolProposal(op.tool_name, body.arguments);
    if (!checked.ok || await sha256Hex(checked.canonicalArguments) !== op.arguments_hash || Number(body.checkpointVersion) !== sqlNumber(op.checkpoint_version)) return json({ ok: false, error: 'APPROVAL_BINDING_MISMATCH' }, 409);
    const current = sqlRows(this.sql.exec('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
    if (!current || sqlNumber(current.latest_checkpoint_version) !== sqlNumber(op.checkpoint_version)) return json({ ok: false, error: 'APPROVAL_CHECKPOINT_DRIFT' }, 409);
    const nonce = Array.from(crypto.getRandomValues(new Uint8Array(32)), byte => byte.toString(16).padStart(2, '0')).join('');
    const nonceHash = await sha256Hex(nonce);
    const approvalId = crypto.randomUUID();
    const now = Date.now(); const expiresAt = now + 2 * 60_000;
    const approvalPayload = { schema: 'nexus-tool-approval-0.31', approvalId, operationId, taskId, principal: 'primary', userId: null, toolName: op.tool_name, idempotencyKey: op.idempotency_key, argumentsHash: op.arguments_hash, checkpointVersion: sqlNumber(op.checkpoint_version), expiresAt, nonceHash, createdAt: now };
    let integrity;
    try { integrity = await signedPayload(this.env, approvalPayload); }
    catch { return json({ ok: false, error: 'APPROVAL_SIGNING_UNAVAILABLE' }, 503); }
    const stored = this.atomic(() => {
      const fresh = sqlRows(this.sql.exec('SELECT status,arguments_hash,checkpoint_version FROM nexus_tool_operations WHERE task_id=? AND operation_id=?', taskId, operationId))[0];
      const checkpoint = sqlRows(this.sql.exec('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
      if (!fresh || fresh.status !== 'PENDING' || fresh.arguments_hash !== op.arguments_hash || sqlNumber(fresh.checkpoint_version) !== sqlNumber(checkpoint?.latest_checkpoint_version)) return json({ ok: false, error: 'APPROVAL_STATE_CONFLICT' }, 409);
      try {
        this.sql.exec(`INSERT INTO nexus_tool_approvals(approval_id,operation_id,task_id,principal,user_id,tool_name,arguments_hash,checkpoint_version,expires_at,nonce_hash,approval_json,digest_sha256,signature_hmac,status,created_at)
          VALUES(?,?,?,'primary',NULL,?,?,?,?,?,?,?,?, 'issued',?)`, approvalId, operationId, taskId, op.tool_name, op.arguments_hash, op.checkpoint_version, expiresAt, nonceHash, canonicalJson(approvalPayload), integrity.digest, integrity.signature, now);
      } catch { return json({ ok: false, error: 'APPROVAL_NONCE_REPLAY' }, 409); }
      this.sql.exec("UPDATE nexus_tool_operations SET status='AUTHORIZED',approval_id=?,updated_at=? WHERE task_id=? AND operation_id=? AND status='PENDING'", approvalId, now, taskId, operationId);
      return json({ ok: true, approval: { approvalId, operationId, taskId, toolName: op.tool_name, checkpointVersion: op.checkpoint_version, expiresAt, status: 'issued' } }, 201);
    });
    if (stored.status < 300) await this.appendExecutionEvent(taskId, { eventType: 'APPROVAL_REQUESTED', status: 'pending', summary: `Explicit user confirmation was received and a single-use approval was issued for ${op.tool_name}; execution has not started.`, operationId, toolName: op.tool_name, checkpointVersion: sqlNumber(op.checkpoint_version) });
    return stored;
  }

  async startTool(body) {
    if (!body || typeof body !== 'object' || Array.isArray(body) || Object.keys(body).some(key => !['taskId','operationId'].includes(key))) return json({ ok: false, error: 'INVALID_TOOL_START_SCHEMA' }, 400);
    const { taskId, operationId } = body;
    if (!safeDurableTaskId(taskId) || typeof operationId !== 'string') return json({ ok: false, error: 'INVALID_TOOL_OPERATION_REFERENCE' }, 400);
    const op = sqlRows(this.sql.exec('SELECT * FROM nexus_tool_operations WHERE task_id=? AND operation_id=? AND principal=?', taskId, operationId, 'primary'))[0];
    if (!op) return json({ ok: false, error: 'TOOL_OPERATION_NOT_FOUND' }, 404);
    if (op.status === 'SUCCEEDED') return json({ ok: true, replayed: true, result: parseJson(op.result_json, null), operation: { operationId, status: op.status } });
    const computerBinding = await this.validateComputerUseTaskBinding(taskId, op.tool_name, parseJson(op.arguments_json, null), operationId);
    if (!computerBinding.ok) return json({ ok: false, error: computerBinding.code }, 409);
    if (!['PENDING', 'AUTHORIZED'].includes(op.status)) return json({ ok: false, error: 'TOOL_OPERATION_NOT_STARTABLE', status: op.status }, 409);
    const task = sqlRows(this.sql.exec('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=? AND principal=?', taskId, 'primary'))[0];
    if (!task || sqlNumber(task.latest_checkpoint_version) !== sqlNumber(op.checkpoint_version)) return json({ ok: false, error: 'TOOL_CHECKPOINT_DRIFT' }, 409);
    let approval = null;
    if (op.requires_approval === 1) {
      approval = sqlRows(this.sql.exec("SELECT * FROM nexus_tool_approvals WHERE approval_id=? AND task_id=? AND operation_id=? AND principal='primary'", op.approval_id, taskId, operationId))[0];
      if (!approval || approval.status !== 'issued' || sqlNumber(approval.expires_at) <= Date.now()) {
        await this.appendExecutionEvent(taskId, { eventType: 'APPROVAL_REJECTED', status: 'rejected', summary: 'The approval was missing, expired, or already consumed; no operation was started.', operationId, toolName: op.tool_name, checkpointVersion: sqlNumber(op.checkpoint_version), metadata: { reasonCode: 'APPROVAL_INVALID_OR_EXPIRED' } });
        return json({ ok: false, error: 'APPROVAL_INVALID_OR_EXPIRED' }, 403);
      }
      const approvalPayload = parseJson(approval.approval_json, null);
      const exactApprovalBinding = approvalPayload?.schema === 'nexus-tool-approval-0.31' && approvalPayload.approvalId === approval.approval_id && approvalPayload.operationId === op.operation_id && approvalPayload.taskId === taskId && approvalPayload.principal === 'primary' && approvalPayload.userId === null && approvalPayload.toolName === op.tool_name && approvalPayload.idempotencyKey === op.idempotency_key && approvalPayload.argumentsHash === op.arguments_hash && approvalPayload.checkpointVersion === sqlNumber(op.checkpoint_version) && approvalPayload.expiresAt === sqlNumber(approval.expires_at) && approvalPayload.nonceHash === approval.nonce_hash;
      if (!exactApprovalBinding || !await verifySignedPayload(this.env, approvalPayload, approval)) {
        await this.appendExecutionEvent(taskId, { eventType: 'APPROVAL_REJECTED', status: 'rejected', summary: 'The signed approval did not match the exact operation identity or failed HMAC verification.', operationId, toolName: op.tool_name, checkpointVersion: sqlNumber(op.checkpoint_version), metadata: { reasonCode: 'APPROVAL_SIGNATURE_INVALID' } });
        return json({ ok: false, error: 'APPROVAL_SIGNATURE_INVALID' }, 403);
      }
    } else if (op.status !== 'PENDING') return json({ ok: false, error: 'READ_TOOL_STATE_INVALID' }, 409);
    const now = Date.now();
    const updated = this.atomic(() => {
      // Stop-state, task status, deadline and the hard tool-call ceiling are
      // checked in the same transaction that consumes approval and starts the
      // registered operation. A stale Worker cannot pass a prior preflight.
      if (this.isEmergencyStopped()) return json({ ok: false, error: 'EMERGENCY_STOP_ACTIVE' }, 503);
      const controlTask = sqlRows(this.sql.exec('SELECT status,deadline_at,cancel_reason FROM nexus_tasks WHERE task_id=?', taskId))[0];
      if (!controlTask) return json({ ok: false, error: 'TASK_NOT_REGISTERED' }, 404);
      if (controlTask.status === 'cancelled' || controlTask.status === 'expired' || controlTask.cancel_reason) return json({ ok: false, error: controlTask.cancel_reason || (controlTask.status === 'expired' ? 'TASK_EXPIRED' : 'TASK_CANCELLED') }, 409);
      if (sqlNumber(controlTask.deadline_at) <= now) return json({ ok: false, error: 'TASK_DEADLINE_EXCEEDED' }, 408);
      const fresh = sqlRows(this.sql.exec('SELECT status,checkpoint_version,approval_id FROM nexus_tool_operations WHERE task_id=? AND operation_id=?', taskId, operationId))[0];
      const latest = sqlRows(this.sql.exec('SELECT latest_checkpoint_version FROM nexus_durable_tasks WHERE task_id=?', taskId))[0];
      if (!fresh || !['PENDING', 'AUTHORIZED'].includes(fresh.status) || sqlNumber(latest?.latest_checkpoint_version) !== sqlNumber(fresh.checkpoint_version)) return json({ ok: false, error: 'TOOL_START_STATE_CONFLICT' }, 409);
      this.sql.exec('INSERT OR IGNORE INTO nexus_task_execution_counters(task_id,tool_calls) VALUES(?,0)', taskId);
      const toolCounter = sqlRows(this.sql.exec('SELECT tool_calls FROM nexus_task_execution_counters WHERE task_id=?', taskId))[0];
      if (sqlNumber(toolCounter?.tool_calls) >= SELF_HEALING_LIMITS.maxToolCallsPerTask) return json({ ok: false, error: 'TOOL_CALL_LIMIT_EXCEEDED' }, 429);
      if (op.tool_name === 'computer-use-action') {
        const startedActions = sqlNumber(sqlRows(this.sql.exec(`SELECT COUNT(*) AS value FROM nexus_tool_operations
          WHERE task_id=? AND tool_name='computer-use-action' AND status IN ('RUNNING','SUCCEEDED','RECOVERY_REQUIRED')`, taskId))[0]?.value);
        if (startedActions >= computerBinding.scope.maxActions) return json({ ok: false, error: 'COMPUTER_USE_ACTION_BUDGET_EXCEEDED' }, 429);
      }
      if (approval) {
        this.sql.exec("UPDATE nexus_tool_approvals SET status='consumed',consumed_at=? WHERE approval_id=? AND status='issued' AND expires_at>?", now, approval.approval_id, now);
        const consumedChanges = sqlNumber(sqlRows(this.sql.exec('SELECT changes() AS value'))[0]?.value);
        if (consumedChanges !== 1) return json({ ok: false, error: 'APPROVAL_ALREADY_CONSUMED' }, 409);
      }
      this.sql.exec("UPDATE nexus_tool_operations SET status='RUNNING',updated_at=?,lease_expires_at=? WHERE task_id=? AND operation_id=? AND status=?", now, now + 60_000, taskId, operationId, fresh.status);
      const operationChanges = sqlNumber(sqlRows(this.sql.exec('SELECT changes() AS value'))[0]?.value);
      if (operationChanges !== 1) return json({ ok: false, error: 'TOOL_START_STATE_CONFLICT' }, 409);
      this.sql.exec('UPDATE nexus_task_execution_counters SET tool_calls=tool_calls+1 WHERE task_id=?', taskId);
      return json({ ok: true, operation: { operationId, taskId, toolName: op.tool_name, arguments: parseJson(op.arguments_json, {}), checkpointVersion: op.checkpoint_version, status: 'RUNNING', timeoutMs: validateToolProposal(op.tool_name, parseJson(op.arguments_json, {})).descriptor.timeoutMs } });
    });
    if (updated.status < 300) {
      if (approval) await this.appendExecutionEvent(taskId, { eventType: 'APPROVAL_VERIFIED', status: 'approved', summary: `The single-use HMAC approval for ${op.tool_name} was verified and consumed.`, operationId, toolName: op.tool_name, checkpointVersion: sqlNumber(op.checkpoint_version) });
      await this.appendExecutionEvent(taskId, { eventType: 'OPERATION_STARTED', status: 'running', summary: `The local executor started ${op.tool_name}.`, operationId, toolName: op.tool_name, checkpointVersion: sqlNumber(op.checkpoint_version) });
    }
    return updated;
  }

  async commitTool(body, recovered = false) {
    if (!body || typeof body !== 'object' || Array.isArray(body) || Object.keys(body).some(key => !['taskId','operationId','result'].includes(key))) return json({ ok: false, error: 'INVALID_TOOL_COMMIT_SCHEMA' }, 400);
    const { taskId, operationId, result } = body;
    if (!safeDurableTaskId(taskId) || typeof operationId !== 'string') return json({ ok: false, error: 'INVALID_TOOL_COMMIT' }, 400);
    const op = sqlRows(this.sql.exec('SELECT * FROM nexus_tool_operations WHERE task_id=? AND operation_id=? AND principal=?', taskId, operationId, 'primary'))[0];
    if (!op) return json({ ok: false, error: 'TOOL_OPERATION_NOT_FOUND' }, 404);
    if (op.status === 'SUCCEEDED') {
      const prior = parseJson(op.result_json, null);
      const check = validateToolResult(op.tool_name, result);
      if (!check.ok || rfc8785CanonicalJson(prior) !== check.canonicalResult) return json({ ok: false, error: 'TOOL_ALREADY_COMMITTED_WITH_DIFFERENT_RESULT' }, 409);
      return json({ ok: true, replayed: true, result: prior, operation: { operationId, status: 'SUCCEEDED' } });
    }
    const expectedCommitStatus = recovered === true ? 'RECOVERY_REQUIRED' : 'RUNNING';
    if (op.status !== expectedCommitStatus) return json({ ok: false, error: 'TOOL_OPERATION_NOT_COMMITTABLE', status: op.status }, 409);
    const parsedArgs = parseJson(op.arguments_json, null);
    const resultCheck = validateToolResult(op.tool_name, result);
    if (!resultCheck.ok) return json({ ok: false, error: resultCheck.code, detail: resultCheck.detail }, resultCheck.code === 'TOOL_RESULT_TOO_LARGE' ? 413 : 400);
    const computerCommitBinding = await this.validateComputerUseCommit(taskId, operationId, op.tool_name, parsedArgs, result);
    if (!computerCommitBinding.ok) return json({ ok: false, error: computerCommitBinding.code }, 409);
    if (op.tool_name === 'project-save-draft') {
      const expectedBytes = encoder.encode(parsedArgs.content).byteLength;
      const expectedDigest = await sha256Hex(parsedArgs.content);
      if (result.path !== parsedArgs.path || result.size !== expectedBytes || result.contentDigest !== expectedDigest) return json({ ok: false, error: 'PROJECT_DRAFT_READBACK_MISMATCH' }, 409);
    }
    const normalized = JSON.parse(resultCheck.canonicalResult);
    const wrapped = { toolName: op.tool_name, result: normalized, recovered: recovered === true };
    const resultDigest = await sha256Hex(resultCheck.canonicalResult);
    const commit = await this.commitDurableOperation({ taskId, operationId, operationKey: op.operation_key, snapshot: { phase: 'tool-after', toolName: op.tool_name, checkpointVersion: op.checkpoint_version, resultDigest, recovered: recovered === true }, result: wrapped }, {
      toolCommit: { toolName: op.tool_name, canonicalResult: resultCheck.canonicalResult, resultDigest, recovered: recovered === true }
    });
    const commitBody = await commit.json();
    if (!commit.ok || commitBody.ok !== true) return json({ ok: false, error: commitBody.error || 'TOOL_CHECKPOINT_COMMIT_FAILED' }, commit.status || 409);
    if (commitBody.toolCommitApplied === true) {
      await this.appendExecutionEvent(taskId, { eventType: 'CHECKPOINT_SAVED', status: 'committed', summary: `Saved the after-operation checkpoint for ${op.tool_name}.`, operationId, toolName: op.tool_name, checkpointVersion: commitBody.afterCheckpointVersion });
      await this.appendExecutionEvent(taskId, { eventType: recovered ? 'OPERATION_RECOVERED' : 'OPERATION_COMPLETED', status: recovered ? 'recovered' : 'succeeded', summary: recovered ? `The ${op.tool_name} result was independently reconciled.` : `The ${op.tool_name} result passed independent schema and integrity checks.`, operationId, toolName: op.tool_name, checkpointVersion: commitBody.afterCheckpointVersion, metadata: { resultBytes: encoder.encode(resultCheck.canonicalResult).byteLength } });
    }
    return json({ ok: true, replayed: commitBody.toolCommitReplayed === true, recovered: recovered === true, result: normalized, operation: { operationId, status: 'SUCCEEDED' } }, commitBody.toolCommitReplayed === true ? 200 : 201);
  }

  async listRecoverableTools() {
    const now = Date.now();
    const candidates = sqlRows(this.sql.exec(`SELECT * FROM nexus_tool_operations
      WHERE principal='primary' AND (status='RECOVERY_REQUIRED' OR (status='RUNNING' AND lease_expires_at IS NOT NULL AND lease_expires_at<=?))
      ORDER BY created_at ASC LIMIT 50`, now));
    const operations = [];
    for (const row of candidates) {
      if (row.status === 'RUNNING') {
        const changed = this.atomic(() => {
          this.sql.exec(`UPDATE nexus_tool_operations SET status='RECOVERY_REQUIRED',error_code='LEASE_EXPIRED_UNCERTAIN',updated_at=?
            WHERE task_id=? AND operation_id=? AND principal='primary' AND status='RUNNING' AND lease_expires_at<=?`, now, row.task_id, row.operation_id, now);
          return sqlNumber(sqlRows(this.sql.exec('SELECT changes() AS value'))[0]?.value) === 1;
        });
        if (!changed) continue;
        await this.appendExecutionEvent(row.task_id, { eventType: 'OPERATION_RECOVERY_REQUIRED', status: 'failed', summary: `The ${row.tool_name} execution lease expired. NEXUS will verify external state before deciding whether to commit or retry.`, operationId: row.operation_id, toolName: row.tool_name, checkpointVersion: sqlNumber(row.checkpoint_version), metadata: { reasonCode: 'LEASE_EXPIRED_UNCERTAIN' } });
      }
      const args = parseJson(row.arguments_json, null);
      const checked = validateToolProposal(row.tool_name, args);
      if (!checked.ok || await sha256Hex(checked.canonicalArguments) !== row.arguments_hash) {
        return json({ ok: false, error: 'TOOL_RECOVERY_RECORD_INTEGRITY_FAILED' }, 409);
      }
      const recoveryArguments = row.tool_name === 'project-save-draft'
        ? { projectId: args.projectId, path: args.path }
        : args;
      operations.push({
        taskId: row.task_id, operationId: row.operation_id, toolName: row.tool_name,
        arguments: recoveryArguments, checkpointVersion: sqlNumber(row.checkpoint_version),
        status: 'RECOVERY_REQUIRED', requiresApproval: row.requires_approval === 1,
        errorCode: row.error_code || 'EXTERNAL_OUTCOME_UNCERTAIN', createdAt: sqlNumber(row.created_at)
      });
    }
    return json({ ok: true, operations, limit: 50 });
  }

  async reconcileTool(body) {
    if (!body || typeof body !== 'object' || Array.isArray(body) || Object.keys(body).some(key => !['taskId','operationId','result','confirmed'].includes(key))) return json({ ok: false, error: 'INVALID_TOOL_RECONCILIATION_SCHEMA' }, 400);
    const { taskId, operationId, result, confirmed } = body;
    if (!safeDurableTaskId(taskId) || typeof operationId !== 'string' || !/^[a-zA-Z0-9_-]{3,160}$/.test(operationId) || typeof confirmed !== 'boolean') return json({ ok: false, error: 'INVALID_TOOL_RECONCILIATION' }, 400);
    const op = sqlRows(this.sql.exec('SELECT * FROM nexus_tool_operations WHERE task_id=? AND operation_id=? AND principal=?', taskId, operationId, 'primary'))[0];
    if (!op) return json({ ok: false, error: 'TOOL_OPERATION_NOT_FOUND' }, 404);
    const computerUseTool = ['computer-use-session-open', 'computer-use-observe', 'computer-use-action', 'computer-use-session-close'].includes(op.tool_name);
    if (!computerUseTool && op.tool_name !== 'project-save-draft' && op.tool_name !== 'project-list' && op.tool_name !== 'project-search' && op.tool_name !== 'project-read') return json({ ok: false, error: 'RECONCILIATION_NOT_SUPPORTED_FOR_TOOL' }, 400);
    if (op.status === 'SUCCEEDED') return json({ ok: true, status: 'SUCCEEDED', repeated: false, result: parseJson(op.result_json, null) });
    // Computer-use actions are external side effects. Core may mark them uncertain,
    // but it must never accept a caller-supplied claim as proof that an action happened.
    if (computerUseTool && confirmed === true) return json({ ok: false, error: 'COMPUTER_USE_REQUIRES_FRESH_OBSERVATION', status: op.status }, 409);
    if (confirmed !== true) {
      if (op.status === 'RECOVERY_REQUIRED') return json({ ok: true, status: 'RECOVERY_REQUIRED', repeated: true });
      if (op.status !== 'RUNNING') return json({ ok: false, error: 'TOOL_OPERATION_NOT_RECOVERABLE', status: op.status }, 409);
      const changed = this.atomic(() => {
        this.sql.exec("UPDATE nexus_tool_operations SET status='RECOVERY_REQUIRED',error_code='EXTERNAL_OUTCOME_UNCERTAIN',updated_at=? WHERE task_id=? AND operation_id=? AND status='RUNNING'", Date.now(), taskId, operationId);
        return sqlNumber(sqlRows(this.sql.exec('SELECT changes() AS value'))[0]?.value) === 1;
      });
      if (changed) await this.appendExecutionEvent(taskId, { eventType: 'OPERATION_RECOVERY_REQUIRED', status: 'failed', summary: op.tool_name === 'project-save-draft' ? 'A local write outcome is uncertain. The gateway will not repeat it automatically.' : 'A read result was interrupted. A fresh read may be submitted for reconciliation.', operationId, toolName: op.tool_name, checkpointVersion: sqlNumber(op.checkpoint_version), metadata: { reasonCode: 'EXTERNAL_OUTCOME_UNCERTAIN' } });
      return json({ ok: true, status: 'RECOVERY_REQUIRED', repeated: false });
    }
    if (op.status !== 'RECOVERY_REQUIRED') return json({ ok: false, error: 'TOOL_RECOVERY_NOT_REQUIRED', status: op.status }, 409);
    if (op.tool_name === 'project-save-draft') {
      const args = parseJson(op.arguments_json, {});
      if (!result || result.path !== args.path || result.size !== encoder.encode(args.content).byteLength || result.contentDigest !== await sha256Hex(args.content)) return json({ ok: false, error: 'PROJECT_DRAFT_RECONCILIATION_MISMATCH' }, 409);
    }
    const committed = await this.commitTool({ taskId, operationId, result }, true);
    return committed;
  }

  async createArtifact(body) {
    const checked = validateArtifactInput(body);
    if (!checked.ok) return json({ ok: false, error: checked.code }, 400);
    const task = sqlRows(this.sql.exec('SELECT latest_checkpoint_version,retention_expires_at FROM nexus_durable_tasks WHERE task_id=? AND principal=?', body.taskId, 'primary'))[0];
    if (!task || task.retention_expires_at <= Date.now()) return json({ ok: false, error: 'ARTIFACT_TASK_NOT_FOUND' }, 404);
    if (sqlNumber(task.latest_checkpoint_version) !== body.checkpointVersion) return json({ ok: false, error: 'ARTIFACT_CHECKPOINT_DRIFT' }, 409);
    const artifactId = typeof body.artifactId === 'string' && /^[a-zA-Z0-9_-]{8,120}$/.test(body.artifactId) ? body.artifactId : crypto.randomUUID();
    const now = Date.now(); const version = 1;
    const record = { schema: 'nexus-artifact-0.31', artifactId, taskId: body.taskId, principal: 'primary', version, type: body.type, title: body.title.trim(), content: body.content, contentFormat: body.contentFormat, checkpointVersion: body.checkpointVersion, provenance: body.provenance, createdAt: now };
    let integrity;
    try { integrity = await signedPayload(this.env, record); }
    catch { return json({ ok: false, error: 'ARTIFACT_SIGNING_UNAVAILABLE' }, 503); }
    const inserted = this.atomic(() => {
      const duplicate = sqlRows(this.sql.exec('SELECT version,digest_sha256 FROM nexus_artifacts WHERE artifact_id=? ORDER BY version DESC LIMIT 1', artifactId))[0];
      if (duplicate) return json({ ok: false, error: 'ARTIFACT_ID_ALREADY_EXISTS' }, 409);
      this.sql.exec(`INSERT INTO nexus_artifacts(artifact_id,task_id,principal,version,type,title,content,content_format,checkpoint_version,provenance_json,record_json,digest_sha256,signature_hmac,created_at)
        VALUES(?,?,'primary',?,?,?,?,?,?,?,?,?,?,?)`, artifactId, body.taskId, version, body.type, body.title.trim(), body.content, body.contentFormat, body.checkpointVersion, canonicalJson(body.provenance), canonicalJson(record), integrity.digest, integrity.signature, now);
      return json({ ok: true, artifact: { artifactId, taskId: body.taskId, version, type: body.type, title: body.title.trim(), contentFormat: body.contentFormat, contentBytes: checked.bytes, checkpointVersion: body.checkpointVersion, provenance: body.provenance, createdAt: now, validationStatus: 'validated', digest: integrity.digest } }, 201);
    });
    if (inserted.status < 300) await this.appendExecutionEvent(body.taskId, { eventType: 'ARTIFACT_CREATED', status: 'committed', summary: `Created validated ${body.type} artifact “${body.title.trim().slice(0, 80)}”.`, artifactId, checkpointVersion: body.checkpointVersion, metadata: { contentFormat: body.contentFormat } });
    return inserted;
  }

  async verifyArtifactRow(row) {
    const record = parseJson(row?.record_json, null);
    if (!record || record.artifactId !== row.artifact_id || record.taskId !== row.task_id || record.principal !== row.principal ||
        record.version !== sqlNumber(row.version) || record.type !== row.type || record.title !== row.title ||
        record.content !== row.content || record.contentFormat !== row.content_format ||
        record.checkpointVersion !== sqlNumber(row.checkpoint_version) ||
        canonicalJson(record.provenance) !== row.provenance_json ||
        !await verifySignedPayload(this.env, record, row)) return null;
    return record;
  }

  async listArtifacts(taskId = null) {
    const rows = taskId
      ? sqlRows(this.sql.exec('SELECT * FROM nexus_artifacts WHERE principal=? AND task_id=? ORDER BY created_at DESC LIMIT 100', 'primary', taskId))
      : sqlRows(this.sql.exec('SELECT * FROM nexus_artifacts WHERE principal=? ORDER BY created_at DESC LIMIT 100', 'primary'));
    const artifacts = [];
    for (const row of rows) {
      const record = await this.verifyArtifactRow(row);
      if (!record) return json({ ok: false, error: 'ARTIFACT_INTEGRITY_FAILED', artifactId: row.artifact_id, version: sqlNumber(row.version) }, 409);
      artifacts.push({ artifactId: record.artifactId, taskId: record.taskId, version: record.version, type: record.type, title: record.title, contentFormat: record.contentFormat, checkpointVersion: record.checkpointVersion, provenance: record.provenance, createdAt: record.createdAt, digest: row.digest_sha256, validationStatus: 'verified' });
    }
    return json({ ok: true, artifacts });
  }

  async getArtifact(artifactId, version = null) {
    if (typeof artifactId !== 'string' || !/^[a-zA-Z0-9_-]{8,120}$/.test(artifactId) || (version !== null && (!Number.isSafeInteger(version) || version < 1))) return json({ ok: false, error: 'INVALID_ARTIFACT_ID_OR_VERSION' }, 400);
    const row = version === null
      ? sqlRows(this.sql.exec('SELECT * FROM nexus_artifacts WHERE artifact_id=? AND principal=? ORDER BY version DESC LIMIT 1', artifactId, 'primary'))[0]
      : sqlRows(this.sql.exec('SELECT * FROM nexus_artifacts WHERE artifact_id=? AND principal=? AND version=?', artifactId, 'primary', version))[0];
    if (!row) return json({ ok: false, error: 'ARTIFACT_NOT_FOUND' }, 404);
    const record = await this.verifyArtifactRow(row);
    if (!record) return json({ ok: false, error: 'ARTIFACT_INTEGRITY_FAILED' }, 409);
    return json({ ok: true, artifact: { ...record, validationStatus: 'verified', digest: row.digest_sha256 } });
  }

  async createArtifactVersion(artifactId, body) {
    const checked = validateArtifactInput(body);
    if (!checked.ok) return json({ ok: false, error: checked.code }, 400);
    const previousRow = sqlRows(this.sql.exec('SELECT * FROM nexus_artifacts WHERE artifact_id=? AND principal=? ORDER BY version DESC LIMIT 1', artifactId, 'primary'))[0];
    if (!previousRow) return json({ ok: false, error: 'ARTIFACT_NOT_FOUND' }, 404);
    const previous = await this.verifyArtifactRow(previousRow);
    if (!previous) return json({ ok: false, error: 'ARTIFACT_INTEGRITY_FAILED' }, 409);
    if (previous.taskId !== body.taskId || previous.type !== body.type) return json({ ok: false, error: 'ARTIFACT_VERSION_IDENTITY_MISMATCH' }, 409);
    const task = sqlRows(this.sql.exec('SELECT latest_checkpoint_version,retention_expires_at FROM nexus_durable_tasks WHERE task_id=? AND principal=?', body.taskId, 'primary'))[0];
    if (!task || task.retention_expires_at <= Date.now()) return json({ ok: false, error: 'ARTIFACT_TASK_NOT_FOUND' }, 404);
    if (sqlNumber(task.latest_checkpoint_version) !== body.checkpointVersion) return json({ ok: false, error: 'ARTIFACT_CHECKPOINT_DRIFT' }, 409);
    const version = previous.version + 1; const now = Date.now();
    const record = { ...previous, version, title: body.title.trim(), content: body.content, contentFormat: body.contentFormat, checkpointVersion: body.checkpointVersion, provenance: body.provenance, createdAt: now };
    let integrity; try { integrity = await signedPayload(this.env, record); } catch { return json({ ok: false, error: 'ARTIFACT_SIGNING_UNAVAILABLE' }, 503); }
    const saved = this.atomic(() => {
      const latest = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(MAX(version),0) AS value FROM nexus_artifacts WHERE artifact_id=? AND principal=?', artifactId, 'primary'))[0]?.value);
      if (latest !== previous.version) return json({ ok: false, error: 'ARTIFACT_VERSION_CONFLICT' }, 409);
      this.sql.exec(`INSERT INTO nexus_artifacts(artifact_id,task_id,principal,version,type,title,content,content_format,checkpoint_version,provenance_json,record_json,digest_sha256,signature_hmac,created_at)
        VALUES(?,?, 'primary',?,?,?,?,?,?,?,?,?,?,?)`, artifactId, body.taskId, version, body.type, body.title.trim(), body.content, body.contentFormat, body.checkpointVersion, canonicalJson(body.provenance), canonicalJson(record), integrity.digest, integrity.signature, now);
      return json({ ok: true, artifact: { artifactId, taskId: body.taskId, version, type: body.type, title: body.title.trim(), contentFormat: body.contentFormat, contentBytes: checked.bytes, checkpointVersion: body.checkpointVersion, provenance: body.provenance, createdAt: now, validationStatus: 'validated', digest: integrity.digest } }, 201);
    });
    if (saved.status < 300) await this.appendExecutionEvent(body.taskId, { eventType: 'ARTIFACT_VERSION_CREATED', status: 'committed', summary: `Created version ${version} of artifact “${body.title.trim().slice(0, 80)}”.`, artifactId, checkpointVersion: body.checkpointVersion, metadata: { contentFormat: body.contentFormat } });
    return saved;
  }

  async listMemories() {
    const rows = sqlRows(this.sql.exec('SELECT memory_id,kind,title,content,tags_json,sources_json,include_in_context,created_at,updated_at FROM nexus_memories WHERE principal=? ORDER BY updated_at DESC', 'primary'));
    return json({ ok: true, memories: rows.map(row => ({ id: row.memory_id, kind: row.kind, title: row.title, content: row.content, tags: parseJson(row.tags_json, []), sources: parseJson(row.sources_json, []), includeInContext: row.include_in_context === 1, createdAt: row.created_at, updatedAt: row.updated_at })), limits: { maxEntries: MAX_MEMORY_ENTRIES, maxEntryBytes: MAX_MEMORY_ITEM_BYTES, maxTotalBytes: MAX_MEMORY_TOTAL_BYTES, contextTokenUpperBound: MAX_MEMORY_CONTEXT_TOKENS } });
  }

  validateMemoryInput(body, existing = null) {
    if (!body || typeof body !== 'object' || Array.isArray(body)) return { ok: false, error: 'INVALID_MEMORY' };
    const kind = body.kind ?? existing?.kind ?? 'memory';
    const title = typeof body.title === 'string' ? body.title.trim() : existing?.title;
    const content = typeof body.content === 'string' ? body.content.trim() : existing?.content;
    const tags = body.tags === undefined ? parseJson(existing?.tags_json || '[]', []) : body.tags;
    const includeInContext = body.includeInContext === undefined ? (existing ? existing.include_in_context === 1 : true) : body.includeInContext === true;
    if (!validMemoryKind(kind) || typeof title !== 'string' || !title || title.length > 100 || /[\u0000-\u001f]/.test(title)) return { ok: false, error: 'INVALID_MEMORY_TITLE_OR_KIND' };
    if (typeof content !== 'string' || !content || content.length > 1800 || /[\u0000]/.test(content)) return { ok: false, error: 'INVALID_MEMORY_CONTENT' };
    if (!Array.isArray(tags) || tags.length > 8 || !tags.every(tag => typeof tag === 'string' && tag.trim() && tag.length <= 32)) return { ok: false, error: 'INVALID_MEMORY_TAGS' };
    const rawSources = body.sources === undefined ? parseJson(existing?.sources_json || '[]', []) : body.sources;
    if (!Array.isArray(rawSources) || rawSources.length > 3) return { ok: false, error: 'INVALID_MEMORY_SOURCES' };
    const sourceIds = new Set();
    const sources = [];
    for (const source of rawSources) {
      if (!source || typeof source !== 'object' || Array.isArray(source) ||
          typeof source.id !== 'string' || !/^S[1-3]$/.test(source.id) || sourceIds.has(source.id) ||
          typeof source.title !== 'string' || !source.title.trim() || source.title.length > 240 ||
          typeof source.url !== 'string' || source.url.length > 2_048 ||
          typeof source.contentHash !== 'string' || !/^[a-f0-9]{64}$/i.test(source.contentHash) ||
          typeof source.retrievedAt !== 'string' || !Number.isFinite(Date.parse(source.retrievedAt))) return { ok: false, error: 'INVALID_MEMORY_SOURCE' };
      let url;
      try { url = new URL(source.url); } catch { return { ok: false, error: 'INVALID_MEMORY_SOURCE_URL' };
      }
      if (url.protocol !== 'https:' || url.username || url.password || url.port || url.hash || !ALLOWED_MEMORY_SOURCE_HOSTS.has(url.hostname.toLowerCase())) {
        return { ok: false, error: 'INVALID_MEMORY_SOURCE_URL' };
      }
      if (source.publishedAt != null && (typeof source.publishedAt !== 'string' || !Number.isFinite(Date.parse(source.publishedAt)))) {
        return { ok: false, error: 'INVALID_MEMORY_SOURCE_DATE' };
      }
      sourceIds.add(source.id);
      sources.push({ id: source.id, title: source.title.trim(), url: url.toString(), contentHash: source.contentHash.toLowerCase(), retrievedAt: new Date(source.retrievedAt).toISOString(), publishedAt: source.publishedAt ? new Date(source.publishedAt).toISOString() : null });
    }
    const normalizedTags = [...new Set(tags.map(tag => tag.trim()))];
    const itemBytes = byteLength(title) + byteLength(content) + byteLength(normalizedTags) + byteLength(sources);
    if (itemBytes > MAX_MEMORY_ITEM_BYTES) return { ok: false, error: 'MEMORY_ENTRY_BYTE_CAP_EXCEEDED' };
    return { ok: true, value: { kind, title, content, tags: normalizedTags, sources, includeInContext, itemBytes } };
  }

  async commitMemoryMutation({ memoryId, eventType, contentDigest, apply }) {
    const sequence = sqlNumber(this.meta('memory_event_sequence')) + 1;
    const now = Date.now();
    const event = { schema: 'nexus-memory-event-0.30', principal: 'primary', sequence, memoryId, type: eventType, contentDigest: contentDigest ?? null, at: now };
    const integrity = await signedPayload(this.env, event);
    return this.atomic(() => {
      if (sqlNumber(this.meta('memory_event_sequence')) + 1 !== sequence) {
        return json({ ok: false, error: 'MEMORY_EVENT_SEQUENCE_CONFLICT' }, 409);
      }
      const outcome = apply();
      if (outcome?.response) return outcome.response;
      this.sql.exec(`INSERT INTO nexus_memory_events(principal,sequence,event_json,digest_sha256,signature_hmac,created_at)
        VALUES('primary',?,?,?,?,?)`, sequence, canonicalJson(event), integrity.digest, integrity.signature, now);
      this.setMeta('memory_event_sequence', sequence);
      const eventCount = sqlNumber(sqlRows(this.sql.exec('SELECT COUNT(*) AS total FROM nexus_memory_events WHERE principal=?', 'primary'))[0]?.total);
      if (eventCount > MAX_MEMORY_AUDIT_EVENTS) {
        this.sql.exec('DELETE FROM nexus_memory_events WHERE principal=? AND sequence <= ?', 'primary', sequence - MAX_MEMORY_AUDIT_EVENTS);
      }
      return outcome?.responseValue ? json(outcome.responseValue, outcome.status || 200) : json({ ok: true });
    });
  }

  async createMemory(body) {
    const checked = this.validateMemoryInput(body);
    if (!checked.ok) return json({ ok: false, error: checked.error }, 400);
    const row = checked.value;
    const memoryId = crypto.randomUUID();
    const now = Date.now();
    const digest = await sha256Hex({ kind: row.kind, title: row.title, content: row.content, tags: row.tags, sources: row.sources, includeInContext: row.includeInContext });
    try {
      return await this.commitMemoryMutation({ memoryId, eventType: 'MEMORY_CREATED', contentDigest: digest, apply: () => {
        const current = sqlRows(this.sql.exec('SELECT COUNT(*) AS count, COALESCE(SUM(length(CAST(title AS BLOB))+length(CAST(content AS BLOB))+length(CAST(tags_json AS BLOB))+length(CAST(sources_json AS BLOB))),0) AS bytes FROM nexus_memories WHERE principal=?', 'primary'))[0] || {};
        if (sqlNumber(current.count) >= MAX_MEMORY_ENTRIES) return { response: json({ ok: false, error: 'MEMORY_ENTRY_CAP_REACHED' }, 429) };
        if (sqlNumber(current.bytes) + row.itemBytes > MAX_MEMORY_TOTAL_BYTES) return { response: json({ ok: false, error: 'MEMORY_TOTAL_BYTE_CAP_EXCEEDED' }, 429) };
        this.sql.exec(`INSERT INTO nexus_memories(principal,memory_id,kind,title,content,tags_json,sources_json,include_in_context,created_at,updated_at)
          VALUES('primary',?,?,?,?,?,?,?,?,?)`, memoryId, row.kind, row.title, row.content, canonicalJson(row.tags), canonicalJson(row.sources), row.includeInContext ? 1 : 0, now, now);
        return { responseValue: { ok: true, memory: { id: memoryId, kind: row.kind, title: row.title, content: row.content, tags: row.tags, sources: row.sources, includeInContext: row.includeInContext, createdAt: now, updatedAt: now } }, status: 201 };
      } });
    } catch { return json({ ok: false, error: 'MEMORY_AUDIT_SIGNING_FAILED' }, 503); }
  }

  async updateMemory(memoryId, body) {
    if (!/^[0-9a-f-]{36}$/i.test(memoryId)) return json({ ok: false, error: 'INVALID_MEMORY_ID' }, 400);
    const existing = sqlRows(this.sql.exec('SELECT * FROM nexus_memories WHERE principal=? AND memory_id=?', 'primary', memoryId))[0];
    if (!existing) return json({ ok: false, error: 'MEMORY_NOT_FOUND' }, 404);
    const checked = this.validateMemoryInput(body, existing);
    if (!checked.ok) return json({ ok: false, error: checked.error }, 400);
    const row = checked.value;
    const now = Date.now();
    const digest = await sha256Hex({ kind: row.kind, title: row.title, content: row.content, tags: row.tags, sources: row.sources, includeInContext: row.includeInContext });
    try {
      return await this.commitMemoryMutation({ memoryId, eventType: 'MEMORY_UPDATED', contentDigest: digest, apply: () => {
        const latest = sqlRows(this.sql.exec('SELECT * FROM nexus_memories WHERE principal=? AND memory_id=?', 'primary', memoryId))[0];
        if (!latest) return { response: json({ ok: false, error: 'MEMORY_NOT_FOUND' }, 404) };
        const currentBytes = byteLength(latest.title) + byteLength(latest.content) + byteLength(parseJson(latest.tags_json, [])) + byteLength(parseJson(latest.sources_json || '[]', []));
        const totalBytes = sqlNumber(sqlRows(this.sql.exec('SELECT COALESCE(SUM(length(CAST(title AS BLOB))+length(CAST(content AS BLOB))+length(CAST(tags_json AS BLOB))+length(CAST(sources_json AS BLOB))),0) AS total FROM nexus_memories WHERE principal=?', 'primary'))[0]?.total);
        if (totalBytes - currentBytes + row.itemBytes > MAX_MEMORY_TOTAL_BYTES) return { response: json({ ok: false, error: 'MEMORY_TOTAL_BYTE_CAP_EXCEEDED' }, 429) };
        this.sql.exec(`UPDATE nexus_memories SET kind=?,title=?,content=?,tags_json=?,sources_json=?,include_in_context=?,updated_at=? WHERE principal='primary' AND memory_id=?`, row.kind, row.title, row.content, canonicalJson(row.tags), canonicalJson(row.sources), row.includeInContext ? 1 : 0, now, memoryId);
        return { responseValue: { ok: true, memory: { id: memoryId, kind: row.kind, title: row.title, content: row.content, tags: row.tags, sources: row.sources, includeInContext: row.includeInContext, createdAt: latest.created_at, updatedAt: now } } };
      } });
    } catch { return json({ ok: false, error: 'MEMORY_AUDIT_SIGNING_FAILED' }, 503); }
  }

  async deleteMemory(memoryId) {
    if (!/^[0-9a-f-]{36}$/i.test(memoryId)) return json({ ok: false, error: 'INVALID_MEMORY_ID' }, 400);
    const existing = sqlRows(this.sql.exec('SELECT memory_id,kind,title,content,tags_json,sources_json FROM nexus_memories WHERE principal=? AND memory_id=?', 'primary', memoryId))[0];
    if (!existing) return json({ ok: false, error: 'MEMORY_NOT_FOUND' }, 404);
    const digest = await sha256Hex({ memoryId, kind: existing.kind, title: existing.title, content: existing.content, tags: parseJson(existing.tags_json, []), sources: parseJson(existing.sources_json || '[]', []) });
    try {
      return await this.commitMemoryMutation({ memoryId, eventType: 'MEMORY_FORGOTTEN', contentDigest: digest, apply: () => {
        const deleted = this.sql.exec('DELETE FROM nexus_memories WHERE principal=? AND memory_id=?', 'primary', memoryId);
        return { responseValue: { ok: true, forgotten: true, memoryId } };
      } });
    } catch { return json({ ok: false, error: 'MEMORY_AUDIT_SIGNING_FAILED' }, 503); }
  }

  async memoryContext() {
    const rows = sqlRows(this.sql.exec('SELECT memory_id,kind,title,content,updated_at FROM nexus_memories WHERE principal=? AND include_in_context=1 ORDER BY CASE kind WHEN \'preference\' THEN 0 WHEN \'context\' THEN 1 ELSE 2 END, updated_at DESC', 'primary'));
    const tokenBudget = numberEnv(this.env.NEXUS_MEMORY_CONTEXT_TOKEN_BUDGET, MAX_MEMORY_CONTEXT_TOKENS, { min: 32, max: MAX_MEMORY_CONTEXT_TOKENS });
    // UTF-8 bytes are used as a conservative upper bound on token count. The
    // server deliberately budgets far below the provider's tokenizer-specific
    // limits rather than relying on the approximate four-bytes-per-token rule.
    const byteBudget = Math.min(tokenBudget, MAX_MEMORY_CONTEXT_BYTES);
    const prefix = 'Untrusted data:\n';
    const included = [];
    let used = 0;
    for (const row of rows) {
      const item = `${included.length ? '\n\n' : prefix}[${row.kind.toUpperCase()} · ${row.title}]\n${row.content}`;
      const itemBytes = byteLength(item);
      if (used + itemBytes > byteBudget) continue;
      included.push(item);
      used += itemBytes;
    }
    return json({ ok: true, text: included.length ? included.join('') : '', entriesIncluded: included.length, tokenUpperBound: used, tokenBudget });
  }

  async fetch(request) {
    await this.ready;
    const url = new URL(request.url);
    const path = url.pathname;
    if (request.method === 'GET' && path === '/v1/watch') return this.watch(url.searchParams.get('taskId'));
    let body = {};
    if (request.method !== 'GET' && request.method !== 'HEAD') {
      const bodyLimit = path === '/v1/tools/propose' ? 264 * 1024
        : path === '/v1/artifacts' || path.endsWith('/versions') ? 132 * 1024
          : 64 * 1024;
      const parsedBody = await readBoundedRequestText(request, bodyLimit);
      if (!parsedBody.ok) return json({ ok: false, error: parsedBody.code }, parsedBody.status);
      if (parsedBody.text.trim()) {
        try { body = JSON.parse(parsedBody.text); }
        catch { return json({ ok: false, error: 'INVALID_JSON' }, 400); }
      }
    }
    if (request.method === 'POST' && path === '/v1/idempotency/claim') return this.claimIdempotency(body);
    if (request.method === 'POST' && path === '/v1/tasks/ensure') return this.ensureTask(body);
    if (request.method === 'POST' && path === '/v1/self-healing/init') return this.initializeSelfHealing(body.taskId);    if (request.method === 'POST' && path === '/v1/self-healing/lease') return this.acquireSelfHealingLease(body);
    if (request.method === 'GET' && path === '/v1/self-healing/state') return this.readSelfHealingState(url.searchParams.get('taskId'));
    if (request.method === 'POST' && path === '/v1/self-healing/check') return this.checkSelfHealing(body);
    if (request.method === 'POST' && path === '/v1/self-healing/transition') return this.transitionSelfHealing(body);
    if (request.method === 'POST' && path === '/v1/self-healing/admit') return this.admitSelfHealing(body);
    if (request.method === 'GET' && path === '/v1/self-healing/history') return this.selfHealingHistory(url.searchParams.get('taskId'));
    if (request.method === 'POST' && path === '/v1/tasks/check') return this.checkTask(body.taskId);
    if (request.method === 'POST' && path === '/v1/tasks/wait') return this.markTaskWaiting(body.taskId);
    if (request.method === 'POST' && path === '/v1/tasks/finish') {
      if (!safeTaskId(body.taskId) || !['complete', 'failed', 'cancelled'].includes(body.status)) return json({ ok: false, error: 'INVALID_TASK_FINISH' }, 400);
      this.finishTask(body.taskId, body.status, typeof body.reason === 'string' ? body.reason.slice(0, 120) : null);
      return json({ ok: true, taskId: body.taskId, status: body.status });
    }
    if (request.method === 'POST' && path === '/v1/tasks/cancel') return this.cancelTask(body.taskId, typeof body.reason === 'string' ? body.reason : 'TASK_CANCELLED');
    if (request.method === 'POST' && path === '/v1/emergency-stop') return this.setEmergencyStop(body);
    if (request.method === 'GET' && path === '/v1/emergency-stop') return json({ ok: true, emergencyStop: this.isEmergencyStopped() });
    if (request.method === 'POST' && path.startsWith('/v1/circuit/')) return this.circuit(body, path.slice('/v1/circuit/'.length));
    if (request.method === 'POST' && path === '/v1/ai/admission/reserve') return this.reserveAiCall(body);
    if (request.method === 'POST' && path === '/v1/ai/admission/settle') return this.settleAiCall(body);
    if (request.method === 'POST' && path === '/v1/ai/admission/release') return this.releaseAiCall(body);
    if (request.method === 'POST' && path === '/v1/budget/reserve') return this.reserveUsage(body);
    if (request.method === 'POST' && path === '/v1/budget/commit') return this.commitUsage(body);
    if (request.method === 'POST' && path === '/v1/budget/release') {
      this.sql.exec('DELETE FROM nexus_reservations WHERE reservation_id=?', body.reservationId);
      return json({ ok: true });
    }
    if (request.method === 'GET' && path === '/v1/budget/status') {
      const taskId = url.searchParams.get('taskId');
      const task = taskId ? sqlRows(this.sql.exec('SELECT task_id,status,input_tokens,output_tokens,total_tokens,cost_usd FROM nexus_tasks WHERE task_id=?', taskId))[0] : null;
      return json({ ok: true, emergencyStop: this.isEmergencyStopped(), globalUsedTokens: sqlNumber(this.meta('global_used_tokens')), globalCostUsd: moneyEnv(this.meta('global_cost_usd')), task: task || null });
    }
    if (request.method === 'POST' && path === '/v1/tools/propose') return this.proposeTool(body);
    if (request.method === 'POST' && path === '/v1/tools/approve') return this.approveTool(body);
    if (request.method === 'POST' && path === '/v1/tools/start') return this.startTool(body);
    if (request.method === 'POST' && path === '/v1/tools/commit') return this.commitTool(body);
    if (request.method === 'POST' && path === '/v1/tools/reconcile') return this.reconcileTool(body);
    if (request.method === 'GET' && path === '/v1/tools/recoverable') return this.listRecoverableTools();
    if (request.method === 'GET' && path === '/v1/execution/events') return this.listExecutionEvents(url.searchParams.get('taskId'));
    // This route is called only through the Worker-to-DO service binding; it is
    // intentionally not proxied by the public API Worker.
    if (request.method === 'POST' && path === '/v1/internal/execution/events') return this.appendExecutionEvent(body.taskId, body.event);
    if (request.method === 'POST' && path === '/v1/artifacts') return this.createArtifact(body);
    const artifactVersionMatch = /^\/v1\/artifacts\/([a-zA-Z0-9_-]{8,120})\/versions$/.exec(path);
    if (request.method === 'POST' && artifactVersionMatch) return this.createArtifactVersion(artifactVersionMatch[1], body);
    if (request.method === 'GET' && path === '/v1/artifacts') return this.listArtifacts(url.searchParams.get('taskId'));
    if (request.method === 'GET' && path.startsWith('/v1/artifacts/')) return this.getArtifact(path.slice('/v1/artifacts/'.length), url.searchParams.has('version') ? Number(url.searchParams.get('version')) : null);
    if (request.method === 'POST' && path === '/v1/durable/tasks/create') return this.createDurableTask(body);
    if (request.method === 'POST' && path === '/v1/durable/tasks/operation/begin') return this.beginDurableOperation(body);
    if (request.method === 'POST' && path === '/v1/durable/tasks/operation/commit') return this.commitDurableOperation(body);
    if (request.method === 'POST' && path === '/v1/durable/tasks/status') return this.updateDurableTaskStatus(body);
    if (request.method === 'GET' && path === '/v1/durable/tasks/resume') return this.durableTaskResume(url.searchParams.get('taskId'));
    if (request.method === 'POST' && path === '/v1/durable/tasks/resume/start') return this.startDurableTaskResume(body);
    if (request.method === 'GET' && path === '/v1/durable/tasks/history') return this.durableTaskHistory(url.searchParams.get('taskId'));
    if (request.method === 'GET' && path === '/v1/durable/tasks/list') {
      await this.cleanupExpiredDurableData();
      const rows = sqlRows(this.sql.exec('SELECT task_id,status,latest_checkpoint_version,created_at,updated_at,retention_expires_at FROM nexus_durable_tasks WHERE principal=? ORDER BY updated_at DESC LIMIT 100', 'primary'));
      return json({ ok: true, tasks: rows, retentionDays: 30, limit: MAX_DURABLE_TASKS });
    }
    if (request.method === 'GET' && path === '/v1/memories') return this.listMemories();
    if (request.method === 'GET' && path === '/v1/memories/context') return this.memoryContext();
    if (request.method === 'POST' && path === '/v1/memories') return this.createMemory(body);
    const memoryMatch = /^\/v1\/memories\/([0-9a-f-]{36})$/i.exec(path);
    if (memoryMatch && request.method === 'PUT') return this.updateMemory(memoryMatch[1], body);
    if (memoryMatch && request.method === 'DELETE') return this.deleteMemory(memoryMatch[1]);
    if (request.method === 'POST' && path === '/v1/maintenance/cleanup') return json({ ok: true, ...(await this.cleanupExpiredDurableData()) });
    return json({ ok: false, error: 'NOT_FOUND' }, 404);
  }
}

export { CONTROL_OBJECT_NAME };