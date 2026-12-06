# Garden UI

A self-hosted dashboard for a [Garden](https://docs.garden.io/) project:
- shows the **action graph** (Build / Deploy / Run / Test) with live states, drawn with Gravity UI;
- lets **operators** start `garden build | deploy | test` and follow the log.

It runs on **GKE behind IAP** and is itself deployed with Garden.

```
browser ──HTTPS──▶ GCLB (managed cert, SSL policy) ─▶ Cloud Armor ─▶ IAP ─▶ web (nginx + SPA)
                                                                           │ /api/ (same origin)
                                                                           ▼
                                                                  api (Spring Boot) ──▶ garden CLI ──▶ cluster
```

| Part | Stack | Where |
|------|-------|-------|
| `apps/web` | TypeScript 6, React 18, Gravity UI (`@gravity-ui/uikit`, `@gravity-ui/graph`), Vite, Vitest, Playwright | SPA + nginx-unprivileged |
| `apps/api` | Java 25, Spring Boot 4.2, Spring Security 7 (IAP JWT), Gradle 9.9 | REST API wrapping the Garden CLI 0.14.20 |
| `contracts/openapi.yaml` | OpenAPI 3.1 | API contract (source of truth) |
| `garden.yml`, `*/garden.yml`, `*/manifests` | Garden 0.14 | Builds and deploys to `local` (local Kubernetes) or `gcp` (GKE) |
| `infra/gcp` | Terraform 1.17, google provider 8.12 | GKE Autopilot, Artifact Registry, WIF, Cloud Armor, SSL policy, IAP access |
| `.github/workflows` | GitHub Actions (SHA-pinned) | `ci.yml`, `security.yml`, `release.yml` |

The specifications live in [`docs/spec`](docs/spec/SPEC.md): global spec, service specs, threat model, ADRs and GCP deployment.

## Local development

You need Java 25, Node 26 with pnpm 12, Docker, and the Garden CLI 0.14.20.

```bash
# api against any Garden project on your machine (auth disabled: local only)
cd apps/api
APP_ENVIRONMENT=local APP_AUTH_MODE=none \
APP_GARDEN_PROJECT_ROOT=/path/to/garden/project APP_GARDEN_ENVIRONMENTS=local \
./gradlew bootRun

# web dev server (proxies /api to 127.0.0.1:8080)
cd apps/web
pnpm install
pnpm dev
```

To try everything in containers against a bundled exec-only Garden project, with no cluster needed:

```bash
docker build -t garden-ui-api:dev apps/api
docker build -t garden-ui-web:dev apps/web
docker network create gui
NETWORK=gui sh tests/smoke-project/run-api.sh garden-ui-api:dev 18081
docker run -d --name web --network gui --read-only --tmpfs /tmp -e API_UPSTREAM=api:8080 -p 127.0.0.1:18080:8080 garden-ui-web:dev
# open http://127.0.0.1:18080
```

## Checks

| Part | Commands |
|------|----------|
| api | `./gradlew spotlessCheck test spotbugsMain` |
| web | `pnpm lint && pnpm format:check && pnpm typecheck && pnpm test && pnpm build && pnpm bundle:check && pnpm test:e2e` |
| infra | `terraform -chdir=infra/gcp fmt -check && terraform -chdir=infra/gcp validate` |

## Deploying to Google Cloud

Follow [docs/spec/deployment-gcp.md](docs/spec/deployment-gcp.md):
1. Run Terraform.
2. Set the repository variables.
3. Protect the `production` environment.
4. Push a `v*` tag.

The release workflow authenticates through Workload Identity Federation, so no keys are involved. It then:
- builds and pushes the images with Garden;
- signs them with cosign, keyless, and attaches SBOM attestations;
- runs `garden deploy --env gcp`;
- verifies that every Deploy action is ready.
