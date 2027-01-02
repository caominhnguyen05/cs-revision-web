package com.csrevision.classrooms;

import com.csrevision.roles.Roles;
import com.csrevision.roles.Roles.Role;
import com.csrevision.web.Refused;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * How students get into and out of classrooms. A change of membership locks the
 * classroom first, so that it cannot overlap with another change to it.
 */
@Service
public class Joining {

	private static final int MAX_STUDENTS = 50;

	private final JdbcClient jdbc;
	private final Roles roles;
	private final ClassroomAccess access;

	public Joining(JdbcClient jdbc, Roles roles, ClassroomAccess access) {
		this.jdbc = jdbc;
		this.roles = roles;
		this.access = access;
	}

	/** What the holder of a link sees. The classroom's ID is only for its members. */
	public Preview preview(String userId, String token) {
		return jdbc.sql("""
				SELECT c."name", u."name" AS "teacher_name",
				       CASE WHEN c."teacher_id" = :userId OR EXISTS (
				           SELECT 1 FROM "classroom_student" s
				           WHERE s."classroom_id" = c."id" AND s."student_id" = :userId) THEN c."id" END AS "id"
				FROM "classroom" c
				JOIN "user" u ON u."id" = c."teacher_id"
				WHERE c."join_token" = :token
				""")
				.param("userId", userId)
				.param("token", token)
				.query((row, index) -> new Preview(
						row.getString("name"), row.getString("teacher_name"), row.getObject("id", UUID.class)))
				.optional()
				.orElseThrow(() -> unknown("UNKNOWN_INVITATION"));
	}

	/** Exactly one of the code and the token is given. Joining again changes nothing. */
	@Transactional
	public UUID join(String userId, String code, String token) {
		roles.require(userId, Role.STUDENT);
		String column = code != null ? "join_code" : "join_token";
		String value = code != null ? code : token;
		String reason = code != null ? "UNKNOWN_CODE" : "UNKNOWN_INVITATION";

		UUID id = find(column, value).orElseThrow(() -> unknown(reason));
		try {
			access.lock(id);
		} catch (ResponseStatusException e) {
			// Deleted since it was found.
			throw unknown(reason);
		}
		// The teacher may have replaced the invitation before the lock was ours.
		if (find(column, value).filter(id::equals).isEmpty()) {
			throw unknown(reason);
		}

		boolean member = jdbc.sql("""
				SELECT EXISTS (SELECT 1 FROM "classroom_student"
				    WHERE "classroom_id" = :id AND "student_id" = :userId)
				""")
				.param("id", id)
				.param("userId", userId)
				.query(Boolean.class)
				.single();
		if (member) {
			return id;
		}
		int students = jdbc.sql("SELECT count(*) FROM \"classroom_student\" WHERE \"classroom_id\" = :id")
				.param("id", id)
				.query(Integer.class)
				.single();
		if (students >= MAX_STUDENTS) {
			throw new Refused(HttpStatus.CONFLICT, "CLASSROOM_FULL");
		}
		jdbc.sql("""
				INSERT INTO "classroom_student" ("classroom_id", "student_id") VALUES (:id, :userId)
				ON CONFLICT DO NOTHING
				""")
				.param("id", id)
				.param("userId", userId)
				.update();
		return id;
	}

	/** The teacher removes a student, or a student leaves. */
	@Transactional
	public void remove(String userId, UUID classroomId, String studentId) {
		access.lock(classroomId);
		if (userId.equals(studentId)) {
			access.roleIn(userId, classroomId);
		} else {
			access.requireTeacher(userId, classroomId);
		}
		int removed = jdbc.sql(
				"DELETE FROM \"classroom_student\" WHERE \"classroom_id\" = :id AND \"student_id\" = :studentId")
				.param("id", classroomId)
				.param("studentId", studentId)
				.update();
		if (removed == 0) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not a student of this classroom");
		}
	}

	/** The column is one of two names written above, never something the user sent. */
	private Optional<UUID> find(String column, String value) {
		return jdbc.sql("SELECT \"id\" FROM \"classroom\" WHERE \"%s\" = :value".formatted(column))
				.param("value", value)
				.query(UUID.class)
				.optional();
	}

	private static Refused unknown(String reason) {
		return new Refused(HttpStatus.NOT_FOUND, reason);
	}

	/** The classroom ID is null unless the user is a member. */
	public record Preview(String classroomName, String teacherName, UUID classroomId) {
	}
}
