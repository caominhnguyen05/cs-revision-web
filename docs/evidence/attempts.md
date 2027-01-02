# Attempt history: evidence

Collected on 2 January 2027 on a Windows 11 laptop with PostgreSQL 17, for the [attempts release](../plans/2027-01-02-attempts.md). Everything except the [production release](#production-release) ran locally.

## Test results

| Suite | Result |
|---|---|
| API (`./mvnw verify`) | 153 passed |
| Site, unit (`npm test`) | 53 passed |
| Site and API, end to end (`npm run test:e2e`) | 63 passed |

The end-to-end tests ran with five browsers at once (`--workers=5`). With ten, four tests reached their time limits because the laptop was overloaded.

## Saving once when the answer is lost

```mermaid
sequenceDiagram
  participant B as Browser
  participant N as Next.js
  participant S as Spring Boot
  participant D as PostgreSQL
  B->>B: create a UUID and keep it in the tab
  B->>N: save (UUID, paper, marks, date)
  N->>S: PUT /attempts/UUID
  S->>D: BEGIN, lock this student and paper
  S->>D: INSERT ... ON CONFLICT DO NOTHING
  S->>D: remove the to-do entry
  S->>D: COMMIT (releases the lock)
  S--xN: the answer is lost
  N-->>B: "We could not confirm"
  B->>N: try again with the same UUID
  N->>S: PUT /attempts/UUID
  S->>D: the same attempt exists: change nothing
  S-->>B: 200, saved
```

`api-outage.spec.ts` does this with a proxy that passes the request on and never answers.

## Do the tests notice a mistake?

Each protection was removed in a temporary copy, and the tests were run again.

| Removed | Test that failed |
|---|---|
| The advisory lock | `aPaperIsNeverTodoAndAttemptedWhenBothAreSavedAtOnce` |
| The transaction | `aFailureKeepsTheTodoPaperAndSavesNothing` |
| Reusing the UUID for a retry | `an attempt whose answer was lost can be saved again without a copy` |

The race tests start two requests together on separate connections, 25 times each.

## Release rehearsal

A database with the version that is live today (commit `8b82901`, migrations 1 and 2) was filled with 200 students and 4,000 saved papers. It was then migrated while the live API was answering requests.

| Check | Result |
|---|---|
| Requests to the live API during the migration | 4,002, none failed |
| Saved papers | Unchanged |
| Lists of all 200 students from the live API, after V3 and V4 and again after the grants | Identical |
| Lists of all 200 students from the new API | Identical |
| Live site's end-to-end tests, new schema, live API | 50 of 51 passed |
| Live site's end-to-end tests, new schema, new API | 50 of 51 passed |

The one failure is expected: the catalogue no longer has the two papers that [do not exist](paper-max-marks.md#papers-that-do-not-exist). The APIs used a role with only the permissions in `api-role.sql`.

**Going back:** the live API does not know attempts, so a paper that is completed only through an attempt disappears from its completed list. Nothing is lost, and it returns with the new API. Therefore go back with the site first, and keep the new API.

## Production release

Released on 2 January 2027, in this order:

1. Made a copy of the production database as a Neon branch, and checked that no student had saved the two papers that V3 removes.
2. Ran V3 and V4 with Flyway. They took 4.4 seconds. The catalogue went from 210 to 208 papers, all with a maximum mark.
3. Ran `api-role.sql`, then checked that the API's role can change attempts and cannot read accounts.
4. Checked that the live site, still without attempts, showed its pages.
5. Merged the API (#28). Once Render had deployed it, all 208 papers had a maximum mark, and private requests without a valid token got a 401.
6. Merged the site (#30), then recorded and edited attempts on the live site with a real account.

Requests were not counted during the production migration. The figure above is from the rehearsal.

## Query plans

Measured with 400,001 attempts by 2,001 students. The student in the test has 200 attempts at 50 papers.

| Query | Attempts read through | Time |
|---|---|---|
| History of one paper | `attempt_history` | 0.3 ms |
| Trends | primary key | 1.1 ms |
| To-do and completed lists | primary key | 0.6 ms |
| History, with both indexes removed | the whole table | 98.9 ms |

These are single runs with the data in memory, and each student's rows were stored together. A real database would be slower, but would read the same rows.

## Limits

- If a save got no answer and the student deletes that attempt elsewhere, trying again saves it again.
- Render's free plan sleeps. The first request can then time out, and the student has to try again.
