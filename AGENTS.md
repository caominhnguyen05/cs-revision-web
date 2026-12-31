# Guide for AI agents

CS Revision Hub: a Next.js 15 App Router app for Cambridge Computer Science past papers. See [docs/architecture.md](docs/architecture.md) before changing structure or data.

## Commands

- `npm ci` installs dependencies and generates the Prisma client
- `npm run lint` and `npm run build` must both pass before a pull request
- There is no test suite yet. Do not claim behaviour is tested; say how you checked it

## Layout

- `app/` routes and route-specific components
- `components/` shared components; `components/ui/` is shadcn/ui
- `lib/` auth, server actions, helpers and the paper catalogue
- `prisma/` schema and migrations

The target is a feature-based `src/` layout ([ADR 0001](docs/adr/0001-feature-based-structure.md)). Move code only as part of a task that asks for it, one feature per pull request.

## Code rules

- TypeScript strict mode. Do not add `any` or disable lint rules to get a build passing
- Components are Server Components unless they need state, effects or browser APIs
- Server actions are public endpoints: check the session and validate every input
- Never pass the whole session object to a Client Component; pass only the fields it shows
- Import the shared Prisma client from `lib/prisma.ts`. Do not add another `new PrismaClient()`
- Reuse `components/ui/` before writing a new primitive

## Database

- Never edit an applied migration; add a new one
- Never run migrations or write test data against production
- Schema changes need a plan for existing data

## Security

- Never commit, print or log secrets or `.env` contents
- Sign in, sign up and sign out through `lib/auth-client.ts`. Calling `auth.api` for these from a server action skips rate limiting
- Keep OAuth account linking checks enabled
- Ask before adding a dependency

## Git

- Branch from `main`; all changes go through a pull request
- Small, single-purpose pull requests; imperative commit subjects
- Do not push, merge or deploy unless asked
