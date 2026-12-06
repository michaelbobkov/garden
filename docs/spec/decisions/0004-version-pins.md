# ADR-0004: Pin React 18.3, TypeScript 6.0 and ESLint 9.39 (not the absolute latest)

Date: 2026-12-05 · Status: accepted · Review: when the peers widen

## Context (verified 2026-12-05 with `pnpm view <pkg> peerDependencies`)
- `@gravity-ui/graph@1.13.1` has the peer `react: ^17.0.0 || ^18.0.0`. React 19.3.1 is the latest stable.
- `typescript-eslint@8.74.0` has the peer `typescript: >=4.8.4 <6.1.0`. TypeScript 7.0.2 is the latest stable.
- `@gravity-ui/uikit@8.3.0` supports React 18 and 19.
- `eslint-plugin-jsx-a11y@6.10.2` (latest) has the peer `eslint: ^3 || … || ^9`. ESLint 10.16.0 is the latest stable. (verified 2026-12-06)
- The legacy `Table` of `@gravity-ui/uikit@8.3.0` imports the optional peer `@hello-pangea/dnd` at module load, so using it means either installing a drag-and-drop library we do not need or a runtime crash.

## Decision
- Use React/ReactDOM 18.3.1, the latest of the 18 line, still maintained and supported by every Gravity package we use.
- Use TypeScript 6.0.3, the latest in the range type-aware linting supports. Strict type checking without lint coverage was judged worse than one major version behind.
- Use ESLint 9.39.5 and `@eslint/js` 9.39.5, the latest 9.x, so the accessibility rules (jsx-a11y) stay inside their declared support range.
- Do not use the legacy uikit `Table`. A ~60-line semantic `DataTable` (`<table>`, `<th scope="row">`, optional row button) covers the two tables with no extra dependency.

## Exit criteria
Move to React 19 when `@gravity-ui/graph` declares it, to TS 7 when `typescript-eslint` supports it, and to ESLint 10 when `eslint-plugin-jsx-a11y` declares it. Dependabot will propose all three. Revisit the uikit table when it stops requiring the dnd peer eagerly.
