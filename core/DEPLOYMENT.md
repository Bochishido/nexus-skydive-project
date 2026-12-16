# NEXUS Core 0.27.0 Deployment

Core 0.27.0 contains two independent deployables:

1. `APP_UPLOAD.zip` (or the generated `pwa-site/` directory) — static mobile web app. Publish to HTTPS for PWA installation and durable browser-origin OPFS/IndexedDB storage.
2. `SERVER/nexus-worker.js` (generated from `worker/index.js`) — optional private API Worker with a Cloudflare Workers AI binding.

Build and verify the source with:

```bash
npm test
npm run test:native-model
npm run test:native-v019
python -m compileall -q native_model
node --check worker/index.js
node --check worker/dashboard-worker.js
```

For exact Worker setup, secret configuration, allowed-origin and live-inference steps, follow `CLOUDFLARE_WORKER_SETUP.md`. Do not put `NEXUS_ACCESS_TOKEN` in the static app or repository. The Worker accepts browser traffic only from exact HTTPS origins in `NEXUS_ALLOWED_ORIGINS`; wildcard CORS is not emitted.

The current adapter uses Google Gemma 4 26B A4B (`@cf/google/gemma-4-26b-a4b-it`) with forced structured function calling. Actual deployment and live inference against the user's account are not verified by this release. The connection diagnostic does not run inference; the explicit live inference test makes one real low-token call and may use Workers AI allocation.

The local Agent Workspace is separate from the Worker: its Project Vault tools and IndexedDB checkpoints run in the browser. The model is not dynamically dispatching arbitrary tools. There is no durable server-side job queue, no background execution and no arbitrary external-action gateway. The only local write action is an exact-approval, create-only Markdown draft below `NEXUS_Artifacts/`.

The native Python model runtime is separate from the Cloudflare Worker and does not run inside the Android PWA. No production cloud deployment, signed Android APK or capable native NEXUS assistant is included.
