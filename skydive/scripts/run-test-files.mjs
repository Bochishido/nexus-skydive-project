import { spawnSync } from 'node:child_process';
import path from 'node:path';

const args = process.argv.slice(2);
const strict = args[0] === '--strict';
const testFiles = strict ? args.slice(1) : args;

if (testFiles.length === 0 || testFiles.some((file) => !file || file.startsWith('-'))) {
  throw new Error('Pass one or more test file paths; use --strict before paths for --disable-proto=throw.');
}

let total = 0;
let passed = 0;
let failed = 0;
let skipped = 0;

for (const file of testFiles) {
  const resolved = path.resolve(process.cwd(), file);
  process.stdout.write(`\n=== ${file} ===\n`);
  const nodeArgs = [
    ...(strict ? ['--disable-proto=throw'] : []),
    '--test',
    '--test-concurrency=1',
    resolved,
  ];
  const child = spawnSync(process.execPath, nodeArgs, {
    cwd: process.cwd(),
    env: process.env,
    encoding: 'utf8',
    maxBuffer: 16 * 1024 * 1024,
  });

  if (child.stdout) process.stdout.write(child.stdout);
  if (child.stderr) process.stderr.write(child.stderr);
  if (child.error) throw child.error;
  if (child.signal || child.status !== 0) {
    process.stderr.write(`Test process failed: ${file} (exit ${child.signal ?? child.status}).\n`);
    process.exit(child.status ?? 1);
  }

  const count = (pattern) => {
    const match = child.stdout?.match(pattern);
    return match ? Number(match[1]) : 0;
  };
  if (!/^# tests \d+/m.test(child.stdout ?? '')) {
    throw new Error(`No TAP summary was returned by ${file}`);
  }
  total += count(/^# tests (\d+)/m);
  passed += count(/^# pass (\d+)/m);
  failed += count(/^# fail (\d+)/m);
  skipped += count(/^# skipped (\d+)/m);
}

process.stdout.write(
  `\nTest summary: ${passed}/${total} passed; ${failed} failed; ${skipped} skipped across ${testFiles.length} isolated files${strict ? ' (strict mode)' : ''}.\n`,
);
if (failed !== 0 || passed + skipped !== total) process.exit(1);
