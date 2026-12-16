# Deploy the NEXUS Core 0.26 Worker

This guide deploys the optional live Ask/Research backend. It is separate from hosting the PWA. Do not publish a bearer token in the static app or a public repository.

## 1. What you need

- A Cloudflare account with Workers and Workers AI access enabled.
- The NEXUS app hosted on an HTTPS origin (for example `https://nexus-yourname.pages.dev`). A local `file://` preview is only for checking the interface; the production Worker intentionally blocks opaque file origins.
- The generated single-file Worker script `worker/dashboard-worker.js` from this release. It is approximately 40 KB and has no external runtime imports.

### Phone-first deployment (Cloudflare Dashboard, no terminal)

This is the easiest route from Android. Cloudflare's Dashboard supports creating a Worker and editing its code in the browser. The exact labels may change slightly as Cloudflare updates its Dashboard.

1. Extract the NEXUS One Pack with ZArchiver. For the phone-first Dashboard workflow, open `SERVER/nexus-worker.js`. The matching editable source is `worker/dashboard-worker.js` inside `SOURCE_AND_TESTS.zip`.
2. Open that JavaScript file in a text editor, choose **Select all**, then **Copy**. Keep the file open until it is pasted.
3. In Chrome, open the Cloudflare Dashboard and sign in. Go to **Workers & Pages → Create application → Create Worker**. Give it a name such as `nexus-core-api`, then deploy the starter Worker.
4. Open the new Worker and choose **Edit code**. Select all starter code, paste the complete contents of `dashboard-worker.js`, save, and deploy.
5. Open that Worker’s settings and add a **Workers AI binding**. Set the variable name to exactly `AI`. Save/deploy the binding change. The runtime expects this binding as `env.AI`.
6. In **Settings → Variables and Secrets**, add a **Secret** named `NEXUS_ACCESS_TOKEN`. Generate a strong 64-character token in NEXUS connection setup, copy it, and paste it as the secret value. Do not put the token in a plain-text variable or public file.
7. Add a plain-text variable named `NEXUS_ALLOWED_ORIGINS`. Its value must be the exact PWA origin only, for example `https://nexus-yourname.pages.dev` (no path, no trailing slash, no wildcard). Save/deploy.
8. Return to the Worker overview and copy its HTTPS `workers.dev` URL. That is the Worker URL used in NEXUS.
9. In NEXUS open **Ask → Connect NEXUS AI**, paste the Worker URL and the same token. Run **Verify Worker + token** first. Only after it succeeds, optionally run **Run live model test** and confirm the request. The live test consumes Workers AI allocation.

**Important:** do not paste a truncated script. If the mobile code editor struggles with a 40 KB paste, use the Wrangler route below from a computer or hosted terminal instead. The `dashboard-worker.js` file is generated from source; do not manually edit it.

## 2. What the Worker uses

The Worker requires a Workers AI binding named `AI`, a Secret named `NEXUS_ACCESS_TOKEN`, and a plain-text variable named `NEXUS_ALLOWED_ORIGINS`. Cloudflare exposes the AI binding to the Worker as `env.AI`. The app and Worker remain two separate deployments.

## 3. Verify the model configuration

`src/adapters/cloudflare-workers-ai.mjs` pins `@cf/google/gemma-4-26b-a4b-it`. Cloudflare currently lists this model as supporting function calling and reasoning. NEXUS uses a forced single structured-output function call; it does not execute the returned function. Provider model availability, quota and terms can change, so check the model page before deployment.

## 4. Set the Worker secrets and origin variable (Wrangler alternative)

From the NEXUS source directory:

```bash
npx wrangler secret put NEXUS_ACCESS_TOKEN
```

Paste a high-entropy token of at least 24 characters. NEXUS can generate a 64-character hexadecimal token using 32 random bytes. Use the exact same value in the NEXUS connection setup later.

Set the allowed app origin as a normal Worker variable:

```bash
npx wrangler vars set NEXUS_ALLOWED_ORIGINS "https://your-project.pages.dev"
```

Use only the exact HTTPS origin. Do not include a path, trailing slash or wildcard. Multiple origins may be comma-separated. For local development only, `http://localhost` and `http://127.0.0.1` origins are accepted by the Worker parser.

## 5. Deploy with Wrangler

The repository's `wrangler.jsonc` already declares the entry point and Workers AI binding named `AI`.

```bash
npm install
npm run build:dashboard
node --check worker/index.js
node --check worker/dashboard-worker.js
npx wrangler deploy
```

The dashboard single-file artifact at `worker/dashboard-worker.js` is for the Dashboard editor workflow; `wrangler.jsonc` deploys the source Worker at `worker/index.js`. Use one deployment path, not two conflicting copies. If using the Dashboard editor, paste the freshly generated `worker/dashboard-worker.js`, save and deploy it, then configure the same secret and variable in that Worker.

## 6. Connect from the NEXUS app

1. Publish the contents of `pwa-site/` to an HTTPS static host.
2. Open the app's **Ask → Connect NEXUS AI** panel.
3. Enter the base Worker URL, for example `https://nexus-core-04-api.<your-subdomain>.workers.dev`.
4. Paste the same secret value that is stored as `NEXUS_ACCESS_TOKEN` in Cloudflare.
5. Tap **Verify Worker + token**. This authenticated diagnostic does not run a model call.
6. If successful, tap **Run live model test** and confirm. This invokes one fixed, low-token prompt against the selected model and may consume Workers AI allocation. The response reports measured latency and usage where available.
7. If the live test passes, try a simple planning request. Plans are proposals only; NEXUS does not execute the steps.

## 7. Routes and security boundaries

| Route | Auth | Purpose |
|---|---|---|
| `GET /api/health` | No | Non-sensitive service/model/binding status |
| `GET /api/connection` | Bearer | Auth + AI binding diagnostic; no inference |
| `POST /api/connection/test-inference` | Bearer | One fixed structured inference smoke test |
| `POST /api/plan` | Bearer | Structured plan proposal |
| `POST /api/research` | Bearer | Fetch up to three explicit allowlisted source URLs and synthesize a source-bounded brief |

The Worker blocks browser `Origin` values not exactly present in `NEXUS_ALLOWED_ORIGINS`. CORS never uses `*`. Non-browser requests without an `Origin` can still use the authenticated API. The access token is compared server-side and is never returned by the API.

The structured-output function is a data envelope, not an executable tool. The model receives no external action capability. The Worker and browser validate the schema; no plan step or tool is run. Source page contents are treated as untrusted data. Redirects and unsupported source hosts are blocked by the research retrieval layer.

## 8. Common failures

- **401 token rejected:** set the Worker secret to exactly match the token pasted into NEXUS.
- **403 app origin blocked / browser CORS error:** set `NEXUS_ALLOWED_ORIGINS` to the app's exact current HTTPS origin.
- **503 AI binding missing:** verify the `AI` binding in Cloudflare Worker settings and redeploy.
- **Inference test failed:** check Cloudflare Workers AI access, model availability, account/region restrictions and allocation; inspect Worker logs. A binding can exist while the model request still fails.
- **Model output invalid:** NEXUS rejects malformed structured output; no task is executed.

## Not verified in this release

No Worker was deployed to the user's Cloudflare account, no real account credential was used, and no live inference/charge/quota was tested during QA. The test suite uses a mocked AI binding. Successful deployment and inference are user-account acceptance gates, not claims made by this source release.
