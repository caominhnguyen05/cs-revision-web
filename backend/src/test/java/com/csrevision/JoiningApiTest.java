package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class JoiningApiTest extends ApiTest {

	private static final String CLASSROOMS = "/api/v1/classrooms";
	private static final String JOINED = "/api/v1/me/classrooms";
	private static final String INVITATIONS = "/api/v1/invitations/";
	private static final int ROUNDS = 10;

	@Test
	void joinsWithTheCodeOrTheLink() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher);
		String first = createStudent();
		String second = createUser("Grace");
		send("PUT", "/api/v1/me/role", second, "{\"role\":\"STUDENT\"}");

		var withCode = send("POST", JOINED, first, code(invitation(teacher, id)));
		var withToken = send("POST", JOINED, second, token(invitation(teacher, id)));

		for (var response : new HttpResponse<?>[] { withCode, withToken }) {
			assertThat(response.statusCode()).isEqualTo(200);
			assertThat(response.body()).isEqualTo("{\"classroomId\":\"%s\"}".formatted(id));
		}
		assertThat(json(send("GET", path(id), first)).get("students").toString()).isEqualTo(
				"[{\"id\":\"%s\",\"name\":\"Grace\"},{\"id\":\"%s\",\"name\":\"Student\"}]".formatted(second, first));
	}

	@Test
	void anInvitationShowsTheClassroomButItsIdOnlyToMembers() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher);
		String student = createStudent();
		String path = INVITATIONS + invitation(teacher, id).get("token").asString();
		String outside = "{\"classroomName\":\"Year 11\",\"teacherName\":\"Teacher\",\"classroomId\":null}";
		String inside = "{\"classroomName\":\"Year 11\",\"teacherName\":\"Teacher\",\"classroomId\":\"%s\"}".formatted(id);

		// Any account may look, also one that has not chosen a role.
		for (String user : new String[] { student, createUser(), createTeacher() }) {
			var response = send("GET", path, user);
			assertThat(response.statusCode()).isEqualTo(200);
			assertThat(response.body()).isEqualTo(outside);
		}
		assertThat(send("GET", path, teacher).body()).isEqualTo(inside);
		send("POST", JOINED, student, code(invitation(teacher, id)));
		assertThat(send("GET", path, student).body()).isEqualTo(inside);
	}

	@ParameterizedTest
	@ValueSource(strings = { "AAAAAAAAAAAAAAAAAAAAAA", "short", "AAAAAAAAAAAAAAAAAAAAAA!" })
	void anUnknownOrMalformedLink(String token) throws Exception {
		assertRefused(send("GET", INVITATIONS + token, createStudent()), 404, "UNKNOWN_INVITATION");
	}

	@Test
	void joiningAgainChangesNothing() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher);
		String student = createStudent();
		var invitation = invitation(teacher, id);
		send("POST", JOINED, student, code(invitation));
		String joinedAt = joinedAt(id, student);

		var again = send("POST", JOINED, student, token(invitation));

		assertThat(again.statusCode()).isEqualTo(200);
		assertThat(again.body()).isEqualTo("{\"classroomId\":\"%s\"}".formatted(id));
		assertThat(joinedAt(id, student)).isEqualTo(joinedAt);
	}

	@Test
	void joiningTwiceAtOnceCreatesOneMembership() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher);
		String body = code(invitation(teacher, id));
		for (int round = 0; round < ROUNDS; round++) {
			String student = createStudent();

			var statuses = atOnce(
					() -> send("POST", JOINED, student, body).statusCode(),
					() -> send("POST", JOINED, student, body).statusCode());

			assertThat(statuses).containsExactly(200, 200);
			assertThat(TestDatabase.queryText(URL, "SELECT count(*) FROM \"classroom_student\" WHERE \"student_id\" = '"
					+ student + "'")).isEqualTo("1");
		}
	}

	@Test
	void aTeacherCannotJoin() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher);
		var invitation = invitation(teacher, id);

		for (String user : new String[] { teacher, createTeacher(), createUser() }) {
			assertRefused(send("POST", JOINED, user, code(invitation)), 403, "STUDENTS_ONLY");
			assertRefused(send("POST", JOINED, user, token(invitation)), 403, "STUDENTS_ONLY");
			// The role is checked before the code, so a teacher cannot test which codes exist.
			assertRefused(send("POST", JOINED, user, "{\"code\":\"AAAAAAAA\"}"), 403, "STUDENTS_ONLY");
		}

		assertThat(json(send("GET", path(id), teacher)).get("students").toString()).isEqualTo("[]");
	}

	@Test
	void anOldCodeAndLinkStopWorking() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher);
		var old = invitation(teacher, id);
		send("POST", path(id) + "/invitation", teacher);
		String student = createStudent();

		assertRefused(send("POST", JOINED, student, code(old)), 404, "UNKNOWN_CODE");
		assertRefused(send("POST", JOINED, student, token(old)), 404, "UNKNOWN_INVITATION");
		assertRefused(send("GET", INVITATIONS + old.get("token").asString(), student), 404, "UNKNOWN_INVITATION");

		assertThat(send("GET", path(id), student).statusCode()).isEqualTo(404);
	}

	/** The request finds the classroom, then waits while another transaction changes it. */
	@ParameterizedTest
	@ValueSource(strings = {
			"UPDATE \"classroom\" SET \"join_code\" = 'ZZZZZZZZ' WHERE \"id\" = '%s'",
			"DELETE FROM \"classroom\" WHERE \"id\" = '%s'" })
	void aCodeThatStopsWorkingWhileJoiningIsRefused(String change) throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher);
		String student = createStudent();
		String body = code(invitation(teacher, id));

		try (var executor = Executors.newSingleThreadExecutor();
				Connection other = DriverManager.getConnection(URL, TestDatabase.USERNAME, TestDatabase.PASSWORD);
				var statement = other.createStatement()) {
			other.setAutoCommit(false);
			statement.execute(change.formatted(id));
			var response = CompletableFuture.supplyAsync(() -> {
				try {
					return send("POST", JOINED, student, body);
				} catch (Exception e) {
					throw new IllegalStateException(e);
				}
			}, executor);
			try (var pid = statement.executeQuery("SELECT pg_backend_pid()")) {
				pid.next();
				awaitBlockedBy(pid.getInt(1));
			}
			other.commit();

			assertRefused(response.get(10, TimeUnit.SECONDS), 404, "UNKNOWN_CODE");
		}
		assertThat(send("GET", CLASSROOMS, student).body()).isEqualTo("[]");
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{\"code\":\"k7mp4xqd\"}", "{\"code\":\"123456\"}", "{\"code\":\"K7MP-4XQD\"}", "{\"code\":\"\"}",
			"{\"code\":\"AAAAAAAA\\u0000\"}", "{\"token\":\"short\"}", "{\"token\":\"AAAAAAAAAAAAAAAAAAAAA!\"}",
			"{\"code\":\"AAAAAAAA\",\"token\":\"AAAAAAAAAAAAAAAAAAAAAA\"}", "{}", "{\"code\":null}",
			"{\"code\":\"AAAAAAAA\",\"studentId\":\"other\"}", "null", "" })
	void refusesAMalformedRequest(String json) throws Exception {
		assertThat(send("POST", JOINED, createStudent(), json).statusCode()).isEqualTo(400);
	}

	@Test
	void anUnknownCodeOrToken() throws Exception {
		String student = createStudent();

		assertRefused(send("POST", JOINED, student, "{\"code\":\"AAAAAAAA\"}"), 404, "UNKNOWN_CODE");
		assertRefused(send("POST", JOINED, student, "{\"token\":\"AAAAAAAAAAAAAAAAAAAAAA\"}"), 404,
				"UNKNOWN_INVITATION");
	}

	@Test
	void theLastPlaceGoesToOneStudent() throws Exception {
		String teacher = createTeacher();
		for (int round = 0; round < ROUNDS; round++) {
			UUID id = create(teacher);
			String body = code(invitation(teacher, id));
			fill(id, 49);
			String first = createStudent();
			String second = createStudent();

			var statuses = atOnce(
					() -> send("POST", JOINED, first, body).statusCode(),
					() -> send("POST", JOINED, second, body).statusCode());

			assertThat(statuses).containsExactlyInAnyOrder(200, 409);
			String member = statuses.get(0) == 200 ? first : second;
			// A member is not a new student, so the limit does not refuse them.
			assertThat(send("POST", JOINED, member, body).statusCode()).isEqualTo(200);
			assertRefused(send("POST", JOINED, createStudent(), body), 409, "CLASSROOM_FULL");
			assertThat(json(send("GET", path(id), teacher)).get("students").size()).isEqualTo(50);
		}
	}

	@Test
	void leavingAndRemovingEndAccess() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher);
		var invitation = invitation(teacher, id);
		String leaver = createStudent();
		String removed = createStudent();
		send("POST", JOINED, leaver, code(invitation));
		send("POST", JOINED, removed, code(invitation));

		assertRefused(send("DELETE", student(id, removed), leaver), 403, "TEACHERS_ONLY");
		assertThat(send("GET", path(id), removed).statusCode()).isEqualTo(200);

		assertThat(send("DELETE", student(id, leaver), leaver).statusCode()).isEqualTo(204);
		assertThat(send("DELETE", student(id, removed), teacher).statusCode()).isEqualTo(204);

		for (String user : new String[] { leaver, removed }) {
			assertThat(send("GET", path(id), user).statusCode()).isEqualTo(404);
			assertThat(send("GET", CLASSROOMS, user).body()).isEqualTo("[]");
			assertThat(json(send("GET", INVITATIONS + invitation.get("token").asString(), user)).get("classroomId")
					.isNull()).isTrue();
			assertThat(send("DELETE", student(id, user), user).statusCode()).isEqualTo(404);
			assertThat(send("DELETE", student(id, user), teacher).statusCode()).isEqualTo(404);
		}
		assertThat(json(send("GET", path(id), teacher)).get("students").toString()).isEqualTo("[]");

		for (String user : new String[] { leaver, removed }) {
			assertThat(send("POST", JOINED, user, code(invitation)).statusCode()).isEqualTo(200);
			assertThat(send("GET", path(id), user).statusCode()).isEqualTo(200);
		}
	}

	@Test
	void anotherTeacherCannotRemove() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher);
		String student = createStudent();
		send("POST", JOINED, student, code(invitation(teacher, id)));

		for (String other : new String[] { createTeacher(), createStudent() }) {
			assertThat(send("DELETE", student(id, student), other).statusCode()).isEqualTo(404);
		}

		assertThat(send("GET", path(id), student).statusCode()).isEqualTo(200);
	}

	@ParameterizedTest
	@CsvSource({
			"GET, /api/v1/invitations/AAAAAAAAAAAAAAAAAAAAAA", "POST, /api/v1/me/classrooms",
			"DELETE, /api/v1/classrooms/00000000-0000-0000-0000-000000000000/students/someone" })
	void needsAToken(String method, String path) throws Exception {
		assertThat(send(method, path, null).statusCode()).isEqualTo(401);
	}

	private static String path(UUID id) {
		return CLASSROOMS + "/" + id;
	}

	private static String student(UUID classroom, String student) {
		return path(classroom) + "/students/" + student;
	}

	private static String code(JsonNode invitation) {
		return "{\"code\":\"%s\"}".formatted(invitation.get("code").asString());
	}

	private static String token(JsonNode invitation) {
		return "{\"token\":\"%s\"}".formatted(invitation.get("token").asString());
	}

	private UUID create(String teacher) throws Exception {
		UUID id = UUID.randomUUID();
		var response = send("PUT", path(id), teacher, "{\"name\":\"Year 11\",\"subjects\":[\"CS_IGCSE\"]}");
		assertThat(response.statusCode()).isEqualTo(201);
		return id;
	}

	private JsonNode invitation(String teacher, UUID classroom) throws Exception {
		return json(send("GET", path(classroom), teacher)).get("invitation");
	}

	/** Students who exist only to take places. */
	private static void fill(UUID classroom, int students) throws SQLException {
		TestDatabase.execute(URL, """
				WITH "added" AS (
				    INSERT INTO "user" ("id", "name", "email")
				    SELECT gen_random_uuid()::text, 'Filler', gen_random_uuid()::text || '@example.test'
				    FROM generate_series(1, %d)
				    RETURNING "id")
				INSERT INTO "classroom_student" ("classroom_id", "student_id")
				SELECT '%s', "id" FROM "added"
				""".formatted(students, classroom));
	}

	private static String joinedAt(UUID classroom, String student) throws SQLException {
		return TestDatabase.queryText(URL, """
				SELECT "joined_at" FROM "classroom_student" WHERE "classroom_id" = '%s' AND "student_id" = '%s'
				""".formatted(classroom, student));
	}

	private static void awaitBlockedBy(int pid) throws Exception {
		long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
		while (TestDatabase.queryText(URL, "SELECT count(*) FROM pg_stat_activity WHERE " + pid
				+ " = ANY (pg_blocking_pids(pid))").equals("0")) {
			assertThat(System.nanoTime()).as("The request never waited").isLessThan(deadline);
			Thread.sleep(20);
		}
	}

	private static void assertRefused(HttpResponse<String> response, int status, String reason) {
		assertThat(response.statusCode()).isEqualTo(status);
		assertThat(response.body()).isEqualTo("{\"reason\":\"%s\"}".formatted(reason));
	}

	private static JsonNode json(HttpResponse<String> response) {
		return JsonMapper.shared().readTree(response.body());
	}
}
