# Guide for AI agents

CS Revision Hub: a Next.js 15 App Router app for Cambridge Computer Science past papers. See [docs/architecture.md](docs/architecture.md) before changing structure or data.

## Commands

Run these in `frontend/`.

- `npm ci` installs dependencies
- `npm run lint`, `npm test` and `npm run build` must pass before a pull request
- `npm run test:e2e` packages the API, migrates a local test database and runs Playwright against the production build of the site (see the README). Run `npm run build` first
- In `backend/`, `./mvnw verify` builds and tests the Spring Boot API. It needs JDK 21 and the local test database
- Add or update tests when behaviour changes. Do not weaken a test to make it pass

## Layout

- `frontend/` the Next.js app. Paths in this guide are relative to it unless they start with `docs/`
- `backend/` the Spring Boot API (Java 21, Maven, JDBC without an ORM), organized by feature. It owns papers, progress, attempts, roles and classrooms
- `docs/` architecture, decisions, specs and plans

Inside `frontend/`:

- `app/` routes and route-specific components
- `components/` shared components; `components/ui/` is shadcn/ui
- `lib/` auth, server actions, helpers and the API client
- `lib/*.test.ts` unit tests, next to the code; `tests/e2e/` Playwright tests

The target is a feature-based `src/` layout ([ADR 0001](docs/adr/0001-feature-based-structure.md)). Move code only as part of a task that asks for it, one feature per pull request.

## Code rules

- TypeScript strict mode. Do not add `any` or disable lint rules to get a build passing
- Components are Server Components unless they need state, effects or browser APIs
- Server actions are public endpoints: check the session and validate every input
- In Server Components, read the session with `getSession` from `lib/session.ts`
- Do not read the session, cookies or headers in the root layout: it would stop every public page from being static
- Never pass the whole session object to a Client Component; pass only the fields it shows
- `lib/auth-db.ts` is the connection pool for Better Auth only: all other data comes from the API. Its dates must stay in UTC
- In end-to-end tests, use `sql` from `tests/e2e/database.ts` for what no page shows
- Reuse `components/ui/` before writing a new primitive

## Database

- Flyway owns the schema: migrations are in `backend/src/main/resources/db/migration` ([guide](docs/database-migrations.md)). `backend/src/test/resources/prisma-migrations` is a frozen archive that `MigrationTest` uses
- Never edit an applied migration; add a new one
- Never run migrations or write test data against production
- Schema changes need a plan for existing data
- Read and write progress through `lib/progress.ts`, and papers through `lib/paper-catalogue.ts`. Both call the API through `lib/api.ts`
- New papers go in a new Flyway migration that inserts them into `paper`, with a verified `max_mark` ([evidence](docs/evidence/paper-max-marks.md)). Then update the catalogue baselines (see the README)

## Security

- Never commit, print or log secrets or `.env` contents
- Sign in, sign up and sign out through `lib/auth-client.ts`. Calling `auth.api` for these from a server action skips rate limiting
- Keep OAuth account linking checks enabled
- Create API tokens only in server code, with `auth.api.getToken`. Never send one to the browser
- Never answer a failed API call with an empty list or a second attempt at a change. Let it throw
- In the API, take the user ID only from the verified token, never from the request
- In the API, a change to progress or attempts calls `PaperProgress.lock` first, in the same transaction
- In the API, a change to an existing classroom calls `ClassroomAccess.lock` first, in the same transaction
- Ask before adding a dependency

## Git

- Branch from `main`; all changes go through a pull request
- Small, single-purpose pull requests; imperative commit subjects
- Do not credit an AI tool: no `Co-Authored-By: Claude` line in commit messages, and no "Generated with Claude Code" line in pull request descriptions
- Do not push, merge or deploy unless asked
