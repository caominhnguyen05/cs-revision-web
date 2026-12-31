package com.csrevision;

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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Calls the API over HTTP, with signed tokens. All subclasses share one migrated
 * database, which is deleted when the tests end.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
abstract class ApiTest {

	protected static final String URL;
	private static final TokenIssuer ISSUER;
	private static final ECKey KEY;

	static {
		String database = "api_test_" + UUID.randomUUID().toString().replace("-", "");
		URL = TestDatabase.urlOf(database);
		try {
			TestDatabase.execute(TestDatabase.URL, "CREATE DATABASE " + database);
			Runtime.getRuntime().addShutdownHook(new Thread(() -> drop(database)));
			Flyway.configure().dataSource(URL, TestDatabase.USERNAME, TestDatabase.PASSWORD).load().migrate();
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
		registry.add("spring.datasource.username", () -> TestDatabase.USERNAME);
		registry.add("spring.datasource.password", () -> TestDatabase.PASSWORD);
		registry.add("AUTH_URL", ISSUER::url);
	}

	/** Sends a request without a token when the user is null. */
	protected HttpResponse<String> send(String method, String path, String user) throws Exception {
		var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
				.method(method, BodyPublishers.noBody());
		if (user != null) {
			String token = TokenIssuer.sign(ISSUER.validClaims().subject(user).build(), KEY);
			request.header("Authorization", "Bearer " + token);
		}
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request.build(), BodyHandlers.ofString());
		}
	}

	private static void drop(String database) {
		try {
			TestDatabase.execute(TestDatabase.URL, "DROP DATABASE IF EXISTS " + database + " WITH (FORCE)");
		} catch (SQLException e) {
			System.err.println("Could not delete " + database + ": " + e.getMessage());
		}
	}
}
