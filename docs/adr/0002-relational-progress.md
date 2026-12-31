# ADR 0002: Store progress in relational tables

- **Status:** Accepted
- **Date:** 2026-12-31

## Context

Progress was stored as two string arrays on `User`. They could not hold dates or scores, the database could not check that a paper exists, and simultaneous updates could overwrite each other.

## Options

1. **`UserPaper` only**, with the catalogue in code. Least work, but nothing guarantees that a paper exists.
2. **`Paper` and `UserPaper`.** Enforced relationships and simple statistics in SQL.
3. **Option 2 plus an `Attempt` table.** Score history, for a feature that does not exist yet.

## Decision

Option 2. One row per user and paper, so a paper cannot be both to-do and completed. The catalogue is inserted by migrations.

## Consequences

- Scores can be added as a column, and attempts later as one more table.
- Until the past papers page reads from the database, new papers go in both `lib/papers-data.ts` and a migration. A test fails if they differ.
- Completion dates from before this change are unknown and stay empty.
- The old columns were dropped by the `drop_old_progress_columns` migration once the copied data was confirmed.
