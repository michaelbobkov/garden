# Threat model (STRIDE + OWASP Top 10:2025 / API Top 10:2023)

Last updated: 2026-12-06

## Assets

1. **Ability to deploy** to the clusters Garden targets. This is the crown jewel: whoever can run `garden deploy` can change production.
2. Kubernetes credentials of the api pod (KSA token) and CI (WIF tokens).
3. Garden project source and configuration, including variable values.
4. Run logs. They may contain hostnames, image names and occasionally sensitive output.
5. Availability of the UI.

## Trust boundaries and data flow

```
[Browser] ──TLS──▶ [GCLB/Cloud Armor/IAP] ──▶ [web nginx] ──▶ [api JVM] ──argv──▶ [garden process] ──▶ [K8s API / registry]
   untrusted          Google-managed edge       DMZ pod       trusted app        semi-trusted CLI      cluster
```

## STRIDE

| # | Threat | Where | Mitigation | Test |
|---|--------|-------|------------|------|
| S1 | Spoofed identity by sending a forged `x-goog-iap-jwt-assertion` directly to the pod | api | ES256 signature check against the IAP JWKS, issuer/aud/exp validated, `alg` fixed (no `none`). The pod is reachable only through web (NetworkPolicy), and web only through the LB. | `SecurityIapTest.rejects*` |
| S2 | `APP_AUTH_MODE=none` accidentally enabled in the cloud | api config | fail-fast: startup aborts unless `APP_ENVIRONMENT=local`. The gcp environment sets `iap` (`garden.yml`). Blank optional IAP values are treated as unset, so the manifests can render them empty. | `AuthModeGuardTest` |
| S3 | Local mode grants more than intended or breaks identity endpoints | api | `none` mode authenticates every request as the fixed principal `local-developer` with both roles, through an authenticated token rather than an anonymous one; it exists only with `APP_ENVIRONMENT=local` | `LocalAuthModeTest` |
| T1 | **Command injection** through action names or env (`;rm`, `$(..)`, `--flag`) | api → CLI | no shell (argv vector); names must match `^[a-z0-9][a-z0-9._-]{0,62}$` (the case-insensitive variant) and exist in the live action list of the matching kind; env allowlisted; sub-command from enum; `--` is not needed because names can't start with `-` | `ActionNamesTest`, `RunServiceTest.unknownAction`, `ProcessRunnerIT.noShellInterpretation`, `RunApiSecurityTest.injection` |
| T2 | Tampering with run requests (mass assignment, extra fields) | api | explicit request DTO records, `FAIL_ON_UNKNOWN_PROPERTIES` | `RunApiSecurityTest.unknownFields` |
| R1 | An operator denies triggering a deploy | api | structured audit event (principal email, env, command, actions, run id, outcome) | `RunServiceTest.audit` |
| I1 | Error responses leak stack traces, paths or Garden internals | api | RFC 9457 handler with generic messages. Garden `errors[].stack` is never forwarded. | `ProblemHandlingTest` |
| I2 | Run logs exposed to viewers | api | `/runs/**` requires `OPERATOR` | `RunApiSecurityTest.viewerForbidden` |
| I3 | Secrets of the api process passed into the Garden subprocess | api | the subprocess env is built from an allowlist (`PATH`, `HOME`, `KUBECONFIG`, plus `APP_GARDEN_PASSTHROUGH_ENV`) | `ProcessRunnerIT.envIsSanitised` |
| I4 | XSS through action names or log text rendered in the SPA | web | React escaping only, `dangerouslySetInnerHTML` banned by an ESLint rule, strict CSP (`script-src 'self'`) | `RunLog.test.tsx`, lint |
| D1 | DoS: many status requests → many heavy Garden processes | api | Caffeine cache (TTL), a semaphore on concurrent CLI queries with a bounded wait (→ 503), Cloud Armor throttle | `CachingGardenGatewayTest`, `QueryLimiterTest` |
| D2 | DoS: many runs, or huge/infinite output | api | 1 active run per env (→ 409), a global cap (→ 429), a run timeout, a log tail cap, a query output byte cap, history size cap | `RunServiceTest.*`, `ProcessRunnerIT.outputCap/timeout` |
| D3 | Concurrent Garden processes (a status poll during a deploy) corrupt Garden's global config store (`$HOME/.garden`, only an in-process lock) and crash | api → CLI | every CLI invocation runs with its own temporary `HOME`; the extracted runtime (`XDG_DATA_HOME`) and the tools cache stay shared; the temporary home is deleted afterwards. Found by the real-CLI container smoke test. | `GardenHomesIT`, `GardenCliGatewayIT.everyInvocationRunsWithItsOwnTemporaryHome`, container stress check (6 deploys + 18 concurrent status reads, 0 crashes) |
| E1 | **BFLA**: a viewer triggers a deploy | api | `hasRole('OPERATOR')` on POST runs. Deny-by-default for unmatched routes. | `RunApiSecurityTest.viewerForbidden` |
| E2 | CSRF: a malicious site makes an operator's browser POST a run (the IAP session cookie is ambient) | api/web | Spring Security SPA CSRF token (cookie + header). No CORS. | `RunApiSecurityTest.csrfRequired` |
| E3 | A compromised api pod pivots in the cluster | infra | KSA bound with `edit` only in the target namespace, plus `get/list namespaces`. Non-root, read-only root FS, no caps, seccomp RuntimeDefault, default-deny ingress NetworkPolicy. | manifest review, `trivy config` (security.yml) |

## OWASP Top 10:2025 mapping

| Category | Measures |
|----------|----------|
| A01 Broken Access Control | deny-by-default `authorizeHttpRequests`, roles per route, env allowlist (404 for others), CSRF, no CORS |
| A02 Security Misconfiguration | fail-fast config validation, actuator on a separate port exposing only `health`, hardened containers (read-only root FS), IaC scan (`trivy config`), security headers (CSP, HSTS, nosniff, frame-deny, referrer, COOP/COEP/CORP), ZAP baseline DAST in CI with documented suppressions (`.zap/rules.tsv`) |
| A03 Software Supply Chain Failures | lock files (pnpm-lock, Gradle dependency locking + wrapper checksum), the Garden binary checksum pinned in the Dockerfile, base images pinned by digest plus distro security upgrades at build time, Terraform provider lock with hashes, actions pinned by SHA, OSV-Scanner, `pnpm audit`, Trivy image gate (fixable HIGH/CRITICAL fail the build), SBOM (Syft) attested with cosign, keyless image signing |
| A04 Cryptographic Failures | TLS at GCLB with an SSL policy (TLS 1.2+ MODERN), ES256 JWT verification through Nimbus, no custom crypto |
| A05 Injection | argv without a shell, regex plus live-list validation, no SQL |
| A06 Insecure Design | this threat model, business limits (concurrency, timeouts) |
| A07 Authentication Failures | managed IdP (Google IAP). No passwords in the system. |
| A08 Software/Data Integrity Failures | image signing (cosign keyless), checksums, CI with least-privilege `permissions:` |
| A09 Security Logging & Alerting Failures | audit events, structured logs with no tokens or PII beyond the operator email, Cloud Logging alert on `audit.outcome=failed` (documented in deployment-gcp.md) |
| A10 Mishandling of Exceptional Conditions | fail closed (any auth error → 401/403), a global exception handler, timeouts on every external call, tests for timeouts and Garden failures |

## OWASP API Top 10:2023 quick check

API1 BOLA: runs are global to the project, and the only object authorisation is by role and environment. Every operator may see every run, and this is intended. API2: IAP + JWT. API3: response DTOs are minimal (no file paths or versions). API4: limits (see D1/D2). API5: OPERATOR on writes. API6: run creation is limited per env. API7 SSRF: no user-controlled URLs. API8: see A02. API9 inventory: only `/api/v1` exists, and there is no Swagger UI in prod. API10: Garden JSON is parsed into typed records with size caps.

## Residual risks (accepted, with owner: platform team)

- R-1: Garden itself may print secrets in run logs. Mitigation: only operators can read logs, and logs are kept in memory only.
- R-2: Without `APP_IAP_AUDIENCE`, the audience check is a prefix check (`/projects/<number>/global/backendServices/`). Tokens minted for another IAP backend in the same project would be accepted. Set the exact audience after the first deploy (see deployment-gcp.md).
- R-3: In-cluster builds triggered from the cloud UI need registry push credentials. They are not provisioned in v0.1 (ADR-0005), so build-heavy runs should go through CI.
- R-4: Egress from the api pod is not restricted by FQDN. Enabling GKE FQDNNetworkPolicy is a follow-up.
- R-5: The in-cluster api can modify workloads in its target namespace, which by default is its own namespace (it visualises this repository). Point `GARDEN_UI_TARGET_NAMESPACE` at a separate namespace for other projects.
- R-6: The full Garden manifest render (`garden deploy`) is verified only against a live cluster in the release job. CI resolves the configuration of both environments without a cluster (`garden-config` job).
