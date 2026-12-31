package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.csrevision.progress.PaperProgress;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class PaperProgressTest {

	private static final String DATABASE = "progress_test_" + UUID.randomUUID().toString().replace("-", "");
	private static final String URL = TestDatabase.urlOf(DATABASE);
	private static final String A = "0478_s24_qp_11";
	private static final String B = "0478_s24_qp_12";
	private static final String C = "9618_w23_qp_41";
	private static JdbcClient jdbc;
	private static PaperProgress progress;

	@BeforeAll
	static void migrateDatabase() throws SQLException {
		TestDatabase.execute(TestDatabase.URL, "CREATE DATABASE " + DATABASE);
		Flyway.configure().dataSource(URL, TestDatabase.USERNAME, TestDatabase.PASSWORD).load().migrate();
		jdbc = JdbcClient.create(new DriverManagerDataSource(URL, TestDatabase.USERNAME, TestDatabase.PASSWORD));
		progress = new PaperProgress(jdbc);
	}

	@AfterAll
	static void dropDatabase() throws SQLException {
		TestDatabase.execute(TestDatabase.URL, "DROP DATABASE IF EXISTS " + DATABASE);
	}

	@Test
	void readsListsInOrderWithUnknownCompletionDatesFirst() {
		String user = createUser();
		seedProgress(user, A, "TODO", "2024-01-04", null);
		seedProgress(user, B, "TODO", "2024-01-02", null);
		seedProgress(user, C, "TODO", "2024-01-01", null);
		assertThat(progress.getPaperLists(user).todo()).containsExactly(C, B, A);

		progress.removeTodo(user, A);
		progress.removeTodo(user, B);
		progress.removeTodo(user, C);
		seedProgress(user, A, "COMPLETED", "2024-01-01", "2024-01-05");
		seedProgress(user, B, "COMPLETED", "2024-01-02", "2024-01-04");
		seedProgress(user, C, "COMPLETED", "2024-01-03", null);
		assertThat(progress.getPaperLists(user).completed()).containsExactly(C, B, A);
	}

	@Test
	void completionPreservesCreationTimeAndAnExistingCompletionDate() {
		String user = createUser();
		seedProgress(user, A, "TODO", "2024-01-01", null);
		progress.complete(user, A);
		assertThat(progress.getPaperLists(user).todo()).isEmpty();
		assertThat(progress.getPaperLists(user).completed()).containsExactly(A);
		ProgressDates firstCompletion = dates(user, A);
		assertThat(firstCompletion.createdAt()).isEqualTo(LocalDateTime.of(2024, 1, 1, 0, 0));
		assertThat(firstCompletion.completedAt()).isNotNull();

		progress.complete(user, A);
		progress.addTodo(user, A);
		assertThat(dates(user, A)).isEqualTo(firstCompletion);
		assertThat(progress.getPaperLists(user).completed()).containsExactly(A);

		seedProgress(user, B, "COMPLETED", "2024-01-02", null);
		progress.complete(user, B);
		assertThat(dates(user, B).completedAt()).isNull();
	}

	@Test
	void removalsAreScopedToTheUserAndStatus() {
		String first = createUser();
		String second = createUser();
		progress.addTodo(first, A);
		progress.addTodo(first, A);
		progress.complete(second, A);

		progress.removeCompleted(first, A);
		progress.removeTodo(second, A);
		assertThat(progress.getPaperLists(first)).isEqualTo(new PaperProgress.PaperLists(List.of(A), List.of()));
		assertThat(progress.getPaperLists(second)).isEqualTo(new PaperProgress.PaperLists(List.of(), List.of(A)));

		progress.removeTodo(first, A);
		progress.removeCompleted(second, A);
		assertThat(progress.getPaperLists(first)).isEqualTo(new PaperProgress.PaperLists(List.of(), List.of()));
		assertThat(progress.getPaperLists(second)).isEqualTo(new PaperProgress.PaperLists(List.of(), List.of()));
	}

	@Test
	void concurrentUpdatesKeepAllPapersAndCompletionWins() throws Exception {
		String user = createUser();
		try (var executor = Executors.newFixedThreadPool(4)) {
			var changes = List.of(
					executor.submit(() -> progress.addTodo(user, A)),
					executor.submit(() -> progress.complete(user, A)),
					executor.submit(() -> progress.complete(user, A)),
					executor.submit(() -> progress.addTodo(user, B)),
					executor.submit(() -> progress.addTodo(user, C)));
			for (var change : changes) {
				change.get();
			}
		}
		assertThat(progress.getPaperLists(user).todo()).containsExactlyInAnyOrder(B, C);
		assertThat(progress.getPaperLists(user).completed()).containsExactly(A);
	}

	@Test
	void unknownPapersAreRejectedOnWritesAndIgnoredOnRemoval() {
		String user = createUser();
		String unknown = "0478_s24_qp_99";
		assertThatThrownBy(() -> progress.addTodo(user, unknown)).isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> progress.complete(user, unknown)).isInstanceOf(DataIntegrityViolationException.class);
		progress.removeTodo(user, unknown);
		progress.removeCompleted(user, unknown);
		assertThat(progress.getPaperLists(user)).isEqualTo(new PaperProgress.PaperLists(List.of(), List.of()));
	}

	@Test
	void deletingAUserDeletesOnlyTheirProgress() {
		String first = createUser();
		String second = createUser();
		progress.addTodo(first, A);
		progress.complete(second, A);

		jdbc.sql("DELETE FROM \"user\" WHERE \"id\" = :id").param("id", first).update();

		assertThat(progress.getPaperLists(first)).isEqualTo(new PaperProgress.PaperLists(List.of(), List.of()));
		assertThat(progress.getPaperLists(second)).isEqualTo(new PaperProgress.PaperLists(List.of(), List.of(A)));
	}

	@Test
	void theDatabaseRefusesACompletionDateOnATodoPaper() {
		String user = createUser();
		assertThatThrownBy(() -> seedProgress(user, A, "TODO", "2024-01-01", "2024-01-02"))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	private static String createUser() {
		String id = UUID.randomUUID().toString();
		jdbc.sql("""
				INSERT INTO "user" ("id", "name", "email")
				VALUES (:id, 'Student', :email)
				""").param("id", id).param("email", id + "@example.test").update();
		return id;
	}

	private static void seedProgress(String userId, String paperId, String status, String created, String completed) {
		jdbc.sql("""
				INSERT INTO "user_paper" ("userId", "paperId", "status", "createdAt", "completedAt")
				VALUES (:userId, :paperId, CAST(:status AS "PaperStatus"),
				        CAST(:created AS timestamp), CAST(:completed AS timestamp))
				""")
				.param("userId", userId)
				.param("paperId", paperId)
				.param("status", status)
				.param("created", created)
				.param("completed", completed)
				.update();
	}

	private static ProgressDates dates(String userId, String paperId) {
		return jdbc.sql("""
				SELECT "createdAt", "completedAt" FROM "user_paper"
				WHERE "userId" = :userId AND "paperId" = :paperId
				""")
				.param("userId", userId)
				.param("paperId", paperId)
				.query((rows, index) -> new ProgressDates(
						rows.getObject("createdAt", LocalDateTime.class),
						rows.getObject("completedAt", LocalDateTime.class)))
				.single();
	}

	private record ProgressDates(LocalDateTime createdAt, LocalDateTime completedAt) {
	}
}
