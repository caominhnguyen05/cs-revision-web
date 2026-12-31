package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import com.csrevision.security.TokenIssuer;
import com.nimbusds.jose.jwk.ECKey;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The progress endpoints over HTTP, with signed tokens and a database of their own. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@DirtiesContext // closes the connection pool, so that the database can be dropped
class ProgressApiTest {

	private static final String DATABASE = "progress_api_test_" + UUID.randomUUID().toString().replace("-", "");
	private static final String URL = TestDatabase.urlOf(DATABASE);
	private static final String A = "0478_s24_qp_11";
	private static final String B = "9618_w23_qp_41";
	private static final TokenIssuer ISSUER;
	private static final ECKey KEY;

	static {
		try {
			ISSUER = new TokenIssuer();
			KEY = TokenIssuer.newKey("key-1");
			ISSUER.publish(KEY);
		} catch (Exception e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	@LocalServerPort
	int port;

	@DynamicPropertySource
	static void configure(DynamicPropertyRegistry registry) throws SQLException {
		TestDatabase.execute(TestDatabase.URL, "CREATE DATABASE " + DATABASE);
		Flyway.configure().dataSource(URL, TestDatabase.USERNAME, TestDatabase.PASSWORD).load().migrate();
		registry.add("spring.datasource.url", () -> URL);
		registry.add("spring.datasource.username", () -> TestDatabase.USERNAME);
		registry.add("spring.datasource.password", () -> TestDatabase.PASSWORD);
		registry.add("AUTH_URL", ISSUER::url);
	}

	@AfterAll
	static void cleanUp() throws SQLException {
		ISSUER.close();
		TestDatabase.execute(TestDatabase.URL, "DROP DATABASE IF EXISTS " + DATABASE + " WITH (FORCE)");
	}

	@Test
	void movesAPaperFromTodoToCompletedAndRemovesIt() throws Exception {
		String user = createUser();
		assertThat(lists(user)).isEqualTo("{\"todo\":[],\"completed\":[]}");

		assertThat(send("PUT", A + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(send("PUT", B + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(lists(user)).isEqualTo("{\"todo\":[\"" + A + "\",\"" + B + "\"],\"completed\":[]}");

		assertThat(send("PUT", A + "/completed", user).statusCode()).isEqualTo(204);
		assertThat(lists(user)).isEqualTo("{\"todo\":[\"" + B + "\"],\"completed\":[\"" + A + "\"]}");

		// The wrong list is a no-op.
		assertThat(send("DELETE", A + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(send("DELETE", B + "/completed", user).statusCode()).isEqualTo(204);
		assertThat(lists(user)).isEqualTo("{\"todo\":[\"" + B + "\"],\"completed\":[\"" + A + "\"]}");

		assertThat(send("DELETE", A + "/completed", user).statusCode()).isEqualTo(204);
		assertThat(send("DELETE", B + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(lists(user)).isEqualTo("{\"todo\":[],\"completed\":[]}");
	}

	@Test
	void eachUserSeesAndChangesOnlyTheirOwnPapers() throws Exception {
		String first = createUser();
		String second = createUser();
		send("PUT", A + "/todo", first);

		assertThat(lists(second)).isEqualTo("{\"todo\":[],\"completed\":[]}");
		assertThat(send("DELETE", A + "/todo?userId=" + first, second).statusCode()).isEqualTo(204);
		assertThat(lists(first)).contains(A);
	}

	@ParameterizedTest
	@CsvSource({ "GET,''", "PUT,/0478_s24_qp_11/todo", "PUT,/0478_s24_qp_11/completed",
			"DELETE,/0478_s24_qp_11/todo", "DELETE,/0478_s24_qp_11/completed" })
	void needsAToken(String method, String path) throws Exception {
		var request = HttpRequest.newBuilder(uri(path)).method(method, BodyPublishers.noBody()).build();

		assertThat(send(request).statusCode()).isEqualTo(401);
	}

	@Test
	void unknownPapersAreNotFoundWhenAddedAndIgnoredWhenRemoved() throws Exception {
		String user = createUser();
		String unknown = "0478_s24_qp_99";

		assertThat(send("PUT", unknown + "/todo", user).statusCode()).isEqualTo(404);
		assertThat(send("PUT", unknown + "/completed", user).statusCode()).isEqualTo(404);
		assertThat(send("DELETE", unknown + "/todo", user).statusCode()).isEqualTo(204);
		assertThat(send("DELETE", unknown + "/completed", user).statusCode()).isEqualTo(204);
	}

	@ParameterizedTest
	@ValueSource(strings = { "nonsense", "0478_S24_QP_11", "0478_s24_qp_11%00", "0478_s24_qp_11%0A", "%20" })
	void malformedPaperIdsAreRefused(String paperId) throws Exception {
		String user = createUser();

		for (String method : new String[] { "PUT", "DELETE" }) {
			for (String list : new String[] { "/todo", "/completed" }) {
				var response = send(method, paperId + list, user);
				assertThat(response.statusCode()).as(method + list).isEqualTo(400);
			}
		}
	}

	/** A token can outlive its account by a few minutes. */
	@Test
	void aDeletedUserCannotSavePapers() throws Exception {
		String user = createUser();
		TestDatabase.execute(URL, "DELETE FROM \"user\" WHERE \"id\" = '" + user + "'");

		assertThat(send("PUT", A + "/todo", user).statusCode()).isEqualTo(401);
		assertThat(send("PUT", A + "/completed", user).statusCode()).isEqualTo(401);
	}

	private String lists(String user) throws Exception {
		var response = send(request("", user).build());
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
		return response.body();
	}

	private HttpResponse<String> send(String method, String path, String user) throws Exception {
		return send(request("/" + path, user).method(method, BodyPublishers.noBody()).build());
	}

	private static HttpResponse<String> send(HttpRequest request) throws Exception {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request, BodyHandlers.ofString());
		}
	}

	private HttpRequest.Builder request(String path, String user) throws Exception {
		String token = TokenIssuer.sign(ISSUER.validClaims().subject(user).build(), KEY);
		return HttpRequest.newBuilder(uri(path)).header("Authorization", "Bearer " + token);
	}

	private URI uri(String path) {
		return URI.create("http://127.0.0.1:" + port + "/api/v1/me/progress" + path);
	}

	private static String createUser() throws SQLException {
		String id = UUID.randomUUID().toString();
		TestDatabase.execute(URL, "INSERT INTO \"user\" (\"id\", \"name\", \"email\") VALUES ('%s', 'Student', '%s@example.test')"
				.formatted(id, id));
		return id;
	}
}
