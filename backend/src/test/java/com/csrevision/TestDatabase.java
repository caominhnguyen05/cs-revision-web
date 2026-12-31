package com.csrevision;

import java.net.URI;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Set;

/** The local test database. Loading this class fails if the URL is remote. */
final class TestDatabase {

	static final String URL = env("TEST_JDBC_URL", "jdbc:postgresql://127.0.0.1:5432/cs_revision_test");
	static final String USERNAME = env("TEST_JDBC_USERNAME", "postgres");
	static final String PASSWORD = env("TEST_JDBC_PASSWORD", "postgres");

	static {
		String host = URI.create(URL.substring("jdbc:".length())).getHost();
		if (host == null || !Set.of("localhost", "127.0.0.1").contains(host)) {
			throw new IllegalStateException("TEST_JDBC_URL must point to a local database.");
		}
	}

	private TestDatabase() {
	}

	/** The URL of another database on the same server. */
	static String urlOf(String database) {
		return URL.substring(0, URL.lastIndexOf('/') + 1) + database;
	}

	/** Runs one or more statements, separated by semicolons. */
	static void execute(String url, String sql) throws SQLException {
		try (Connection connection = DriverManager.getConnection(url, USERNAME, PASSWORD);
				var statement = connection.createStatement()) {
			statement.execute(sql);
		}
	}

	/** Runs a query that returns one text value. */
	static String queryText(String url, String sql) throws SQLException {
		try (Connection connection = DriverManager.getConnection(url, USERNAME, PASSWORD);
				var statement = connection.createStatement();
				var result = statement.executeQuery(sql)) {
			result.next();
			return result.getString(1);
		}
	}

	private static String env(String name, String fallback) {
		return System.getenv().getOrDefault(name, fallback);
	}
}
