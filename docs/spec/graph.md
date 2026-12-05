# Service graph

Last updated: 2026-12-05. Any new edge needs a "why" entry in the specs of both services.

```mermaid
graph LR
  User((Operator / Viewer)) -->|HTTPS| LB[GCLB + Cloud Armor + IAP]
  LB -->|HTTP + x-goog-iap-jwt-assertion| Web[web · nginx + SPA]
  Web -->|HTTP /api/ reverse proxy, same origin| API[api · Spring Boot]
  API -->|JWKS fetch HTTPS| JWKS[(gstatic IAP JWKS)]
  API -->|exec, argv, no shell| CLI[Garden CLI 0.14 in api container]
  CLI -->|HTTPS, in-cluster SA token| K8s[(Kubernetes API · GKE)]
  CLI -->|HTTPS| AR[(Artifact Registry)]
  CI[GitHub Actions] -->|OIDC → WIF| GCP[(GCP APIs)]
  CI -->|garden deploy --env gcp| K8s
  CI -->|docker push| AR
```

| Edge | Why | Sync | AuthN |
|------|-----|------|-------|
| User → LB | single public entry point, with TLS, WAF and rate limiting | sync | IAP (Google identity) |
| LB → web | serves the SPA and the proxy | sync | the IAP JWT header is forwarded |
| web → api | data API. Same origin, so there is no CORS. | sync | the IAP JWT is verified by api |
| api → JWKS | verifies IAP JWT signatures. Cached by the Nimbus decoder. | sync | public |
| api → Garden CLI | the only supported, documented Garden interface (ADR-0002) | sync (query) / async (runs) | process boundary |
| CLI → K8s API / AR | Garden reads statuses and deploys | sync | KSA token + RBAC / Workload Identity |
| CI → GCP | builds, pushes and deploys | — | GitHub OIDC → Workload Identity Federation (no keys) |

Checks: no cycles. The longest synchronous chain in the system is web → api (then an external process), which is within the limit of 2 hops.
