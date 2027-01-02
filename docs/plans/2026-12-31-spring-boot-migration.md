# Plan for migrating CS Revision Hub to Spring Boot

**Proposed against main at 0b1dc46 (PR #10).** The migration is complete when the current Next.js app runs against a Spring Boot API and the existing Neon PostgreSQL database, a fresh checkout can start both services, and installation, builds, tests and deployments work without Prisma. Score tracking, ranked search, catalogue imports and recommendations come afterwards.

**Status:** done. The live site has used the API for papers and progress since 2027-01-02, and nothing uses Prisma. Not done: a separate API for previews, and a measured start time on Render.

**Change to steps 4 to 6:** there is no temporary switch between the old and new code. None of these steps changes a table, and both versions follow the same rules, so the way back is to redeploy the previous version of the site.

## Service boundaries

Keep one repository. Add a single Java 21 application in `backend/` with a Maven wrapper, Spring Web, Spring Security, Spring JDBC, the PostgreSQL driver and Flyway with PostgreSQL support. Use explicit SQL for the existing quoted column names, PostgreSQL enums and conditional progress updates. Organize Java code by feature under `papers` and `progress`, with shared security configuration. The Next.js project is in `frontend/`. Paths such as `lib/auth.ts` in this plan are relative to it.

| Owner | Responsibilities | Database access |
| --- | --- | --- |
| Next.js | Existing pages, navigation, session-aware rendering and Server Actions. A server-only HTTP client calls Spring. | No catalogue or progress credentials |
| Better Auth in Next.js | Existing sign-in routes, cookies, email/password, OAuth, account linking, rate limits and issuing short-lived API tokens | A restricted PostgreSQL pool for `user`, `account`, `session`, `verification`, `rateLimit` and signing keys |
| Spring Boot | Paper metadata, progress queries and mutations, authorization and transactions | A runtime role with read access to `paper` and read/write access to `user_paper` |
| Flyway | All future schema and catalogue changes, including auth tables | Separate migration role used by an explicit release step |

The one remaining Node database connection belongs to Better Auth. Its [PostgreSQL adapter](https://better-auth.com/docs/adapters/postgresql) can replace Prisma while keeping existing credentials, sessions and callback URLs. Moving authentication into Java would require a separate identity migration. Retain database foreign keys across the ownership boundary.

## Contracts to preserve

Keep browser URLs and Server Action signatures stable. Define the following internal REST contract in a checked-in OpenAPI document during implementation. Require HTTPS outside local development.

| Endpoint | Result and behavior |
| --- | --- |
| `GET /api/v1/papers?program=igcse` | Public catalogue for one program. Return ID, program, year, season, component and variant in a documented order. Support `a-level` too. |
| `GET /api/v1/me/progress` | Return `{ todo: string[], completed: string[] }`. Sort by `"completedAt" ASC NULLS FIRST, "createdAt" ASC`. Preserve unknown historical completion dates. |
| `PUT /api/v1/me/progress/{paperId}/todo` | Insert TODO on conflict do nothing. An already completed paper stays completed. |
| `PUT /api/v1/me/progress/{paperId}/completed` | Insert COMPLETED or update only a TODO row in one atomic upsert. Keep the original creation time. Repeats preserve the first completion time, including a legacy null. |
| `DELETE /api/v1/me/progress/{paperId}/todo` and `…/completed` | Delete only the matching user's row in that status. Missing or mismatched rows are successful no-ops. |

Return 204 for successful writes. Return 400 for malformed requests, 401 for missing or invalid authentication, 403 for denied access and 404 for unknown papers on PUT. Map errors to the current UI messages. Keep current validation in Server Actions and enforce it independently in Spring. Derive the user ID solely from the verified token subject. Scope every progress query by that ID.

## Implementation sequence

Each numbered change should be independently reviewable and deployable. Keep the current application working between changes. Confirm new dependencies per [AGENTS.md](../../AGENTS.md) before implementation.

### 1. Capture the existing behavior

- Run lint, Vitest, the production build and Playwright on the base revision. Record the static route list and current paper ordering. Extend coverage for any missing cases below before switching implementations.
- Prepare a disposable PostgreSQL 17 upgrade fixture using the five existing migrations through `20261231160000_drop_old_progress_columns`. Use synthetic accounts created through the old auth flow. Include a valid session, an expired session, a linked provider, two users with overlapping papers, TODO rows and completed rows with known and unknown dates. Keep test credentials and cookies out of logs and committed fixtures.
- Capture expected list responses and compare every paper ID, metadata field, question paper URL and mark scheme URL with the current catalogue. Include grade thresholds, profile links, invalid programs, default series and invalid series fallback. Preserve program tabs and the existing series query parameter.

### 2. Establish Spring and hand migration ownership to Flyway

- Choose the host for the Spring service before writing its container image or deployment configuration, and record the decision in an ADR. Prefer a region in or near Frankfurt, because the Next.js functions run in `fra1` and Neon in `eu-central-1`, and every progress request will cross between all three. Compare:
  - behavior when idle: whether the service stops, and the measured time to the first response afterwards
  - memory limits against the running application's actual use
  - monthly cost, HTTPS, secret storage, health checks and rollback
  - a separate staging service for previews
- Add a health endpoint and a database readiness check. Add a local start script and a container image. Pin a supported Spring Boot release and compatible dependencies. Configure bounded connection pools, UTC timestamp handling, connect/query timeouts and TLS for Neon. Document server-only configuration in examples with placeholders.
- Freeze Prisma migration changes at the verified cutoff. Build `backend/src/main/resources/db/migration/V1__existing_schema.sql` from a clean database at that revision. Include final tables, enum types, quoted identifiers, indexes, foreign keys, delete rules, TODO date check and all 210 catalogue rows. Exclude personal data, credentials and migration metadata. Preserve the original SQL files unchanged as a read-only archive outside Flyway's scan path.
- **Empty database** — apply V1 onward. Compare the schema and catalogue against the legacy fixture, excluding migration bookkeeping. Check that timestamps and required fields previously supplied by Prisma are supplied by the new writers.
- **Existing database** — inspect migration history, actual schema and catalogue first. Stop on missing migrations, drift or unexpected data. After a tested backup, explicitly baseline at version 1 once, then apply only V2 onward. Keep the existing Prisma history table for audit. Never run V1 against a populated database. Disable automatic baselining and startup migrations. Use Flyway as the sole migration runner after handoff.
- Rehearse both paths on isolated local databases. Verify Flyway validation, a second migration run with no changes, and unchanged account, session and progress rows. Run the old app against the upgraded fixture too. Retain a reproducible legacy fixture after removing Prisma from tooling.

### 3. Connect authenticated requests

This is the riskiest step, because a mistake can sign users out or lock them out. Deliver it as two pull requests, and deploy and check the first before starting the second. A sign-in failure then points to one change.

**3a. Replace the Better Auth database adapter**

- Switch `lib/auth.ts` to Better Auth's shared `pg` pool using the existing table and field names. Keep the auth version, secret, origin, cookie configuration, provider IDs, callbacks, name limit and database-backed rate limits stable. Verify existing password hashes, timestamps, account links and rate-limit counters work through the new adapter.
- Prove that a pre-switch session still opens the same profile, sign-out invalidates it, existing password login works and an expired session is rejected. Check Google and GitHub login and linking with dedicated staging credentials. CI uses isolated fixtures for provider responses.
- Keep Prisma for progress queries until step 4. Roll back by redeploying the previous version; this change alters no tables.

**3b. Issue and verify API tokens**

- Add the [Better Auth JWT plugin](https://better-auth.com/docs/plugins/jwt) and its signing-key table via an additive V2 Flyway migration. Configure an explicit issuer, API-specific audience, short lifetime and a signing algorithm supported by both services. Limit claims to the existing user ID and required token metadata.
- Use the incoming validated session in Next.js server code to obtain an API token. Send it only to the configured Spring origin as a bearer token. Keep it out of page props, browser storage, caches and logs. Check plugin response headers and token endpoints for unintended browser exposure.
- Configure [Spring Security](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html) with a fixed trusted JWKS URL, allowed algorithm, issuer, audience, expiry and nonempty subject validation. Test key rotation and rejection of invalid tokens. Keep private responses uncached. After sign-out the app must stop issuing requests for that session. A previously issued token can remain valid until expiry, so keep its lifetime short and test that boundary.
- Repeat the session and sign-in checks from 3a after adding the plugin.

### 4. Move progress to Spring

- Implement the progress contract with parameterized queries and PostgreSQL integration tests. Preserve the composite primary key, status enum, cascade on user deletion and restriction on deleting referenced papers. Exercise parallel adds and completions, wrong-list removal, duplicate requests and cross-user isolation.
- Replace the internals of `lib/progress.ts` with the typed server-only client. Update callers so credentials come from the request. Keep `lib/session.ts` request-scoped, retain Server Action checks and revalidate both profile and paper pages after successful writes.
- Compare old and new reads against identical fixture data. Switch reads and writes together behind a temporary server-side setting. Use one writer per request. On timeout report failure and refresh state before retrying. Never turn a failed read into an empty list or retry a failed write through the old code path.

### 5. Move the catalogue and preserve rendering

- Serve the paper table through the public API. Reconstruct filenames from IDs only after proving exact parity with every existing pair. Store explicit filenames in an additive migration if exceptions exist. Preserve series ordering and paper ordering explicitly. Keep external PDF URL generation in the existing tested helpers.
- Replace runtime imports of `lib/papers-data.ts` and synchronous catalogue lookups, including profile links and action validation. Keep a reference snapshot for parity tests. Use the database as the canonical catalogue and document how future migrations invalidate public caches.
- Keep `/`, `/books`, `/syllabus`, `/revision-notes` and `/past-papers` static. Keep the navbar session lookup in the browser. Keep `/auth`, `/profile` and `/past-papers/[program]` dynamic. Verify server-rendered HTML, signed-out browsing, refresh after mutations and the absence of private data in shared caches. Cache only public metadata. Test cold starts and API outages with a recoverable error state.

### 6. Remove Prisma and make the full stack reproducible

- In `tests/e2e/past-papers-html.spec.ts`, set up progress through the signed-in browser before fetching the raw HTML. Preserve the assertion that progress is present before hydration.
- Move the database assertions from `tests/e2e/progress.spec.ts` into Java integration tests or local-only SQL fixtures before removing their Prisma imports. Keep browser coverage for sign-up, rate limiting, sign-out, filtering and the full save/complete/remove flow. Add two-account browser isolation and stale-session checks.
- Replace Playwright's Prisma startup command with a local-only test launcher. Validate both services' database targets before migrating or inserting fixtures. Start disposable PostgreSQL, migrate, start Spring, wait for readiness, then start the Next production build and run Chromium. Keep test ports, origins and signing-key discovery consistent. Tear down owned processes on failure.
- Update GitHub Actions to run Java verification, fresh-install and upgrade checks, npm lint/unit/build and full-stack Playwright. Use the existing PostgreSQL service and no production secrets. Ensure the frontend builds without a live API. Test the same sequence on a clean checkout.
- After the rollback window, remove the temporary switch, old data access, `lib/prisma.ts`, active Prisma schema, CLI/client dependencies, generation hook and obsolete configuration. Regenerate the lockfile. Check tracked source, scripts and CI for remaining executable Prisma references. Keep historical migration records.
- Update README, architecture, ADRs, contributor and agent instructions, environment examples and deployment commands. Include exact local setup, test, migration, backup and restore steps. Document preview isolation and the host's measured cold-start behavior and operating cost.

## Release and rollback

1. Rehearse the complete upgrade and rollback locally with synthetic data. Use a separate staging service and database for previews. Keep production credentials out of previews and CI.
2. Have the database owner verify a restorable backup, target database, schema cutoff and catalogue parity before the explicit production handoff. Record migration versions and aggregate counts. Apply only compatible additions while the previous build may still serve traffic.
3. Deploy Spring first and verify readiness. Roll out the auth adapter, API tokens, progress and catalogue changes in order. Check sign-in failures, API errors, latency and connection usage after each step. Compare existing saved lists through authorized read-only checks. Stop on any unexplained mismatch.
4. On regression, revert the affected app release or switch back to the previous writer. Keep compatible tables and data in place. Keep Flyway in charge of migrations. Reconcile any affected writes before reopening traffic. Reserve restore for confirmed data loss under a separate recovery decision.
5. Remove fallback code only after the production checks pass and rollback has been rehearsed. Retain the last compatible deployable artifacts.

## Ready for the next feature

The release passes when both database paths produce the same application schema, existing users retain access and ordered progress, all CI jobs pass without Prisma, and the deployed app passes the route and authentication checks. Record the evidence in the release PR. Then add attempt history as a separate Spring feature with its own Flyway migration, authenticated endpoints and retry-safety tests.

Migration references — [Flyway baseline](https://documentation.red-gate.com/flyway/reference/commands/baseline) and [Spring Boot database initialization](https://docs.spring.io/spring-boot/how-to/data-initialization.html).
