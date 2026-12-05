# Test Garden project root

Placeholder directory used as `app.garden.project-root` in tests. The real Garden CLI is never
invoked by unit/security tests (a stub gateway or `fake-garden.sh` is used), so no `garden.yml`
lives here; that also keeps it out of the repository's own Garden project scan.
