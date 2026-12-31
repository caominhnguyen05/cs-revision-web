-- The database as the five Prisma migrations in frontend/prisma/migrations left it.
-- Only empty databases run this file. A database that Prisma built is baselined
-- at version 1 instead: see docs/database-migrations.md.

-- Accounts and sessions, used by Better Auth.
-- "updatedAt" in "session" and "account" has no default: the writer sets it.

CREATE TABLE "user" (
    "id" TEXT NOT NULL,
    "name" TEXT NOT NULL,
    "email" TEXT NOT NULL,
    "emailVerified" BOOLEAN NOT NULL DEFAULT false,
    "image" TEXT,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "user_pkey" PRIMARY KEY ("id")
);

CREATE TABLE "session" (
    "id" TEXT NOT NULL,
    "expiresAt" TIMESTAMP(3) NOT NULL,
    "token" TEXT NOT NULL,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,
    "ipAddress" TEXT,
    "userAgent" TEXT,
    "userId" TEXT NOT NULL,

    CONSTRAINT "session_pkey" PRIMARY KEY ("id")
);

CREATE TABLE "account" (
    "id" TEXT NOT NULL,
    "accountId" TEXT NOT NULL,
    "providerId" TEXT NOT NULL,
    "userId" TEXT NOT NULL,
    "accessToken" TEXT,
    "refreshToken" TEXT,
    "idToken" TEXT,
    "accessTokenExpiresAt" TIMESTAMP(3),
    "refreshTokenExpiresAt" TIMESTAMP(3),
    "scope" TEXT,
    "password" TEXT,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "account_pkey" PRIMARY KEY ("id")
);

CREATE TABLE "verification" (
    "id" TEXT NOT NULL,
    "identifier" TEXT NOT NULL,
    "value" TEXT NOT NULL,
    "expiresAt" TIMESTAMP(3) NOT NULL,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "verification_pkey" PRIMARY KEY ("id")
);

CREATE UNIQUE INDEX "user_email_key" ON "user"("email");

CREATE UNIQUE INDEX "session_token_key" ON "session"("token");

ALTER TABLE "session" ADD CONSTRAINT "session_userId_fkey" FOREIGN KEY ("userId") REFERENCES "user"("id") ON DELETE CASCADE ON UPDATE CASCADE;

ALTER TABLE "account" ADD CONSTRAINT "account_userId_fkey" FOREIGN KEY ("userId") REFERENCES "user"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- Rate limits, used by Better Auth.

CREATE TABLE "rateLimit" (
    "id" TEXT NOT NULL,
    "key" TEXT NOT NULL,
    "count" INTEGER NOT NULL,
    "lastRequest" BIGINT NOT NULL,

    CONSTRAINT "rateLimit_pkey" PRIMARY KEY ("id")
);

CREATE UNIQUE INDEX "rateLimit_key_key" ON "rateLimit"("key");

-- Papers and progress

CREATE TYPE "ExamProgram" AS ENUM ('A_LEVEL', 'IGCSE');

CREATE TYPE "ExamSeason" AS ENUM ('MAY_JUNE', 'OCT_NOV');

CREATE TYPE "PaperStatus" AS ENUM ('TODO', 'COMPLETED');

CREATE TABLE "paper" (
    "id" TEXT NOT NULL,
    "program" "ExamProgram" NOT NULL,
    "year" INTEGER NOT NULL,
    "season" "ExamSeason" NOT NULL,
    "component" INTEGER NOT NULL,
    "variant" INTEGER NOT NULL,

    CONSTRAINT "paper_pkey" PRIMARY KEY ("id")
);

CREATE TABLE "user_paper" (
    "userId" TEXT NOT NULL,
    "paperId" TEXT NOT NULL,
    "status" "PaperStatus" NOT NULL,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "completedAt" TIMESTAMP(3),

    CONSTRAINT "user_paper_pkey" PRIMARY KEY ("userId","paperId")
);

CREATE UNIQUE INDEX "paper_program_year_season_component_variant_key" ON "paper"("program", "year", "season", "component", "variant");

ALTER TABLE "user_paper" ADD CONSTRAINT "user_paper_userId_fkey" FOREIGN KEY ("userId") REFERENCES "user"("id") ON DELETE CASCADE ON UPDATE CASCADE;

ALTER TABLE "user_paper" ADD CONSTRAINT "user_paper_paperId_fkey" FOREIGN KEY ("paperId") REFERENCES "paper"("id") ON DELETE RESTRICT ON UPDATE CASCADE;

-- "completedAt" may be empty for a completed paper: its date is unknown.
ALTER TABLE "user_paper" ADD CONSTRAINT "user_paper_todo_has_no_completed_at"
    CHECK ("status" <> 'TODO' OR "completedAt" IS NULL);

-- Catalogue: the papers in frontend/lib/papers-data.ts
INSERT INTO "paper" ("id", "program", "year", "season", "component", "variant") VALUES
    ('9618_s25_qp_11', 'A_LEVEL', 2025, 'MAY_JUNE', 1, 1),
    ('9618_s25_qp_12', 'A_LEVEL', 2025, 'MAY_JUNE', 1, 2),
    ('9618_s25_qp_13', 'A_LEVEL', 2025, 'MAY_JUNE', 1, 3),
    ('9618_s25_qp_21', 'A_LEVEL', 2025, 'MAY_JUNE', 2, 1),
    ('9618_s25_qp_22', 'A_LEVEL', 2025, 'MAY_JUNE', 2, 2),
    ('9618_s25_qp_23', 'A_LEVEL', 2025, 'MAY_JUNE', 2, 3),
    ('9618_s25_qp_31', 'A_LEVEL', 2025, 'MAY_JUNE', 3, 1),
    ('9618_s25_qp_32', 'A_LEVEL', 2025, 'MAY_JUNE', 3, 2),
    ('9618_s25_qp_33', 'A_LEVEL', 2025, 'MAY_JUNE', 3, 3),
    ('9618_s25_qp_41', 'A_LEVEL', 2025, 'MAY_JUNE', 4, 1),
    ('9618_s25_qp_42', 'A_LEVEL', 2025, 'MAY_JUNE', 4, 2),
    ('9618_s25_qp_43', 'A_LEVEL', 2025, 'MAY_JUNE', 4, 3),
    ('9618_w24_qp_11', 'A_LEVEL', 2024, 'OCT_NOV', 1, 1),
    ('9618_w24_qp_12', 'A_LEVEL', 2024, 'OCT_NOV', 1, 2),
    ('9618_w24_qp_13', 'A_LEVEL', 2024, 'OCT_NOV', 1, 3),
    ('9618_w24_qp_21', 'A_LEVEL', 2024, 'OCT_NOV', 2, 1),
    ('9618_w24_qp_22', 'A_LEVEL', 2024, 'OCT_NOV', 2, 2),
    ('9618_w24_qp_23', 'A_LEVEL', 2024, 'OCT_NOV', 2, 3),
    ('9618_w24_qp_31', 'A_LEVEL', 2024, 'OCT_NOV', 3, 1),
    ('9618_w24_qp_32', 'A_LEVEL', 2024, 'OCT_NOV', 3, 2),
    ('9618_w24_qp_33', 'A_LEVEL', 2024, 'OCT_NOV', 3, 3),
    ('9618_w24_qp_41', 'A_LEVEL', 2024, 'OCT_NOV', 4, 1),
    ('9618_w24_qp_42', 'A_LEVEL', 2024, 'OCT_NOV', 4, 2),
    ('9618_w24_qp_43', 'A_LEVEL', 2024, 'OCT_NOV', 4, 3),
    ('9618_s24_qp_11', 'A_LEVEL', 2024, 'MAY_JUNE', 1, 1),
    ('9618_s24_qp_12', 'A_LEVEL', 2024, 'MAY_JUNE', 1, 2),
    ('9618_s24_qp_13', 'A_LEVEL', 2024, 'MAY_JUNE', 1, 3),
    ('9618_s24_qp_21', 'A_LEVEL', 2024, 'MAY_JUNE', 2, 1),
    ('9618_s24_qp_22', 'A_LEVEL', 2024, 'MAY_JUNE', 2, 2),
    ('9618_s24_qp_23', 'A_LEVEL', 2024, 'MAY_JUNE', 2, 3),
    ('9618_s24_qp_31', 'A_LEVEL', 2024, 'MAY_JUNE', 3, 1),
    ('9618_s24_qp_32', 'A_LEVEL', 2024, 'MAY_JUNE', 3, 2),
    ('9618_s24_qp_33', 'A_LEVEL', 2024, 'MAY_JUNE', 3, 3),
    ('9618_s24_qp_41', 'A_LEVEL', 2024, 'MAY_JUNE', 4, 1),
    ('9618_s24_qp_42', 'A_LEVEL', 2024, 'MAY_JUNE', 4, 2),
    ('9618_s24_qp_43', 'A_LEVEL', 2024, 'MAY_JUNE', 4, 3),
    ('9618_w23_qp_11', 'A_LEVEL', 2023, 'OCT_NOV', 1, 1),
    ('9618_w23_qp_12', 'A_LEVEL', 2023, 'OCT_NOV', 1, 2),
    ('9618_w23_qp_13', 'A_LEVEL', 2023, 'OCT_NOV', 1, 3),
    ('9618_w23_qp_21', 'A_LEVEL', 2023, 'OCT_NOV', 2, 1),
    ('9618_w23_qp_22', 'A_LEVEL', 2023, 'OCT_NOV', 2, 2),
    ('9618_w23_qp_23', 'A_LEVEL', 2023, 'OCT_NOV', 2, 3),
    ('9618_w23_qp_31', 'A_LEVEL', 2023, 'OCT_NOV', 3, 1),
    ('9618_w23_qp_32', 'A_LEVEL', 2023, 'OCT_NOV', 3, 2),
    ('9618_w23_qp_33', 'A_LEVEL', 2023, 'OCT_NOV', 3, 3),
    ('9618_w23_qp_41', 'A_LEVEL', 2023, 'OCT_NOV', 4, 1),
    ('9618_w23_qp_42', 'A_LEVEL', 2023, 'OCT_NOV', 4, 2),
    ('9618_w23_qp_43', 'A_LEVEL', 2023, 'OCT_NOV', 4, 3),
    ('9618_s23_qp_11', 'A_LEVEL', 2023, 'MAY_JUNE', 1, 1),
    ('9618_s23_qp_12', 'A_LEVEL', 2023, 'MAY_JUNE', 1, 2),
    ('9618_s23_qp_13', 'A_LEVEL', 2023, 'MAY_JUNE', 1, 3),
    ('9618_s23_qp_21', 'A_LEVEL', 2023, 'MAY_JUNE', 2, 1),
    ('9618_s23_qp_22', 'A_LEVEL', 2023, 'MAY_JUNE', 2, 2),
    ('9618_s23_qp_23', 'A_LEVEL', 2023, 'MAY_JUNE', 2, 3),
    ('9618_s23_qp_31', 'A_LEVEL', 2023, 'MAY_JUNE', 3, 1),
    ('9618_s23_qp_32', 'A_LEVEL', 2023, 'MAY_JUNE', 3, 2),
    ('9618_s23_qp_33', 'A_LEVEL', 2023, 'MAY_JUNE', 3, 3),
    ('9618_s23_qp_41', 'A_LEVEL', 2023, 'MAY_JUNE', 4, 1),
    ('9618_s23_qp_42', 'A_LEVEL', 2023, 'MAY_JUNE', 4, 2),
    ('9618_s23_qp_43', 'A_LEVEL', 2023, 'MAY_JUNE', 4, 3),
    ('9618_w22_qp_11', 'A_LEVEL', 2022, 'OCT_NOV', 1, 1),
    ('9618_w22_qp_12', 'A_LEVEL', 2022, 'OCT_NOV', 1, 2),
    ('9618_w22_qp_13', 'A_LEVEL', 2022, 'OCT_NOV', 1, 3),
    ('9618_w22_qp_21', 'A_LEVEL', 2022, 'OCT_NOV', 2, 1),
    ('9618_w22_qp_22', 'A_LEVEL', 2022, 'OCT_NOV', 2, 2),
    ('9618_w22_qp_23', 'A_LEVEL', 2022, 'OCT_NOV', 2, 3),
    ('9618_w22_qp_31', 'A_LEVEL', 2022, 'OCT_NOV', 3, 1),
    ('9618_w22_qp_32', 'A_LEVEL', 2022, 'OCT_NOV', 3, 2),
    ('9618_w22_qp_33', 'A_LEVEL', 2022, 'OCT_NOV', 3, 3),
    ('9618_w22_qp_41', 'A_LEVEL', 2022, 'OCT_NOV', 4, 1),
    ('9618_w22_qp_42', 'A_LEVEL', 2022, 'OCT_NOV', 4, 2),
    ('9618_w22_qp_43', 'A_LEVEL', 2022, 'OCT_NOV', 4, 3),
    ('9618_s22_qp_11', 'A_LEVEL', 2022, 'MAY_JUNE', 1, 1),
    ('9618_s22_qp_12', 'A_LEVEL', 2022, 'MAY_JUNE', 1, 2),
    ('9618_s22_qp_13', 'A_LEVEL', 2022, 'MAY_JUNE', 1, 3),
    ('9618_s22_qp_21', 'A_LEVEL', 2022, 'MAY_JUNE', 2, 1),
    ('9618_s22_qp_22', 'A_LEVEL', 2022, 'MAY_JUNE', 2, 2),
    ('9618_s22_qp_23', 'A_LEVEL', 2022, 'MAY_JUNE', 2, 3),
    ('9618_s22_qp_31', 'A_LEVEL', 2022, 'MAY_JUNE', 3, 1),
    ('9618_s22_qp_32', 'A_LEVEL', 2022, 'MAY_JUNE', 3, 2),
    ('9618_s22_qp_33', 'A_LEVEL', 2022, 'MAY_JUNE', 3, 3),
    ('9618_s22_qp_41', 'A_LEVEL', 2022, 'MAY_JUNE', 4, 1),
    ('9618_s22_qp_42', 'A_LEVEL', 2022, 'MAY_JUNE', 4, 2),
    ('9618_s22_qp_43', 'A_LEVEL', 2022, 'MAY_JUNE', 4, 3),
    ('9618_w21_qp_11', 'A_LEVEL', 2021, 'OCT_NOV', 1, 1),
    ('9618_w21_qp_12', 'A_LEVEL', 2021, 'OCT_NOV', 1, 2),
    ('9618_w21_qp_13', 'A_LEVEL', 2021, 'OCT_NOV', 1, 3),
    ('9618_w21_qp_21', 'A_LEVEL', 2021, 'OCT_NOV', 2, 1),
    ('9618_w21_qp_22', 'A_LEVEL', 2021, 'OCT_NOV', 2, 2),
    ('9618_w21_qp_23', 'A_LEVEL', 2021, 'OCT_NOV', 2, 3),
    ('9618_w21_qp_31', 'A_LEVEL', 2021, 'OCT_NOV', 3, 1),
    ('9618_w21_qp_32', 'A_LEVEL', 2021, 'OCT_NOV', 3, 2),
    ('9618_w21_qp_33', 'A_LEVEL', 2021, 'OCT_NOV', 3, 3),
    ('9618_w21_qp_41', 'A_LEVEL', 2021, 'OCT_NOV', 4, 1),
    ('9618_w21_qp_42', 'A_LEVEL', 2021, 'OCT_NOV', 4, 2),
    ('9618_w21_qp_43', 'A_LEVEL', 2021, 'OCT_NOV', 4, 3),
    ('9618_s21_qp_11', 'A_LEVEL', 2021, 'MAY_JUNE', 1, 1),
    ('9618_s21_qp_12', 'A_LEVEL', 2021, 'MAY_JUNE', 1, 2),
    ('9618_s21_qp_13', 'A_LEVEL', 2021, 'MAY_JUNE', 1, 3),
    ('9618_s21_qp_21', 'A_LEVEL', 2021, 'MAY_JUNE', 2, 1),
    ('9618_s21_qp_22', 'A_LEVEL', 2021, 'MAY_JUNE', 2, 2),
    ('9618_s21_qp_23', 'A_LEVEL', 2021, 'MAY_JUNE', 2, 3),
    ('9618_s21_qp_31', 'A_LEVEL', 2021, 'MAY_JUNE', 3, 1),
    ('9618_s21_qp_32', 'A_LEVEL', 2021, 'MAY_JUNE', 3, 2),
    ('9618_s21_qp_33', 'A_LEVEL', 2021, 'MAY_JUNE', 3, 3),
    ('9618_s21_qp_41', 'A_LEVEL', 2021, 'MAY_JUNE', 4, 1),
    ('9618_s21_qp_42', 'A_LEVEL', 2021, 'MAY_JUNE', 4, 2),
    ('9618_s21_qp_43', 'A_LEVEL', 2021, 'MAY_JUNE', 4, 3),
    ('0478_s25_qp_11', 'IGCSE', 2025, 'MAY_JUNE', 1, 1),
    ('0478_s25_qp_12', 'IGCSE', 2025, 'MAY_JUNE', 1, 2),
    ('0478_s25_qp_13', 'IGCSE', 2025, 'MAY_JUNE', 1, 3),
    ('0478_s25_qp_21', 'IGCSE', 2025, 'MAY_JUNE', 2, 1),
    ('0478_s25_qp_22', 'IGCSE', 2025, 'MAY_JUNE', 2, 2),
    ('0478_s25_qp_23', 'IGCSE', 2025, 'MAY_JUNE', 2, 3),
    ('0478_w24_qp_11', 'IGCSE', 2024, 'OCT_NOV', 1, 1),
    ('0478_w24_qp_12', 'IGCSE', 2024, 'OCT_NOV', 1, 2),
    ('0478_w24_qp_13', 'IGCSE', 2024, 'OCT_NOV', 1, 3),
    ('0478_w24_qp_21', 'IGCSE', 2024, 'OCT_NOV', 2, 1),
    ('0478_w24_qp_22', 'IGCSE', 2024, 'OCT_NOV', 2, 2),
    ('0478_w24_qp_23', 'IGCSE', 2024, 'OCT_NOV', 2, 3),
    ('0478_s24_qp_11', 'IGCSE', 2024, 'MAY_JUNE', 1, 1),
    ('0478_s24_qp_12', 'IGCSE', 2024, 'MAY_JUNE', 1, 2),
    ('0478_s24_qp_13', 'IGCSE', 2024, 'MAY_JUNE', 1, 3),
    ('0478_s24_qp_21', 'IGCSE', 2024, 'MAY_JUNE', 2, 1),
    ('0478_s24_qp_22', 'IGCSE', 2024, 'MAY_JUNE', 2, 2),
    ('0478_s24_qp_23', 'IGCSE', 2024, 'MAY_JUNE', 2, 3),
    ('0478_w23_qp_11', 'IGCSE', 2023, 'OCT_NOV', 1, 1),
    ('0478_w23_qp_12', 'IGCSE', 2023, 'OCT_NOV', 1, 2),
    ('0478_w23_qp_13', 'IGCSE', 2023, 'OCT_NOV', 1, 3),
    ('0478_w23_qp_21', 'IGCSE', 2023, 'OCT_NOV', 2, 1),
    ('0478_w23_qp_22', 'IGCSE', 2023, 'OCT_NOV', 2, 2),
    ('0478_w23_qp_23', 'IGCSE', 2023, 'OCT_NOV', 2, 3),
    ('0478_s23_qp_11', 'IGCSE', 2023, 'MAY_JUNE', 1, 1),
    ('0478_s23_qp_12', 'IGCSE', 2023, 'MAY_JUNE', 1, 2),
    ('0478_s23_qp_13', 'IGCSE', 2023, 'MAY_JUNE', 1, 3),
    ('0478_s23_qp_21', 'IGCSE', 2023, 'MAY_JUNE', 2, 1),
    ('0478_s23_qp_22', 'IGCSE', 2023, 'MAY_JUNE', 2, 2),
    ('0478_s23_qp_23', 'IGCSE', 2023, 'MAY_JUNE', 2, 3),
    ('0478_w22_qp_11', 'IGCSE', 2022, 'OCT_NOV', 1, 1),
    ('0478_w22_qp_12', 'IGCSE', 2022, 'OCT_NOV', 1, 2),
    ('0478_w22_qp_13', 'IGCSE', 2022, 'OCT_NOV', 1, 3),
    ('0478_w22_qp_21', 'IGCSE', 2022, 'OCT_NOV', 2, 1),
    ('0478_w22_qp_22', 'IGCSE', 2022, 'OCT_NOV', 2, 2),
    ('0478_w22_qp_23', 'IGCSE', 2022, 'OCT_NOV', 2, 3),
    ('0478_s22_qp_11', 'IGCSE', 2022, 'MAY_JUNE', 1, 1),
    ('0478_s22_qp_12', 'IGCSE', 2022, 'MAY_JUNE', 1, 2),
    ('0478_s22_qp_13', 'IGCSE', 2022, 'MAY_JUNE', 1, 3),
    ('0478_s22_qp_21', 'IGCSE', 2022, 'MAY_JUNE', 2, 1),
    ('0478_s22_qp_22', 'IGCSE', 2022, 'MAY_JUNE', 2, 2),
    ('0478_s22_qp_23', 'IGCSE', 2022, 'MAY_JUNE', 2, 3),
    ('0478_w21_qp_11', 'IGCSE', 2021, 'OCT_NOV', 1, 1),
    ('0478_w21_qp_12', 'IGCSE', 2021, 'OCT_NOV', 1, 2),
    ('0478_w21_qp_13', 'IGCSE', 2021, 'OCT_NOV', 1, 3),
    ('0478_w21_qp_21', 'IGCSE', 2021, 'OCT_NOV', 2, 1),
    ('0478_w21_qp_22', 'IGCSE', 2021, 'OCT_NOV', 2, 2),
    ('0478_w21_qp_23', 'IGCSE', 2021, 'OCT_NOV', 2, 3),
    ('0478_s21_qp_11', 'IGCSE', 2021, 'MAY_JUNE', 1, 1),
    ('0478_s21_qp_12', 'IGCSE', 2021, 'MAY_JUNE', 1, 2),
    ('0478_s21_qp_13', 'IGCSE', 2021, 'MAY_JUNE', 1, 3),
    ('0478_s21_qp_21', 'IGCSE', 2021, 'MAY_JUNE', 2, 1),
    ('0478_s21_qp_22', 'IGCSE', 2021, 'MAY_JUNE', 2, 2),
    ('0478_s21_qp_23', 'IGCSE', 2021, 'MAY_JUNE', 2, 3),
    ('0478_w20_qp_11', 'IGCSE', 2020, 'OCT_NOV', 1, 1),
    ('0478_w20_qp_12', 'IGCSE', 2020, 'OCT_NOV', 1, 2),
    ('0478_w20_qp_13', 'IGCSE', 2020, 'OCT_NOV', 1, 3),
    ('0478_w20_qp_21', 'IGCSE', 2020, 'OCT_NOV', 2, 1),
    ('0478_w20_qp_22', 'IGCSE', 2020, 'OCT_NOV', 2, 2),
    ('0478_w20_qp_23', 'IGCSE', 2020, 'OCT_NOV', 2, 3),
    ('0478_s20_qp_11', 'IGCSE', 2020, 'MAY_JUNE', 1, 1),
    ('0478_s20_qp_12', 'IGCSE', 2020, 'MAY_JUNE', 1, 2),
    ('0478_s20_qp_13', 'IGCSE', 2020, 'MAY_JUNE', 1, 3),
    ('0478_s20_qp_21', 'IGCSE', 2020, 'MAY_JUNE', 2, 1),
    ('0478_s20_qp_22', 'IGCSE', 2020, 'MAY_JUNE', 2, 2),
    ('0478_s20_qp_23', 'IGCSE', 2020, 'MAY_JUNE', 2, 3),
    ('0478_w19_qp_11', 'IGCSE', 2019, 'OCT_NOV', 1, 1),
    ('0478_w19_qp_12', 'IGCSE', 2019, 'OCT_NOV', 1, 2),
    ('0478_w19_qp_13', 'IGCSE', 2019, 'OCT_NOV', 1, 3),
    ('0478_w19_qp_21', 'IGCSE', 2019, 'OCT_NOV', 2, 1),
    ('0478_w19_qp_22', 'IGCSE', 2019, 'OCT_NOV', 2, 2),
    ('0478_w19_qp_23', 'IGCSE', 2019, 'OCT_NOV', 2, 3),
    ('0478_s19_qp_11', 'IGCSE', 2019, 'MAY_JUNE', 1, 1),
    ('0478_s19_qp_12', 'IGCSE', 2019, 'MAY_JUNE', 1, 2),
    ('0478_s19_qp_13', 'IGCSE', 2019, 'MAY_JUNE', 1, 3),
    ('0478_s19_qp_21', 'IGCSE', 2019, 'MAY_JUNE', 2, 1),
    ('0478_s19_qp_22', 'IGCSE', 2019, 'MAY_JUNE', 2, 2),
    ('0478_s19_qp_23', 'IGCSE', 2019, 'MAY_JUNE', 2, 3),
    ('0478_w18_qp_11', 'IGCSE', 2018, 'OCT_NOV', 1, 1),
    ('0478_w18_qp_12', 'IGCSE', 2018, 'OCT_NOV', 1, 2),
    ('0478_w18_qp_13', 'IGCSE', 2018, 'OCT_NOV', 1, 3),
    ('0478_w18_qp_21', 'IGCSE', 2018, 'OCT_NOV', 2, 1),
    ('0478_w18_qp_22', 'IGCSE', 2018, 'OCT_NOV', 2, 2),
    ('0478_w18_qp_23', 'IGCSE', 2018, 'OCT_NOV', 2, 3),
    ('0478_s18_qp_11', 'IGCSE', 2018, 'MAY_JUNE', 1, 1),
    ('0478_s18_qp_12', 'IGCSE', 2018, 'MAY_JUNE', 1, 2),
    ('0478_s18_qp_13', 'IGCSE', 2018, 'MAY_JUNE', 1, 3),
    ('0478_s18_qp_21', 'IGCSE', 2018, 'MAY_JUNE', 2, 1),
    ('0478_s18_qp_22', 'IGCSE', 2018, 'MAY_JUNE', 2, 2),
    ('0478_s18_qp_23', 'IGCSE', 2018, 'MAY_JUNE', 2, 3),
    ('0478_w17_qp_11', 'IGCSE', 2017, 'OCT_NOV', 1, 1),
    ('0478_w17_qp_12', 'IGCSE', 2017, 'OCT_NOV', 1, 2),
    ('0478_w17_qp_13', 'IGCSE', 2017, 'OCT_NOV', 1, 3),
    ('0478_w17_qp_21', 'IGCSE', 2017, 'OCT_NOV', 2, 1),
    ('0478_w17_qp_22', 'IGCSE', 2017, 'OCT_NOV', 2, 2),
    ('0478_w17_qp_23', 'IGCSE', 2017, 'OCT_NOV', 2, 3),
    ('0478_s17_qp_11', 'IGCSE', 2017, 'MAY_JUNE', 1, 1),
    ('0478_s17_qp_12', 'IGCSE', 2017, 'MAY_JUNE', 1, 2),
    ('0478_s17_qp_13', 'IGCSE', 2017, 'MAY_JUNE', 1, 3),
    ('0478_s17_qp_21', 'IGCSE', 2017, 'MAY_JUNE', 2, 1),
    ('0478_s17_qp_22', 'IGCSE', 2017, 'MAY_JUNE', 2, 2),
    ('0478_s17_qp_23', 'IGCSE', 2017, 'MAY_JUNE', 2, 3);
