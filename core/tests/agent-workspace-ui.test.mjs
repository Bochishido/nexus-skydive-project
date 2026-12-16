import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const html = await readFile(new URL('../index.template.html', import.meta.url), 'utf8');

test('Agent Workspace is reachable from Studio navigation and exposes real local operation controls', () => {
  assert.match(html, /data-advanced-tab="agent-workspace"/);
  assert.match(html, /id="panel-agent-workspace"/);
  for (const id of ['agentProjectSelect','agentSearchQuery','agentSearchRunBtn','agentDraftPath','agentDraftContent','agentPrepareDraftBtn','agentApprovalConfirm','agentApproveWriteBtn','agentCancelWriteBtn','agentRunHistory','agentLoadRunBtn']) {
    assert.match(html, new RegExp(`id="${id}"`), `missing ${id}`);
  }
});

test('agent workspace persists checkpoints, restores approvals for fresh review, and labels interrupted work', () => {
  assert.match(html, /createAgentRunRepository\(\{ limit: AGENT_STORE_LIMIT \}\)/);
  assert.match(html, /restoreAgentApprovalPrompt\(run\)/);
  assert.match(html, /Restored pending approval — review again before execution/);
  assert.match(html, /previously approved write was restored for fresh review/);
  assert.match(html, /No automatic retry is allowed/);
  assert.match(html, /No file was created by restoring this checkpoint/);
});

test('agent workspace action remains explicitly local and asks before create-only writes', () => {
  assert.match(html, /Local browser only · no shell · no phone control/);
  assert.match(html, /I reviewed the path and content/);
  assert.match(html, /Improve with Ask NEXUS|Review the draft and press Send yourself/);
  assert.match(html, /No external network request is made by the local file executor|bounded gateway API calls leave the browser/);
});

test('agent controls stay fail-closed until checkpoint storage is ready and explain HTTPS preview limits', () => {
  for (const id of ['agentSearchRunBtn','agentRefreshProjectsBtn','agentPrepareDraftBtn','agentReadInsertAskBtn']) {
    assert.match(html, new RegExp(`<button[^>]*id="${id}"[^>]*disabled`));
  }
  assert.match(html, /setAgentWorkspaceControlsReady\(true\)/);
  assert.match(html, /setAgentWorkspaceControlsReady\(false\)/);
  assert.match(html, /file-manager previews and restricted\/opaque browser previews cannot access durable local storage/);
  assert.match(html, /No agent operation was run/);
  assert.match(html, /Project Vault unavailable/);
  assert.match(html, /Open the HTTPS app to load local projects/);
});
