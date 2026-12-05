# ADR-0005: GCP platform: GKE Autopilot, Artifact Registry, WIF, IAP, Cloud Armor

Date: 2026-12-05 · Status: accepted

## Decision
- **GKE Autopilot** (regional, release channel REGULAR, private nodes, Workload Identity always on). The control plane is reached through the **DNS-based endpoint** with IAM authorisation, and the public IP endpoint is disabled. GitHub-hosted runners have dynamic IPs, so authorized networks are not practical.
- **Artifact Registry** Docker repository with a cleanup policy (keep the last 20 versions). Node SA gets `artifactregistry.reader`, so no imagePullSecrets or SA keys are needed.
- **CI auth**: GitHub OIDC → Workload Identity Federation. The provider is restricted with `attribute_condition` to the repository and the `main` branch/tags. The deployer SA has `container.developer` (project) and `artifactregistry.writer` (repository). There are **no service account keys**. This deliberately deviates from the Garden tutorial, which uses key files.
- **Garden**: environment `gcp` uses the `kubernetes` provider (context from `gcloud container clusters get-credentials --dns-endpoint`), the registry `<region>-docker.pkg.dev/<project>/<repo>`, and `buildMode` from `GARDEN_BUILD_MODE`. CI uses `local-docker` on the runner and pushes with the WIF token.
- **Edge**: a global static IP, a Google-managed certificate, an SSL policy (MODERN, TLS ≥ 1.2), Cloud Armor (throttle per IP, plus preconfigured OWASP CRS rules for SQLi/XSS at preview sensitivity), and IAP.

## Known limitations
- In-cluster builds triggered from the cloud UI (buildMode `kaniko`) need registry push credentials for Garden's builder pods. This is not provisioned in v0.1 (residual risk R-3). The supported flow is CI builds; the cloud UI is for status, deploy and test of versions that are already built.
- Upstream kaniko is archived. If in-cluster builds become a requirement, evaluate GKE Standard with `cluster-buildkit` (rootless), or an override of `kaniko.image` to a maintained fork, in a new ADR.
- The IAP OAuth Admin API (`google_iap_brand`/`google_iap_client`) is deprecated. The OAuth client for IAP is created once in the Console (or a Google-managed client is used for internal apps). Its credentials go into the `iap-oauth` Kubernetes secret, which the BackendConfig references when `var.iapOauthSecret` is set.
