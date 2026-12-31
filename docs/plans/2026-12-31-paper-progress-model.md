# Plan: relational paper progress model

Implements [the approved design](../specs/2026-12-31-paper-progress-model.md). Each task ends with passing tests.

## Constraints

- Old `User` columns stay in place and are not written any more
- `getPastPaperLists` keeps returning `{ todo: string[]; completed: string[] }`
- Tests never connect to a remote database

## Tasks

1. **Schema and migration** (`prisma/schema.prisma`, `prisma/migrations/20261231150000_add_paper_progress`)
   - Add `Paper`, `UserPaper`, the enums and the check constraint; insert 210 papers; copy the arrays
   - Proof: rehearsal from the previous migrations keeps every entry and its order, completed wins over to-do, and an unknown ID leaves the database unchanged
2. **Progress module** (`lib/progress.ts`, `tests/e2e/progress.spec.ts`)
   - `getPaperLists(userId)`, `addTodo`, `complete`, `removeTodo`, `removeCompleted` (each `(userId, paperId) => Promise<void>`)
   - Proof: tests for each rule in the design, simultaneous changes, separate users, and catalogue parity
3. **Server actions** (`lib/actions/paper-actions.ts`)
   - Keep the session and input checks; delegate to the progress module
   - Proof: existing end-to-end tests pass unchanged
4. **View Paper link** (`lib/paper-utils.ts`, `app/profile/todo-papers-tab.tsx`)
   - `getQuestionPaperUrl(paperId: string): string | null`
   - Proof: unit test for both programs and an end-to-end check of the link
5. **Documentation:** ADR 0002, `docs/architecture.md`, `README.md`, `AGENTS.md`

## Checking production after deployment

Run this straight after deployment, before new changes are made. No rows means that the copy is complete.

```sql
WITH old AS (
  SELECT u."id" AS "userId", p AS "paperId", 'COMPLETED' AS status
  FROM "user" u, unnest(u."completedPastPapers") p
  UNION
  SELECT u."id", p, 'TODO'
  FROM "user" u, unnest(u."todoPastPapers") p
  WHERE NOT p = ANY (coalesce(u."completedPastPapers", '{}'))
), new AS (
  SELECT "userId", "paperId", status::text FROM "user_paper"
)
SELECT 'only in old columns' AS difference, * FROM (SELECT * FROM old EXCEPT SELECT * FROM new) a
UNION ALL
SELECT 'only in new table', * FROM (SELECT * FROM new EXCEPT SELECT * FROM old) b;
```
