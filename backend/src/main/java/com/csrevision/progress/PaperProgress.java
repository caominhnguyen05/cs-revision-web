package com.csrevision.progress;

import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class PaperProgress {

	private final JdbcClient jdbc;

	public PaperProgress(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public PaperLists getPaperLists(String userId) {
		return jdbc.sql("""
				SELECT "paperId", "status"
				FROM "user_paper"
				WHERE "userId" = :userId
				ORDER BY "completedAt" ASC NULLS FIRST, "createdAt" ASC
				""")
				.param("userId", userId)
				.query(rows -> {
					var todo = new ArrayList<String>();
					var completed = new ArrayList<String>();
					while (rows.next()) {
						var papers = switch (Status.valueOf(rows.getString("status"))) {
							case TODO -> todo;
							case COMPLETED -> completed;
						};
						papers.add(rows.getString("paperId"));
					}
					return new PaperLists(List.copyOf(todo), List.copyOf(completed));
				});
	}

	public void addTodo(String userId, String paperId) {
		jdbc.sql("""
				INSERT INTO "user_paper" ("userId", "paperId", "status", "createdAt")
				VALUES (:userId, :paperId, 'TODO', statement_timestamp() AT TIME ZONE 'UTC')
				ON CONFLICT ("userId", "paperId") DO NOTHING
				""")
				.param("userId", userId)
				.param("paperId", paperId)
				.update();
	}

	public void complete(String userId, String paperId) {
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

	public void removeTodo(String userId, String paperId) {
		remove(userId, paperId, Status.TODO);
	}

	public void removeCompleted(String userId, String paperId) {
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

	public record PaperLists(List<String> todo, List<String> completed) {
	}
}
