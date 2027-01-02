package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AttemptsApiTest extends ApiTest {

	private static final String ATTEMPTS = "/api/v1/me/attempts";
	private static final String PROGRESS = "/api/v1/me/progress";
	/** Maximum 75. */
	private static final String A = "0478_s24_qp_11";
	/** The same component as A, from another series. */
	private static final String A2 = "0478_w22_qp_13";
	/** The same component in two series, with a maximum of 50 and 75. */
	private static final String OUT_OF_50 = "0478_s22_qp_21";
	private static final String OUT_OF_75 = "0478_s23_qp_22";
	private static final String A_LEVEL = "9618_w23_qp_11";
	private static final int ROUNDS = 25;

	@Test
	void savesAnAttemptAndCompletesThePaper() throws Exception {
		String user = createUser();
		send("PUT", PROGRESS + "/" + A + "/todo", user);
		UUID id = UUID.randomUUID();

		var response = save(user, id, A, 60, "2024-05-01");

		assertThat(response.statusCode()).isEqualTo(201);
		assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
		assertThat(response.body()).startsWith(("{\"id\":\"%s\",\"paperId\":\"%s\",\"marks\":60,\"maxMark\":75,"
				+ "\"percentage\":80.0,\"attemptedOn\":\"2024-05-01\",\"createdAt\":\"20").formatted(id, A));
		assertThat(progress(user)).isEqualTo("{\"todo\":[],\"completed\":[\"%s\"],\"attempted\":[\"%s\"]}".formatted(A, A));
	}

	@Test
	void repeatingASaveChangesNothing() throws Exception {
		String user = createUser();
		UUID id = UUID.randomUUID();
		String first = save(user, id, A, 60, "2024-05-01").body();

		var second = save(user, id, A, 60, "2024-05-01");

		assertThat(second.statusCode()).isEqualTo(200);
		assertThat(second.body()).isEqualTo(first);
		assertThat(ids(history(user, A))).containsExactly(id);
	}

	@Test
	void anIdCannotBeReusedForOtherValues() throws Exception {
		String user = createUser();
		UUID id = UUID.randomUUID();
		save(user, id, A, 60, "2024-05-01");
		send("PUT", PROGRESS + "/" + A2 + "/todo", user);

		assertThat(save(user, id, A, 61, "2024-05-01").statusCode()).isEqualTo(409);
		assertThat(save(user, id, A, 60, "2024-05-02").statusCode()).isEqualTo(409);
		assertThat(save(user, id, A2, 60, "2024-05-01").statusCode()).isEqualTo(409);

		assertThat(progress(user)).startsWith("{\"todo\":[\"" + A2 + "\"]");
		edit(user, id, 70, "2024-05-03");
		assertThat(save(user, id, A, 60, "2024-05-01").statusCode()).isEqualTo(409);
		assertThat(history(user, A).at("/latest/marks").asInt()).isEqualTo(70);
	}

	@Test
	void editingChangesOnlyTheMarksAndTheDate() throws Exception {
		String user = createUser();
		UUID id = UUID.randomUUID();
		JsonNode saved = json(save(user, id, A, 60, "2024-05-01"));

		var response = edit(user, id, 0, "2024-04-30");

		assertThat(response.statusCode()).isEqualTo(200);
		JsonNode edited = json(response);
		assertThat(edited.get("marks").asInt()).isZero();
		assertThat(edited.get("attemptedOn").asString()).isEqualTo("2024-04-30");
		assertThat(edited.get("paperId")).isEqualTo(saved.get("paperId"));
		assertThat(edited.get("createdAt")).isEqualTo(saved.get("createdAt"));
		assertThat(history(user, A).get("latest")).isEqualTo(edited);
	}

	/** The completion rules in docs/specs/2027-01-02-attempts.md. */
	@Test
	void deletingTheLastAttemptMakesThePaperIncomplete() throws Exception {
		String user = createUser();
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		send("PUT", PROGRESS + "/" + A + "/todo", user);
		save(user, first, A, 10, "2024-05-01");
		save(user, second, A, 20, "2024-05-01");

		assertThat(delete(user, second)).isEqualTo(204);
		assertThat(progress(user)).contains("\"completed\":[\"" + A + "\"]");
		assertThat(history(user, A).at("/best/marks").asInt()).isEqualTo(10);

		assertThat(delete(user, first)).isEqualTo(204);
		assertThat(progress(user)).isEqualTo("{\"todo\":[],\"completed\":[],\"attempted\":[]}");
		assertThat(delete(user, first)).isEqualTo(404);
	}

	@Test
	void attemptsNeverChangeAManualCompletion() throws Exception {
		String user = createUser();
		TestDatabase.execute(URL, "INSERT INTO \"user_paper\" VALUES ('%s', '%s', 'COMPLETED', '2024-01-01', NULL)".formatted(user, A));
		String row = "SELECT t::text FROM \"user_paper\" t WHERE \"userId\" = '" + user + "'";
		String before = TestDatabase.queryText(URL, row);
		UUID id = UUID.randomUUID();

		save(user, id, A, 60, "2024-05-01");
		assertThat(send("DELETE", PROGRESS + "/" + A + "/completed", user).statusCode()).isEqualTo(409);
		delete(user, id);

		assertThat(TestDatabase.queryText(URL, row)).isEqualTo(before);
		assertThat(progress(user)).isEqualTo("{\"todo\":[],\"completed\":[\"" + A + "\"],\"attempted\":[]}");
		assertThat(send("DELETE", PROGRESS + "/" + A + "/completed", user).statusCode()).isEqualTo(204);
		assertThat(progress(user)).contains("\"completed\":[]");
	}

	@Test
	void anAttemptedPaperCannotBecomeTodo() throws Exception {
		String user = createUser();
		save(user, UUID.randomUUID(), A, 60, "2024-05-01");

		assertThat(send("PUT", PROGRESS + "/" + A + "/todo", user).statusCode()).isEqualTo(204);

		assertThat(progress(user)).startsWith("{\"todo\":[],");
		assertThat(send("DELETE", PROGRESS + "/" + A + "/completed", user).statusCode()).isEqualTo(409);
	}

	/** Unknown dates first. The first save counts for papers that only have attempts. */
	@Test
	void listsCompletedPapersByDate() throws Exception {
		String user = createUser();
		TestDatabase.execute(URL, """
				INSERT INTO "user_paper" VALUES
					('%1$s', '9618_s24_qp_11', 'COMPLETED', '2024-01-01', '2024-03-02 12:00'),
					('%1$s', '9618_s24_qp_12', 'COMPLETED', '2024-01-01', NULL),
					('%1$s', '9618_s24_qp_13', 'COMPLETED', '2024-01-01', '2024-03-04 12:00')
				""".formatted(user));
		seed(user, 1, "9618_s24_qp_21", 1, "2020-01-01", "2024-03-03T12:00Z");
		seed(user, 2, "9618_s24_qp_21", 1, "2020-01-01", "2024-03-05T12:00Z");
		seed(user, 3, "9618_s24_qp_12", 1, "2020-01-01", "2024-03-06T12:00Z");

		assertThat(progress(user)).isEqualTo("{\"todo\":[],\"completed\":[\"9618_s24_qp_12\",\"9618_s24_qp_11\","
				+ "\"9618_s24_qp_21\",\"9618_s24_qp_13\"],\"attempted\":[\"9618_s24_qp_12\",\"9618_s24_qp_21\"]}");
	}

	@Test
	void historyIsNewestFirstWithTheBestAndTheLatest() throws Exception {
		String user = createUser();
		seed(user, 1, A, 70, "2024-05-01", "2024-06-01T00:00Z");
		seed(user, 2, A, 70, "2024-05-02", "2024-06-01T00:00Z");
		seed(user, 3, A, 40, "2024-05-03", "2024-06-01T00:00Z");
		seed(user, 4, A, 40, "2024-05-03", "2024-06-02T00:00Z");
		seed(user, 5, A, 40, "2024-05-03", "2024-06-02T00:00Z");
		seed(user, 6, A2, 75, "2024-05-09", "2024-06-09T00:00Z");

		JsonNode history = history(user, A);

		assertThat(ids(history)).containsExactly(id(5), id(4), id(3), id(2), id(1));
		assertThat(history.at("/best/id").asString()).isEqualTo(id(2).toString());
		assertThat(history.at("/latest/id").asString()).isEqualTo(id(5).toString());
	}

	@Test
	void historyOfAnUnattemptedPaperIsEmpty() throws Exception {
		String user = createUser();

		assertThat(send("GET", ATTEMPTS + "?paperId=" + OUT_OF_50, user).body()).isEqualTo(
				"{\"paperId\":\"" + OUT_OF_50 + "\",\"maxMark\":50,\"items\":[],\"best\":null,\"latest\":null}");
		assertThat(send("GET", ATTEMPTS + "?paperId=0478_s24_qp_99", user).statusCode()).isEqualTo(404);
		assertThat(send("GET", ATTEMPTS + "?paperId=nonsense", user).statusCode()).isEqualTo(400);
		assertThat(send("GET", ATTEMPTS, user).statusCode()).isEqualTo(400);
	}

	@Test
	void trendsGroupByProgramAndComponentAcrossSeries() throws Exception {
		String user = createUser();
		assertThat(send("GET", ATTEMPTS + "/trends", user).body()).isEqualTo("[]");
		save(user, id(1), OUT_OF_75, 45, "2024-05-02");
		save(user, id(2), OUT_OF_50, 25, "2024-05-01");
		save(user, id(3), A, 75, "2024-05-03");
		save(user, id(4), A_LEVEL, 1, "2024-05-04");

		JsonNode trends = json(send("GET", ATTEMPTS + "/trends", user));

		assertThat(trends.values()).extracting(trend -> trend.get("program").asString() + trend.get("component").asInt())
				.containsExactly("a-level1", "igcse1", "igcse2");
		assertThat(trends.get(2).get("attempts").values())
				.extracting(attempt -> attempt.get("paperId").asString(), attempt -> attempt.get("percentage").asDouble())
				.containsExactly(tuple(OUT_OF_50, 50.0), tuple(OUT_OF_75, 60.0));
		assertThat(trends.at("/0/attempts/0/percentage").asDouble()).isEqualTo(100.0 / 75);
	}

	@Test
	void usersCannotReachEachOthersAttempts() throws Exception {
		String owner = createUser();
		String other = createUser();
		UUID id = UUID.randomUUID();
		save(owner, id, A, 60, "2024-05-01");
		String before = history(owner, A).toString();

		assertThat(edit(other, id, 1, "2024-05-02").statusCode()).isEqualTo(404);
		assertThat(delete(other, id)).isEqualTo(404);
		assertThat(ids(history(other, A))).isEmpty();
		assertThat(send("GET", ATTEMPTS + "/trends", other).body()).isEqualTo("[]");
		// The same ID is free for another user, and does not touch the first one.
		assertThat(save(other, id, A, 5, "2024-05-02").statusCode()).isEqualTo(201);
		assertThat(delete(other, id)).isEqualTo(204);

		assertThat(history(owner, A).toString()).isEqualTo(before);
	}

	/** The ID and the first values of an attempt tell another student nothing. */
	@Test
	void replayingAnEditedSaveFromAnotherAccountIsANewAttempt() throws Exception {
		String owner = createUser();
		String other = createUser();
		UUID id = UUID.randomUUID();
		save(owner, id, A, 60, "2024-05-01");
		edit(owner, id, 61, "2024-05-02");
		String before = history(owner, A).toString();

		assertThat(save(owner, id, A, 60, "2024-05-01").statusCode()).isEqualTo(409);
		assertThat(save(other, id, A, 60, "2024-05-01").statusCode()).isEqualTo(201);
		assertThat(save(other, id, A, 60, "2024-05-01").statusCode()).isEqualTo(200);

		assertThat(history(owner, A).toString()).isEqualTo(before);
		assertThat(history(other, A).at("/latest/marks").asInt()).isEqualTo(60);
	}

	@ParameterizedTest
	@CsvSource({ "GET,?paperId=0478_s24_qp_11", "GET,/trends", "PUT,/00000000-0000-0000-0000-000000000001",
			"PATCH,/00000000-0000-0000-0000-000000000001", "DELETE,/00000000-0000-0000-0000-000000000001" })
	void needsAToken(String method, String path) throws Exception {
		assertThat(send(method, ATTEMPTS + path, null).statusCode()).isEqualTo(401);
	}

	@ParameterizedTest
	@CsvSource({ OUT_OF_50 + ",0,201", OUT_OF_50 + ",50,201", OUT_OF_50 + ",51,400", OUT_OF_50 + ",-1,400",
			OUT_OF_75 + ",75,201", OUT_OF_75 + ",76,400", "0478_s24_qp_99,1,404", "0478_s24_qp_99,-1,404" })
	void marksAreFromZeroToTheMaximumOfThePaper(String paper, int marks, int status) throws Exception {
		String user = createUser();

		assertThat(save(user, UUID.randomUUID(), paper, marks, "2024-05-01").statusCode()).isEqualTo(status);

		if (status != 404) {
			UUID id = UUID.randomUUID();
			save(user, id, paper, 1, "2024-05-01");
			assertThat(edit(user, id, marks, "2024-05-01").statusCode()).isEqualTo(status == 201 ? 200 : 400);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"", "null", "[]", "{", "{}",
			"{\"marks\":1}",
			"{\"attemptedOn\":\"2024-05-01\"}",
			"{\"marks\":null,\"attemptedOn\":\"2024-05-01\"}",
			"{\"marks\":1.5,\"attemptedOn\":\"2024-05-01\"}",
			"{\"marks\":\"1\",\"attemptedOn\":\"2024-05-01\"}",
			"{\"marks\":true,\"attemptedOn\":\"2024-05-01\"}",
			"{\"marks\":99999999999,\"attemptedOn\":\"2024-05-01\"}",
			"{\"marks\":1,\"attemptedOn\":\"2024-02-30\"}",
			"{\"marks\":1,\"attemptedOn\":\"2024-5-1\"}",
			"{\"marks\":1,\"attemptedOn\":\"2024-05-01T10:00:00Z\"}",
			"{\"marks\":1,\"attemptedOn\":[2024,5,1]}",
			"{\"marks\":1,\"attemptedOn\":20240501}",
			"{\"marks\":1,\"attemptedOn\":\"9999-01-01\"}",
			"{\"marks\":1,\"attemptedOn\":\"2024-05-01\",\"userId\":\"other\"}" })
	void malformedBodiesAreRefused(String score) throws Exception {
		String user = createUser();
		UUID id = UUID.randomUUID();
		save(user, id, A, 60, "2024-05-01");
		String before = history(user, A).toString();

		assertThat(send("PATCH", ATTEMPTS + "/" + id, user, score).statusCode()).isEqualTo(400);
		String attempt = score.startsWith("{\"") ? "{\"paperId\":\"" + A + "\"," + score.substring(1) : score;
		assertThat(send("PUT", ATTEMPTS + "/" + UUID.randomUUID(), user, attempt).statusCode()).isEqualTo(400);

		assertThat(history(user, A).toString()).isEqualTo(before);
	}

	@Test
	void malformedIdsAreRefused() throws Exception {
		String user = createUser();
		String score = "{\"marks\":1,\"attemptedOn\":\"2024-05-01\"}";

		assertThat(send("PUT", ATTEMPTS + "/" + UUID.randomUUID(), user, score).statusCode()).isEqualTo(400);
		assertThat(save(user, UUID.randomUUID(), "nonsense", 1, "2024-05-01").statusCode()).isEqualTo(400);
		assertThat(send("PATCH", ATTEMPTS + "/nonsense", user, score).statusCode()).isEqualTo(400);
		assertThat(send("DELETE", ATTEMPTS + "/nonsense", user).statusCode()).isEqualTo(400);
		// An attempt cannot move to another paper.
		UUID id = UUID.randomUUID();
		save(user, id, A, 1, "2024-05-01");
		assertThat(send("PATCH", ATTEMPTS + "/" + id, user, attempt(A2, 1, "2024-05-01")).statusCode()).isEqualTo(400);
	}

	@Test
	void deletingAnAccountDeletesItsAttempts() throws Exception {
		String user = createUser();
		save(user, UUID.randomUUID(), A, 60, "2024-05-01");

		TestDatabase.execute(URL, "DELETE FROM \"user\" WHERE \"id\" = '" + user + "'");

		assertThat(count("attempt", "user_id", user)).isEqualTo("0");
		// A token can outlive its account by a few minutes.
		assertThat(save(user, UUID.randomUUID(), A, 60, "2024-05-01").statusCode()).isEqualTo(401);
	}

	@Test
	void aPaperWithAttemptsCannotBeDeleted() throws Exception {
		String user = createUser();
		// No other test uses this paper, so only the attempt protects it.
		String paper = "9618_s25_qp_12";
		save(user, UUID.randomUUID(), paper, 60, "2024-05-01");

		assertThatThrownBy(() -> TestDatabase.execute(URL, "DELETE FROM \"paper\" WHERE \"id\" = '" + paper + "'"))
				.isInstanceOf(SQLException.class)
				.hasMessageContaining("attempt_paper_id_fkey");

		assertThat(history(user, paper).get("items")).hasSize(1);
	}

	@Test
	void aFailureKeepsTheTodoPaperAndSavesNothing() throws Exception {
		String user = createUser();
		send("PUT", PROGRESS + "/" + A + "/todo", user);
		TestDatabase.execute(URL, """
				CREATE FUNCTION refuse() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE 'refused'; END $$;
				CREATE TRIGGER refuse BEFORE DELETE ON "user_paper" FOR EACH ROW
					WHEN (OLD."userId" = '%s') EXECUTE FUNCTION refuse();
				""".formatted(user));
		try {
			assertThat(save(user, UUID.randomUUID(), A, 60, "2024-05-01").statusCode()).isEqualTo(500);
		} finally {
			TestDatabase.execute(URL, "DROP TRIGGER refuse ON \"user_paper\"; DROP FUNCTION refuse()");
		}

		assertThat(progress(user)).isEqualTo("{\"todo\":[\"" + A + "\"],\"completed\":[],\"attempted\":[]}");
	}

	@Test
	void savingTwiceAtOnceKeepsOneAttempt() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			String user = createUser();
			UUID id = UUID.randomUUID();

			var statuses = atOnce(
					() -> save(user, id, A, 60, "2024-05-01").statusCode(),
					() -> save(user, id, A, 60, "2024-05-01").statusCode());

			assertThat(statuses).containsExactlyInAnyOrder(200, 201);
			assertThat(ids(history(user, A))).containsExactly(id);
		}
	}

	@Test
	void differentAttemptsAtOnceAreAllKept() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			String user = createUser();
			send("PUT", PROGRESS + "/" + A + "/todo", user);

			var statuses = atOnce(
					() -> save(user, id(1), A, 60, "2024-05-01").statusCode(),
					() -> save(user, id(2), A, 60, "2024-05-01").statusCode());

			assertThat(statuses).containsExactly(201, 201);
			assertThat(ids(history(user, A))).containsExactlyInAnyOrder(id(1), id(2));
			assertThat(count("user_paper", "userId", user)).isEqualTo("0");
		}
	}

	@Test
	void aPaperIsNeverTodoAndAttemptedWhenBothAreSavedAtOnce() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			String user = createUser();

			var statuses = atOnce(
					() -> save(user, id(1), A, 60, "2024-05-01").statusCode(),
					() -> send("PUT", PROGRESS + "/" + A + "/todo", user).statusCode());

			assertThat(statuses).containsExactly(201, 204);
			assertThat(count("user_paper", "userId", user)).isEqualTo("0");
		}
	}

	@Test
	void deletingAndSavingAtOnceKeepsTheNewAttempt() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			String user = createUser();
			save(user, id(1), A, 60, "2024-05-01");

			var statuses = atOnce(
					() -> delete(user, id(1)),
					() -> save(user, id(2), A, 70, "2024-05-01").statusCode());

			assertThat(statuses).containsExactly(204, 201);
			assertThat(ids(history(user, A))).containsExactly(id(2));
			assertThat(progress(user)).contains("\"completed\":[\"" + A + "\"]");
		}
	}

	/** Runs both on their own connections, started together. Returns both results. */
	private static List<Integer> atOnce(Callable<Integer> first, Callable<Integer> second) throws Exception {
		var start = new CyclicBarrier(2);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var tasks = List.of(first, second).stream().map(task -> executor.submit(() -> {
				start.await();
				return task.call();
			})).toList();
			return List.of(tasks.get(0).get(), tasks.get(1).get());
		}
	}

	private HttpResponse<String> save(String user, UUID id, String paper, int marks, String date) throws Exception {
		return send("PUT", ATTEMPTS + "/" + id, user, attempt(paper, marks, date));
	}

	private HttpResponse<String> edit(String user, UUID id, int marks, String date) throws Exception {
		return send("PATCH", ATTEMPTS + "/" + id, user, "{\"marks\":%d,\"attemptedOn\":\"%s\"}".formatted(marks, date));
	}

	private int delete(String user, UUID id) throws Exception {
		return send("DELETE", ATTEMPTS + "/" + id, user).statusCode();
	}

	private JsonNode history(String user, String paper) throws Exception {
		return json(send("GET", ATTEMPTS + "?paperId=" + paper, user));
	}

	private String progress(String user) throws Exception {
		return send("GET", PROGRESS, user).body();
	}

	private static String attempt(String paper, int marks, String date) {
		return "{\"paperId\":\"%s\",\"marks\":%d,\"attemptedOn\":\"%s\"}".formatted(paper, marks, date);
	}

	private static void seed(String user, int number, String paper, int marks, String date, String savedAt)
			throws SQLException {
		TestDatabase.execute(URL, "INSERT INTO \"attempt\" VALUES ('%s', '%s', '%s', %d, '%s', '%s')"
				.formatted(user, id(number), paper, marks, date, savedAt));
	}

	private static UUID id(int number) {
		return new UUID(0, number);
	}

	private static List<UUID> ids(JsonNode history) {
		return history.get("items").values().stream().map(item -> UUID.fromString(item.get("id").asString())).toList();
	}

	private static String count(String table, String column, String user) throws SQLException {
		return TestDatabase.queryText(URL, "SELECT count(*) FROM \"%s\" WHERE \"%s\" = '%s'".formatted(table, column, user));
	}

	private static JsonNode json(HttpResponse<String> response) {
		return new JsonMapper().readTree(response.body());
	}
}
