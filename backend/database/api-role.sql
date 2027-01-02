-- What the API may do in the database: read papers, read and change progress and
-- attempts, and save a role once. It cannot see accounts, sessions or signing
-- keys.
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
