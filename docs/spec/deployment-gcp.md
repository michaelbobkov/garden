# Deployment: Google Cloud (standard target)

Last updated: 2026-12-05 · Decisions: ADR-0005, ADR-0003

## Topology
```mermaid
graph TB
  subgraph GCP project
    IP[Global static IP] --> LB[GCLB HTTPS · managed cert · SSL policy MODERN]
    LB --> CA[Cloud Armor policy]
    CA --> IAP[IAP]
    subgraph GKE Autopilot · private nodes · DNS endpoint
      subgraph ns garden-ui
        WEB[Deployment web x2] --> API[Deployment api x1]
      end
      TGT[target namespaces of the visualised Garden project]
    end
    IAP --> WEB
    API -. garden CLI · RBAC edit .-> TGT
    AR[(Artifact Registry docker repo)]
  end
  GH[GitHub Actions] -- OIDC/WIF --> GCP
  GH -- push --> AR
  GH -- garden deploy --env gcp --> WEB
```

## Pieces and where they live
| Piece | File |
|-------|------|
| APIs, Artifact Registry, GKE Autopilot, node SA, WIF pool and provider, CI deployer SA, static IP, SSL policy, Cloud Armor, IAP access binding | `infra/gcp/*.tf` (Terraform 1.17, google 8.12) |
| Garden project + environments `local`, `gcp` | `garden.yml` |
| Build/Deploy actions | `apps/api/garden.yml`, `apps/web/garden.yml`, `deploy/gcp/garden.yml` (edge resources, gcp only) |
| k8s manifests | `apps/*/manifests/*.yaml` and `deploy/gcp/manifests/*.yaml` (Ingress, ManagedCertificate, BackendConfig, FrontendConfig) |
| CI/CD | `.github/workflows/{ci,security,release}.yml` |

## One-time bootstrap (manual, needs an org admin)
1. Create a GCS bucket for Terraform state. Then run `terraform -chdir=infra/gcp init -backend-config="bucket=<state-bucket>"` and `terraform -chdir=infra/gcp apply -var-file=env/prod.tfvars`.
2. Create the IAP OAuth client in the Console (APIs & Services → Credentials). Alternatively, use the Google-managed client for internal apps. If you created a custom client, store it as the k8s secret `iap-oauth` (`client_id`, `client_secret`) in namespace `garden-ui` and set Garden var `iapOauthSecret=iap-oauth`.
3. In the GitHub repo, set the **variables** (not secrets) shown in the Terraform outputs: `GCP_PROJECT_ID`, `GCP_PROJECT_NUMBER`, `GCP_REGION`, `GKE_CLUSTER`, `AR_REPOSITORY`, `WIF_PROVIDER`, `DEPLOYER_SA`, `UI_DOMAIN`, `UI_STATIC_IP_NAME`, `ARMOR_POLICY`, `SSL_POLICY`, `OPERATOR_EMAILS`. Protect the `production` environment with required reviewers.
4. Point DNS `UI_DOMAIN` at the static IP output. The managed certificate becomes Active after DNS propagates.
5. After the first deploy, read the backend service id (`gcloud compute backend-services list`). Set `IAP_AUDIENCE=/projects/<num>/global/backendServices/<id>` as a repo variable and redeploy. This closes residual risk R-2.

## Deploy flow (release.yml, on tag `v*`)
1. Authenticate with `google-github-actions/auth` (WIF) and install `gcloud` with `gke-gcloud-auth-plugin`. Then run `gcloud container clusters get-credentials $GKE_CLUSTER --region $GCP_REGION --dns-endpoint`.
2. Run `gcloud auth configure-docker $GCP_REGION-docker.pkg.dev`.
3. Run `garden build --env gcp --yes` with `GARDEN_BUILD_MODE=local-docker`. Builds run on the runner, and Garden pushes them to `deploymentRegistry`.
4. Sign the images with keyless cosign (OIDC), using the digest Garden reports.
5. Run `garden deploy --env gcp --yes`.
6. Smoke check: `garden get status --env gcp -o json`, and verify that every Deploy is `ready`.

## Runtime hardening (manifests)
- **Pod security.**
  - `runAsNonRoot`, explicit UID, `allowPrivilegeEscalation: false`, all capabilities dropped, `seccompProfile: RuntimeDefault`.
  - Read-only root FS (web), with emptyDir for writable paths.
  - `automountServiceAccountToken: false` everywhere except api.
- **Resources.** Explicit requests/limits, which Autopilot requires.
- **Network.**
  - Default-deny ingress NetworkPolicy in the namespace. web accepts traffic from anywhere, because the LB health checks and NEG traffic come from Google ranges. api accepts only from `app=garden-ui-web`.
  - api Service is ClusterIP only, with no Ingress.
- **api RBAC.**
  - KSA `garden-ui-api`, with ClusterRole `garden-ui-namespace-reader` (`get,list` namespaces).
  - A RoleBinding to ClusterRole `edit` only in `var.targetNamespaces`.
- **api project source.** An init container shallow-clones `var.targetRepo` at `var.targetRef` into an emptyDir. The token-free HTTPS URL must point to a public repository. For private repositories, set `var.targetRepoSecret` to a k8s secret holding a fine-grained read-only token.

## Observability and alerts
- Cloud Logging receives JSON from stdout.
- Recommended log-based alerts (not created by Terraform in v0.1):
  - `jsonPayload.event="run.finished" AND jsonPayload.outcome!="succeeded"`;
  - an HTTP 5xx rate on the LB above 5% for 5 minutes.
- Uptime check against `https://$UI_DOMAIN/healthz`. Note that IAP intercepts it, so use the LB health check status instead.

## Cost notes
- Autopilot bills per pod resource request: web 2 × (50m/64Mi), api 1 × (500m/1Gi) for the Garden Node process.
- Cloud Armor: Standard tier.
