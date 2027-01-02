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
			"SELECT \"email\" FROM \"user\"",
			"SELECT \"image\" FROM \"user\"",
			"SELECT * FROM \"user\"",
			"UPDATE \"user\" SET \"name\" = 'x'",
			"SELECT 1 FROM \"account\"",
			"SELECT 1 FROM \"session\"",
			"SELECT 1 FROM \"verification\"",
			"SELECT 1 FROM \"jwks\"",
			"DELETE FROM \"paper\"",
			"UPDATE \"paper\" SET \"max_mark\" = 100",
			"TRUNCATE \"user_paper\"",
			"TRUNCATE \"attempt\"",
			"UPDATE \"attempt\" SET \"user_id\" = 'other'",
			"UPDATE \"attempt\" SET \"paper_id\" = '0478_s24_qp_11'",
			"UPDATE \"attempt\" SET \"created_at\" = now()",
			"INSERT INTO \"attempt\" VALUES ('u', gen_random_uuid(), '0478_s24_qp_11', 1, '2024-01-01', '2024-01-01')",
			"UPDATE \"user_role\" SET \"role\" = 'TEACHER'",
			"DELETE FROM \"user_role\"",
			"UPDATE \"classroom\" SET \"teacher_id\" = 'other'",
			"UPDATE \"classroom_student\" SET \"student_id\" = 'other'",
			"CREATE TABLE extra (id int)" })
	void theApiRoleCannot(String sql) throws SQLException {
		try (var connection = DriverManager.getConnection(URL, ROLE, ROLE_PASSWORD);
				var statement = connection.createStatement()) {
			assertThatThrownBy(() -> statement.execute(sql)).isInstanceOfSatisfying(SQLException.class,
					e -> assertThat(e.getSQLState()).isEqualTo(PERMISSION_DENIED));
		}
	}
}
