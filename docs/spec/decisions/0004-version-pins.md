# ADR-0004: Pin React 18.3 and TypeScript 6.0 (not the absolute latest)

Date: 2026-12-05 · Status: accepted · Review: when the peers widen

## Context (verified 2026-12-05 with `pnpm view <pkg> peerDependencies`)
- `@gravity-ui/graph@1.13.1` has the peer `react: ^17.0.0 || ^18.0.0`. React 19.3.1 is the latest stable.
- `typescript-eslint@8.74.0` has the peer `typescript: >=4.8.4 <6.1.0`. TypeScript 7.0.2 is the latest stable.
- `@gravity-ui/uikit@8.3.0` supports React 18 and 19.

## Decision
- Use React/ReactDOM 18.3.1, the latest of the 18 line, still maintained and supported by every Gravity package we use.
- Use TypeScript 6.0.3, the latest in the range type-aware linting supports. Strict type checking without lint coverage was judged worse than one major version behind.

## Exit criteria
Move to React 19 when `@gravity-ui/graph` declares it, and to TS 7 when `typescript-eslint` supports it. Renovate/Dependabot will propose both.
