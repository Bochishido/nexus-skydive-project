import test from 'node:test';
import assert from 'node:assert/strict';
import {
  MEMORY_EXPORT_SCHEMA,
  createReviewedMemory,
  normalizeImportedMemories,
  confirmImportedMemory,
  searchMemories,
  formatMemoryContext,
  exportMemories,
  removeMemory
} from '../src/memory/store.mjs';

const fixedNow = () => new Date('2026-12-11T12:00:00.000Z');
const source = {
  id: 'S1',
  title: 'OpenAI agent evaluation guide',
  url: 'https://developers.openai.com/api/docs/guides/agent-evals',
  contentHash: 'a'.repeat(64),
  retrievedAt: '2026-12-11T11:00:00.000Z',
  publishedAt: null
};
const researchData = {
  requestId: 'req-001', provider: 'cloudflare-workers-ai', model: '@cf/meta/llama-3.1-8b-instruct',
  brief: { title: 'Agent evaluation methods' }, sources: [source]
};
const finding = {
  claim: 'Agent traces can be converted into repeatable evaluation cases.',
  analysis: 'The source describes using traces to diagnose failure and build regression evaluations.',
  confidence: 'medium', source_ids: ['S1']
};

function createMemory(overrides = {}) {
  return createReviewedMemory({
    researchData, finding, reviewConfirmed: true,
    now: fixedNow, makeId: () => 'memory-0001', ...overrides
  });
}

test('promotion is blocked until the user explicitly confirms source review', () => {
  assert.throws(() => createReviewedMemory({ researchData, finding, reviewConfirmed: false }), /MEMORY_REVIEW_REQUIRED/);
});

test('promoted memory retains provenance and a user-review declaration', () => {
  const record = createMemory();
  assert.equal(record.review.status, 'user-reviewed');
  assert.match(record.review.declaration, /user confirmed/i);
  assert.equal(record.sources[0].url, source.url);
  assert.equal(record.sources[0].contentHash, source.contentHash);
  assert.equal(record.origin.model, researchData.model);
});

test('promotion rejects missing or unknown source provenance', () => {
  assert.throws(() => createMemory({ finding: { ...finding, source_ids: ['S2'] } }), /INVALID_MEMORY_PROVENANCE/);
  assert.throws(() => createMemory({ researchData: { ...researchData, sources: [] } }), /INVALID_MEMORY_PROVENANCE/);
});

test('promotion rejects unbounded content and invalid note types', () => {
  assert.throws(() => createMemory({ note: 'x'.repeat(1001) }), /INVALID_MEMORY_NOTE/);
  assert.throws(() => createMemory({ finding: { ...finding, analysis: '' } }), /INVALID_FINDING/);
});

test('keyword retrieval returns only user-reviewed records', () => {
  const reviewed = createMemory();
  const pending = { ...reviewed, id: 'pending-0001', review: { status: 'needs-review' } };
  const results = searchMemories([pending, reviewed], 'evaluation traces');
  assert.deepEqual(results.map(item => item.id), ['memory-0001']);
});

test('keyword search ranks title matches ahead of content-only matches', () => {
  const first = createMemory();
  const second = { ...createMemory(), id: 'memory-0002', title: 'General research note', content: 'This discusses agent evaluation traces.' };
  assert.equal(searchMemories([second, first], 'agent evaluation')[0].id, first.id);
});

test('memory context includes provenance and excludes unreviewed records', () => {
  const reviewed = createMemory();
  const pending = { ...reviewed, id: 'pending-0001', review: { status: 'needs-review' } };
  const context = formatMemoryContext([pending, reviewed], 1_500);
  assert.match(context, /user-reviewed notes/i);
  assert.match(context, /SHA-256/);
  assert.match(context, /developers\.openai\.com/);
});

test('memory context enforces its limit and requires reviewed records', () => {
  assert.equal(formatMemoryContext([{ review: { status: 'needs-review' } }]), '');
  assert.throws(() => formatMemoryContext([createMemory()], 100), /MEMORY_CONTEXT_TOO_LARGE/);
});

test('export uses a versioned schema and retains records', () => {
  const payload = exportMemories([createMemory()], '2026-12-11T12:00:00.000Z');
  assert.equal(payload.schemaVersion, MEMORY_EXPORT_SCHEMA);
  assert.equal(payload.memories.length, 1);
  assert.equal(payload.exportedAt, '2026-12-11T12:00:00.000Z');
});

test('import marks records unreviewed regardless of the exported review state', () => {
  const exported = exportMemories([createMemory()]);
  const imported = normalizeImportedMemories(exported, { now: fixedNow, makeId: () => 'import-0001' });
  assert.equal(imported[0].review.status, 'needs-review');
  assert.equal(imported[0].review.reviewedAt, null);
  assert.equal(imported[0].id, 'import-0001');
});

test('import rejects invalid schemas and unapproved source URLs', () => {
  assert.throws(() => normalizeImportedMemories({ schemaVersion: 'old', memories: [] }), /INVALID_MEMORY_EXPORT/);
  const exported = exportMemories([createMemory()]);
  exported.memories[0].sources[0].url = 'https://127.0.0.1/private';
  assert.throws(() => normalizeImportedMemories(exported), /INVALID_MEMORY_PROVENANCE/);
});

test('import rejects source URL fragments and resets imported confidence to unrated', () => {
  const exported = exportMemories([createMemory()]);
  exported.memories[0].sources[0].url += '#section';
  assert.throws(() => normalizeImportedMemories(exported), /INVALID_MEMORY_PROVENANCE/);
  const safe = exportMemories([createMemory()]);
  safe.memories[0].confidence = 'high';
  const imported = normalizeImportedMemories(safe, { makeId: () => 'import-unrated' });
  assert.equal(imported[0].confidence, 'unrated');
});

test('import re-review requires explicit confirmation before recall', () => {
  const imported = normalizeImportedMemories(exportMemories([createMemory()]), { makeId: () => 'import-0002' })[0];
  assert.throws(() => confirmImportedMemory(imported, false, fixedNow), /MEMORY_REVIEW_REQUIRED/);
  const reviewed = confirmImportedMemory(imported, true, fixedNow);
  assert.equal(reviewed.review.status, 'user-reviewed');
  assert.ok(reviewed.review.reviewedAt);
});

test('memory deletion removes only the selected record', () => {
  const a = createMemory();
  const b = { ...createMemory(), id: 'memory-0002' };
  assert.deepEqual(removeMemory([a, b], a.id).map(item => item.id), [b.id]);
});
