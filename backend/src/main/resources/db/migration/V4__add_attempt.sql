-- One row for each time a student did a paper and recorded the marks.
-- A paper with attempts counts as completed, even without a row in "user_paper".
CREATE TABLE "attempt" (
    "user_id" TEXT NOT NULL REFERENCES "user" ("id") ON DELETE CASCADE,
    -- Chosen by the browser, so that sending a form twice saves it once.
    "id" UUID NOT NULL,
    "paper_id" TEXT NOT NULL REFERENCES "paper" ("id") ON DELETE RESTRICT,
    -- The API also checks it against the maximum mark of the paper.
    "marks" INTEGER NOT NULL CHECK ("marks" >= 0),
    -- The student's own calendar date.
    "attempted_on" DATE NOT NULL,
    "created_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp(),

    PRIMARY KEY ("user_id", "id")
);

CREATE INDEX "attempt_history" ON "attempt"
    ("user_id", "paper_id", "attempted_on" DESC, "created_at" DESC, "id" DESC);
