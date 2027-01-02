# Architecture

## Overview

- **The site:** a Next.js application on Vercel, in `frontend/`. Vercel uses that folder as its root directory. Paths in this document are relative to it.
- **The API:** a Spring Boot application in `backend/`, on Render ([ADR 0003](adr/0003-render-for-the-backend.md)). It owns papers, progress and attempts ([contracts](../backend/openapi/)).
- **The database:** PostgreSQL on Neon, used by both.

```mermaid
flowchart LR
  B[Browser] --> N[Next.js on Vercel]
  N -->|papers, progress| S[Spring Boot]
  S --> D[(PostgreSQL on Neon)]
  S -->|public keys| N
  N -->|Better Auth: accounts, sessions| D
  N --> O[Google and GitHub OAuth]
  B --> X[Externally hosted PDFs]
```

The browser never calls the API. Next.js does, at `SPRING_API_URL`, through `lib/api.ts`.

## Request flow

- The home, books, syllabus, revision notes and program selection pages are generated at build time and served from Vercel's CDN. The navigation bar reads the session in the browser, so these pages contain nothing about the user.
- `/auth`, `/profile` and `/past-papers/[program]` read the session on the server and are rendered on every request.
- The past papers page is rendered on the server with the chosen series and the student's progress. Only the tabs, sidebar and to-do buttons need JavaScript.
- `/past-papers/search` renders public catalogue results on the server. Next.js sends the URL filters to Spring, which ranks and pages the papers in PostgreSQL. The search form uses GET, and its URLs can be shared with signed-out visitors.
- Server Components read the session through `lib/session.ts`, which looks it up once per request.
- Paper list changes are Server Actions in `lib/actions/`. Each one validates the paper ID, calls the API for the signed-in user, then refreshes the page in view.
- The attempts form gives each submission an ID and keeps it, with the marks and date, in the tab's `sessionStorage` until the API answers. So trying again after a timeout, a reload or an expired session cannot save an attempt twice or lose what was typed.
- For each request about progress, Next.js checks the session and creates a token that names the user for five minutes ([ADR 0005](adr/0005-short-lived-api-tokens.md)). The API takes the user only from that token.
- If the API fails or does not answer in 10 seconds, the page shows an error with a retry button, and a change is reported as failed. Nothing is shown as an empty list or repeated automatically.
- Sign-in, sign-up, sign-out and OAuth callbacks go through `app/api/auth/[...all]`, where Better Auth applies rate limits per IP address.
- A signed-out student who opens an attempts page signs in at `/auth?paper=<paper ID>` and then returns to that page. The address holds a validated paper ID, not a URL to return to, so a link to the sign-in page cannot redirect to another site.

## Data

- **Accounts and sessions:** `User`, `Session`, `Account`, `Verification`, managed by Better Auth through its own connection pool in `lib/auth-db.ts`. The columns hold UTC without a time zone, so the pool converts dates explicitly.
- **Signing keys:** `Jwks`, for the tokens that identify a user to the API.
- **Rate limits:** `RateLimit`, shared by all server instances.
- **Progress:** `UserPaper`, one row per user and paper with a `TODO` or `COMPLETED` status. Only the API reads and writes it. The site calls it through `lib/progress.ts`.
- **Attempts:** `attempt`, one row per recorded score. Its ID comes from the browser, so a repeated save is stored once. Percentages, best, latest and trends are calculated on every read. A paper with attempts counts as completed, whether or not it is marked in `UserPaper`. The site calls it through `lib/attempts.ts`.
- **One change at a time:** every change to progress or attempts first takes a PostgreSQL advisory lock for that user and paper, held until the transaction ends. Without it, saving a score while adding the same paper to the to-do list could leave it both completed and to-do. A row lock would not help, because there may be no row yet.
- **Paper catalogue:** `Paper`, with IDs such as `9618_s24_qp_11` and the maximum mark ([evidence](evidence/paper-max-marks.md)). The API lists it to anyone. The site caches the list for five minutes, so new papers appear within that time after a migration, without a deployment. File names and links are built from the IDs. PDFs are linked, not stored.

## Known limitations and direction

| Today | Direction |
|---|---|
| Code grouped by type | Feature-based structure ([ADR 0001](adr/0001-feature-based-structure.md)) |

## Delivery

GitHub Actions lints, builds and tests each pull request. End-to-end tests run both applications against a temporary PostgreSQL database. Vercel builds previews for pull requests and deploys `main` to production. Flyway makes all schema changes, through a command that is run by hand ([guide](database-migrations.md)).

Deploy the API before a version of the site that needs it, and set `SPRING_API_URL` in Vercel and `AUTH_URL` in the API for each environment.
