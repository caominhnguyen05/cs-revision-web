package com.csrevision.classrooms;

import com.csrevision.roles.Roles;
import com.csrevision.roles.Roles.Role;
import com.csrevision.web.Refused;
import java.security.SecureRandom;
import java.sql.Array;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Classrooms and their invitations. A change to an existing classroom locks it
 * first, so that it cannot overlap with another change to it.
 */
@Service
public class Classrooms {

	private static final int MAX_PER_TEACHER = 50;
	/** No I, L, O, 0 or 1, which are easy to mistake when a code is copied. */
	private static final String CODE_CHARACTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
	private static final int CODE_LENGTH = 8;
	private static final int TOKEN_BYTES = 16;
	private static final int TRIES = 5;

	private static final String CLASSROOM = """
			c."id", c."name", c."teacher_id", c."join_code", c."join_token", u."name" AS "teacher_name",
			ARRAY(SELECT s."subject" FROM "classroom_subject" s WHERE s."classroom_id" = c."id") AS "subjects"
			""";

	private final JdbcClient jdbc;
	private final Roles roles;
	private final ClassroomAccess access;
	private final SecureRandom random = new SecureRandom();

	public Classrooms(JdbcClient jdbc, Roles roles, ClassroomAccess access) {
		this.jdbc = jdbc;
		this.roles = roles;
		this.access = access;
	}

	/** The classrooms that the user teaches or is a student of. */
	public List<ClassroomSummary> list(String userId) {
		return jdbc.sql("""
				SELECT %s,
				       (SELECT count(*) FROM "classroom_student" s WHERE s."classroom_id" = c."id") AS "student_count"
				FROM "classroom" c
				JOIN "user" u ON u."id" = c."teacher_id"
				WHERE c."teacher_id" = :userId OR EXISTS (
				    SELECT 1 FROM "classroom_student" s
				    WHERE s."classroom_id" = c."id" AND s."student_id" = :userId)
				ORDER BY c."name", c."id"
				""".formatted(CLASSROOM))
				.param("userId", userId)
				.query((row, index) -> new ClassroomSummary(
						row.getObject("id", UUID.class), row.getString("name"), subjects(row.getArray("subjects")),
						row.getString("teacher_name"), row.getInt("student_count")))
				.list();
	}

	public Classroom get(String userId, UUID id) {
		Role role = access.roleIn(userId, id);
		Row classroom = find(id).orElseThrow(ClassroomAccess::notFound);
		var students = jdbc.sql("""
				SELECT u."id", u."name"
				FROM "classroom_student" s
				JOIN "user" u ON u."id" = s."student_id"
				WHERE s."classroom_id" = :id
				ORDER BY u."name", u."id"
				""")
				.param("id", id)
				.query((row, index) -> new Student(row.getString("id"), row.getString("name")))
				.list();
		var invitation = role == Role.TEACHER ? classroom.invitation() : null;
		return new Classroom(id, classroom.name(), classroom.subjects(), role, classroom.teacherName(), students,
				invitation);
	}

	/** Repeating a creation with the same ID and values changes nothing. */
	@Transactional
	public Saved create(String userId, UUID id, String name, Set<Subject> subjects) {
		roles.require(userId, Role.TEACHER);
		// So that two requests cannot both take the last place. There is no row to lock.
		jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended('classrooms ' || :userId, 0))")
				.param("userId", userId)
				.query((row, index) -> true)
				.single();

		var existing = find(id);
		if (existing.isPresent()) {
			return repeated(existing.get(), userId, name, subjects);
		}
		int count = jdbc.sql("SELECT count(*) FROM \"classroom\" WHERE \"teacher_id\" = :userId")
				.param("userId", userId)
				.query(Integer.class)
				.single();
		if (count >= MAX_PER_TEACHER) {
			throw new Refused(HttpStatus.CONFLICT, "TOO_MANY_CLASSROOMS");
		}

		for (int attempt = 0; attempt < TRIES; attempt++) {
			var invitation = newInvitation();
			int inserted = jdbc.sql("""
					INSERT INTO "classroom" ("id", "teacher_id", "name", "join_code", "join_token")
					VALUES (:id, :userId, :name, :code, :token)
					ON CONFLICT DO NOTHING
					""")
					.param("id", id)
					.param("userId", userId)
					.param("name", name)
					.param("code", invitation.code())
					.param("token", invitation.token())
					.update();
			if (inserted == 1) {
				addSubjects(id, subjects);
				return new Saved(get(userId, id), true);
			}
			// Either another teacher has just taken the ID, or the code or token is in use.
			var other = find(id);
			if (other.isPresent()) {
				return repeated(other.get(), userId, name, subjects);
			}
		}
		throw new IllegalStateException("No unused join code was found");
	}

	@Transactional
	public Classroom update(String userId, UUID id, String name, Set<Subject> subjects) {
		lockAsTeacher(userId, id);
		jdbc.sql("UPDATE \"classroom\" SET \"name\" = :name WHERE \"id\" = :id")
				.param("name", name)
				.param("id", id)
				.update();
		// A kept subject keeps its row, which other tables may point to.
		jdbc.sql("DELETE FROM \"classroom_subject\" WHERE \"classroom_id\" = :id AND \"subject\" NOT IN (:subjects)")
				.param("id", id)
				.param("subjects", subjects.stream().map(Subject::name).toList())
				.update();
		addSubjects(id, subjects);
		return get(userId, id);
	}

	/** Only an empty classroom, so that nobody's work disappears by mistake. */
	@Transactional
	public void delete(String userId, UUID id) {
		lockAsTeacher(userId, id);
		boolean hasStudents = jdbc.sql("SELECT EXISTS (SELECT 1 FROM \"classroom_student\" WHERE \"classroom_id\" = :id)")
				.param("id", id)
				.query(Boolean.class)
				.single();
		if (hasStudents) {
			throw new Refused(HttpStatus.CONFLICT, "CLASSROOM_NOT_EMPTY");
		}
		jdbc.sql("DELETE FROM \"classroom\" WHERE \"id\" = :id")
				.param("id", id)
				.update();
	}

	/** The old code and link stop working. */
	@Transactional
	public Classroom replaceInvitation(String userId, UUID id) {
		lockAsTeacher(userId, id);
		for (int attempt = 0; attempt < TRIES; attempt++) {
			var invitation = newInvitation();
			// An update cannot skip a conflict, so look before writing.
			int updated = jdbc.sql("""
					UPDATE "classroom" SET "join_code" = :code, "join_token" = :token
					WHERE "id" = :id AND NOT EXISTS (
					    SELECT 1 FROM "classroom" WHERE "join_code" = :code OR "join_token" = :token)
					""")
					.param("code", invitation.code())
					.param("token", invitation.token())
					.param("id", id)
					.update();
			if (updated == 1) {
				return get(userId, id);
			}
		}
		throw new IllegalStateException("No unused join code was found");
	}

	private void lockAsTeacher(String userId, UUID id) {
		access.lock(id);
		access.requireTeacher(userId, id);
	}

	/** The answer to a creation under an ID that is taken. It must not show another teacher's classroom. */
	private Saved repeated(Row existing, String userId, String name, Set<Subject> subjects) {
		if (!existing.teacherId().equals(userId) || !existing.name().equals(name)
				|| !Set.copyOf(existing.subjects()).equals(subjects)) {
			throw new Refused(HttpStatus.CONFLICT, "ID_TAKEN");
		}
		return new Saved(get(userId, existing.id()), false);
	}

	/** Skips the ones that the classroom already has. */
	private void addSubjects(UUID id, Set<Subject> subjects) {
		for (Subject subject : subjects) {
			jdbc.sql("""
					INSERT INTO "classroom_subject" ("classroom_id", "subject") VALUES (:id, :subject)
					ON CONFLICT DO NOTHING
					""")
					.param("id", id)
					.param("subject", subject.name())
					.update();
		}
	}

	private Optional<Row> find(UUID id) {
		return jdbc.sql("""
				SELECT %s
				FROM "classroom" c
				JOIN "user" u ON u."id" = c."teacher_id"
				WHERE c."id" = :id
				""".formatted(CLASSROOM))
				.param("id", id)
				.query((row, index) -> new Row(
						row.getObject("id", UUID.class), row.getString("teacher_id"), row.getString("teacher_name"),
						row.getString("name"), subjects(row.getArray("subjects")),
						new Invitation(row.getString("join_code"), row.getString("join_token"))))
				.optional();
	}

	private static List<Subject> subjects(Array array) throws SQLException {
		return Arrays.stream((String[]) array.getArray()).map(Subject::valueOf).sorted().toList();
	}

	private Invitation newInvitation() {
		var code = new StringBuilder(CODE_LENGTH);
		for (int i = 0; i < CODE_LENGTH; i++) {
			code.append(CODE_CHARACTERS.charAt(random.nextInt(CODE_CHARACTERS.length())));
		}
		var token = new byte[TOKEN_BYTES];
		random.nextBytes(token);
		return new Invitation(code.toString(), Base64.getUrlEncoder().withoutPadding().encodeToString(token));
	}

	private record Row(UUID id, String teacherId, String teacherName, String name, List<Subject> subjects,
			Invitation invitation) {
	}

	/** The invitation is null for students. */
	public record Classroom(UUID id, String name, List<Subject> subjects, Role role, String teacherName,
			List<Student> students, Invitation invitation) {
	}

	public record ClassroomSummary(UUID id, String name, List<Subject> subjects, String teacherName, int studentCount) {
	}

	public record Student(String id, String name) {
	}

	public record Invitation(String code, String token) {
	}

	public record Saved(Classroom classroom, boolean created) {
	}
}
