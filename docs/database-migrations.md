# Database migrations

[Flyway](https://documentation.red-gate.com/flyway) makes every schema and catalogue change. The SQL files are in `backend/src/main/resources/db/migration`. Migrations run only when someone runs a command: neither application changes the schema when it starts.

Prisma built the database before Flyway. Its migrations are kept unchanged in `backend/src/test/resources/prisma-migrations`, where the tests compare them with V1. (V1 still names their old folder, because an applied file must not be edited.)

## Commands

Run these in `backend/` with JDK 21. On Windows, use `.\mvnw.cmd`.

Put the connection in `backend/.env.flyway`, which Git ignores:

```properties
flyway.url=jdbc:postgresql://127.0.0.1:5432/cs_revision_test
flyway.user=postgres
flyway.password=postgres
```

```bash
./mvnw flyway:info "-Dflyway.configFiles=.env.flyway"       # what has run and what is pending
./mvnw flyway:migrate "-Dflyway.configFiles=.env.flyway"    # apply pending migrations
./mvnw flyway:validate "-Dflyway.configFiles=.env.flyway"   # applied files have not been edited
```

The quotes are needed in PowerShell. CI uses `FLYWAY_URL`, `FLYWAY_USER` and `FLYWAY_PASSWORD` instead of a file.

Every command prints the database it connects to. Check that line before trusting the result.

## Add a migration

1. Create the next file, such as `V7__add_goal.sql`. Never edit a file that has been applied.
2. Run `./mvnw verify` in `backend/` and the end-to-end tests in `frontend/`.
3. Keep the change compatible with the version that is live, because the migration and the deployment do not happen at the same moment.
4. Back up production, then migrate it before deploying code that needs the change. For tables used by Better Auth this is critical: if one is missing, it refuses every request, including sign-in. If [api-role.sql](../backend/database/api-role.sql) changed, run it after the migration and before deploying.

New papers need only an `INSERT INTO "paper"` migration. The site shows them within five minutes. Take `max_mark` from the cover of the question paper or the grade threshold document, never from a similar paper, and add it to the [evidence](evidence/paper-max-marks.md), which `MigrationTest` compares with the catalogue.

## Back up and restore

In production, create a Neon branch before each migration. A branch is a copy that later changes do not touch. To go back, point both applications at the branch (`DATABASE_URL` and `SPRING_DATASOURCE_URL`). Anything saved after the backup is not in it, so prefer a new migration that corrects the problem.

For a local database, use the PostgreSQL 17 tools. A dump holds personal data and password hashes: keep it out of the repository.

```bash
pg_dump --format=custom --file=backup.dump cs_revision
createdb cs_revision_restored
pg_restore --no-owner --exit-on-error --dbname=cs_revision_restored backup.dump
```

## Databases that Prisma built

Such a database already contains everything in V1, so V1 must not run on it. Record that once with a baseline:

```bash
./mvnw flyway:baseline "-Dflyway.configFiles=.env.flyway"
```

Before the baseline, `beforeBaseline.sql` compares the tables, constraints, indexes, enums, papers and Prisma migration history with version 1. If anything differs, it lists the differences and changes nothing. Fix the cause; do not skip the check. `migrate` also refuses a database that has tables but no baseline.

A local test database can be deleted and created again instead.

## Hand over production

Do this once. The owner of the database runs it.

1. In Neon, create a branch of production named `before-flyway`. This is the backup, so do not change it.
2. Create a second branch named `flyway-rehearsal`.
3. Put the rehearsal branch's connection in `backend/.env.flyway`. Use the direct host, without `-pooler`, because Flyway holds a lock on its connection:
   ```properties
   flyway.url=jdbc:postgresql://HOST/DATABASE?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
   flyway.user=USER
   flyway.password=PASSWORD
   ```
4. Run `flyway:baseline`, `flyway:migrate`, `flyway:validate` and `flyway:info`. Expect "Successfully baselined schema with version: 1", then "No migration necessary".
5. Change the file to the production host and repeat step 4.
6. Open the live site, sign in and check the saved papers.
7. Delete `backend/.env.flyway` and the rehearsal branch. Keep `before-flyway` until the next migration has run safely.

The baseline only adds the table `flyway_schema_history`. To undo it before any later migration has run, drop that table. The Next.js app does not use it.
