# ADR-0003: Authentication through Google IAP, two roles

Date: 2026-12-05 · Status: accepted

## Decision
- Edge: IAP on the GKE Ingress backend (BackendConfig `iap.enabled`). Access is granted with `roles/iap.httpsResourceAccessor` (Terraform `iap_members`).
- api: Spring Security OAuth2 Resource Server (a ready-made component, not our own JWT code):
  - a custom `BearerTokenResolver` reads the `x-goog-iap-jwt-assertion` header;
  - `NimbusJwtDecoder.withJwkSetUri(APP_IAP_JWKS_URI)` is restricted to ES256;
  - validators check the timestamp, issuer `https://cloud.google.com/iap`, and the audience. The audience must equal `APP_IAP_AUDIENCE` when it is set. Otherwise it must start with `/projects/<APP_IAP_PROJECT_NUMBER>/global/backendServices/` (residual risk R-2).
- Roles: `VIEWER` for every verified principal. `OPERATOR` when the `email` claim (case-insensitive) is in `APP_OPERATOR_EMAILS`.
- Local dev: `APP_AUTH_MODE=none` makes the anonymous principal `local-developer` with VIEWER+OPERATOR. The application **refuses to start** with `none` unless `APP_ENVIRONMENT=local`.

## Alternatives
- A BFF with an OIDC login (Spring OAuth2 Client) and Keycloak/Google. More moving parts: sessions, a client secret in Secret Manager. Suitable outside GCP, and it is a future option behind the same role model.
- SPA bearer tokens (oidc-client-ts). Rejected: tokens live in the browser.

## Consequences
In the cloud there are no secrets to manage. Group-based operators are a future option: map the Workspace group with an IAP access level, or switch to a BFF.
