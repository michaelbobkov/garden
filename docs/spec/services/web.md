# Service: web

## 1. Purpose
A single-page application for viewing and operating a Garden project, built with Gravity UI. nginx serves the SPA and also reverse-proxies `/api/` to `api` (same origin).

It covers these scenarios:
- pick an environment;
- see the **action graph**, a canvas built with `@gravity-ui/graph`. Nodes are coloured by state, with edges running from dependency to dependent;
- see the **action table**: kind, name, type, state and dependencies;
- as an OPERATOR, select actions, start `build | deploy | test`, and follow the run (state and log);
- see recent runs (OPERATOR).

It does **not**:
- hold credentials or tokens, since auth is the IAP cookie at the edge;
- talk to any host except its own origin;
- edit Garden config.

## 2. Connections
| Direction | Service | Protocol | Purpose | Sync/async | AuthN |
|-----------|---------|----------|---------|------------|-------|
| incoming | GCLB + IAP | HTTP | SPA assets and proxy | sync | IAP (edge) |
| outgoing | api | HTTP `/api/` reverse proxy (nginx `proxy_pass`) | data, runs | sync | forwards the `x-goog-iap-jwt-assertion` header, plus CSRF header/cookie |

```mermaid
graph LR
  LB[GCLB+IAP] --> Web[web nginx + SPA]
  Web -->|/api/ proxy| API[api]
```

## 3. Technologies and libraries
| Name | Version (latest stable / pinned) | Why | Verified (2026-12-05, `pnpm view`) |
|------|-------------------------|-----|---------------------|
| TypeScript | 6.0.3 (ADR-0004) | types, strict | registry |
| React, React DOM | 18.3.1 (ADR-0004) | UI runtime required by Gravity | registry |
| @gravity-ui/uikit | 8.3.0 | components (SegmentedRadioGroup, RadioGroup, Checkbox, Button, Dialog, Label, Tabs, Alert, Loader, ThemeProvider). The legacy uikit `Table` is not used: it imports the optional peer `@hello-pangea/dnd` eagerly, so tables use the small semantic `components/DataTable.tsx` instead (no extra dependency, ADR-0004). | registry |
| @gravity-ui/graph | 1.13.1 | DAG visualisation (canvas + React blocks) | registry |
| @gravity-ui/icons | 2.24.1 | icons | registry |
| zod | 4.6.7 | runtime validation of API responses and build-time env | registry |
| Vite + @vitejs/plugin-react | 8.4.1 / 6.3.1 | dev server and bundling, code-splitting | registry |
| Vitest, @testing-library/react, user-event, jest-dom, jsdom | 5.1.2 / 16.3.3 / 14.6.14 / 8.0.0 / 31.0.1 | unit/component tests | registry |
| @playwright/test | 1.65.2 | e2e with a mocked API | registry |
| ESLint, @eslint/js, typescript-eslint, react-hooks, jsx-a11y, globals, Prettier | 9.39.5 / 9.39.5 / 8.74.0 / 7.1.1 / 6.10.2 / 17.15.0 / 3.10.2 | lint, a11y, format. ESLint stays on the 9.x line because jsx-a11y 6.10.2 does not declare ESLint 10 support (ADR-0004). | registry, 2026-12-06 |
| nginx-unprivileged | stable-alpine (digest pinned) | static serving and proxy, non-root | Docker Hub |

There is no router library: it is a single screen with tabs. There is no data-fetching library: a small typed `fetch` wrapper and a polling hook are enough. There is no state library: React state is enough.

## 4. Project structure
```text
apps/web/
  package.json, pnpm-lock.yaml, tsconfig*.json, eslint.config.js, .prettierrc, vite.config.ts, vitest.config.ts, playwright.config.ts
  Dockerfile, nginx/default.conf.template, nginx/security-headers.conf  # node:26-alpine build → nginx-unprivileged (Alpine packages upgraded, curl removed); template rendered into /tmp at start; CSP and security headers on every location; /api proxy
  garden.yml, manifests/                    # Garden actions + Kubernetes manifests
  .env.example
  scripts/check-bundle-size.ts              # bundle budget gate
  src/
    main.tsx                 # bootstrap (ThemeProvider, Gravity styles)
    config/env.ts            # the only place that reads import.meta.env (zod, fail-fast)
    api/schemas.ts           # zod schemas mirroring contracts/openapi.yaml
    api/client.ts            # typed fetch (same-origin, CSRF header, problem+json → ApiError)
    domain/graph-layout.ts   # pure layered DAG layout (no React)
    domain/action-state.ts   # state → label theme / colours
    hooks/usePolling.ts      # interval polling with abort
    features/graph/          # ActionGraph (lazy-loaded chunk, @gravity-ui/graph)
    features/actions/        # ActionsTable
    features/runs/           # RunDialog, RunLog
    components/DataTable.tsx # semantic <table> (row header per row, optional row button) used by the actions and runs tables
    app/App.tsx              # layout, env select, tabs (Graph / Actions / Runs), runs list, error handling
  tests/
    unit/ (vitest, *.test.ts[x]), e2e/ (Playwright, mocked API), security/ (XSS in run log)
```

## 5. API
web exposes no API of its own. It consumes `contracts/openapi.yaml` v1. The zod schemas in `src/api/schemas.ts` must match the contract; `tests/unit/schemas.test.ts` checks this against example payloads.

## 6. Data model
There is no persistent data. Only in-memory UI state: selected env, active tab, selected actions.

## 7. Configuration
| Variable | Type | Required | Example |
|----------|------|----------|---------|
| `VITE_API_BASE_PATH` | path that starts with `/` (same origin only) | no | `/api` |
| `VITE_STATUS_POLL_MS` | int 2000..60000 | no | `10000` |
| `VITE_RUN_POLL_MS` | int 500..10000 | no | `2000` |
| `API_UPSTREAM` (nginx runtime, envsubst) | host:port | yes (container) | `api:8080` |
| `DEV_API_PROXY_TARGET` (vite dev server only) | URL | no | `http://127.0.0.1:8080` |

## 8. Security
- **XSS.**
  - React escaping only, with `dangerouslySetInnerHTML` banned by an ESLint rule.
  - Log text is rendered as text.
  - CSP: `default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'; object-src 'none'`. Gravity UI and the graph set inline style attributes, so `'unsafe-inline'` is allowed for styles only.
- **CSRF.** The client sends `X-XSRF-TOKEN` from the `XSRF-TOKEN` cookie on POST and uses `credentials: 'same-origin'`.
- **Headers set by nginx.**
  - `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `X-Frame-Options: DENY`, `Permissions-Policy` (minimal), `Cross-Origin-Opener-Policy: same-origin`, `Cross-Origin-Resource-Policy: same-origin`, `Cross-Origin-Embedder-Policy: require-corp`.
  - The headers live in one snippet included in every `location`, because nginx drops inherited `add_header` lines in a location that sets its own.
  - HSTS on the edge.
- **Request limits.**
  - nginx `client_max_body_size 16k` for `/api/`.
  - Proxy timeouts.
- **Information leaks.**
  - `server_tokens off`.
  - No source maps in production builds.
- **Container.** Runs as non-root (uid 101), with a read-only root FS and all capabilities dropped. `/tmp` (emptyDir) holds the nginx caches and the config rendered from the template (`NGINX_ENVSUBST_OUTPUT_DIR=/tmp`, linked from `conf.d`). The build output's `.vite/manifest.json` is removed from the image, and `/.vite/` returns 404.

These measures cover OWASP A01 (UI only hides actions, and the server enforces them), A02, A03, A05 (XSS) and A08.

## 9. Performance
| Target | Value |
|--------|-------|
| LCP | ≤ 2.5 s |
| INP | ≤ 200 ms |
| CLS | ≤ 0.1 |
| Initial JS | ≤ 350 KB gzip |
| Graph chunk | ≤ 250 KB gzip |

The graph is code-split with `React.lazy`. Assets have hashed names and are served with `Cache-Control: public, max-age=31536000, immutable`. `index.html` is served with `no-cache`, and gzip is on. The UI pauses status polling when the tab is hidden. The Gravity fonts CSS is not imported; the UI uses system fonts, so there is no third-party font request and no CLS.

## 10. Tests
| ID | Level | What | Requirement | Status |
|----|-------|------|-------------|--------|
| W-U1 | unit | `graph-layout.test.ts`: layering by longest path, no overlapping blocks, deterministic, tolerates cycles and missing deps | graph view | green |
| W-U2 | unit | `action-state.test.ts`: every state maps to a theme, unknown → fallback | state view | green |
| W-U3 | unit | `env.test.ts`: rejects absolute/external API base, bad poll intervals | config | green |
| W-U4 | unit | `client.test.ts`: validates responses (zod), throws ApiError with problem title, POST sends CSRF header + same-origin credentials | E2, API10 | green |
| W-U5 | unit | `schemas.test.ts`: zod schemas accept contract examples, reject unknown enum values | contract | green |
| W-C1 | component | `ActionsTable.test.tsx`: renders actions with states | table view | green |
| W-C2 | component | `RunDialog.test.tsx`: lists only actions of the chosen command kind, submits, disabled for viewer | runs | green |
| W-C3 | component | `App.test.tsx`: env select, error alert on API failure, viewer does not see Run button | app | green |
| W-S1 | security | `RunLog.test.tsx`: `<script>`/HTML in log rendered as text | I4 | green |
| W-E1 | e2e | `app.spec.ts` (Playwright, mocked API): load → graph canvas + table → operator starts deploy → log shown, `<script>` in the log stays inert, POST carries the CSRF header | critical path, I4, E2 | green |
| W-P1 | perf | `scripts/check-bundle-size.ts`: gzip size of the initial JS closure and of the graph chunk, read from the Vite manifest (measured 121.0 KB / 61.9 KB) | NFR | green |

## 11. Workflows (CI/CD)
| Workflow | Jobs |
|----------|------|
| `ci.yml` | `web-lint` (eslint, prettier --check, tsc), `web-test` (vitest + coverage), `web-build` (vite build + bundle budget), `web-e2e` (Playwright), `web-image` (docker build + Trivy) |
| `security.yml` | CodeQL (javascript-typescript), OSV-Scanner (pnpm-lock), `pnpm audit --prod` |
| `release.yml` | Garden build/deploy |

## 12. Observability
nginx writes its access log as JSON to stdout, without query strings for `/api` (no PII). Health is checked with the `GET /healthz` nginx endpoint (static 200), which the k8s probes use. Front-end errors are not reported; Sentry or OTel web is a follow-up.

## 13. Changelog
- 2026-12-05: initial version (v0.1.0).
- 2026-12-06: tables moved to `DataTable` (legacy uikit Table needs an optional dnd peer); ESLint pinned to 9.39.5; COEP/CORP/X-Frame-Options headers added in a shared snippet; nginx renders its config into /tmp for the read-only root FS; Alpine packages upgraded in the image (Trivy gate). Commit: not yet committed.
