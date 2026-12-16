import { readdirSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const packageRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const testDir = path.join(packageRoot, 'tests');
const testFiles = readdirSync(testDir)
  .filter((name) => name.endsWith('.test.mjs'))
  .sort((a, b) => a.localeCompare(b));

if (testFiles.length === 0) {
  throw new Error(`No *.test.mjs files found in ${testDir}`);
}

let total = 0;
let passed = 0;
let failed = 0;
let skipped = 0;

for (const file of testFiles) {
  process.stdout.write(`\n=== ${file} ===\n`);
  const child = spawnSync(
    process.execPath,
    ['--test', '--test-concurrency=1', path.join('tests', file)],
    {
      cwd: packageRoot,
      env: process.env,
      encoding: 'utf8',
      maxBuffer: 16 * 1024 * 1024,
    },
  );

  if (child.stdout) process.stdout.write(child.stdout);
  if (child.stderr) process.stderr.write(child.stderr);
  if (child.error) throw child.error;
  if (child.signal || child.status !== 0) {
    process.stderr.write(
      `Sequential test runner stopped: ${file} exited with ${child.signal ?? child.status}.\n`,
    );
    process.exit(child.status ?? 1);
  }

  const count = (pattern) => {
    const match = child.stdout?.match(pattern);
    return match ? Number(match[1]) : 0;
  };
  if (!/^# tests \d+/m.test(child.stdout ?? '')) {
    throw new Error(`No TAP test summary was returned by ${file}`);
  }
  total += count(/^# tests (\d+)/m);
  passed += count(/^# pass (\d+)/m);
  failed += count(/^# fail (\d+)/m);
  skipped += count(/^# skipped (\d+)/m);
}

process.stdout.write(
  `\nSequential test summary: ${passed}/${total} passed; ${failed} failed; ${skipped} skipped across ${testFiles.length} isolated files.\n`,
);
if (failed !== 0 || passed + skipped !== total) process.exit(1);