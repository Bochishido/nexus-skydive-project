/** Build the static directory that can be uploaded as a PWA site. */
import { cp, mkdir, readFile, writeFile, rm } from 'node:fs/promises';
import { resolve } from 'node:path';

const root = process.cwd();
const out = resolve(root, 'pwa-site');
await rm(out, { recursive: true, force: true });
await mkdir(resolve(out, 'icons'), { recursive: true });
await mkdir(resolve(out, 'assets'), { recursive: true });
await mkdir(resolve(out, 'downloads'), { recursive: true });
for (const file of ['index.html', 'manifest.webmanifest', 'sw.js']) {
  await cp(resolve(root, file), resolve(out, file));
}
await cp(resolve(root, 'assets/nexus-hero.webp'), resolve(out, 'assets/nexus-hero.webp'));
for (const file of ['nexus-192.png', 'nexus-512.png']) {
  await cp(resolve(root, 'icons', file), resolve(out, 'icons', file));
}
for (const file of ['START_HERE.md', 'NEXUS_Native_Training_Workbench_0.19.ipynb', 'NEXUS_Core_0.19.0_Native_Training_Kit.zip', 'README_V019.md', 'CORPUS_JSONL_SCHEMA_V019.md']) {
  await cp(resolve(root, 'downloads', file), resolve(out, 'downloads', file));
}
await writeFile(resolve(out, '_headers'), `/*\n  X-Content-Type-Options: nosniff\n  Referrer-Policy: strict-origin-when-cross-origin\n  X-Frame-Options: DENY\n  Permissions-Policy: camera=(), microphone=(), geolocation=()\n\n/sw.js\n  Cache-Control: no-cache\n\n/manifest.webmanifest\n  Content-Type: application/manifest+json; charset=utf-8\n`, 'utf8');
await writeFile(resolve(out, 'PWA_README.txt'), "NEXUS Core 0.33.2 app site. These are the exact contents packaged into APP_UPLOAD.zip at the One Pack root. Upload that ZIP through Cloudflare Pages Direct Upload. The optional AI Worker is separate in SERVER/nexus-worker.js. See START_HERE.md at the One Pack root.\n", 'utf8');
console.log('Built pwa-site/ static upload directory.');
