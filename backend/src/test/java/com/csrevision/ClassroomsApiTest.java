package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ClassroomsApiTest extends ApiTest {

	private static final String CLASSROOMS = "/api/v1/classrooms";
	private static final String YEAR_11 = body("Year 11", "CS_IGCSE");
	private static final int ROUNDS = 10;

	@Test
	void aTeacherCreatesAClassroom() throws Exception {
		String teacher = createUser("Ada");
		send("PUT", "/api/v1/me/role", teacher, "{\"role\":\"TEACHER\"}");
		UUID id = UUID.randomUUID();

		var response = send("PUT", path(id), teacher,
				body("  Year 11 ", "MATHS_A_LEVEL", "CS_IGCSE", "MATHS_A_LEVEL"));

		assertThat(response.statusCode()).isEqualTo(201);
		var classroom = json(response);
		assertThat(classroom.get("id").asString()).isEqualTo(id.toString());
		assertThat(classroom.get("name").asString()).isEqualTo("Year 11");
		assertThat(classroom.get("subjects").toString()).isEqualTo("[\"CS_IGCSE\",\"MATHS_A_LEVEL\"]");
		assertThat(classroom.get("role").asString()).isEqualTo("TEACHER");
		assertThat(classroom.get("teacherName").asString()).isEqualTo("Ada");
		assertThat(classroom.get("students").toString()).isEqualTo("[]");
		assertThat(code(classroom)).matches("[A-HJKMNP-Z2-9]{8}");
		assertThat(token(classroom)).matches("[A-Za-z0-9_-]{22}");
		assertThat(send("GET", path(id), teacher).body()).isEqualTo(response.body());
	}

	@Test
	void repeatingTheRequestCreatesOne() throws Exception {
		String teacher = createTeacher();
		UUID id = UUID.randomUUID();
		var first = send("PUT", path(id), teacher, YEAR_11);

		var again = send("PUT", path(id), teacher, YEAR_11);
		var otherName = send("PUT", path(id), teacher, body("Year 12", "CS_IGCSE"));
		var otherSubjects = send("PUT", path(id), teacher, body("Year 11", "CS_A_LEVEL"));

		assertThat(again.statusCode()).isEqualTo(200);
		assertThat(again.body()).isEqualTo(first.body());
		for (var other : List.of(otherName, otherSubjects)) {
			assertRefused(other, 409, "ID_TAKEN");
		}
		assertThat(json(send("GET", CLASSROOMS, teacher)).size()).isEqualTo(1);
	}

	/** The database chooses the clash, because the API chooses codes at random. */
	@Test
	void aTakenCodeIsReplaced() throws Exception {
		String teacher = createTeacher();
		UUID existing = create(teacher, "Year 11");
		String taken = code(json(send("GET", path(existing), teacher)));
		TestDatabase.execute(URL, """
				CREATE SEQUENCE "clashes";
				CREATE FUNCTION clash() RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER AS $$
				BEGIN
					IF nextval('clashes') = 1 THEN
						NEW."join_code" := '%s';
					END IF;
					RETURN NEW;
				END $$;
				CREATE TRIGGER "clash" BEFORE INSERT ON "classroom"
					FOR EACH ROW WHEN (NEW."name" = 'Clashes') EXECUTE FUNCTION clash()
				""".formatted(taken));
		try {
			var response = send("PUT", path(UUID.randomUUID()), teacher, body("Clashes", "CS_IGCSE"));

			assertThat(response.statusCode()).isEqualTo(201);
			assertThat(code(json(response))).isNotEqualTo(taken);
			assertThat(TestDatabase.queryText(URL, "SELECT last_value FROM \"clashes\"")).isEqualTo("2");
		} finally {
			TestDatabase.execute(URL, """
					DROP TRIGGER "clash" ON "classroom";
					DROP FUNCTION clash();
					DROP SEQUENCE "clashes"
					""");
		}
	}

	/** A row that is kept stays the same row, so that other tables can point to it. */
	@Test
	void editingKeepsTheRowsOfKeptSubjects() throws Exception {
		String teacher = createTeacher();
		UUID id = UUID.randomUUID();
		send("PUT", path(id), teacher, body("Year 11", "CS_IGCSE", "CS_A_LEVEL"));
		String before = subjectVersion(id, "CS_IGCSE");

		var response = send("PATCH", path(id), teacher, body("Year 11", "CS_IGCSE", "MATHS_A_LEVEL"));

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(subjectVersion(id, "CS_IGCSE")).isEqualTo(before);
		assertThat(TestDatabase.queryText(URL, """
				SELECT string_agg("subject", ',' ORDER BY "subject") FROM "classroom_subject" WHERE "classroom_id" = '%s'
				""".formatted(id))).isEqualTo("CS_IGCSE,MATHS_A_LEVEL");
	}

	@Test
	void aNameHasAtMostTwoHundredCharacters() throws Exception {
		String teacher = createTeacher();
		UUID id = UUID.randomUUID();

		var longest = send("PUT", path(id), teacher, body("a".repeat(200), "CS_IGCSE"));
		var tooLong = send("PUT", path(UUID.randomUUID()), teacher, body("a".repeat(201), "CS_IGCSE"));

		assertThat(longest.statusCode()).isEqualTo(201);
		assertThat(json(longest).get("name").asString()).isEqualTo("a".repeat(200));
		assertThat(tooLong.statusCode()).isEqualTo(400);
		assertThat(send("PATCH", path(id), teacher, body("b".repeat(201), "CS_IGCSE")).statusCode()).isEqualTo(400);
		assertThat(json(send("GET", CLASSROOMS, teacher)).size()).isEqualTo(1);
	}

	@Test
	void twoTeachersCannotTakeTheSameIdAtOnce() throws Exception {
		String first = createTeacher();
		String second = createTeacher();
		for (int round = 0; round < ROUNDS; round++) {
			UUID id = UUID.randomUUID();
			var refusals = new ConcurrentLinkedQueue<String>();
			Function<String, Callable<Integer>> creation = teacher -> () -> {
				var response = send("PUT", path(id), teacher, YEAR_11);
				if (response.statusCode() == 409) {
					refusals.add(response.body());
				}
				return response.statusCode();
			};

			var statuses = atOnce(creation.apply(first), creation.apply(second));

			assertThat(statuses).containsExactlyInAnyOrder(201, 409);
			assertThat(refusals).containsExactly("{\"reason\":\"ID_TAKEN\"}");
		}
	}

	@Test
	void aStudentCannotCreateOne() throws Exception {
		for (String user : List.of(createStudent(), createUser())) {
			UUID id = UUID.randomUUID();

			assertRefused(send("PUT", path(id), user, YEAR_11), 403, "TEACHERS_ONLY");

			assertThat(send("GET", path(id), user).statusCode()).isEqualTo(404);
		}
	}

	@Test
	void anotherTeachersIdIsNotRevealed() throws Exception {
		String owner = createTeacher();
		String other = createTeacher();
		UUID id = create(owner, "Year 11");

		assertRefused(send("PUT", path(id), other, YEAR_11), 409, "ID_TAKEN");

		assertThat(send("GET", path(id), other).statusCode()).isEqualTo(404);
		assertThat(send("PATCH", path(id), other, YEAR_11).statusCode()).isEqualTo(404);
		assertThat(send("DELETE", path(id), other).statusCode()).isEqualTo(404);
		assertThat(send("POST", path(id) + "/invitation", other).statusCode()).isEqualTo(404);
		assertThat(send("GET", CLASSROOMS, other).body()).isEqualTo("[]");
	}

	@Test
	void editsNameAndSubjects() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher, "Year 11");

		var response = send("PATCH", path(id), teacher, body(" Year 12 ", "CS_A_LEVEL", "CS_A_LEVEL"));

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(json(response).get("name").asString()).isEqualTo("Year 12");
		assertThat(json(response).get("subjects").toString()).isEqualTo("[\"CS_A_LEVEL\"]");
		assertThat(send("GET", path(id), teacher).body()).isEqualTo(response.body());
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{}", "{\"name\":\"Year 12\"}", "{\"subjects\":[\"CS_IGCSE\"]}",
			"{\"name\":\"Year 12\",\"subjects\":[]}", "{\"name\":\"Year 12\",\"subjects\":[null]}",
			"{\"name\":\"Year 12\",\"subjects\":[\"PHYSICS\"]}", "{\"name\":\"Year 12\",\"subjects\":[0]}",
			"{\"name\":\"   \",\"subjects\":[\"CS_IGCSE\"]}", "{\"name\":\"a\\u0000b\",\"subjects\":[\"CS_IGCSE\"]}",
			"{\"name\":\"Year 12\",\"subjects\":[\"CS_IGCSE\"],\"teacherId\":\"other\"}" })
	void refusesAnInvalidClassroom(String json) throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher, "Year 11");
		String before = send("GET", path(id), teacher).body();

		assertThat(send("PATCH", path(id), teacher, json).statusCode()).isEqualTo(400);
		assertThat(send("PUT", path(UUID.randomUUID()), teacher, json).statusCode()).isEqualTo(400);

		assertThat(send("GET", path(id), teacher).body()).isEqualTo(before);
		assertThat(json(send("GET", CLASSROOMS, teacher)).size()).isEqualTo(1);
	}

	@Test
	void aNewInvitationReplacesTheOld() throws Exception {
		String teacher = createTeacher();
		UUID id = create(teacher, "Year 11");
		var before = json(send("GET", path(id), teacher));

		var response = send("POST", path(id) + "/invitation", teacher);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(code(json(response))).matches("[A-HJKMNP-Z2-9]{8}").isNotEqualTo(code(before));
		assertThat(token(json(response))).matches("[A-Za-z0-9_-]{22}").isNotEqualTo(token(before));
		assertThat(send("GET", path(id), teacher).body()).isEqualTo(response.body());
	}

	@Test
	void deletesOnlyAnEmptyClassroom() throws Exception {
		String teacher = createTeacher();
		String student = createStudent();
		UUID id = create(teacher, "Year 11");
		join(id, student);

		assertRefused(send("DELETE", path(id), teacher), 409, "CLASSROOM_NOT_EMPTY");
		assertThat(send("GET", path(id), teacher).statusCode()).isEqualTo(200);

		TestDatabase.execute(URL, "DELETE FROM \"classroom_student\" WHERE \"classroom_id\" = '" + id + "'");

		assertThat(send("DELETE", path(id), teacher).statusCode()).isEqualTo(204);
		assertThat(send("GET", path(id), teacher).statusCode()).isEqualTo(404);
		assertThat(send("DELETE", path(id), teacher).statusCode()).isEqualTo(404);
	}

	@Test
	void aTeacherHasAtMostFiftyClassrooms() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			String teacher = createTeacher();
			TestDatabase.execute(URL, """
					INSERT INTO "classroom" ("id", "teacher_id", "name", "join_code", "join_token")
					SELECT gen_random_uuid(), '%s', 'Class ' || n,
					       translate(upper(substr(md5(gen_random_uuid()::text), 1, 8)), '01', 'XY'), gen_random_uuid()::text
					FROM generate_series(1, 49) n
					""".formatted(teacher));
			UUID first = UUID.randomUUID();
			UUID second = UUID.randomUUID();

			var statuses = atOnce(
					() -> send("PUT", path(first), teacher, YEAR_11).statusCode(),
					() -> send("PUT", path(second), teacher, YEAR_11).statusCode());

			assertThat(statuses).containsExactlyInAnyOrder(201, 409);
			UUID saved = statuses.get(0) == 201 ? first : second;
			// A repeat is not a new classroom, so the limit does not refuse it.
			assertThat(send("PUT", path(saved), teacher, YEAR_11).statusCode()).isEqualTo(200);
			assertRefused(send("PUT", path(UUID.randomUUID()), teacher, YEAR_11), 409, "TOO_MANY_CLASSROOMS");
		}
	}

	@Test
	void studentsSeeNamesOnly() throws Exception {
		String teacher = createTeacher();
		String student = createStudent();
		String classmate = createUser("Grace");
		UUID id = create(teacher, "Year 11");
		join(id, student);
		join(id, classmate);

		var response = send("GET", path(id), student);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).doesNotContain("@", "email").contains("\"invitation\":null");
		assertThat(json(response).get("role").asString()).isEqualTo("STUDENT");
		assertThat(json(response).get("students").toString()).isEqualTo(
				"[{\"id\":\"%s\",\"name\":\"Grace\"},{\"id\":\"%s\",\"name\":\"Student\"}]".formatted(classmate, student));
	}

	@Test
	void aStudentCannotChangeTheClassroom() throws Exception {
		String teacher = createTeacher();
		String student = createStudent();
		UUID id = create(teacher, "Year 11");
		join(id, student);
		String before = send("GET", path(id), teacher).body();

		assertRefused(send("PATCH", path(id), student, body("Mine", "CS_IGCSE")), 403, "TEACHERS_ONLY");
		assertRefused(send("DELETE", path(id), student), 403, "TEACHERS_ONLY");
		assertRefused(send("POST", path(id) + "/invitation", student), 403, "TEACHERS_ONLY");

		assertThat(send("GET", path(id), teacher).body()).isEqualTo(before);
	}

	@Test
	void listsTheClassroomsOfATeacherOrAStudentByName() throws Exception {
		String teacher = createTeacher();
		String student = createStudent();
		UUID second = create(teacher, "Year 12");
		UUID first = create(teacher, "Year 11");
		join(second, student);
		join(second, createStudent());

		var taught = send("GET", CLASSROOMS, teacher);

		assertThat(taught.statusCode()).isEqualTo(200);
		assertThat(taught.body()).isEqualTo(("[%s,%s]").formatted(
				summary(first, "Year 11", 0), summary(second, "Year 12", 2)));
		assertThat(send("GET", CLASSROOMS, student).body()).isEqualTo("[" + summary(second, "Year 12", 2) + "]");
		assertThat(send("GET", CLASSROOMS, createStudent()).body()).isEqualTo("[]");
	}

	@ParameterizedTest
	@CsvSource({
			"GET, ''", "GET, /00000000-0000-0000-0000-000000000000", "PUT, /00000000-0000-0000-0000-000000000000",
			"PATCH, /00000000-0000-0000-0000-000000000000", "DELETE, /00000000-0000-0000-0000-000000000000",
			"POST, /00000000-0000-0000-0000-000000000000/invitation" })
	void needsAToken(String method, String path) throws Exception {
		assertThat(send(method, CLASSROOMS + path, null).statusCode()).isEqualTo(401);
	}

	private static String path(UUID id) {
		return CLASSROOMS + "/" + id;
	}

	private static String body(String name, String... subjects) {
		return "{\"name\":\"%s\",\"subjects\":[\"%s\"]}".formatted(name, String.join("\",\"", subjects));
	}

	private static String summary(UUID id, String name, int students) {
		return "{\"id\":\"%s\",\"name\":\"%s\",\"subjects\":[\"CS_IGCSE\"],\"teacherName\":\"Teacher\",\"studentCount\":%d}"
				.formatted(id, name, students);
	}

	private UUID create(String teacher, String name) throws Exception {
		UUID id = UUID.randomUUID();
		assertThat(send("PUT", path(id), teacher, body(name, "CS_IGCSE")).statusCode()).isEqualTo(201);
		return id;
	}

	/** Changes when the row is written again. */
	private static String subjectVersion(UUID classroom, String subject) throws SQLException {
		return TestDatabase.queryText(URL, """
				SELECT xmin::text FROM "classroom_subject" WHERE "classroom_id" = '%s' AND "subject" = '%s'
				""".formatted(classroom, subject));
	}

	private static void join(UUID classroom, String student) throws SQLException {
		TestDatabase.execute(URL, "INSERT INTO \"classroom_student\" (\"classroom_id\", \"student_id\") VALUES ('%s', '%s')"
				.formatted(classroom, student));
	}

	private static void assertRefused(HttpResponse<String> response, int status, String reason) {
		assertThat(response.statusCode()).isEqualTo(status);
		assertThat(response.body()).isEqualTo("{\"reason\":\"%s\"}".formatted(reason));
	}

	private static JsonNode json(HttpResponse<String> response) {
		return JsonMapper.shared().readTree(response.body());
	}

	private static String code(JsonNode classroom) {
		return classroom.at("/invitation/code").asString();
	}

	private static String token(JsonNode classroom) {
		return classroom.at("/invitation/token").asString();
	}
}
