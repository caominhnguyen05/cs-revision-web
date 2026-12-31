-- Flyway runs this before "baseline" and stops if it fails. A baseline records that
-- V1 is already in place, so the database must match what V1 creates.
-- This file describes version 1 only: do not change it when adding migrations.
DO $check$
DECLARE
    differences TEXT;
BEGIN
    PERFORM set_config('search_path', 'public', true);

    IF to_regclass('public._prisma_migrations') IS NULL THEN
        RAISE EXCEPTION 'Cannot baseline: no Prisma migration history. If this database is empty, run "migrate" instead.';
    END IF;

    WITH expected (line) AS (VALUES
        ('column account.accessToken text'),
        ('column account.accessTokenExpiresAt timestamp(3) without time zone'),
        ('column account.accountId text NOT NULL'),
        ('column account.createdAt timestamp(3) without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP'),
        ('column account.id text NOT NULL'),
        ('column account.idToken text'),
        ('column account.password text'),
        ('column account.providerId text NOT NULL'),
        ('column account.refreshToken text'),
        ('column account.refreshTokenExpiresAt timestamp(3) without time zone'),
        ('column account.scope text'),
        ('column account.updatedAt timestamp(3) without time zone NOT NULL'),
        ('column account.userId text NOT NULL'),
        ('column paper.component integer NOT NULL'),
        ('column paper.id text NOT NULL'),
        ('column paper.program "ExamProgram" NOT NULL'),
        ('column paper.season "ExamSeason" NOT NULL'),
        ('column paper.variant integer NOT NULL'),
        ('column paper.year integer NOT NULL'),
        ('column rateLimit.count integer NOT NULL'),
        ('column rateLimit.id text NOT NULL'),
        ('column rateLimit.key text NOT NULL'),
        ('column rateLimit.lastRequest bigint NOT NULL'),
        ('column session.createdAt timestamp(3) without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP'),
        ('column session.expiresAt timestamp(3) without time zone NOT NULL'),
        ('column session.id text NOT NULL'),
        ('column session.ipAddress text'),
        ('column session.token text NOT NULL'),
        ('column session.updatedAt timestamp(3) without time zone NOT NULL'),
        ('column session.userAgent text'),
        ('column session.userId text NOT NULL'),
        ('column user.createdAt timestamp(3) without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP'),
        ('column user.email text NOT NULL'),
        ('column user.emailVerified boolean NOT NULL DEFAULT false'),
        ('column user.id text NOT NULL'),
        ('column user.image text'),
        ('column user.name text NOT NULL'),
        ('column user.updatedAt timestamp(3) without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP'),
        ('column user_paper.completedAt timestamp(3) without time zone'),
        ('column user_paper.createdAt timestamp(3) without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP'),
        ('column user_paper.paperId text NOT NULL'),
        ('column user_paper.status "PaperStatus" NOT NULL'),
        ('column user_paper.userId text NOT NULL'),
        ('column verification.createdAt timestamp(3) without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP'),
        ('column verification.expiresAt timestamp(3) without time zone NOT NULL'),
        ('column verification.id text NOT NULL'),
        ('column verification.identifier text NOT NULL'),
        ('column verification.updatedAt timestamp(3) without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP'),
        ('column verification.value text NOT NULL'),
        ('constraint account.account_pkey PRIMARY KEY (id)'),
        ('constraint account.account_userId_fkey FOREIGN KEY ("userId") REFERENCES "user"(id) ON UPDATE CASCADE ON DELETE CASCADE'),
        ('constraint paper.paper_pkey PRIMARY KEY (id)'),
        ('constraint rateLimit.rateLimit_pkey PRIMARY KEY (id)'),
        ('constraint session.session_pkey PRIMARY KEY (id)'),
        ('constraint session.session_userId_fkey FOREIGN KEY ("userId") REFERENCES "user"(id) ON UPDATE CASCADE ON DELETE CASCADE'),
        ('constraint user.user_pkey PRIMARY KEY (id)'),
        ('constraint user_paper.user_paper_paperId_fkey FOREIGN KEY ("paperId") REFERENCES paper(id) ON UPDATE CASCADE ON DELETE RESTRICT'),
        ('constraint user_paper.user_paper_pkey PRIMARY KEY ("userId", "paperId")'),
        ('constraint user_paper.user_paper_todo_has_no_completed_at CHECK (((status <> ''TODO''::"PaperStatus") OR ("completedAt" IS NULL)))'),
        ('constraint user_paper.user_paper_userId_fkey FOREIGN KEY ("userId") REFERENCES "user"(id) ON UPDATE CASCADE ON DELETE CASCADE'),
        ('constraint verification.verification_pkey PRIMARY KEY (id)'),
        ('enum ExamProgram A_LEVEL, IGCSE'),
        ('enum ExamSeason MAY_JUNE, OCT_NOV'),
        ('enum PaperStatus TODO, COMPLETED'),
        ('index CREATE UNIQUE INDEX "rateLimit_key_key" ON public."rateLimit" USING btree (key)'),
        ('index CREATE UNIQUE INDEX "rateLimit_pkey" ON public."rateLimit" USING btree (id)'),
        ('index CREATE UNIQUE INDEX account_pkey ON public.account USING btree (id)'),
        ('index CREATE UNIQUE INDEX paper_pkey ON public.paper USING btree (id)'),
        ('index CREATE UNIQUE INDEX paper_program_year_season_component_variant_key ON public.paper USING btree (program, year, season, component, variant)'),
        ('index CREATE UNIQUE INDEX session_pkey ON public.session USING btree (id)'),
        ('index CREATE UNIQUE INDEX session_token_key ON public.session USING btree (token)'),
        ('index CREATE UNIQUE INDEX user_email_key ON public."user" USING btree (email)'),
        ('index CREATE UNIQUE INDEX user_paper_pkey ON public.user_paper USING btree ("userId", "paperId")'),
        ('index CREATE UNIQUE INDEX user_pkey ON public."user" USING btree (id)'),
        ('index CREATE UNIQUE INDEX verification_pkey ON public.verification USING btree (id)'),
        ('papers 210 747547bb4200669849211322cbf0d7fe'),
        ('prisma migration 20250911124043_init'),
        ('prisma migration 20250913144312_add_user_fields'),
        ('prisma migration 20261231120000_add_rate_limit'),
        ('prisma migration 20261231150000_add_paper_progress'),
        ('prisma migration 20261231160000_drop_old_progress_columns')
    ),
    actual (line) AS (
        -- Columns of every table and view
        SELECT concat_ws(' ', 'column', c.relname || '.' || a.attname, format_type(a.atttypid, a.atttypmod),
            CASE WHEN a.attnotnull THEN 'NOT NULL' END,
            'DEFAULT ' || pg_get_expr(d.adbin, d.adrelid))
        FROM pg_class c
        JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum > 0 AND NOT a.attisdropped
        LEFT JOIN pg_attrdef d ON d.adrelid = c.oid AND d.adnum = a.attnum
        WHERE c.relnamespace = 'public'::regnamespace
            AND c.relkind IN ('r', 'p', 'v', 'm', 'f')
            AND c.relname <> '_prisma_migrations'
        UNION ALL
        -- Primary keys, foreign keys with their delete rules, unique and check constraints
        SELECT concat_ws(' ', 'constraint', c.relname || '.' || k.conname, pg_get_constraintdef(k.oid))
        FROM pg_constraint k
        JOIN pg_class c ON c.oid = k.conrelid
        WHERE c.relnamespace = 'public'::regnamespace
            AND k.contype IN ('p', 'f', 'u', 'c', 'x')
            AND c.relname <> '_prisma_migrations'
        UNION ALL
        SELECT 'index ' || indexdef
        FROM pg_indexes
        WHERE schemaname = 'public' AND tablename <> '_prisma_migrations'
        UNION ALL
        SELECT concat_ws(' ', 'trigger', c.relname || '.' || t.tgname)
        FROM pg_trigger t
        JOIN pg_class c ON c.oid = t.tgrelid
        WHERE c.relnamespace = 'public'::regnamespace AND NOT t.tgisinternal
        UNION ALL
        SELECT concat_ws(' ', 'enum', t.typname, string_agg(e.enumlabel, ', ' ORDER BY e.enumsortorder))
        FROM pg_type t
        JOIN pg_enum e ON e.enumtypid = t.oid
        WHERE t.typnamespace = 'public'::regnamespace
        GROUP BY t.typname
        UNION ALL
        -- The number of papers and a hash of all their values
        SELECT concat_ws(' ', 'papers', count(*), md5(string_agg(
            concat_ws(',', id, program, year, season, component, variant), ';' ORDER BY id COLLATE "C")))
        FROM paper
        UNION ALL
        SELECT 'prisma migration ' || migration_name
        FROM _prisma_migrations
        WHERE finished_at IS NOT NULL AND rolled_back_at IS NULL
    )
    SELECT string_agg(line, E'\n' ORDER BY line)
    INTO differences
    FROM (
        SELECT 'missing: ' || line AS line FROM (SELECT line FROM expected EXCEPT SELECT line FROM actual) AS m
        UNION ALL
        SELECT 'unexpected: ' || line FROM (SELECT line FROM actual EXCEPT SELECT line FROM expected) AS u
    ) AS d;

    IF differences IS NOT NULL THEN
        RAISE EXCEPTION E'Cannot baseline: this database differs from version 1.\n%', differences;
    END IF;
END
$check$;
