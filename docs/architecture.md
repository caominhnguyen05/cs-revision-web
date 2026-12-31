# Architecture

## Overview

One Next.js application on Vercel, with PostgreSQL on Neon. The application is in `frontend/`, and paths in this document are relative to it. Vercel uses `frontend` as its root directory.

The Spring Boot API in `backend/` serves the public paper catalogue ([API contract](../backend/openapi/papers.yml), [plan](plans/2026-12-31-spring-boot-migration.md), [hosting](adr/0003-render-for-the-backend.md)).

```mermaid
flowchart LR
  B[Browser] --> N[Next.js on Vercel]
  N -->|Server Components and Actions| P[Prisma]
  N -->|Public paper metadata| S[Spring Boot]
  S --> D
  P --> D[(PostgreSQL on Neon)]
  N --> A[Better Auth]
  A --> D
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

- **Accounts and sessions:** `User`, `Session`, `Account`, `Verification`, managed by Better Auth.
- **Rate limits:** `RateLimit`, shared by all server instances.
- **Progress:** `UserPaper`, one row per user and paper with a `TODO` or `COMPLETED` status. All reads and writes go through `lib/progress.ts`.
- **Paper catalogue:** Spring reads the `paper` table. The API orders by year descending, Oct/Nov before May/June, then component and variant ascending. Next.js fetches it from the server-only `SPRING_API_URL` and revalidates public metadata every five minutes. The next request after that interval refreshes the cache. Apply catalogue migrations before releasing code that depends on new papers. Private progress is fetched separately. Tests retain the old catalogue and rendered URL snapshots for parity.

## Known limitations and direction

| Today | Direction |
|---|---|
| Scores are not recorded | Score tracking and statistics on `UserPaper` |
| Next.js reads and writes progress directly | Authenticated Spring Boot progress API |
| Code grouped by type | Feature-based structure ([ADR 0001](adr/0001-feature-based-structure.md)) |

## Delivery

GitHub Actions lints, builds and tests each pull request. End-to-end tests run against a temporary PostgreSQL database. Vercel builds previews for pull requests and deploys `main` to production. Flyway makes all schema changes, through a command that is run by hand ([guide](database-migrations.md)).

Before deploying the frontend, verify the Spring readiness endpoint and paper API, then set `SPRING_API_URL` in Vercel to the matching backend for each environment.
