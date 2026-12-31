# Contributing

## Workflow

1. Update `main`, then create a branch: `feat/...`, `fix/...`, `docs/...`, `ci/...` or `refactor/...`.
2. Make one focused change.
3. Run `npm run lint` and `npm run build`.
4. Open a pull request and fill in the template.
5. Merge once the **Lint and build** check passes. Direct pushes to `main` are blocked.

## Commits

Use a short imperative subject, such as `Add grade threshold viewer`. Explain why in the body when it is not obvious.

## Definition of done

- Lint and build pass
- The changed behaviour was checked, and the pull request says how
- Documentation is updated if commands, structure or data changed
- A significant technical decision has an [ADR](docs/adr/)
- No secrets or personal data in the diff

## Setup

See the [README](README.md#getting-started).
