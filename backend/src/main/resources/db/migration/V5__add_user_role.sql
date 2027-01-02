-- Whether an account teaches or learns. Accounts without a row have not chosen.
CREATE TABLE "user_role" (
    "user_id" TEXT PRIMARY KEY REFERENCES "user" ("id") ON DELETE CASCADE,
    "role" TEXT NOT NULL CHECK ("role" IN ('TEACHER', 'STUDENT')),
    "chosen_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp()
);
