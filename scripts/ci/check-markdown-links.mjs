#!/usr/bin/env node
/**
 * Check local relative Markdown links in the changed files supplied by CI.
 * External URLs and fragment-only links are intentionally left to normal review.
 */
import assert from 'node:assert/strict';
import { existsSync } from 'node:fs';
import { readFile } from 'node:fs/promises';
import path from 'node:path';

const repoRoot = process.cwd();

function resolveLocalTarget(markdownFile, href, rootDirectory = repoRoot) {
  const value = href.trim();
  if (
    !value ||
    value.startsWith('#') ||
    value.startsWith('//') ||
    /^(?:https?:|mailto:|tel:|data:|ftp:)/i.test(value)
  ) return null;

  const withoutQueryOrFragment = value.split(/[?#]/, 1)[0];
  if (!withoutQueryOrFragment) return null;

  let decoded;
  try {
    decoded = decodeURIComponent(withoutQueryOrFragment);
  } catch {
    return path.resolve(path.dirname(path.resolve(rootDirectory, markdownFile)), withoutQueryOrFragment);
  }

  return decoded.startsWith('/')
    ? path.resolve(rootDirectory, decoded.slice(1))
    : path.resolve(path.dirname(path.resolve(rootDirectory, markdownFile)), decoded);
}

function extractLinks(markdown) {
  const links = [];
  const pattern = /!?\[[^\]]*\]\(\s*(<[^>]+>|[^\s)]+)(?:\s+[^)]*)?\)/g;
  for (const match of markdown.matchAll(pattern)) {
    const target = match[1].startsWith('<') && match[1].endsWith('>')
      ? match[1].slice(1, -1)
      : match[1];
    links.push(target);
  }
  return links;
}

function selfTest() {
  const root = path.resolve('/virtual/repo');
  const relative = path.resolve(root, 'docs/architecture.md');
  const sibling = resolveLocalTarget('docs/README.md', 'architecture.md', root);
  const parent = resolveLocalTarget('docs/README.md', '../README.md', root);
  const encoded = resolveLocalTarget('docs/README.md', 'file%20name.md', root);
  const rootLink = resolveLocalTarget('docs/README.md', '/android/README.md', root);
  const external = resolveLocalTarget('docs/README.md', 'https://example.com/a', root);
  const anchor = resolveLocalTarget('docs/README.md', '#overview', root);

  assert.equal(sibling, relative);
  assert.equal(parent, path.resolve(root, 'README.md'));
  assert.equal(encoded, path.resolve(root, 'docs/file name.md'));
  assert.equal(rootLink, path.resolve(root, 'android/README.md'));
  assert.equal(external, null);
  assert.equal(anchor, null);
  assert.deepEqual(extractLinks('[guide](../README.md) and ![image](./img.png)'), ['../README.md', './img.png']);
  process.stdout.write('Markdown link-checker self-test passed.\n');
}

const args = process.argv.slice(2);
if (args.includes('--self-test')) selfTest();

const markdownFiles = args.filter(arg => arg !== '--self-test');
if (markdownFiles.length === 0) {
  if (!args.includes('--self-test')) {
    process.stdout.write('No changed Markdown files supplied; nothing to check.\n');
  }
  process.exit(0);
}

const failures = [];
let checkedLinks = 0;
for (const file of markdownFiles) {
  const absoluteFile = path.resolve(repoRoot, file);
  if (!absoluteFile.startsWith(repoRoot + path.sep) && absoluteFile !== repoRoot) {
    failures.push(`${file}: path is outside the repository`);
    continue;
  }
  if (!existsSync(absoluteFile)) continue; // Deleted Markdown files have no links to inspect.
  const source = await readFile(absoluteFile, 'utf8');
  for (const href of extractLinks(source)) {
    const target = resolveLocalTarget(file, href);
    if (target === null) continue;
    checkedLinks += 1;
    const relativeTarget = path.relative(repoRoot, target);
    if (relativeTarget === '..' || relativeTarget.startsWith(`..${path.sep}`) || path.isAbsolute(relativeTarget)) {
      failures.push(`${file}: local link target escapes the repository "${href}"`);
      continue;
    }
    if (!existsSync(target)) failures.push(`${file}: missing local link target "${href}"`);
  }
}

if (failures.length) {
  process.stderr.write(failures.map(item => `- ${item}`).join('\n') + '\n');
  process.exitCode = 1;
} else {
  process.stdout.write(`Checked ${checkedLinks} local Markdown link(s) in ${markdownFiles.length} changed file(s); no missing targets.\n`);
}
