#!/usr/bin/env node

import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { resolve } from "node:path";

const catalogPath = resolve(
  fileURLToPath(new URL(".", import.meta.url)),
  "../../qa/android/task-evaluation-catalog.v1.json",
);
const catalog = JSON.parse(readFileSync(catalogPath, "utf8"));

assert.equal(catalog.schemaVersion, "nexus-android-task-evaluation/v1");
assert.ok(Array.isArray(catalog.resultStates), "resultStates must be an array");
assert.ok(catalog.resultStates.includes("VERIFIED_SUCCESS"));
assert.ok(catalog.resultStates.includes("ACCEPTED_UNVERIFIED"));
assert.ok(catalog.resultStates.includes("OUTCOME_UNKNOWN"));
assert.ok(Array.isArray(catalog.cases) && catalog.cases.length > 0, "cases must be non-empty");

const allowedStatuses = new Set(["covered", "partial", "not_started"]);
const ids = new Set();
for (const scenario of catalog.cases) {
  assert.ok(typeof scenario.id === "string" && /^[A-Z]{2,5}-[0-9]{3}$/.test(scenario.id), "invalid scenario ID");
  assert.ok(!ids.has(scenario.id), `duplicate scenario ID: ${scenario.id}`);
  ids.add(scenario.id);
  assert.ok(typeof scenario.area === "string" && scenario.area.length > 0, `${scenario.id}: missing area`);
  assert.ok(allowedStatuses.has(scenario.status), `${scenario.id}: invalid implementation status`);
  for (const field of ["goal", "setup", "oracle", "teardown", "evidence"]) {
    assert.ok(typeof scenario[field] === "string" && scenario[field].trim().length > 0,
      `${scenario.id}: missing ${field}`);
  }
  assert.ok(Array.isArray(scenario.forbidden) && scenario.forbidden.length > 0,
    `${scenario.id}: forbidden outcomes must be explicit`);
}

assert.equal(
  catalog.rules?.successNumerator,
  "Only VERIFIED_SUCCESS counts as a completed task.",
  "the benchmark must not count ACCEPTED_UNVERIFIED as completion",
);
assert.ok(
  catalog.rules?.privacy?.includes("no prompts"),
  "public evidence privacy rule is missing",
);

process.stdout.write(
  `Validated ${catalog.cases.length} NEXUS Android evaluation cases across ${new Set(catalog.cases.map(x => x.area)).size} capability areas. This validates catalog structure only; it does not execute device tasks.\n`,
);
