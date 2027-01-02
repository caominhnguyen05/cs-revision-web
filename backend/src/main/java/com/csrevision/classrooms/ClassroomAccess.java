package com.csrevision.classrooms;

import com.csrevision.roles.Roles.Role;
import com.csrevision.web.Refused;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Who may see and change a classroom. To everyone else it looks like a
 * classroom that does not exist.
 */
@Service
public class ClassroomAccess {

	private final JdbcClient jdbc;

	public ClassroomAccess(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Whether the user teaches this classroom or is a student of it. */
	public Role roleIn(String userId, UUID classroomId) {
		return jdbc.sql("""
				SELECT CASE WHEN "teacher_id" = :userId THEN 'TEACHER' ELSE 'STUDENT' END
				FROM "classroom" c
				WHERE c."id" = :classroomId AND (c."teacher_id" = :userId OR EXISTS (
				    SELECT 1 FROM "classroom_student" s
				    WHERE s."classroom_id" = c."id" AND s."student_id" = :userId))
				""")
				.param("userId", userId)
				.param("classroomId", classroomId)
				.query((row, index) -> Role.valueOf(row.getString(1)))
				.optional()
				.orElseThrow(ClassroomAccess::notFound);
	}

	public void requireTeacher(String userId, UUID classroomId) {
		if (roleIn(userId, classroomId) != Role.TEACHER) {
			throw new Refused(HttpStatus.FORBIDDEN, "TEACHERS_ONLY");
		}
	}

	/**
	 * Makes other changes to this classroom wait until the transaction ends. Call
	 * it before reading anything that the change depends on.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void lock(UUID classroomId) {
		jdbc.sql("SELECT 1 FROM \"classroom\" WHERE \"id\" = :classroomId FOR UPDATE")
				.param("classroomId", classroomId)
				.query((row, index) -> true)
				.optional()
				.orElseThrow(ClassroomAccess::notFound);
	}

	static ResponseStatusException notFound() {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown classroom");
	}
}
