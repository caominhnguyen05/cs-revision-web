package com.csrevision.attempts;

import com.csrevision.progress.PaperProgress;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * The scores a student has recorded. Each change locks the paper first, so that
 * it cannot overlap with another change to the same paper and student.
 */
@Service
public class Attempts {

	private static final String ATTEMPT = """
			a."id", a."paper_id", a."marks", a."attempted_on", a."created_at",
			p."max_mark", 100.0 * a."marks" / p."max_mark" AS "percentage"
			""";

	private final JdbcClient jdbc;
	private final PaperProgress progress;

	public Attempts(JdbcClient jdbc, PaperProgress progress) {
		this.jdbc = jdbc;
		this.progress = progress;
	}

	/** Repeating a save with the same ID and values changes nothing. */
	@Transactional
	public Saved save(String userId, UUID id, String paperId, int marks, LocalDate attemptedOn) {
		progress.lock(userId, paperId);
		int inserted = jdbc.sql("""
				INSERT INTO "attempt" ("user_id", "id", "paper_id", "marks", "attempted_on")
				SELECT :userId, :id, "id", :marks, :attemptedOn
				FROM "paper"
				WHERE "id" = :paperId AND :marks BETWEEN 0 AND "max_mark"
				ON CONFLICT ("user_id", "id") DO NOTHING
				""")
				.param("userId", userId)
				.param("id", id)
				.param("paperId", paperId)
				.param("marks", marks)
				.param("attemptedOn", attemptedOn)
				.update();
		if (inserted == 1) {
			progress.removeTodo(userId, paperId);
			return new Saved(find(userId, id).orElseThrow(), true);
		}

		var existing = find(userId, id);
		if (existing.isEmpty()) {
			requireMarksInRange(paperId, marks);
		}
		return existing
				.filter(attempt -> attempt.paperId().equals(paperId) && attempt.marks() == marks
						&& attempt.attemptedOn().equals(attemptedOn))
				.map(attempt -> new Saved(attempt, false))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
						"This ID belongs to an attempt with other values"));
	}

	@Transactional
	public Attempt edit(String userId, UUID id, int marks, LocalDate attemptedOn) {
		String paperId = lockPaperOf(userId, id);
		int updated = jdbc.sql("""
				UPDATE "attempt" a
				SET "marks" = :marks, "attempted_on" = :attemptedOn
				FROM "paper" p
				WHERE a."user_id" = :userId AND a."id" = :id AND a."paper_id" = :paperId
				  AND p."id" = a."paper_id" AND :marks BETWEEN 0 AND p."max_mark"
				""")
				.param("userId", userId)
				.param("id", id)
				.param("paperId", paperId)
				.param("marks", marks)
				.param("attemptedOn", attemptedOn)
				.update();
		if (updated == 0) {
			requireMarksInRange(paperId, marks);
			throw notFound();
		}
		return find(userId, id).orElseThrow();
	}

	@Transactional
	public void delete(String userId, UUID id) {
		String paperId = lockPaperOf(userId, id);
		int deleted = jdbc.sql("""
				DELETE FROM "attempt"
				WHERE "user_id" = :userId AND "id" = :id AND "paper_id" = :paperId
				""")
				.param("userId", userId)
				.param("id", id)
				.param("paperId", paperId)
				.update();
		if (deleted == 0) {
			throw notFound();
		}
	}

	/** One statement, so the list and the summaries always agree. */
	public History history(String userId, String paperId) {
		return jdbc.sql("""
				SELECT %s,
				       row_number() OVER (ORDER BY a."marks" DESC, a."attempted_on" DESC,
				                                   a."created_at" DESC, a."id" DESC) AS "best_rank"
				FROM "paper" p
				LEFT JOIN "attempt" a ON a."paper_id" = p."id" AND a."user_id" = :userId
				WHERE p."id" = :paperId
				ORDER BY a."attempted_on" DESC, a."created_at" DESC, a."id" DESC
				""".formatted(ATTEMPT))
				.param("userId", userId)
				.param("paperId", paperId)
				.query(rows -> {
					if (!rows.next()) {
						throw unknownPaper();
					}
					int maxMark = rows.getInt("max_mark");
					var items = new ArrayList<Attempt>();
					Attempt best = null;
					do {
						if (rows.getObject("id") == null) {
							break; // the paper has no attempts
						}
						Attempt attempt = attempt(rows);
						items.add(attempt);
						if (rows.getInt("best_rank") == 1) {
							best = attempt;
						}
					} while (rows.next());
					return new History(paperId, maxMark, items, best, items.isEmpty() ? null : items.getFirst());
				});
	}

	/** The groups that have attempts, each with its oldest attempt first. */
	public List<Trend> trends(String userId) {
		return jdbc.sql("""
				SELECT %s, replace(lower(p."program"::text), '_', '-') AS "program", p."component"
				FROM "attempt" a
				JOIN "paper" p ON p."id" = a."paper_id"
				WHERE a."user_id" = :userId
				ORDER BY p."program", p."component", a."attempted_on", a."created_at", a."id"
				""".formatted(ATTEMPT))
				.param("userId", userId)
				.query(rows -> {
					var trends = new ArrayList<Trend>();
					while (rows.next()) {
						String program = rows.getString("program");
						int component = rows.getInt("component");
						if (trends.isEmpty() || !trends.getLast().isFor(program, component)) {
							trends.add(new Trend(program, component, new ArrayList<>()));
						}
						trends.getLast().attempts().add(attempt(rows));
					}
					return trends;
				});
	}

	/**
	 * Finding the paper cannot wait for the lock, so the caller must check again
	 * that the attempt exists and is for this paper.
	 */
	private String lockPaperOf(String userId, UUID id) {
		String paperId = find(userId, id).orElseThrow(Attempts::notFound).paperId();
		progress.lock(userId, paperId);
		return paperId;
	}

	private Optional<Attempt> find(String userId, UUID id) {
		return jdbc.sql("""
				SELECT %s
				FROM "attempt" a
				JOIN "paper" p ON p."id" = a."paper_id"
				WHERE a."user_id" = :userId AND a."id" = :id
				""".formatted(ATTEMPT))
				.param("userId", userId)
				.param("id", id)
				.query((row, index) -> attempt(row))
				.optional();
	}

	private void requireMarksInRange(String paperId, int marks) {
		int maxMark = jdbc.sql("SELECT \"max_mark\" FROM \"paper\" WHERE \"id\" = :paperId")
				.param("paperId", paperId)
				.query(Integer.class)
				.optional()
				.orElseThrow(Attempts::unknownPaper);
		if (marks < 0 || marks > maxMark) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Marks must be from 0 to " + maxMark);
		}
	}

	private static Attempt attempt(ResultSet row) throws SQLException {
		return new Attempt(
				row.getObject("id", UUID.class), row.getString("paper_id"), row.getInt("marks"), row.getInt("max_mark"),
				row.getDouble("percentage"), row.getObject("attempted_on", LocalDate.class),
				row.getObject("created_at", OffsetDateTime.class).toInstant());
	}

	private static ResponseStatusException notFound() {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown attempt");
	}

	private static ResponseStatusException unknownPaper() {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown paper");
	}

	public record Attempt(UUID id, String paperId, int marks, int maxMark, double percentage, LocalDate attemptedOn,
			Instant createdAt) {
	}

	public record Saved(Attempt attempt, boolean created) {
	}

	/** Newest attempt first. Best and latest are null if there are none. */
	public record History(String paperId, int maxMark, List<Attempt> items, Attempt best, Attempt latest) {
	}

	public record Trend(String program, int component, List<Attempt> attempts) {

		private boolean isFor(String program, int component) {
			return this.program.equals(program) && this.component == component;
		}
	}
}
