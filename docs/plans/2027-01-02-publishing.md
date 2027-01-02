# 3. Implement catalogue import and publishing

[Product spec](../specs/2027-01-02-publishing.md) · [Previous](2027-01-02-search.md) · [Release sequence](2027-01-02-roadmap.md)

**High difficulty.** Build last. The command needs the verified max_mark constraint, working search and browse, and stable PDF URL rules. The main engineering challenge is ensuring a preview stays trustworthy across file changes, network failures and concurrent publishers.

## P1. Define the batch format and pure validation

- [ ] Keep ordered, append-only files in catalogue/batches/ with a sortable unique sequence and descriptive name. Store source citations next to each batch outside the CSV. Keep the Flyway baseline out of these files. Record the last catalogue migration at cutover.
- [ ] Build a Java command in the backend package com.csrevision.catalogue with its own non-web entry point and explicit JDBC configuration. Package a separate runnable artifact or Maven execution so the normal API jar still starts unchanged. No HTTP endpoint, automatic Flyway execution or default connection fallback. Use the JDK HTTP client and existing PostgreSQL driver. Ask before introducing any dependency.
- [ ] Accept the [two-column format](../specs/2027-01-02-publishing.md) as a strict subset of CSV. Allow LF or CRLF and one final newline. Reject quoted fields, extra commas, blank records, surrounding whitespace, empty batches and malformed UTF-8 with line numbers. Both fields are simple ASCII tokens. Parse positive decimal integers within PostgreSQL integer bounds. Mark all occurrences of duplicate IDs invalid.
- [ ] Match the whole ID against (0478|9618)_([sw])([0-9]{2})_qp_([1-4])([1-3]). Map 0478 to IGCSE components 1–2, 9618 to A_LEVEL components 1–4, s to MAY_JUNE, w to OCT_NOV and YY to 2000 + YY. Reject unsupported combinations and mark scheme IDs. Preserve leading zeros. Cross-check every baseline ID against the existing database tuple and the frontend's generated URLs.
- [ ] Load matching rows by ID and by unique (program, year, season, component, variant) tuple in bulk. Compare all fields including max_mark. Never silently ignore a conflict. Separate parsing, comparison, link checking and reporting so tests can exercise them without a live database or provider.

## P2. Produce a reproducible preview

Proposed command surface from the repository root after packaging, with a local target for rehearsal:

    java -jar backend/target/catalogue.jar preview --target local --file catalogue/batches/0001-series.csv --report preview.json
    java -jar backend/target/catalogue.jar publish --target local --file catalogue/batches/0001-series.csv --report preview.json

- [ ] Resolve named targets from private configuration with dedicated credentials. Show a non-secret target identity and require a match with the connected database. Never pass passwords on the command line. Keep generated reports ignored and free of credentials.
- [ ] Derive HTTPS URLs from validated IDs only. Match the hard-coded host, encoded subject folders, series folder and qp/ms filenames in frontend/lib/paper-utils.ts. Share golden URL fixtures with the frontend. Never accept a URL from the CSV.
- [ ] Use bounded streaming GET requests, short connection and overall timeouts, limited concurrency and a small response prefix. Accept 200 or 206 only with a PDF signature and compatible content type. Reject HTML error pages, empty bodies and redirects outside the approved HTTPS origin. Restrict redirect count and close streams. Check both resources independently. Record per-link diagnostics including 404, rate limiting and timeouts. Keep all network access outside write transactions.
- [ ] Produce a human table and machine-readable report containing format version, SHA-256 of the exact file bytes, target identity, derived row values, existing-state classification, check times, outcomes and counts. Exit nonzero for invalid input, unreachable resources or database failures. Make preview use a read-only transaction for database comparisons. Recompute facts on publish, never trust edited report contents.

## P3. Isolate permissions and commit atomically

- [ ] Add backend/database/catalogue-role.sql and provisioning steps in docs/deployment.md following api-role.sql. The owner grants a dedicated non-owner login schema usage and SELECT, INSERT on paper only. Review inherited and PUBLIC privileges. Deny updates, deletes, truncation, DDL, auth tables, user_paper and attempts. Keep publisher credentials out of Vercel and the Render API. Test the actual restricted roles including denied paper writes for cs_revision_api.
- [ ] Publish reads the file once into bounded memory, verifies digest and target, parses again and repeats link checks. Refuse invalid reports or failed checks. Use those same immutable input bytes throughout. Do not hold database locks while waiting for HTTP.
- [ ] Begin one transaction, acquire a transaction-level advisory lock common to all catalogue publishers, then re-read matching rows under READ COMMITTED. Compare with preview. Accept an expected new row now present only when all values match exactly, allowing a concurrent identical publish or replay. Stop on any other drift, including a vanished unchanged row.
- [ ] Insert only missing rows in deterministic ID order with bound parameters. Keep both database uniqueness constraints as the final guard against other writers. On any error roll back the whole batch, report the offending row where available and require a fresh preview. Never issue UPDATE, DELETE or an unconditional conflict-ignore. Commit before reporting success. Print a concise result with digest and counts for the release record.

## P4. Reproduce the catalogue and retire routine seed migrations

- [ ] Rehearse against a disposable database migrated through the final historical seed. Test preview, publish and a second publish, compare exact rows, then confirm browse, ranked search, PDF hrefs and a scored attempt on an imported paper. Compare existing progress and attempts before and after.
- [ ] Use protected, reviewed Git history as the batch ledger. Each production release records the published sequence and digest in its release evidence. Track pending merged batches separately from confirmed publication. To rebuild production-equivalent data, migrate then replay through the confirmed sequence. For PR tests include the proposed batch. Block changes to released batch bytes in CI.
- [ ] Provide an offline test-only replay harness using the same parser, comparison and transaction code with a local PDF fixture server. Restrict it to disposable loopback test databases and test sources. Production CLI has no skip-check flag. Run it after Flyway and before full-stack catalogue tests. Keep Flyway baseline tests independent of later batches. Update frontend/tests/e2e/baseline via the README snapshot command and review each added URL. Keep normal CI independent of third-party uptime.
- [ ] In one cutover PR update AGENTS.md, README, docs/architecture.md, docs/database-migrations.md and docs/deployment.md with the new rule, commands, grants, recovery and fresh setup. Leave applied SQL and baseline checks untouched. Switch only after owner approval of the rehearsal. Until then continue using Flyway for additions.
- [ ] For each live batch review the diff, source evidence and preview, merge through a PR, then have the maintainer preview the merged bytes against the intended target and explicitly publish. Verify counts and both application paths after cache refresh. If interrupted, preview the same bytes again before deciding whether anything remains.

## P5. Failure tests and rollback

- [ ] Unit-test file format, metadata decoding, ID/tuple collisions, conflicting maxima and report tampering. Simulate valid PDF, HTML with status 200, missing scheme, redirect, slow response and provider outage. Assert both URLs checked and no writes on failure.
- [ ] Integration-test read-only preview, unchanged replay, a changed file or target, denied privileges, two concurrent identical batches, conflicting overlapping batches, and a forced failure after the first insert. Verify persisted counts from another connection and no partial commits.
- [ ] Run the [shared checks](2027-01-02-roadmap.md). Keep before/after report samples, denied-operation assertions and concurrent-run evidence. If publishing must stop, disable the publisher login and keep serving existing data. A committed bad row requires an owner-reviewed forward repair and a matching rebuild strategy for the affected batch. Never delete a referenced paper or rewrite an applied migration.

P1 fixtures and role provisioning tests can progress independently. P2 and P3 converge on one tested comparison routine. P4 depends on both and on passing P5 failure tests before activating the new rule.
