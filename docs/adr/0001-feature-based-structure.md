# ADR 0001: Organise code by feature

- **Status:** Accepted
- **Date:** 2026-12-31

## Context

Code is grouped by type (`app/`, `components/`, `lib/`). One change to past papers or progress touches several distant folders, and database, authentication and business logic are mixed in the server actions.

## Options

1. **Keep grouping by type.** No migration work, but the coupling grows with each feature.
2. **Group by feature** in one application.
3. **Monorepo with packages.** Only worth it with several applications.

## Decision

Option 2.

Paths are relative to `frontend/`.

```text
src/
  app/            routes only, kept thin
  features/       papers/  progress/  auth/  resources/
  components/ui/  shadcn/ui
  server/         Prisma client, auth configuration
  lib/            small shared helpers
```

Each feature holds its own components, validation, business logic, server actions and unit tests. Imports go one way: `app` to `features` to `server` and `lib`.

## Consequences

- Related code is found and reviewed together.
- Moving files takes time, so it happens one feature per pull request.
- Until lint rules enforce the import direction, it relies on review.
