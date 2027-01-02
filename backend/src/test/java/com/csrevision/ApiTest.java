package com.csrevision;

import com.csrevision.security.TokenIssuer;
import com.nimbusds.jose.jwk.ECKey;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.flywaydb.core.Flyway;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Calls the API over HTTP, with signed tokens. The API has the same database
 * permissions as in production. All subclasses share one migrated database, which
 * is deleted with its role when the tests end.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
abstract class ApiTest {

	protected static final String URL;
	protected static final String ROLE;
	protected static final String ROLE_PASSWORD = "test";
	private static final TokenIssuer ISSUER;
	private static final ECKey KEY;

	static {
		String suffix = UUID.randomUUID().toString().replace("-", "");
		String database = "api_test_" + suffix;
		ROLE = "api_role_" + suffix;
		URL = TestDatabase.urlOf(database);
		try {
			TestDatabase.execute(TestDatabase.URL, "CREATE DATABASE " + database);
			Runtime.getRuntime().addShutdownHook(new Thread(() -> drop(database)));
			Flyway.configure().dataSource(URL, TestDatabase.USERNAME, TestDatabase.PASSWORD).load().migrate();
			TestDatabase.execute(URL, "CREATE ROLE %s LOGIN PASSWORD '%s'".formatted(ROLE, ROLE_PASSWORD));
			TestDatabase.execute(URL, Files.readString(Path.of("database/api-role.sql")).replace("cs_revision_api", ROLE));
			ISSUER = new TokenIssuer();
			KEY = TokenIssuer.newKey("key-1");
			ISSUER.publish(KEY);
		} catch (Exception e) {
			throw new ExceptionInInitializerError(e);
		}
	}

	@LocalServerPort
	private int port;

	@DynamicPropertySource
	static void configure(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> URL);
		registry.add("spring.datasource.username", () -> ROLE);
		registry.add("spring.datasource.password", () -> ROLE_PASSWORD);
		registry.add("AUTH_URL", ISSUER::url);
	}

	/** Sends a request without a token when the user is null. */
	protected HttpResponse<String> send(String method, String path, String user) throws Exception {
		return send(method, path, user, null);
	}

	protected HttpResponse<String> send(String method, String path, String user, String json) throws Exception {
		var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
				.method(method, json == null ? BodyPublishers.noBody() : BodyPublishers.ofString(json))
				.header("Content-Type", "application/json");
		if (user != null) {
			String token = TokenIssuer.sign(ISSUER.validClaims().subject(user).build(), KEY);
			request.header("Authorization", "Bearer " + token);
		}
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request.build(), BodyHandlers.ofString());
		}
	}

	/** An account that has not chosen a role yet. */
	protected static String createUser() throws SQLException {
		return createUser("Student");
	}

	protected static String createUser(String name) throws SQLException {
		String id = UUID.randomUUID().toString();
		TestDatabase.execute(URL, "INSERT INTO \"user\" (\"id\", \"name\", \"email\") VALUES ('%s', '%s', '%s@example.test')"
				.formatted(id, name.replace("'", "''"), id));
		return id;
	}

	protected static String createTeacher() throws SQLException {
		return createWithRole("Teacher", "TEACHER");
	}

	protected static String createStudent() throws SQLException {
		return createWithRole("Student", "STUDENT");
	}

	private static String createWithRole(String name, String role) throws SQLException {
		String id = createUser(name);
		TestDatabase.execute(URL, "INSERT INTO \"user_role\" (\"user_id\", \"role\") VALUES ('%s', '%s')".formatted(id, role));
		return id;
	}

	/** Runs both on their own connections, started together. Returns both results. */
	protected static List<Integer> atOnce(Callable<Integer> first, Callable<Integer> second) throws Exception {
		var start = new CyclicBarrier(2);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var tasks = List.of(first, second).stream().map(task -> executor.submit(() -> {
				start.await();
				return task.call();
			})).toList();
			return List.of(tasks.get(0).get(), tasks.get(1).get());
		}
	}

	private static void drop(String database) {
		try {
			TestDatabase.execute(TestDatabase.URL, "DROP DATABASE IF EXISTS " + database + " WITH (FORCE)");
			TestDatabase.execute(TestDatabase.URL, "DROP ROLE IF EXISTS " + ROLE);
		} catch (SQLException e) {
			System.err.println("Could not delete " + database + ": " + e.getMessage());
		}
	}
}
