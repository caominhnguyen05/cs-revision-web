-- The maximum raw mark of every paper. The sources are in
-- docs/evidence/paper-max-marks.md. A migration that adds papers must set it too.

-- Cambridge did not set these papers: the November 2021 grade thresholds list no
-- component 33 or 43. This fails if a student has saved one of them.
DELETE FROM "paper" WHERE "id" IN ('9618_w21_qp_33', '9618_w21_qp_43');

ALTER TABLE "paper" ADD COLUMN "max_mark" INTEGER;

-- Within a series, all variants of a component have the same maximum.
CREATE TEMPORARY TABLE "verified_mark" (
    "program" "ExamProgram",
    "year" INTEGER,
    "season" "ExamSeason",
    "component" INTEGER,
    "max_mark" INTEGER NOT NULL,

    PRIMARY KEY ("program", "year", "season", "component")
) ON COMMIT DROP;

INSERT INTO "verified_mark" ("program", "year", "season", "component", "max_mark") VALUES
    ('A_LEVEL', 2021, 'MAY_JUNE', 1, 75),
    ('A_LEVEL', 2021, 'MAY_JUNE', 2, 75),
    ('A_LEVEL', 2021, 'MAY_JUNE', 3, 75),
    ('A_LEVEL', 2021, 'MAY_JUNE', 4, 75),
    ('A_LEVEL', 2021, 'OCT_NOV', 1, 75),
    ('A_LEVEL', 2021, 'OCT_NOV', 2, 75),
    ('A_LEVEL', 2021, 'OCT_NOV', 3, 75),
    ('A_LEVEL', 2021, 'OCT_NOV', 4, 75),
    ('A_LEVEL', 2022, 'MAY_JUNE', 1, 75),
    ('A_LEVEL', 2022, 'MAY_JUNE', 2, 75),
    ('A_LEVEL', 2022, 'MAY_JUNE', 3, 75),
    ('A_LEVEL', 2022, 'MAY_JUNE', 4, 75),
    ('A_LEVEL', 2022, 'OCT_NOV', 1, 75),
    ('A_LEVEL', 2022, 'OCT_NOV', 2, 75),
    ('A_LEVEL', 2022, 'OCT_NOV', 3, 75),
    ('A_LEVEL', 2022, 'OCT_NOV', 4, 75),
    ('A_LEVEL', 2023, 'MAY_JUNE', 1, 75),
    ('A_LEVEL', 2023, 'MAY_JUNE', 2, 75),
    ('A_LEVEL', 2023, 'MAY_JUNE', 3, 75),
    ('A_LEVEL', 2023, 'MAY_JUNE', 4, 75),
    ('A_LEVEL', 2023, 'OCT_NOV', 1, 75),
    ('A_LEVEL', 2023, 'OCT_NOV', 2, 75),
    ('A_LEVEL', 2023, 'OCT_NOV', 3, 75),
    ('A_LEVEL', 2023, 'OCT_NOV', 4, 75),
    ('A_LEVEL', 2024, 'MAY_JUNE', 1, 75),
    ('A_LEVEL', 2024, 'MAY_JUNE', 2, 75),
    ('A_LEVEL', 2024, 'MAY_JUNE', 3, 75),
    ('A_LEVEL', 2024, 'MAY_JUNE', 4, 75),
    ('A_LEVEL', 2024, 'OCT_NOV', 1, 75),
    ('A_LEVEL', 2024, 'OCT_NOV', 2, 75),
    ('A_LEVEL', 2024, 'OCT_NOV', 3, 75),
    ('A_LEVEL', 2024, 'OCT_NOV', 4, 75),
    ('A_LEVEL', 2025, 'MAY_JUNE', 1, 75),
    ('A_LEVEL', 2025, 'MAY_JUNE', 2, 75),
    ('A_LEVEL', 2025, 'MAY_JUNE', 3, 75),
    ('A_LEVEL', 2025, 'MAY_JUNE', 4, 75),
    ('IGCSE', 2017, 'MAY_JUNE', 1, 75),
    ('IGCSE', 2017, 'MAY_JUNE', 2, 50),
    ('IGCSE', 2017, 'OCT_NOV', 1, 75),
    ('IGCSE', 2017, 'OCT_NOV', 2, 50),
    ('IGCSE', 2018, 'MAY_JUNE', 1, 75),
    ('IGCSE', 2018, 'MAY_JUNE', 2, 50),
    ('IGCSE', 2018, 'OCT_NOV', 1, 75),
    ('IGCSE', 2018, 'OCT_NOV', 2, 50),
    ('IGCSE', 2019, 'MAY_JUNE', 1, 75),
    ('IGCSE', 2019, 'MAY_JUNE', 2, 50),
    ('IGCSE', 2019, 'OCT_NOV', 1, 75),
    ('IGCSE', 2019, 'OCT_NOV', 2, 50),
    ('IGCSE', 2020, 'MAY_JUNE', 1, 75),
    ('IGCSE', 2020, 'MAY_JUNE', 2, 50),
    ('IGCSE', 2020, 'OCT_NOV', 1, 75),
    ('IGCSE', 2020, 'OCT_NOV', 2, 50),
    ('IGCSE', 2021, 'MAY_JUNE', 1, 75),
    ('IGCSE', 2021, 'MAY_JUNE', 2, 50),
    ('IGCSE', 2021, 'OCT_NOV', 1, 75),
    ('IGCSE', 2021, 'OCT_NOV', 2, 50),
    ('IGCSE', 2022, 'MAY_JUNE', 1, 75),
    ('IGCSE', 2022, 'MAY_JUNE', 2, 50),
    ('IGCSE', 2022, 'OCT_NOV', 1, 75),
    ('IGCSE', 2022, 'OCT_NOV', 2, 50),
    ('IGCSE', 2023, 'MAY_JUNE', 1, 75),
    ('IGCSE', 2023, 'MAY_JUNE', 2, 75),
    ('IGCSE', 2023, 'OCT_NOV', 1, 75),
    ('IGCSE', 2023, 'OCT_NOV', 2, 75),
    ('IGCSE', 2024, 'MAY_JUNE', 1, 75),
    ('IGCSE', 2024, 'MAY_JUNE', 2, 75),
    ('IGCSE', 2024, 'OCT_NOV', 1, 75),
    ('IGCSE', 2024, 'OCT_NOV', 2, 75),
    ('IGCSE', 2025, 'MAY_JUNE', 1, 75),
    ('IGCSE', 2025, 'MAY_JUNE', 2, 75);

UPDATE "paper"
SET "max_mark" = "verified_mark"."max_mark"
FROM "verified_mark"
WHERE ("paper"."program", "paper"."year", "paper"."season", "paper"."component")
    = ("verified_mark"."program", "verified_mark"."year", "verified_mark"."season", "verified_mark"."component");

DO $check$
DECLARE
    problems TEXT;
BEGIN
    SELECT string_agg("id", ', ' ORDER BY "id") INTO problems FROM "paper" WHERE "max_mark" IS NULL;
    IF problems IS NOT NULL THEN
        RAISE EXCEPTION 'No verified maximum mark for: %', problems;
    END IF;

    SELECT string_agg(v::text, ', ') INTO problems
    FROM "verified_mark" v
    WHERE NOT EXISTS (
        SELECT FROM "paper" p
        WHERE (p."program", p."year", p."season", p."component")
            = (v."program", v."year", v."season", v."component"));
    IF problems IS NOT NULL THEN
        RAISE EXCEPTION 'A verified maximum mark matches no paper: %', problems;
    END IF;
END
$check$;

ALTER TABLE "paper"
    ALTER COLUMN "max_mark" SET NOT NULL,
    ADD CONSTRAINT "paper_max_mark_positive" CHECK ("max_mark" > 0);
