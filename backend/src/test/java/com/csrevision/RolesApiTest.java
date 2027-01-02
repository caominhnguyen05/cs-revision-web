package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.csrevision.roles.Roles;
import com.csrevision.roles.Roles.Role;
import com.csrevision.web.Refused;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

class RolesApiTest extends ApiTest {

	private static final String ROLE_PATH = "/api/v1/me/role";
	private static final String TEACHER = "{\"role\":\"TEACHER\"}";
	private static final String STUDENT = "{\"role\":\"STUDENT\"}";
	private static final int ROUNDS = 25;

	@Autowired
	private Roles roles;

	@Test
	void aNewAccountHasNoRole() throws Exception {
		var response = send("GET", ROLE_PATH, createUser());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).isEqualTo("{\"role\":null}");
	}

	@Test
	void aRoleIsChosenOnce() throws Exception {
		String user = createUser();

		var first = choose(user, TEACHER);
		var again = choose(user, TEACHER);
		var other = choose(user, STUDENT);

		assertThat(first.statusCode()).isEqualTo(200);
		assertThat(first.body()).isEqualTo(TEACHER);
		assertThat(again.statusCode()).isEqualTo(200);
		assertThat(again.body()).isEqualTo(TEACHER);
		assertThat(other.statusCode()).isEqualTo(409);
		assertThat(other.body()).isEqualTo("{\"reason\":\"ROLE_CHOSEN\"}");
		assertThat(send("GET", ROLE_PATH, user).body()).isEqualTo(TEACHER);
	}

	@Test
	void twoTabsCannotChooseDifferentRoles() throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			String user = createUser();

			var statuses = atOnce(
					() -> choose(user, TEACHER).statusCode(),
					() -> choose(user, STUDENT).statusCode());

			assertThat(statuses).containsExactlyInAnyOrder(200, 409);
			assertThat(send("GET", ROLE_PATH, user).body()).isEqualTo(statuses.get(0) == 200 ? TEACHER : STUDENT);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"", "{}", "{\"role\":null}", "{\"role\":\"ADMIN\"}", "{\"role\":\"teacher\"}", "{\"role\":0}",
			"{\"role\":\"0\"}", "{\"role\":\"TEACHER\",\"userId\":\"other\"}" })
	void refusesOtherRoles(String json) throws Exception {
		String user = createUser();

		assertThat(choose(user, json).statusCode()).isEqualTo(400);

		assertThat(send("GET", ROLE_PATH, user).body()).isEqualTo("{\"role\":null}");
	}

	@ParameterizedTest
	@CsvSource({ "GET", "PUT" })
	void needsAToken(String method) throws Exception {
		assertThat(send(method, ROLE_PATH, null, method.equals("PUT") ? TEACHER : null).statusCode()).isEqualTo(401);
	}

	/** A token can outlive its account by a few minutes. */
	@Test
	void aDeletedAccountCannotChooseARole() throws Exception {
		String user = createTeacher();

		TestDatabase.execute(URL, "DELETE FROM \"user\" WHERE \"id\" = '" + user + "'");

		assertThat(send("GET", ROLE_PATH, user).body()).isEqualTo("{\"role\":null}");
		assertThat(choose(user, TEACHER).statusCode()).isEqualTo(401);
	}

	@Test
	void onlyTheRequiredRoleIsLetThrough() throws Exception {
		String teacher = createTeacher();
		String student = createStudent();

		roles.require(teacher, Role.TEACHER);
		roles.require(student, Role.STUDENT);

		for (String user : new String[] { student, createUser() }) {
			assertThatThrownBy(() -> roles.require(user, Role.TEACHER))
					.isInstanceOf(Refused.class)
					.extracting("status", "reason")
					.containsExactly(HttpStatus.FORBIDDEN, "TEACHERS_ONLY");
		}
		assertThatThrownBy(() -> roles.require(teacher, Role.STUDENT))
				.isInstanceOf(Refused.class)
				.extracting("status", "reason")
				.containsExactly(HttpStatus.FORBIDDEN, "STUDENTS_ONLY");
	}

	private HttpResponse<String> choose(String user, String json) throws Exception {
		return send("PUT", ROLE_PATH, user, json);
	}
}
