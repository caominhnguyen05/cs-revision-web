package com.csrevision.roles;

import com.csrevision.web.Refused;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Whether each account teaches or learns. The choice is permanent. */
@Service
public class Roles {

	private final JdbcClient jdbc;

	public Roles(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public Optional<Role> find(String userId) {
		return jdbc.sql("SELECT \"role\" FROM \"user_role\" WHERE \"user_id\" = :userId")
				.param("userId", userId)
				.query((row, index) -> Role.valueOf(row.getString("role")))
				.optional();
	}

	/**
	 * Repeating the same choice changes nothing. The insert waits for another
	 * choice being saved at the same time, so the first one wins.
	 */
	public Role choose(String userId, Role role) {
		jdbc.sql("""
				INSERT INTO "user_role" ("user_id", "role") VALUES (:userId, :role)
				ON CONFLICT ("user_id") DO NOTHING
				""")
				.param("userId", userId)
				.param("role", role.name())
				.update();
		if (find(userId).orElseThrow() != role) {
			throw new Refused(HttpStatus.CONFLICT, "ROLE_CHOSEN");
		}
		return role;
	}

	/** An account that has not chosen is refused too. */
	public void require(String userId, Role role) {
		if (find(userId).orElse(null) != role) {
			throw new Refused(HttpStatus.FORBIDDEN, role == Role.TEACHER ? "TEACHERS_ONLY" : "STUDENTS_ONLY");
		}
	}

	public enum Role {
		TEACHER, STUDENT
	}
}
