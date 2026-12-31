# Architecture

## Overview

One Next.js application on Vercel, with PostgreSQL on Neon.

```mermaid
flowchart LR
  B[Browser] --> N[Next.js on Vercel]
  N -->|Server Components and Actions| P[Prisma]
  P --> D[(PostgreSQL on Neon)]
  N --> A[Better Auth]
  A --> D
  A --> O[Google and GitHub OAuth]
  B --> X[Externally hosted PDFs]
```

## Request flow

- The root layout reads the session to render the navigation bar, so pages are currently rendered on every request.
- Paper list changes are Server Actions in `lib/actions/`. Each one checks the session and validates the paper ID.
- Sign-in, sign-up, sign-out and OAuth callbacks go through `app/api/auth/[...all]`, where Better Auth applies rate limits per IP address.

## Data

- **Accounts and sessions:** `User`, `Session`, `Account`, `Verification`, managed by Better Auth.
- **Rate limits:** `RateLimit`, shared by all server instances.
- **Progress:** `UserPaper`, one row per user and paper with a `TODO` or `COMPLETED` status. All reads and writes go through `lib/progress.ts`. The old array columns on `User` are unused and will be dropped.
- **Paper catalogue:** `Paper`, with IDs such as `9618_s24_qp_11`. The screens still read the same list from `lib/papers-data.ts`; a test keeps the two in sync. PDFs are linked, not stored.

## Known limitations and direction

| Today | Direction |
|---|---|
| Scores are not recorded | Score tracking and statistics on `UserPaper` |
| Paper list filtered in the browser | Server-rendered paper pages |
| All pages dynamic | Static public pages |
| Code grouped by type | Feature-based structure ([ADR 0001](adr/0001-feature-based-structure.md)) |

## Delivery

GitHub Actions lints, builds and tests each pull request. End-to-end tests run against a temporary PostgreSQL database. Vercel builds previews for pull requests and deploys `main` to production. Database migrations are applied manually.
