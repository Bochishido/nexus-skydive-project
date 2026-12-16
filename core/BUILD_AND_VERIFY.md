# NEXUS Core 0.27.0 — Build and verify

Requirements: Node.js 20+ and Python 3.10+.

From the extracted `SOURCE_AND_TESTS.zip` root:

```bash
npm test
OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 npm run test:native-model
OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 npm run test:native-v019
python -m compileall -q native_model
node --check worker/index.js
node --check worker/dashboard-worker.js
```

`npm test` rebuilds `worker/dashboard-worker.js`, `index.html` and `pwa-site/`, then runs all JavaScript test files. Do not count focused Vault/Agent test subsets a second time. The source archive is expected to contain `index.template.html`, build scripts, icons, assets, downloads, Worker sources, all `src/` modules, tests, native model source and package metadata.

To prepare deployment, upload the files inside `pwa-site/` or use `APP_UPLOAD.zip` from the One Pack. The deployed app should be hosted at HTTPS. Do not replace the existing Pages project with a new hostname during an update; OPFS and IndexedDB data belong to the origin.

Automated fake-storage tests and `page.set_content` browser smoke do not certify real-origin storage or physical handset behavior. Run the device diagnostics from `START_HERE.md` and record the result separately.
