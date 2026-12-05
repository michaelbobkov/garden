# ADR-0001: Two deployables (web, api), no database

Date: 2026-12-05 · Status: accepted

## Context
A browser cannot run the Garden CLI, so a backend is required. The guidance is a modular monolith by default.

## Decision
- `api`: one Spring Boot service, organised as modules by package (`api`, `domain`, `infra`, `config`).
- `web`: a static SPA served by nginx, which also reverse-proxies `/api/` to `api`.

The two are separate because they have different runtimes: JVM plus the Garden binary, versus a ~10 MB nginx. The SPA can be rolled out on its own, without restarting runs in progress. There is no direct path from the edge to api, and the same-origin layout removes CORS entirely.

There is no database. Garden is the source of truth for actions and state. Run history is ephemeral, held in memory and bounded.

## Alternatives
- Serve the SPA from Spring Boot. Rejected: it couples the pnpm and Gradle builds and makes the api image bigger and its attack surface larger.
- PostgreSQL for run history. Rejected for v0.1 because it is not needed. Revisit if an audit trail with retention becomes a requirement. Note that audit events already go to Cloud Logging.

## Consequences
Run history is lost on restart, and the api runs as 1 replica. Runs are stateful in memory. Scaling out requires shared state and is a future ADR.
