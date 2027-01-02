-- What the API may do in the database: read papers, read and change progress,
-- attempts and classrooms, and save a role once. Of an account it sees only the
-- ID and name. It cannot see sessions or signing keys.
-- ApiTest runs all API tests with these permissions.
-- Run it as the database owner, after creating the role and again whenever it
-- changes: see docs/deployment.md.
-- It is not a migration, because local databases do not need the role.
GRANT USAGE ON SCHEMA public TO cs_revision_api;
GRANT SELECT ON "paper" TO cs_revision_api;
GRANT SELECT, INSERT, UPDATE, DELETE ON "user_paper" TO cs_revision_api;
GRANT SELECT, DELETE ON "attempt" TO cs_revision_api;
-- The database sets "created_at". An attempt never moves to another paper or user.
GRANT INSERT ("user_id", "id", "paper_id", "marks", "attempted_on") ON "attempt" TO cs_revision_api;
GRANT UPDATE ("marks", "attempted_on") ON "attempt" TO cs_revision_api;
-- A role is permanent, so there is no UPDATE or DELETE.
GRANT SELECT ON "user_role" TO cs_revision_api;
GRANT INSERT ("user_id", "role") ON "user_role" TO cs_revision_api;
-- Names shown in classrooms. Not emails or anything else.
GRANT SELECT ("id", "name") ON "user" TO cs_revision_api;
GRANT SELECT, INSERT, DELETE ON "classroom", "classroom_subject", "classroom_student" TO cs_revision_api;
-- A classroom never moves to another teacher. This also lets the API lock one.
GRANT UPDATE ("name", "join_code", "join_token") ON "classroom" TO cs_revision_api;
