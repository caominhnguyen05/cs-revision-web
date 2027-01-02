package com.csrevision.progress;

import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * A paper is completed if the student marked it or recorded an attempt. Only the
 * first is stored here, in "user_paper". A completed paper is never to-do.
 */
@Service
public class PaperProgress {

	private final JdbcClient jdbc;

	public PaperProgress(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public PaperLists getPaperLists(String userId) {
		return jdbc.sql("""
				WITH marked AS (
				    SELECT * FROM "user_paper" WHERE "userId" = :userId
				), attempted AS (
				    SELECT "paper_id", min("created_at") AS "first_saved"
				    FROM "attempt"
				    WHERE "user_id" = :userId
				    GROUP BY "paper_id"
				)
				SELECT COALESCE(m."paperId", a."paper_id") AS "paperId",
				       a."paper_id" IS NOT NULL AS "attempted",
				       a."paper_id" IS NOT NULL OR m."status" = 'COMPLETED' AS "completed"
				FROM marked m
				FULL JOIN attempted a ON a."paper_id" = m."paperId"
				ORDER BY CASE WHEN m."status" = 'COMPLETED' THEN m."completedAt"
				              ELSE a."first_saved" AT TIME ZONE 'UTC' END NULLS FIRST,
				         m."createdAt", "paperId"
				""")
				.param("userId", userId)
				.query(rows -> {
					var todo = new ArrayList<String>();
					var completed = new ArrayList<String>();
					var attempted = new ArrayList<String>();
					while (rows.next()) {
						String paperId = rows.getString("paperId");
						(rows.getBoolean("completed") ? completed : todo).add(paperId);
						if (rows.getBoolean("attempted")) {
							attempted.add(paperId);
						}
					}
					return new PaperLists(todo, completed, attempted);
				});
	}

	/**
	 * Makes other changes to this student's paper wait until the transaction ends.
	 * Call it before reading anything that the change depends on. A row cannot be
	 * locked instead, because there may be none yet.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void lock(String userId, String paperId) {
		jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:paperId || ' ' || :userId, 0))")
				.param("paperId", paperId)
				.param("userId", userId)
				.query((row, index) -> true)
				.single();
	}

	/** Does nothing if the paper is completed. */
	@Transactional
	public void addTodo(String userId, String paperId) {
		lock(userId, paperId);
		jdbc.sql("""
				INSERT INTO "user_paper" ("userId", "paperId", "status", "createdAt")
				SELECT :userId, :paperId, 'TODO', statement_timestamp() AT TIME ZONE 'UTC'
				WHERE NOT EXISTS (SELECT FROM "attempt" WHERE "user_id" = :userId AND "paper_id" = :paperId)
				ON CONFLICT ("userId", "paperId") DO NOTHING
				""")
				.param("userId", userId)
				.param("paperId", paperId)
				.update();
	}

	@Transactional
	public void complete(String userId, String paperId) {
		lock(userId, paperId);
		jdbc.sql("""
				INSERT INTO "user_paper" ("userId", "paperId", "status", "createdAt", "completedAt")
				VALUES (:userId, :paperId, 'COMPLETED',
				        statement_timestamp() AT TIME ZONE 'UTC', statement_timestamp() AT TIME ZONE 'UTC')
				ON CONFLICT ("userId", "paperId") DO UPDATE
				SET "status" = EXCLUDED."status", "completedAt" = EXCLUDED."completedAt"
				WHERE "user_paper"."status" = 'TODO'
				""")
				.param("userId", userId)
				.param("paperId", paperId)
				.update();
	}

	@Transactional
	public void removeTodo(String userId, String paperId) {
		lock(userId, paperId);
		remove(userId, paperId, Status.TODO);
	}

	/** Refuses if there are attempts, because the paper would stay completed. */
	@Transactional
	public void removeCompleted(String userId, String paperId) {
		lock(userId, paperId);
		boolean attempted = jdbc.sql("""
				SELECT EXISTS (SELECT FROM "attempt" WHERE "user_id" = :userId AND "paper_id" = :paperId)
				""")
				.param("userId", userId)
				.param("paperId", paperId)
				.query(Boolean.class)
				.single();
		if (attempted) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The paper has recorded attempts");
		}
		remove(userId, paperId, Status.COMPLETED);
	}

	private void remove(String userId, String paperId, Status status) {
		jdbc.sql("""
				DELETE FROM "user_paper"
				WHERE "userId" = :userId AND "paperId" = :paperId
				  AND "status" = CAST(:status AS "PaperStatus")
				""")
				.param("userId", userId)
				.param("paperId", paperId)
				.param("status", status.name())
				.update();
	}

	private enum Status {
		TODO, COMPLETED
	}

	/** Attempted papers are also in the completed list. */
	public record PaperLists(List<String> todo, List<String> completed, List<String> attempted) {
	}
}
