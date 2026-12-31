# Architecture

## Overview

One Next.js application on Vercel, with PostgreSQL on Neon. The application is in `frontend/`, and paths in this document are relative to it. Vercel uses `frontend` as its root directory.

A Spring Boot API is being added in `backend/` ([plan](plans/2026-12-31-spring-boot-migration.md), [hosting](adr/0003-render-for-the-backend.md)). So far it only has health checks and nothing calls it. Every other request needs a signed token ([ADR 0005](adr/0005-short-lived-api-tokens.md)).

```mermaid
flowchart LR
  B[Browser] --> N[Next.js on Vercel]
  N -->|Server Components and Actions| P[Prisma]
  P --> D[(PostgreSQL on Neon)]
  N --> A[Better Auth]
  A -->|pg| D
  A --> O[Google and GitHub OAuth]
  B --> X[Externally hosted PDFs]
```

## Request flow

- The home, books, syllabus, revision notes and program selection pages are generated at build time and served from Vercel's CDN. The navigation bar reads the session in the browser, so these pages contain nothing about the user.
- `/auth`, `/profile` and `/past-papers/[program]` read the session on the server and are rendered on every request.
- The past papers page is rendered on the server with the chosen series and the student's progress. Only the tabs, sidebar and to-do buttons need JavaScript.
- Server Components read the session through `lib/session.ts`, which looks it up once per request.
- Paper list changes are Server Actions in `lib/actions/`. Each one checks the session and validates the paper ID, then refreshes the page in view.
- Sign-in, sign-up, sign-out and OAuth callbacks go through `app/api/auth/[...all]`, where Better Auth applies rate limits per IP address.

## Data

- **Accounts and sessions:** `User`, `Session`, `Account`, `Verification`, managed by Better Auth through its own connection pool in `lib/auth-db.ts`. Prisma is used only for papers and progress. The columns hold UTC without a time zone, so the pool converts dates explicitly.
- **Signing keys:** `Jwks`, for the tokens that identify a user to the API ([ADR 0005](adr/0005-short-lived-api-tokens.md)). Nothing requests a token yet.
- **Rate limits:** `RateLimit`, shared by all server instances.
- **Progress:** `UserPaper`, one row per user and paper with a `TODO` or `COMPLETED` status. All reads and writes go through `lib/progress.ts`.
- **Paper catalogue:** `Paper`, with IDs such as `9618_s24_qp_11`. The screens still read the same list from `lib/papers-data.ts`; a test keeps the two in sync. PDFs are linked, not stored.

## Known limitations and direction

| Today | Direction |
|---|---|
| Scores are not recorded | Score tracking and statistics on `UserPaper` |
| Next.js reads and writes papers and progress directly | Spring Boot API in `backend/` |
| Code grouped by type | Feature-based structure ([ADR 0001](adr/0001-feature-based-structure.md)) |

## Delivery

GitHub Actions lints, builds and tests each pull request. End-to-end tests run against a temporary PostgreSQL database. Vercel builds previews for pull requests and deploys `main` to production. Flyway makes all schema changes, through a command that is run by hand ([guide](database-migrations.md)).
