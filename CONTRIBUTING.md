# Contributing

## Workflow

1. Update `main`, then create a branch: `feat/...`, `fix/...`, `docs/...`, `ci/...` or `refactor/...`.
2. Make one focused change.
3. In `frontend/`, run `npm run lint`, `npm test` and `npm run build`. Run `npm run test:e2e` if you changed a user flow. For the API, run `./mvnw verify` in `backend/`.
4. Open a pull request and fill in the template.
5. Merge once the **Lint and build**, **End-to-end tests** and **Backend** checks pass. Direct pushes to `main` are blocked.

## Commits

Use a short imperative subject, such as `Add grade threshold viewer`. Explain why in the body when it is not obvious.

## Definition of done

- Lint, tests and build pass
- Changed behaviour is covered by a test, or the pull request says how it was checked
- Documentation is updated if commands, structure or data changed
- A significant technical decision has an [ADR](docs/adr/)
- No secrets or personal data in the diff

## Setup

See the [README](README.md#getting-started).

Use npm 10 or npm 12 when changing dependencies. npm 11.5 can leave platform binaries out of `package-lock.json`, which makes `npm ci` fail in CI.
