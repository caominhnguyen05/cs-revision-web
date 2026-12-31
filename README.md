# CS Revision Hub

A revision site for Cambridge Computer Science students (A-Level 9618 and IGCSE 0478): past papers, mark schemes, grade thresholds and syllabuses in one place, with a personal to-do and completed list.

**Live site:** https://cs-revision.vercel.app

## Features

- Past papers and mark schemes by exam series and paper number
- Grade threshold viewer
- Sign in with email and password, Google or GitHub
- Track papers as to-do or completed
- Links to official syllabuses

Revision notes are a placeholder for now.

## Tech stack

Next.js 15 (App Router, Server Actions), React 19, TypeScript, Tailwind CSS 4 with shadcn/ui, Better Auth, Prisma 6, PostgreSQL (Neon), deployed on Vercel. A Spring Boot 4 API (Java 21) is being added in [backend/](backend/); the site does not use it yet.

## Getting started

The Next.js app is in [frontend/](frontend/). You need Node.js 22, JDK 21 for the database migrations, and a PostgreSQL database. Use a development database, never the production one.

1. Install dependencies:
   ```bash
   cd frontend
   npm ci
   ```
2. In `frontend/`, create `.env` and `.env.local` using [.env.example](frontend/.env.example).
3. Create OAuth apps for local use, with these callback URLs:
   - Google: `http://localhost:3000/api/auth/callback/google`
   - GitHub: `http://localhost:3000/api/auth/callback/github`
4. Create the tables by running `flyway:migrate` in `backend/`, as described in [Database migrations](docs/database-migrations.md#commands). For a database that Prisma built, [baseline it](docs/database-migrations.md#databases-that-prisma-built) first.
5. Start the development server and open http://localhost:3000:
   ```bash
   npm run dev
   ```

### Backend

You need JDK 21. Maven comes with the project. In `backend/`, create `.env` using [.env.example](backend/.env.example), then:

```bash
./mvnw spring-boot:run     # http://localhost:8080/actuator/health/readiness
./mvnw verify              # build and test
```

On Windows, use `.\mvnw.cmd`. If another Java version is the default, set `JAVA_HOME` to JDK 21 first.

The tests use the same local database as the end-to-end tests. Set `TEST_JDBC_URL`, `TEST_JDBC_USERNAME` and `TEST_JDBC_PASSWORD` to use another one. They refuse to run against a remote database. The migration tests create and delete their own databases on the same server, so the user needs permission to create databases and roles.

## Scripts

Run these in `frontend/`.

| Command | What it does |
|---|---|
| `npm run dev` | Development server |
| `npm run build` | Production build, including type checking |
| `npm start` | Serve the production build |
| `npm run lint` | Run ESLint |
| `npm test` | Unit tests |
| `npm run test:e2e` | End-to-end tests, after `npm run build` |

### End-to-end tests

These need a local PostgreSQL database and the Playwright browser. They refuse to run against a remote database.

```bash
npx playwright install chromium
createdb cs_revision_test
(cd ../backend && ./mvnw flyway:migrate "-Dflyway.configFiles=.env.flyway")
npm run build
npm run test:e2e
```

`frontend/tests/e2e/baseline` lists every paper and link the site shows. After an intended catalogue change, update it with `npm run test:e2e -- catalogue --update-snapshots` and review the diff. `mock-oauth.mjs` answers for Google and GitHub, so no test contacts them.

Run the `flyway:migrate` line again after pulling new migrations. [Database migrations](docs/database-migrations.md#commands) shows what to put in `.env.flyway`.

The default connection is `postgresql://postgres:postgres@127.0.0.1:5432/cs_revision_test`. Set `TEST_DATABASE_URL` to use another local database.

## Documentation

- [Architecture](docs/architecture.md)
- [Database migrations](docs/database-migrations.md)
- [Deployment](docs/deployment.md)
- [Architecture decision records](docs/adr/)
- [Feature specs](docs/specs/)
- [Implementation plans](docs/plans/)
- [Contributing](CONTRIBUTING.md)
- [Guide for AI agents](AGENTS.md)

## Status

The project is being restructured. Planned work, in order:

1. Move papers and progress to a Spring Boot API ([plan](docs/plans/2026-12-31-spring-boot-migration.md))
2. Add score tracking and progress analytics
