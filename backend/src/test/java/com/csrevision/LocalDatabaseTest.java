package com.csrevision;

import java.net.URI;
import java.util.Set;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Starts the application against a local test database. These settings override
 * backend/.env and environment variables, so tests cannot reach another database.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
abstract class LocalDatabaseTest {

	private static final String URL = env("TEST_JDBC_URL", "jdbc:postgresql://127.0.0.1:5432/cs_revision_test");

	@DynamicPropertySource
	static void useTestDatabase(DynamicPropertyRegistry registry) {
		String host = URI.create(URL.substring("jdbc:".length())).getHost();
		if (host == null || !Set.of("localhost", "127.0.0.1").contains(host)) {
			throw new IllegalStateException("TEST_JDBC_URL must point to a local database.");
		}
		registry.add("spring.datasource.url", () -> URL);
		registry.add("spring.datasource.username", () -> env("TEST_JDBC_USERNAME", "postgres"));
		registry.add("spring.datasource.password", () -> env("TEST_JDBC_PASSWORD", "postgres"));
	}

	private static String env(String name, String fallback) {
		return System.getenv().getOrDefault(name, fallback);
	}
}
