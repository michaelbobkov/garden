# Service: api

## 1. Purpose
REST API (`/api/v1`) over the Garden CLI for **one** Garden project (`APP_GARDEN_PROJECT_ROOT`). It does the following:

- returns the project name and the allowed environments (the intersection of the Garden env list and `APP_GARDEN_ENVIRONMENTS`);
- returns the action graph per env (`garden get actions --detail`) and action states (`garden get status --skip-detail`), cached;
- starts `garden build|deploy|test <names>` runs asynchronously for OPERATORs, enforcing the limits, and exposes the run state and log tail;
- verifies identity (IAP JWT), enforces roles and CSRF, and writes audit events.

It does **not**:

- run arbitrary commands or flags;
- edit Garden config;
- persist data;
- serve the SPA;
- talk to Garden Cloud.

## 2. Connections
| Direction | Service | Protocol | Purpose | Sync/async | AuthN |
|-----------|---------|----------|---------|------------|-------|
| incoming | web (nginx proxy) | HTTP REST JSON | all API calls | sync | IAP JWT (`x-goog-iap-jwt-assertion`) verified here + CSRF on POST |
| outgoing | Google IAP JWKS (`www.gstatic.com`) | HTTPS | JWT signature keys (cached by Nimbus) | sync | — |
| outgoing | Garden CLI (child process) | argv / stdout JSON | queries and runs | sync (queries), async (runs) | process boundary, sanitised env |
| indirect (via CLI) | Kubernetes API, Artifact Registry | HTTPS | statuses, deploys | sync | KSA token (RBAC), Workload Identity |

```mermaid
graph LR
  Web[web] -->|REST /api/v1| API[api]
  API -->|HTTPS JWKS| JWKS[(IAP JWKS)]
  API -->|exec argv| CLI[garden CLI]
  CLI --> K8s[(K8s API)]
```

## 3. Technologies and libraries
| Name | Version | Why | Verified |
|------|---------|-----|----------|
| Java (Temurin) | 25 | current LTS | Docker Hub tags, 2026-12-05 |
| Spring Boot (webmvc, security, oauth2-resource-server, validation, actuator) | 4.2.0 | HTTP, ready-made security/JWT, validation, health | Maven Central metadata, 2026-12-05 |
| Caffeine | 3.3.1 | TTL cache for expensive CLI queries. Spring's simple cache has no TTL. | Maven Central, 2026-12-05 |
| Garden CLI (runtime, in image) | 0.14.20 (sha256 pinned) | the integration target | GitHub releases API, 2026-12-05 |
| JUnit 5, AssertJ, Mockito (via `spring-boot-starter-*-test`) | managed by Boot 4.2.0 BOM | tests | BOM |
| ArchUnit | 1.5.1 | architecture rules | Maven Central |
| swagger-request-validator-mockmvc | 3.0.0 | contract tests against `contracts/openapi.yaml` | Maven Central |
| guava (test-only constraint) | 33.7.2-jre | forces the fixed version over 32.1.3 pulled by swagger-core 1.6 (GHSA-xxph-c9ww-hj94, High) | OSV-Scanner, 2026-12-06 |
| Spotless + google-java-format | 8.12.0 / default of the plugin | formatting | Plugin Portal |
| SpotBugs Gradle plugin + FindSecBugs | 6.5.15 / 1.14.0 | static analysis / security bugs | Plugin Portal / Maven Central |

Why these are needed:

- **JSON**: Jackson comes with Boot.
- **HTTP**: no HTTP client library is needed, because Nimbus is bundled with the resource server.
- **Process execution**: plain JDK `ProcessBuilder`.
- **Cache**: Caffeine is the only extra runtime library.

## 4. Project structure
```text
apps/api/
  build.gradle.kts, settings.gradle.kts, gradle/libs.versions.toml, gradlew*  # build (Gradle wrapper, version catalog, dependency locking)
  Dockerfile                    # multi-stage: Gradle build → Temurin JRE + git + Garden CLI (checksum-verified), non-root
  garden.yml                    # Garden Build/Deploy actions for this service
  manifests/                    # Kubernetes manifests (templated by Garden)
  .env.example                  # names of every env var, no secrets
  src/main/java/dev/gardenui/api/
    GardenUiApplication.java    # entry point
    config/   # AppProperties (the only place that reads env, validated, fail-fast), SecurityConfig, LocalDeveloperFilter (auth mode `none`, local only), wiring of domain beans
    api/      # REST controllers + request/response DTO records + RFC 9457 handler + request-id filter. Validation and mapping only.
    domain/   # framework-free: model (GardenAction, ActionState, Run…), ports (GardenGateway, AuditLog), services (ProjectService, RunService), validation (ActionNames)
    infra/    # Garden CLI adapter (ProcessRunner, GardenCliGateway, GardenJsonParser, GardenHomes = one temporary HOME per CLI invocation), Caffeine caching decorator, SLF4J audit log
  src/main/resources/application.properties   # maps env → properties, defaults with no secrets
  src/test/java/dev/gardenui/api/
    unit/ integration/ contract/ security/ architecture/
  src/test/resources/garden/    # real Garden 0.14.20 JSON fixtures + fake garden script
```

## 5. API
The contract is [`contracts/openapi.yaml`](../../../contracts/openapi.yaml) (source of truth, schema-first). It is at version v1. Deprecation policy: `Deprecation`/`Sunset` headers, at least 90 days before removal.

| Type | Method and path | Auth | Input | Output | Errors | Idempotent | Rate limit |
|------|-----------------|------|-------|--------|--------|------------|------------|
| REST | GET `/api/v1/me` | VIEWER | — | `Me` | 401 | yes | edge throttle |
| REST | GET `/api/v1/project` | VIEWER | — | `Project` | 401, 502, 503, 504 | yes | edge + query semaphore, cache TTL `APP_CACHE_PROJECT_TTL` |
| REST | GET `/api/v1/environments/{env}/actions` | VIEWER | env | `ActionList` | 401, 404, 502, 503, 504 | yes | cache `APP_CACHE_ACTIONS_TTL` |
| REST | GET `/api/v1/environments/{env}/status` | VIEWER | env | `StatusList` | 401, 404, 502, 503, 504 | yes | cache `APP_CACHE_STATUS_TTL` |
| REST | POST `/api/v1/environments/{env}/runs` | OPERATOR + CSRF | `RunRequest` | 202 `Run` + `Location` | 400, 401, 403, 404, 409, 422, 429 | no; one active run per env stops accidental duplicates | 1/env, `APP_RUNS_MAX_CONCURRENT` global |
| REST | GET `/api/v1/runs?limit` | OPERATOR | limit 1..50 | `RunList` | 400, 401, 403 | yes | edge |
| REST | GET `/api/v1/runs/{id}` | OPERATOR | uuid | `Run` | 400, 401, 403, 404 | yes | edge |

Error mapping:

- `UnknownEnvironment` → 404
- a Garden failure (`success:false` / non-zero exit on a query) → 502
- query limiter saturated → 503
- CLI timeout → 504
- an action name that is invalid or not of the right kind → 422
- body or field validation → 400
- a run already active in the env → 409
- global run cap → 429

Pagination: none. The collection is bounded by `APP_RUNS_HISTORY_SIZE` and `limit`, which has a maximum of 50.

## 6. Data model
There is no database. In-memory state:

- Caffeine caches: project (1 key), actions per env, status per env.
- Run registry: a `ConcurrentHashMap<UUID, RunRecord>` bounded to `APP_RUNS_HISTORY_SIZE` (oldest finished runs are evicted first).
- Log tail per run, capped at `APP_RUNS_MAX_LOG_CHARS` characters.

Data classification:

- the operator email (`requestedBy`) is PII (low), and is kept in memory and in audit logs;
- run logs are internal and may be sensitive (R-1).

Retention lasts until the process restarts.

## 7. Configuration
The only place env is read is `config/AppProperties` (`@ConfigurationProperties("app")`, `@Validated`, fail-fast).

| Variable | Type | Required | Example / default |
|----------|------|----------|-------------------|
| `APP_ENVIRONMENT` | enum local/test/staging/prod | yes | `local` |
| `APP_AUTH_MODE` | enum iap/none | yes | `iap`. `none` only allowed when `APP_ENVIRONMENT=local`. |
| `APP_IAP_PROJECT_NUMBER` | digits | when iap | `123456789012` |
| `APP_IAP_AUDIENCE` | string | no (recommended) | `/projects/123/global/backendServices/456` |
| `APP_IAP_ISSUER` | URL | no | `https://cloud.google.com/iap` |
| `APP_IAP_JWKS_URI` | URL | no | `https://www.gstatic.com/iap/verify/public_key-jwk` |
| `APP_OPERATOR_EMAILS` | comma list of emails | no (empty = nobody is OPERATOR) | `alice@example.com` |
| `APP_GARDEN_BINARY` | path | no | `garden` |
| `APP_GARDEN_PROJECT_ROOT` | path (must exist) | yes | `/workspace/project` |
| `APP_GARDEN_ENVIRONMENTS` | comma list | yes | `local` |
| `APP_GARDEN_PASSTHROUGH_ENV` | comma list of env names | no | `GARDEN_BUILD_MODE,GCP_PROJECT_ID` |
| `APP_GARDEN_QUERY_TIMEOUT` | duration | no | `120s` |
| `APP_GARDEN_RUN_TIMEOUT` | duration | no | `30m` |
| `APP_GARDEN_MAX_OUTPUT_BYTES` | bytes | no | `8388608` |
| `APP_GARDEN_MAX_CONCURRENT_QUERIES` | int 1..32 | no | `4` |
| `APP_GARDEN_QUERY_QUEUE_TIMEOUT` | duration | no | `10s` |
| `APP_RUNS_MAX_CONCURRENT` | int 1..16 | no | `2` |
| `APP_RUNS_HISTORY_SIZE` | int 1..1000 | no | `100` |
| `APP_RUNS_MAX_LOG_CHARS` | int (1024–4194304) | no | `262144` |
| `APP_CACHE_PROJECT_TTL` / `APP_CACHE_ACTIONS_TTL` / `APP_CACHE_STATUS_TTL` | duration | no | `300s` / `60s` / `15s` |
| `SERVER_PORT` / `MANAGEMENT_SERVER_PORT` | int | no | `8080` / `8081` |

## 8. Security
Threats and tests are in [threat-model.md](../threat-model.md) (S1, S2, T1–T2, R1, I1–I3, D1–D2, E1–E3).

Specific measures:

- **Authentication.** The IAP JWT is checked with ES256 only, plus the issuer, audience and timestamp. The token header is a custom `BearerTokenResolver`.
- **Authorisation.** Rules per route, and `denyAll` for anything else.
- **Requests.**
  - CSRF uses SPA mode.
  - Sessions are stateless.
  - DTOs are explicit and unknown properties are rejected.
- **Garden subprocess.**
  - Names are checked by regex and against the live list.
  - Commands are built as an argv vector with no shell.
  - The environment is sanitised.
  - There are timeouts and a byte cap.
- **Errors.** RFC 9457 with no internals.
- **Response headers.**
  - CSP `default-src 'none'; frame-ancestors 'none'`.
  - `Referrer-Policy: no-referrer`.
  - `nosniff`, plus HSTS on HTTPS.
  - `Cache-Control: no-store`.
- **Actuator.** Separate port, `health` only.

| Standard | Covers |
|----------|--------|
| OWASP Top 10:2025 | A01, A02, A05, A06, A07, A09, A10 |
| OWASP API Top 10:2023 | API1–API5, API8, API9 |

## 9. Performance
- **Hot paths.** GET actions and status. They are served from the Caffeine cache, with a target p95 ≤ 50 ms on a hit.
- **Cache misses.**
  - At most `APP_GARDEN_MAX_CONCURRENT_QUERIES` Garden processes run at once.
  - The wait for a slot is bounded; when it runs out the API returns 503.
  - Concurrent callers for the same key share one in-flight load (Caffeine `get(key, loader)`), which prevents a cache stampede.
- **Runs.** They execute on virtual threads (`spring.threads.virtual.enabled=true`).
- **Output.** Streamed line by line into the tail buffer.
- **Load test.** The k6 smoke test is `tests/perf/api-smoke.js` (CI `perf-smoke` job: the real api image running the real Garden CLI against the exec-only project in `tests/smoke-project`).

## 10. Tests
Test DB: not applicable (no database).

Fake Garden: integration tests run a POSIX shell script (`src/test/resources/garden/fake-garden.sh`) that returns the recorded JSON fixtures from Garden 0.14.20. Unit tests use an in-memory `GardenGateway` stub.

| ID | Level | What | Requirement / threat | Status |
|----|-------|------|----------------------|--------|
| A-U1 | unit | `GardenJsonParserTest`: parses actions, status, config fixtures, maps unknown state → unknown, rejects `success:false` with sanitised error | ADR-0002, I1 | green |
| A-U2 | unit | `ActionNamesTest`: accepts valid names, rejects injection strings / leading dash / too long | T1 | green |
| A-U3 | unit | `RunServiceTest`: start → running → succeeded/failed/timed_out; one run per env (409); global cap (429); unknown action / wrong kind (422); log tail truncation and ANSI stripping; audit events; history bound | D2, T1, R1 | green |
| A-U4 | unit | `ProjectServiceTest`: env allowlist ∩ Garden envs, unknown env → exception | A01 | green |
| A-U5 | unit | `CachingGardenGatewayTest`: TTL hit/miss, single-flight, query limiter saturation → busy (also exercised in `GardenCliGatewayIT`) | D1 | green |
| A-U6 | unit | `IapJwtValidationTest`: issuer / audience (exact + prefix) / expiry validators | S1 | green |
| A-U7 | unit | `AuthModeGuardTest`: `none` outside local fails startup; missing project number in iap fails; blank optional IAP settings are treated as unset | S2, A02 | green |
| A-I1 | integration | `ProcessRunnerIT`: argv not shell-interpreted, env sanitised, timeout kills process, output cap | T1, I3, D2 | green |
| A-I2 | integration | `GardenCliGatewayIT`: end-to-end parse via fake garden script, correct argv (`--root`, `--env`, `-o json`) | ADR-0002 | green |
| A-C1 | contract | `OpenApiContractTest`: every endpoint's responses (200/202/4xx) validate against `contracts/openapi.yaml` | schema-first | green |
| A-S1 | security | `SecurityIapTest`: no/invalid token → 401; viewer/operator role mapping | S1, E1 | green |
| A-S2 | security | `RunApiSecurityTest`: viewer → 403 on runs, CSRF missing → 403, injection names → 400, unknown fields → 400, unknown env → 404 | E1, E2, T1, T2 | green |
| A-S3 | security | `ProblemHandlingTest`: Garden failure → 502 without stack/paths, has traceId; security headers present | I1, A02 | green |
| A-A1 | architecture | `ArchitectureTest`: domain is framework-free; api ↛ infra; env read only in config | layering | green |
| A-I3 | integration | `GardenHomesIT`: each lease gets its own HOME with the shared tool cache linked, `close()` deletes it without following symlinks; `GardenCliGatewayIT.everyInvocationRunsWithItsOwnTemporaryHome` | D3 | green |
| A-S4 | security | `LocalAuthModeTest`: in `none` mode `/me` returns `local-developer` with VIEWER+OPERATOR and runs are allowed (no anonymous principal) | S3 | green |
| A-P1 | performance | k6 `tests/perf/api-smoke.js` against the real api image + real Garden CLI on the exec-only smoke project: cached reads p95 < 50 ms, 0 errors (measured 17.8 ms) | NFR | green |

## 11. Workflows (CI/CD)
- `ci.yml` jobs:
  - `api-lint` (spotlessCheck, `-Werror` compile, SpotBugs);
  - `api-test` (unit + integration + contract + security + architecture);
  - `api-image` (build, Trivy, SBOM);
  - `perf-smoke` (k6);
  - `dast` (ZAP baseline against api).
- `security.yml`: CodeQL (java), OSV-Scanner (Gradle lockfile), gitleaks, Trivy config.
- `release.yml`: Garden build+push (`--env gcp`), cosign sign, `garden deploy --env gcp`.

All of them are required gates on `main`.

## 12. Observability
- Logs: Spring Boot structured logging (`logging.structured.format.console=ecs`). They carry no tokens, and the request id goes in MDC (`traceId`, taken from `X-Cloud-Trace-Context` or generated).
- Audit events: logger `audit`, with fields `event, principal, environment, command, actions, runId, outcome`.
- Health: `/actuator/health/liveness` and `/actuator/health/readiness` on port 8081.
- Metrics: not exported in v0.1. Prometheus/OTel is a follow-up.
- Alerts: a Cloud Logging log-based alert on `audit outcome=failed` and on 5xx bursts (see deployment-gcp.md).

## 13. Changelog
- 2026-12-05: initial version (v0.1.0). The service was created with the endpoints above. Commit: initial.
- 2026-12-06: fixes found by running the real Garden CLI in the api image (each test-first):
  - `GardenHomes`: every Garden invocation gets its own temporary `HOME` (shared tool cache linked, `XDG_DATA_HOME` shared). Concurrent Garden processes otherwise crash on the global config store (threat D3).
  - `LocalDeveloperFilter`: in auth mode `none`, `/me` returned 500 (no principal). It now authenticates a fixed `local-developer` with both roles (threat S3).
  - Blank optional IAP settings (`APP_AUTH_IAP_*` set to "") are treated as unset instead of failing validation.
  - `APP_RUNS_MAX_LOG_BYTES` renamed in the spec to the implemented `APP_RUNS_MAX_LOG_CHARS`.
  - guava pinned to 33.7.2 on the test classpath (OSV finding).
  Commit: not yet committed.
