# Specification changelog

Format: date · change · reason · reference.

## 2026-12-05 · v0.1.0
- Created the global SPEC, graph, threat model, ADR-0001…0006, service specs (api, web) and the GCP deployment spec.
  Reason: initial version of Garden UI. Reference: initial commit.
- Contract `contracts/openapi.yaml` v1: `/api/v1/me`, `/project`, `/environments/{env}/actions|status|runs`, `/runs`, `/runs/{id}`.
