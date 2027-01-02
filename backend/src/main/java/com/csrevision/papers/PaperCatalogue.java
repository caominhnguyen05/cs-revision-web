package com.csrevision.papers;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class PaperCatalogue {

	private final JdbcClient jdbc;

	public PaperCatalogue(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@GetMapping("/api/v1/papers")
	public List<Paper> papers(@RequestParam String program) {
		String databaseProgram = switch (program) {
			case "a-level" -> "A_LEVEL";
			case "igcse" -> "IGCSE";
			default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown exam program");
		};

		return jdbc.sql("""
				SELECT "id", "program", "year", "season", "component", "variant", "max_mark"
				FROM "paper"
				WHERE "program" = CAST(:program AS "ExamProgram")
				ORDER BY "year" DESC, "season" DESC, "component", "variant"
				""")
				.param("program", databaseProgram)
				.query((row, index) -> mapPaper(row))
				.list();
	}

	static Paper mapPaper(ResultSet row) throws SQLException {
		String program = row.getString("program").equals("A_LEVEL") ? "a-level" : "igcse";
		return new Paper(row.getString("id"), program, row.getInt("year"), row.getString("season"),
				row.getInt("component"), row.getInt("variant"), row.getInt("max_mark"));
	}

	public record Paper(String id, String program, int year, String season, int component, int variant,
			int maxMark) {
	}
}
