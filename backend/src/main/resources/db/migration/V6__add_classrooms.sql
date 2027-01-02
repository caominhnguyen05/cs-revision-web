-- A teacher's classrooms, what each teaches and who is in it. The join code and
-- token are the two ways a student is invited.
CREATE TABLE "classroom" (
    "id" UUID PRIMARY KEY,
    "teacher_id" TEXT NOT NULL REFERENCES "user" ("id") ON DELETE CASCADE,
    "name" TEXT NOT NULL,
    "join_code" TEXT NOT NULL UNIQUE CHECK ("join_code" ~ '^[A-HJKMNP-Z2-9]{8}$'),
    "join_token" TEXT NOT NULL UNIQUE,
    "created_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp()
);
CREATE INDEX "classroom_teacher" ON "classroom" ("teacher_id");

CREATE TABLE "classroom_subject" (
    "classroom_id" UUID NOT NULL REFERENCES "classroom" ("id") ON DELETE CASCADE,
    "subject" TEXT NOT NULL CHECK ("subject" IN ('CS_IGCSE', 'CS_A_LEVEL', 'MATHS_A_LEVEL')),
    PRIMARY KEY ("classroom_id", "subject")
);

CREATE TABLE "classroom_student" (
    "classroom_id" UUID NOT NULL REFERENCES "classroom" ("id") ON DELETE CASCADE,
    "student_id" TEXT NOT NULL REFERENCES "user" ("id") ON DELETE CASCADE,
    "joined_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp(),
    PRIMARY KEY ("classroom_id", "student_id")
);
CREATE INDEX "classroom_student_student" ON "classroom_student" ("student_id");
