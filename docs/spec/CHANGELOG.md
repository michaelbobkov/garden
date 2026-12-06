# Specification changelog

Format: date · change · reason · reference.

## 2026-12-05 · v0.1.0
- Created the global SPEC, graph, threat model, ADR-0001…0006, service specs (api, web) and the GCP deployment spec.
  Reason: initial version of Garden UI. Reference: initial commit.
- Contract `contracts/openapi.yaml` v1: `/api/v1/me`, `/project`, `/environments/{env}/actions|status|runs`, `/runs`, `/runs/{id}`.

## 2026-12-06 · v0.1.0 (sync after implementation and security gates)
- api: per-invocation Garden `HOME` (`GardenHomes`), `LocalDeveloperFilter` for auth mode `none`, blank optional IAP settings accepted as unset. `APP_RUNS_MAX_LOG_BYTES` corrected to `APP_RUNS_MAX_LOG_CHARS`. New tests A-I3, A-S4; all A-* green; A-P1 now runs against the real Garden CLI.
  Reason: bugs found by running the real Garden 0.14.20 CLI inside the api image. Reference: threat model S3, D3; ADR-0002 addendum.
- web: legacy uikit `Table` replaced by a semantic `DataTable`; ESLint pinned to 9.39.5; COEP/CORP/X-Frame-Options added; nginx config rendered into `/tmp` for the read-only root FS. All W-* green.
  Reason: optional-peer crash in the uikit Table, jsx-a11y peer range, header hardening. Reference: ADR-0004.
- Supply chain: guava forced to 33.7.2 on the api test classpath (OSV GHSA-xxph-c9ww-hj94); Alpine packages upgraded in the web image (Trivy); `.gitleaks.toml` allowlists git-ignored build output only.
  Reason: security gates. Reference: `security.yml`, `ci.yml`.
- deployment-gcp: resources, optional repository variables, `GARDEN_KUBE_CONTEXT`, `garden-ui-git` secret, Google-managed IAP client, digest-based signing with SBOM attestation.
  Reason: spec matched to the manifests and release workflow.
