# ADR-0002: Integrate with Garden through the CLI with `--output json`

Date: 2026-12-05 · Status: accepted

## Context
The options considered were:

- `garden serve` with its internal HTTP/WebSocket API. It is undocumented as a public contract and is tied to Garden Cloud.
- A reimplementation of Garden's config resolution. Rejected out of hand.
- The CLI. Its output schemas are documented at docs.garden.io/reference/commands.

The output of `garden get graph` has **no documented schema**. Verified against Garden 0.14.20:

- `garden get actions --detail -o json` returns `result.actions[]` with `name, kind, type, state, path, dependencies[], dependents[], disabled, version`. Dependencies are strings like `build.a`.
- `garden get status --skip-detail -o json` returns `result.actions.{Build|Deploy|Run|Test}.<name>.state`.
- `garden get config --resolve partial -o json` returns `result.projectName` and `result.allEnvironmentNames`.
- The state enum in the Garden source is `ready | not-ready | processing | failed | unknown`.
- On failure the CLI returns `{success:false, errors:[{type,message,stack}]}`.

## Decision
- The graph is derived from `get actions --detail` (dependencies and dependents). `get graph` is not used.
- State comes from `get status --skip-detail`. Unknown values map to `unknown`.
- Runs execute `garden <build|deploy|test> <names…> --env <env> --yes --show-timestamps --log-level info`, without `--output`, so that we get line logs. The exit code decides the outcome.
- Every call adds `--root <APP_GARDEN_PROJECT_ROOT>`. Garden's analytics and version check are disabled through env (`GARDEN_DISABLE_ANALYTICS`, `GARDEN_DISABLE_VERSION_CHECK`).
- The parser is lenient (unknown fields are ignored) with size caps. Contract fixtures live in `apps/api/src/test/resources/garden/`.

## Consequences
Each query spawns a Node process (~1–10 s), so caching and a concurrency limit are mandatory. Upgrading Garden means re-running the fixture tests.

## Addendum 2026-12-06: process environment (found by running the real CLI)
- Garden 0.14.20 keeps a global config store in `$HOME/.garden/global-config.json`, guarded only by an in-process lock. Concurrent `garden` processes sharing one `HOME` crash ("config store does not contain a record for key activeProcesses…").
- Decision: every invocation runs with its own temporary `HOME` (`GardenHomes`, under `<home>/.garden-ui/homes/<uuid>`), deleted afterwards without following symlinks. `<home>/.garden/tools` is linked in so downloaded tools (kubectl, helm) are shared, and `XDG_DATA_HOME` points at the shared `<home>/.local/share`, so the CLI's extracted Node runtime is unpacked only once. That location must allow exec (tmpfs mounted with `exec`).
- Garden requires the project to be a git repository; the init container clones the target repo (`apps/api/manifests/deployment.yaml`).
- In the cluster the api uses an in-cluster kubeconfig (service-account token file) from a ConfigMap; the context name for the `gcp` environment comes from `GARDEN_KUBE_CONTEXT`.
- `garden validate` and `get actions` need a reachable cluster. Offline CI checks use `garden get config --resolve partial` only.
