-- Progress now lives in "user_paper". Apply this only after the version whose
-- Prisma schema no longer has these columns is live: older versions read them.
ALTER TABLE "user" DROP COLUMN "todoPastPapers",
DROP COLUMN "completedPastPapers";
