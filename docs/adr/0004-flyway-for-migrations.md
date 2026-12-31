# ADR 0004: Run database migrations with Flyway

- **Status:** Accepted
- **Date:** 2026-12-31

## Context

Prisma created the database, but the [Spring Boot migration](../plans/2026-12-31-spring-boot-migration.md) removes Prisma. Two migration tools on one database would each miss the other's changes, so one has to own the schema.

## Options

1. **Keep Prisma Migrate until the end.** No work now, but the Java API would depend on Node tooling for its schema.
2. **Flyway when the API starts.** Spring Boot supports this directly. However, every start could change the production schema, and the API would need permission to do so.
3. **Flyway as a separate command.** One more release step, but the change happens when someone chooses, and the API can use a restricted database role.

## Decision

Option 3, through the Flyway Maven plugin. V1 recreates the schema and the papers that Prisma left. Databases that Prisma built are baselined at version 1.

## Consequences

- The API does not contain Flyway, so it cannot run migrations.
- A baseline is refused unless the database matches version 1.
- Tests build one database from the Prisma files and one from V1, and require both to match.
- The end-to-end tests run on a database that Flyway built, so local runs also need JDK 21.
- Prisma has since been removed. Its migrations stay in the backend's test resources, unchanged, so that the comparison keeps running.
