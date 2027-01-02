package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Checks the two ways a database comes under Flyway: an empty one runs V1, and
 * one that Prisma built is baselined. Each test has its own database, which is
 * deleted afterwards.
 */
class MigrationTest {

	private static final Path PRISMA_MIGRATIONS = Path.of("src/test/resources/prisma-migrations");
	private static final String PRISMA_BUILT = "migration_test_prisma_" + suffix();

	/** Every row that a user could notice losing. */
	private static final String USER_DATA = """
			SELECT concat_ws(E'\\n',
				(SELECT string_agg(t::text, E'\\n' ORDER BY t::text) FROM "user" t),
				(SELECT string_agg(t::text, E'\\n' ORDER BY t::text) FROM "account" t),
				(SELECT string_agg(t::text, E'\\n' ORDER BY t::text) FROM "session" t),
				(SELECT string_agg(t::text, E'\\n' ORDER BY t::text) FROM "user_paper" t))
			""";

	private final String database = "migration_test_" + suffix();
	private final String url = TestDatabase.urlOf(database);

	@BeforeAll
	static void buildWithPrismaMigrations() throws Exception {
		server("CREATE DATABASE " + PRISMA_BUILT);
		String prismaBuilt = TestDatabase.urlOf(PRISMA_BUILT);
		TestDatabase.execute(prismaBuilt, """
				CREATE TABLE "_prisma_migrations" (
					id VARCHAR(36) PRIMARY KEY,
					checksum VARCHAR(64) NOT NULL,
					finished_at TIMESTAMPTZ,
					migration_name VARCHAR(255) NOT NULL,
					logs TEXT,
					rolled_back_at TIMESTAMPTZ,
					started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
					applied_steps_count INTEGER NOT NULL DEFAULT 0
				)""");
		for (Path migration : prismaMigrations()) {
			TestDatabase.execute(prismaBuilt, Files.readString(migration.resolve("migration.sql")));
			TestDatabase.execute(prismaBuilt, """
					INSERT INTO "_prisma_migrations" (id, checksum, finished_at, migration_name, applied_steps_count)
					VALUES (gen_random_uuid(), 'not checked', now(), '%s', 1)""".formatted(migration.getFileName()));
		}
		TestDatabase.execute(prismaBuilt, """
				INSERT INTO "user" ("id", "name", "email") VALUES ('u1', 'Student', 'student@example.test');
				INSERT INTO "account" ("id", "accountId", "providerId", "userId", "updatedAt")
					VALUES ('a1', 'u1', 'credential', 'u1', now());
				INSERT INTO "session" ("id", "expiresAt", "token", "updatedAt", "userId")
					VALUES ('s1', now() + interval '1 day', 'token', now(), 'u1');
				INSERT INTO "user_paper" ("userId", "paperId", "status", "completedAt")
					VALUES ('u1', '0478_s24_qp_11', 'TODO', NULL), ('u1', '9618_w23_qp_41', 'COMPLETED', now());
				""");
	}

	@AfterAll
	static void dropPrismaDatabase() throws SQLException {
		server("DROP DATABASE IF EXISTS " + PRISMA_BUILT);
	}

	@AfterEach
	void dropDatabase() throws SQLException {
		server("DROP DATABASE IF EXISTS " + database);
	}

	@Test
	void emptyDatabaseRunsEveryMigrationOnce() throws SQLException {
		createEmpty();

		assertThat(flyway().migrate().migrationsExecuted).isPositive();
		assertThat(flyway().migrate().migrationsExecuted).isZero();
		flyway().validate();
	}

	/** The baseline check accepts only the schema and papers that Prisma built. */
	@Test
	void firstMigrationBuildsTheSameDatabaseAsPrisma() throws SQLException {
		createEmpty();
		migrateTo("1");
		TestDatabase.execute(url, "DROP TABLE flyway_schema_history");
		copyPrismaHistory();

		flyway().baseline();
	}

	@Test
	void existingDatabaseIsBaselinedWithoutChangingItsData(@TempDir Path next) throws Exception {
		createFromPrisma();
		String before = TestDatabase.queryText(url, USER_DATA);
		assertThat(before).contains("student@example.test", "0478_s24_qp_11");
		Files.writeString(next.resolve("V9999__later.sql"), "CREATE TABLE later (id INTEGER)");

		flyway().baseline();
		var result = flyway("filesystem:" + next).migrate();

		assertThat(result.migrations).extracting(migration -> migration.version)
				.doesNotContain("1")
				.contains("3", "4", "5", "6", "9999");
		assertThat(TestDatabase.queryText(url, USER_DATA)).isEqualTo(before);
		assertThat(TestDatabase.queryText(url, "SELECT count(*) FROM \"_prisma_migrations\"")).isEqualTo("5");
		flyway("filesystem:" + next).validate();
	}

	/** Compares every paper with the reviewed evidence, in both directions. */
	@Test
	void everyPaperHasTheMaximumMarkInTheEvidence() throws Exception {
		createEmpty();
		flyway().migrate();

		var evidence = Files.readAllLines(Path.of("../docs/evidence/paper-max-marks.csv")).stream()
				.skip(1)
				.map(line -> line.split(",", -1))
				.toList();
		assertThat(evidence).hasSize(208).allSatisfy(row -> assertThat(row[2]).isIn(row[1], ""));

		String papers = TestDatabase.queryText(url, "SELECT string_agg(id || ',' || max_mark, ' ') FROM paper");
		assertThat(papers.split(" ")).containsExactlyInAnyOrderElementsOf(
				evidence.stream().map(row -> row[0] + "," + row[1]).toList());
	}

	@ParameterizedTest(name = "{1}")
	@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
			INSERT INTO "paper" VALUES ('0478_s26_qp_11', 'IGCSE', 2026, 'MAY_JUNE', 1, 1)                            | No verified maximum mark for: 0478_s26_qp_11
			DELETE FROM "paper" WHERE "id" LIKE '0478_s17_qp_2_'                                                     | matches no paper: (IGCSE,2017,MAY_JUNE,2,50)
			INSERT INTO "user_paper" ("userId", "paperId", "status") VALUES ('u1', '9618_w21_qp_33', 'TODO')          | user_paper_paperId_fkey
			""")
	void maximumMarksChangeNothingIfTheCatalogueIsUnexpected(String change, String reason) throws SQLException {
		createEmpty();
		migrateTo("2");
		TestDatabase.execute(url, "INSERT INTO \"user\" (\"id\", \"name\", \"email\") VALUES ('u1', 'Student', 'u1@example.test')");
		TestDatabase.execute(url, change);
		String papers = "SELECT string_agg(t::text, ' ' ORDER BY t::text) FROM \"paper\" t";
		String before = TestDatabase.queryText(url, papers);

		assertThatThrownBy(() -> flyway().migrate())
				.isInstanceOf(FlywayException.class)
				.hasMessageContaining(reason);

		assertThat(TestDatabase.queryText(url, papers)).isEqualTo(before);
		assertThat(flyway().info().current().getVersion()).isEqualTo(MigrationVersion.fromVersion("2"));
	}

	@Test
	void migrateRefusesAnExistingDatabaseWithoutABaseline() throws SQLException {
		createFromPrisma();

		assertThatThrownBy(() -> flyway().migrate())
				.isInstanceOf(FlywayException.class)
				.hasMessageContaining("no schema history table");
	}

	@ParameterizedTest(name = "{1}")
	@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
			ALTER TABLE "user" DROP COLUMN "image"                                         | missing: column user.image
			ALTER TABLE "user" ADD COLUMN "extra" TEXT                                     | unexpected: column user.extra
			ALTER TABLE "session" ALTER COLUMN "expiresAt" TYPE TIMESTAMPTZ                | unexpected: column session.expiresAt timestamp with time zone
			ALTER TABLE "account" ALTER COLUMN "userId" DROP NOT NULL                      | unexpected: column account.userId text
			ALTER TABLE "session" ALTER COLUMN "createdAt" DROP DEFAULT                    | missing: column session.createdAt
			DROP INDEX "user_email_key"                                                    | missing: index CREATE UNIQUE INDEX user_email_key
			ALTER TABLE "user_paper" DROP CONSTRAINT "user_paper_todo_has_no_completed_at" | missing: constraint user_paper.user_paper_todo_has_no_completed_at
			ALTER TABLE "session" DROP CONSTRAINT "session_userId_fkey"                    | missing: constraint session.session_userId_fkey
			ALTER TYPE "PaperStatus" ADD VALUE 'SKIPPED'                                   | unexpected: enum PaperStatus
			CREATE TABLE "other" ("id" INTEGER)                                            | unexpected: column other.id
			DELETE FROM "paper" WHERE "id" = '0478_s24_qp_13'                              | unexpected: papers 209
			UPDATE "paper" SET "year" = 1999 WHERE "id" = '0478_s24_qp_13'                 | unexpected: papers 210
			DELETE FROM "_prisma_migrations" WHERE migration_name LIKE '%drop_old%'        | missing: prisma migration 20261231160000
			UPDATE "_prisma_migrations" SET finished_at = NULL                             | missing: prisma migration 20250911124043
			DROP TABLE "_prisma_migrations"                                                | no Prisma migration history
			""")
	void baselineRefusesAnUnexpectedDatabase(String change, String reason) throws SQLException {
		createFromPrisma();
		TestDatabase.execute(url, change);

		assertThatThrownBy(() -> flyway().baseline())
				.isInstanceOf(FlywayException.class)
				.hasMessageContaining(reason);
		assertThat(TestDatabase.queryText(url, "SELECT to_regclass('flyway_schema_history')::text")).isNull();
	}

	private void migrateTo(String version) {
		Flyway.configure().configuration(flyway().getConfiguration()).target(version).load().migrate();
	}

	private Flyway flyway(String... extraLocations) {
		var locations = new ArrayList<>(List.of("classpath:db/migration"));
		locations.addAll(List.of(extraLocations));
		return Flyway.configure()
				.dataSource(url, TestDatabase.USERNAME, TestDatabase.PASSWORD)
				.locations(locations.toArray(String[]::new))
				.validateMigrationNaming(true)
				.load();
	}

	private void createEmpty() throws SQLException {
		server("CREATE DATABASE " + database);
	}

	private void createFromPrisma() throws SQLException {
		server("CREATE DATABASE " + database + " TEMPLATE " + PRISMA_BUILT);
	}

	private void copyPrismaHistory() throws SQLException {
		TestDatabase.execute(url, """
				CREATE TABLE "_prisma_migrations" (migration_name TEXT, finished_at TIMESTAMPTZ, rolled_back_at TIMESTAMPTZ)""");
		for (Path migration : prismaMigrations()) {
			TestDatabase.execute(url, "INSERT INTO \"_prisma_migrations\" VALUES ('%s', now(), NULL)"
					.formatted(migration.getFileName()));
		}
	}

	private static List<Path> prismaMigrations() {
		try (var entries = Files.list(PRISMA_MIGRATIONS)) {
			return entries.filter(Files::isDirectory).sorted().toList();
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read " + PRISMA_MIGRATIONS.toAbsolutePath(), e);
		}
	}

	private static void server(String sql) throws SQLException {
		TestDatabase.execute(TestDatabase.URL, sql);
	}

	private static String suffix() {
		return UUID.randomUUID().toString().replace("-", "");
	}
}
