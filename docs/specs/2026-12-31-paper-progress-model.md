# Relational model for papers and progress

- **Status:** Draft, awaiting approval
- **Date:** 2026-12-31

## Why

Progress is stored as two string arrays on `User` (`todoPastPapers`, `completedPastPapers`). They cannot hold a score or a date, the database cannot check that a paper exists, and simultaneous updates can overwrite each other because each change rewrites a whole list.

A relational model fixes this and is the base for score tracking and progress analytics.

## Goals

- Store the paper catalogue and each user's progress in tables with enforced relationships
- Keep all existing progress
- Record when a paper is completed
- Make each change a small, safe write

## Non-goals

- Entering scores, or recording several attempts at one paper
- New screens or statistics
- Reading the paper list from the database on the past papers page; this comes with the server-rendering work
- Moving files into `src/`

This change fails if any user loses progress, or if a paper can appear in both lists.

## Approaches considered

| Approach | For | Against |
|---|---|---|
| A. `UserPaper` only, catalogue stays in code | Least work | No check that a paper exists; statistics must parse IDs |
| **B. `Paper` and `UserPaper`** (chosen) | Enforced relationships; statistics in plain SQL | The catalogue must be kept in the database |
| C. B plus `Attempt` | Score history per paper | Complexity for a feature that does not exist yet |

B was chosen because it supports one score per paper with a new column, and C can be added later as one more table.

## Data model

```prisma
enum ExamProgram {
  A_LEVEL
  IGCSE
}

enum ExamSeason {
  MAY_JUNE
  OCT_NOV
}

enum PaperStatus {
  TODO
  COMPLETED
}

model Paper {
  id        String      @id // for example 0478_s24_qp_11
  program   ExamProgram
  year      Int
  season    ExamSeason
  component Int // 1 in "Paper 12"
  variant   Int // 2 in "Paper 12"
  progress  UserPaper[]

  @@unique([program, year, season, component, variant])
  @@map("paper")
}

model UserPaper {
  userId      String
  paperId     String
  status      PaperStatus
  createdAt   DateTime    @default(now())
  completedAt DateTime?
  user        User        @relation(fields: [userId], references: [id], onDelete: Cascade)
  paper       Paper       @relation(fields: [paperId], references: [id], onDelete: Restrict)

  @@id([userId, paperId])
  @@map("user_paper")
}
```

- **Paper ID:** keeps the existing text ID. It is unique, stable and already stored for every user. The mark scheme name and URLs are still derived from it in code.
- **One row per user and paper:** the primary key makes it impossible for a paper to be in both lists.
- **Deletes:** deleting a user removes their progress. A paper with progress cannot be deleted.
- **Check constraint:** a `TODO` row must have no `completedAt`. Prisma cannot express this, so it is written in the migration SQL.

## Behaviour

`getPastPaperLists` returns the same `{ todo, completed }` shape, so the screens do not change.

| Action | Result |
|---|---|
| Add to to-do | Creates a `TODO` row. Does nothing if the paper is already to-do or completed |
| Complete | Sets `COMPLETED` and the current time, creating the row if needed. Completing twice keeps the first time |
| Remove from to-do | Deletes the row only if it is `TODO` |
| Unmark completed | Deletes the row only if it is `COMPLETED`, as today |

To-do papers are listed by `createdAt`. Completed papers are listed by `completedAt`, with unknown dates first, then by `createdAt`.

Actions still check the session and validate the paper ID. Database queries move out of the actions into `lib/progress.ts`.

The **View Paper** button in the to-do list currently points to a page that no longer exists. It will use the same URL builder as the past papers page.

## Catalogue

`lib/papers-data.ts` stays the list used by the screens. The migration inserts the same 210 papers into `Paper`.

New papers are added to the file and inserted by a new migration, so the catalogue ships through the same reviewed process as schema changes and needs no extra script. An automated test fails if the file and the table differ. The file is removed when the past papers page reads from the database.

## Migrating existing data

One migration, applied as a single transaction:

1. Create the types and tables.
2. Insert the catalogue.
3. Copy the arrays into `UserPaper`. If a paper is in both lists, completed wins.

- An unknown paper ID stops the migration with an error, so nothing is dropped silently.
- `completedAt` stays empty for copied papers, because the real date is unknown. Statistics must treat it as unknown.
- `createdAt` is the migration time, offset by list position to keep the current order.

On 2026-12-31, production had 3 users, 5 to-do and 12 completed entries, with no unknown, duplicate or conflicting IDs.

## Rollout

1. Create a Neon branch of production as a backup.
2. Apply the migration. The live version keeps using the old columns.
3. Merge and deploy straight away.
4. Compare the old columns with the new table, and correct any change made between steps 2 and 3.
5. After at least one week without problems, drop the old columns in a separate pull request.

**Rollback:** redeploy the previous version, which still reads the old columns. Changes made after step 3 would not appear in it.

## Testing

- **Migration rehearsal** on a temporary database: apply the old migrations, add users with sample lists including a paper in both, apply the new one and compare. Also confirm that an unknown ID stops it with no partial changes.
- **End-to-end:** the existing tests must pass unchanged. New tests cover the View Paper link, adding a completed paper, completing twice, and simultaneous changes to different papers.
- **Catalogue:** the file and the `Paper` table match.

## Left to the implementer

Exact query style, test file layout, and how the catalogue SQL is generated. An ADR for this decision and an updated `docs/architecture.md` are part of the change.
