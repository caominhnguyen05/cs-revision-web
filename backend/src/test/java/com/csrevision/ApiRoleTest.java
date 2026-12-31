package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** If the API were taken over, it could not reach accounts or change papers. */
class ApiRoleTest extends ApiTest {

	private static final String PERMISSION_DENIED = "42501";

	@ParameterizedTest
	@ValueSource(strings = {
			"SELECT 1 FROM \"user\"",
			"SELECT 1 FROM \"account\"",
			"SELECT 1 FROM \"session\"",
			"SELECT 1 FROM \"verification\"",
			"SELECT 1 FROM \"jwks\"",
			"DELETE FROM \"paper\"",
			"TRUNCATE \"user_paper\"",
			"CREATE TABLE extra (id int)" })
	void theApiRoleCannot(String sql) throws SQLException {
		try (var connection = DriverManager.getConnection(URL, ROLE, ROLE_PASSWORD);
				var statement = connection.createStatement()) {
			assertThatThrownBy(() -> statement.execute(sql)).isInstanceOfSatisfying(SQLException.class,
					e -> assertThat(e.getSQLState()).isEqualTo(PERMISSION_DENIED));
		}
	}
}
