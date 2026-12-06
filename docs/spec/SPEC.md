# Garden UI — Global Specification

Status: v0.1.0 · Last updated: 2026-12-06

## 1. Goal and boundaries

**Goal.** A self-hosted web UI for a [Garden](https://docs.garden.io/) project:

- show the project, its environments and the action graph (Build / Deploy / Run / Test with their dependencies);
- show the live state of every action in an environment (`ready`, `not-ready`, `processing`, `failed`, `unknown`);
- let an authorised operator trigger `garden build | deploy | test` for selected actions and follow the run log.

The repository also has the **Garden configuration that deploys the UI to Google Cloud** (GKE Autopilot + Artifact Registry). The Terraform for that infrastructure and the GitHub Actions CI/CD are here too.

**Out of scope (v0.1).**

- Editing Garden configuration from the UI.
- Arbitrary Garden commands or flags. Only `build`, `deploy` and `test`, with action names, are allowed.
- Persistent run history. History is in memory and bounded, so a restart loses it.
- Multi-project support. One api instance serves exactly one Garden project.
- Our own user management. Identity comes from Google IAP.
- Garden Cloud / `garden login` features.

## 2. Services

| Name | Purpose | Language / framework | Type | Owner |
|------|---------|----------------------|------|-------|
| `web` | SPA (Gravity UI). nginx serves the static bundle and reverse-proxies `/api/` to `api` (same origin) | TypeScript 6.0, React 18, Gravity UI; nginx-unprivileged | frontend | platform team |
| `api` | REST API (`/api/v1`). Wraps the Garden CLI (`--output json`), applies authZ, caches queries and runs commands | Java 25, Spring Boot 4.2 | API | platform team |

There is no database (ADR-0001). Specs per service: [services/web.md](services/web.md) and [services/api.md](services/api.md). For deployment, see [deployment-gcp.md](deployment-gcp.md).

## 3. Technology stack (versions verified 2026-12-05)

The method is in the third column. "registry" means `pnpm view <pkg> version`, the Maven Central `maven-metadata.xml`, the Gradle Plugin Portal, the Docker Hub tags API or the GitHub releases API.

| Area | Choice | Version | Verified by |
|------|--------|---------|-------------|
| JDK (LTS) | Eclipse Temurin | 25 (`25.0.5.1_2`) | Docker Hub tags |
| Backend framework | Spring Boot | 4.2.0 | Maven Central `spring-boot` metadata |
| Build (JVM) | Gradle (Kotlin DSL, wrapper, version catalog) | 9.9.3 | services.gradle.org/versions/current |
| Cache (in-process) | Caffeine | 3.3.1 | Maven Central |
| Node (LTS) | Node.js "Lithium" | 26.14.0 | nodejs.org/dist/index.json |
| JS package manager | pnpm | 12.26.0 | registry |
| UI kit | @gravity-ui/uikit | 8.3.0 | registry |
| Graph visualisation | @gravity-ui/graph | 1.13.1 | registry |
| Icons | @gravity-ui/icons | 2.24.1 | registry |
| UI runtime | React / React DOM | 18.3.1 (ADR-0004: `@gravity-ui/graph` peer is `^17 \|\| ^18`) | registry |
| Language | TypeScript | 6.0.3 (ADR-0004: `typescript-eslint` peer is `<6.1`) | registry |
| Bundler | Vite | 8.4.1 | registry |
| Validation (web) | zod | 4.6.7 | registry |
| Unit tests (web) | Vitest + Testing Library | 5.1.2 / 16.3.3 | registry |
| E2E | Playwright | 1.65.2 | registry |
| Lint (web) | ESLint + typescript-eslint, Prettier | 9.39.5 / 8.74.0 / 3.10.2 (ADR-0004: `jsx-a11y` peer is `<=9`) | registry, 2026-12-06 |
| Lint (JVM) | Spotless (google-java-format), SpotBugs + FindSecBugs, javac `-Werror` | 8.12.0 / 6.5.15 / 1.14.0 | Gradle Plugin Portal, Maven Central |
| Arch tests | ArchUnit | 1.5.1 | Maven Central |
| Contract tests | swagger-request-validator-mockmvc | 3.0.0 | Maven Central |
| Dev orchestration / deploy | Garden CLI | 0.14.20 | GitHub releases API |
| Web server | nginxinc/nginx-unprivileged | `stable-alpine` (pinned by digest in the Dockerfile) | Docker Hub |
| IaC | Terraform / hashicorp/google provider | 1.17.3 / 8.12.0 | checkpoint-api.hashicorp.com, registry.terraform.io |
| Cloud | GCP: GKE Autopilot, Artifact Registry, IAP, Cloud Armor, Workload Identity Federation | — | — |
| CI | GitHub Actions (actions pinned by commit SHA) | — | — |
| Security tooling | gitleaks, CodeQL, Semgrep, OSV-Scanner, Trivy, Syft, cosign, OWASP ZAP | see workflows | — |

## 4. Service graph

See [graph.md](graph.md). Summary:
`Browser → (HTTPS) GCLB + Cloud Armor + IAP → web(nginx) → api → Garden CLI → Kubernetes API / registry`.
The graph has no cycles, and the longest synchronous chain inside the system is 2 hops (web → api).

## 5. Cross-cutting requirements

| Concern | Requirement |
|---------|-------------|
| Authentication | Google **Identity-Aware Proxy** in front of the load balancer. `api` re-verifies the IAP JWT (`x-goog-iap-jwt-assertion`: ES256, issuer `https://cloud.google.com/iap`, audience, exp) using Spring Security's OAuth2 Resource Server (ADR-0003). Local dev uses `APP_AUTH_MODE=none`, which the app refuses unless `APP_ENVIRONMENT=local`. |
| Authorization | RBAC with 2 roles. `VIEWER`: any authenticated principal (IAP IAM already restricts who gets in). `OPERATOR`: email is in `APP_OPERATOR_EMAILS`. Deny by default. Every endpoint has an explicit rule. |
| CSRF | Spring Security SPA CSRF (cookie `XSRF-TOKEN` → header `X-XSRF-TOKEN`) on state-changing requests (ADR-0006) |
| Input validation | Bean Validation on DTOs, unknown JSON fields rejected, path params checked against allowlists/regex, action names cross-checked against the live action list |
| Command execution | `ProcessBuilder` with an argument vector (no shell), a fixed allowlisted sub-command, a sanitised environment, timeouts, an output byte cap and bounded concurrency |
| Errors | RFC 9457 `application/problem+json` with `traceId`. No stack traces, paths or Garden internals. |
| Logging | Structured JSON (ECS) to stdout, with no secrets or tokens. An audit event for every run request (who, env, command, actions, result). |
| Observability | Spring Boot Actuator `health` (liveness/readiness) on a separate management port. GKE / Cloud Logging collects stdout. |
| API versioning | URI prefix `/api/v1`. Breaking changes → `/api/v2`. Deprecation is signalled with `Deprecation` / `Sunset` headers. |
| Rate limiting | Cloud Armor throttle (per IP) at the edge, plus app-level limits: a query concurrency semaphore, at most one active run per environment and a global run cap |
| Transport | TLS terminates at GCLB (Google-managed certificate, TLS ≥ 1.2 via SSL policy). HSTS. In-cluster traffic is HTTP inside a default-deny NetworkPolicy namespace. |

## 6. Threat model

The detailed model is in [threat-model.md](threat-model.md). The main risks are:

- command injection through the action names → Garden CLI;
- unauthorised deploys (BFLA);
- CSRF on run creation;
- DoS by fanning out expensive Garden calls;
- leaks through errors or logs;
- supply chain of the Garden binary and the images.

## 7. Environments

| Env | Where | Config |
|-----|-------|--------|
| `local` | Developer machine. `garden deploy --env local` against local Kubernetes, or `pnpm dev` plus `./gradlew bootRun` | `apps/api/.env.example` and `apps/web/.env.example` → `.env` (git-ignored) |
| `test` | CI / unit and integration tests | `apps/api/src/test/resources/application-test.properties` (no secrets), Playwright with mocked API |
| `gcp` (staging/prod) | GKE Autopilot via `garden deploy --env gcp` from GitHub Actions | ConfigMap rendered by Garden from project variables. No secrets are needed (IAP handles auth, Workload Identity handles cloud credentials). |

## 8. Non-functional requirements

| Metric | Target |
|--------|--------|
| `GET /api/v1/environments/{env}/actions`, cache hit | p95 ≤ 50 ms |
| `GET /api/v1/environments/{env}/status`, cache hit | p95 ≤ 50 ms. A cache miss is bounded by the Garden CLI (≤ `APP_GARDEN_QUERY_TIMEOUT`). |
| Throughput | ≥ 50 RPS on cached reads per api replica (k6 smoke in CI) |
| Availability (gcp) | 99.5 % monthly. This is an internal tool. |
| Web Core Web Vitals | LCP ≤ 2.5 s, INP ≤ 200 ms, CLS ≤ 0.1 |
| Bundle budget | initial JS ≤ 350 KB gzip. The graph chunk is lazy and ≤ 250 KB gzip. Checked in CI. |

## 9. Decisions

See [decisions/](decisions/):

- 0001 two deployables, no database;
- 0002 Garden via CLI JSON;
- 0003 IAP authN + roles;
- 0004 version pins (React 18, TS 6.0);
- 0005 GCP platform;
- 0006 CSRF.

## 10. Assumptions

1. "UI for Garden" means an operational dashboard for one Garden project. Garden's own dashboard moved to Garden Cloud, which this UI does not depend on.
2. Users are staff with Google identities (Workspace/Cloud Identity). IAP is acceptable as the IdP.
3. Run history is not business-critical (in memory, last `APP_RUNS_HISTORY_SIZE`).
4. The repository is hosted on GitHub. Deployment target: one GCP project, one region.
