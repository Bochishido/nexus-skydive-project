import { fileURLToPath } from 'node:url';
import { dirname, resolve } from 'node:path';
const root = resolve(dirname(fileURLToPath(import.meta.url)), '../../..');
process.chdir(root);
await import('../../../scripts/build-pwa-site.mjs');
