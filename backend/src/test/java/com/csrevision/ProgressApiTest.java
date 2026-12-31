package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ProgressApiTest extends ApiTest {

	private static final String PROGRESS = "/api/v1/me/progress";
	private static final String A = "0478_s24_qp_11";
	private static final String B = "9618_w23_qp_41";

	@Test
	void movesAPaperFromTodoToCompletedAndRemovesIt() throws Exception {
		String user = createUser();
		assertThat(lists(user)).isEqualTo("{\"todo\":[],\"completed\":[]}");

		assertThat(change("PUT", A + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(change("PUT", B + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(lists(user)).isEqualTo("{\"todo\":[\"" + A + "\",\"" + B + "\"],\"completed\":[]}");

		assertThat(change("PUT", A + "/completed", user).statusCode()).isEqualTo(204);
		assertThat(lists(user)).isEqualTo("{\"todo\":[\"" + B + "\"],\"completed\":[\"" + A + "\"]}");

		// The wrong list is a no-op.
		assertThat(change("DELETE", A + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(change("DELETE", B + "/completed", user).statusCode()).isEqualTo(204);
		assertThat(lists(user)).isEqualTo("{\"todo\":[\"" + B + "\"],\"completed\":[\"" + A + "\"]}");

		assertThat(change("DELETE", A + "/completed", user).statusCode()).isEqualTo(204);
		assertThat(change("DELETE", B + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(lists(user)).isEqualTo("{\"todo\":[],\"completed\":[]}");
	}

	@Test
	void eachUserSeesAndChangesOnlyTheirOwnPapers() throws Exception {
		String first = createUser();
		String second = createUser();
		change("PUT", A + "/todo", first);

		assertThat(lists(second)).isEqualTo("{\"todo\":[],\"completed\":[]}");
		assertThat(change("DELETE", A + "/todo?userId=" + first, second).statusCode()).isEqualTo(204);
		assertThat(lists(first)).contains(A);
	}

	@ParameterizedTest
	@CsvSource({ "GET,''", "PUT,/0478_s24_qp_11/todo", "PUT,/0478_s24_qp_11/completed",
			"DELETE,/0478_s24_qp_11/todo", "DELETE,/0478_s24_qp_11/completed" })
	void needsAToken(String method, String path) throws Exception {
		assertThat(send(method, PROGRESS + path, null).statusCode()).isEqualTo(401);
	}

	@Test
	void unknownPapersAreNotFoundWhenAddedAndIgnoredWhenRemoved() throws Exception {
		String user = createUser();
		String unknown = "0478_s24_qp_99";

		assertThat(change("PUT", unknown + "/todo", user).statusCode()).isEqualTo(404);
		assertThat(change("PUT", unknown + "/completed", user).statusCode()).isEqualTo(404);
		assertThat(change("DELETE", unknown + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(change("DELETE", unknown + "/completed", user).statusCode()).isEqualTo(204);
	}

	@ParameterizedTest
	@ValueSource(strings = { "nonsense", "0478_S24_QP_11", "0478_s24_qp_11%00", "0478_s24_qp_11%0A", "%20" })
	void malformedPaperIdsAreRefused(String paperId) throws Exception {
		String user = createUser();

		for (String method : new String[] { "PUT", "DELETE" }) {
			for (String list : new String[] { "/todo", "/completed" }) {
				var response = change(method, paperId + list, user);
				assertThat(response.statusCode()).as(method + list).isEqualTo(400);
			}
		}
	}

	/** A token can outlive its account by a few minutes. */
	@Test
	void aDeletedUserCannotSavePapers() throws Exception {
		String user = createUser();
		TestDatabase.execute(URL, "DELETE FROM \"user\" WHERE \"id\" = '" + user + "'");

		assertThat(change("PUT", A + "/todo", user).statusCode()).isEqualTo(401);
		assertThat(change("PUT", A + "/completed", user).statusCode()).isEqualTo(401);
	}

	private String lists(String user) throws Exception {
		var response = send("GET", PROGRESS, user);
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
		return response.body();
	}

	private HttpResponse<String> change(String method, String path, String user) throws Exception {
		return send(method, PROGRESS + "/" + path, user);
	}

	private static String createUser() throws SQLException {
		String id = UUID.randomUUID().toString();
		TestDatabase.execute(URL, "INSERT INTO \"user\" (\"id\", \"name\", \"email\") VALUES ('%s', 'Student', '%s@example.test')"
				.formatted(id, id));
		return id;
	}
}
