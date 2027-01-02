package com.csrevision.papers;

import com.csrevision.papers.PaperCatalogue.Paper;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PaperSearch {
	private static final String ORDER = """
			exact_id DESC, exact_number DESC, whole_matches DESC, prefix_matches,
			year DESC, autumn DESC, syllabus, component, variant, id
			""";
	static final String SQL = """
			WITH criteria AS (
				SELECT CAST(:program AS "ExamProgram") AS program, CAST(:year AS integer) AS year,
				       CAST(:season AS "ExamSeason") AS season, CAST(:component AS integer) AS component,
				       CAST(:variant AS integer) AS variant, CAST(:exactId AS text) AS exact_id,
				       CAST(:tokens AS text[]) AS tokens
			), filtered AS (
				SELECT p.*, split_part(p.id, '_', 1) AS syllabus,
				       p.season = 'OCT_NOV' AS autumn,
				       (p.id = c.exact_id) IS TRUE AS exact_id,
				       (p.program = c.program AND p.component = c.component AND p.variant = c.variant) IS TRUE
				           AS exact_number,
				       c.tokens,
				       string_to_array(p.id, '_') ||
				           ARRAY[p.id, CAST(p.year AS text), 'paper', 'component', 'variant', 'cambridge',
				                 'computer', 'science'] ||
				           CASE WHEN p.program = 'A_LEVEL' THEN ARRAY['a', 'level', 'alevel']
				                ELSE ARRAY['igcse'] END ||
				           CASE WHEN p.season = 'MAY_JUNE' THEN ARRAY['may', 'june']
				                ELSE ARRAY['oct', 'nov', 'october', 'november'] END AS metadata
				FROM paper p CROSS JOIN criteria c
				WHERE (c.program IS NULL OR p.program = c.program)
				  AND (c.year IS NULL OR p.year = c.year)
				  AND (c.season IS NULL OR p.season = c.season)
				  AND (c.component IS NULL OR p.component = c.component)
				  AND (c.variant IS NULL OR p.variant = c.variant)
			), ranked AS (
				SELECT f.id, f.program, f.year, f.season, f.component, f.variant, f.max_mark,
				       f.syllabus, f.autumn, f.exact_id, f.exact_number, score.whole_matches, score.prefix_matches
				FROM filtered f
				CROSS JOIN LATERAL (
					SELECT count(*) FILTER (WHERE strength = 2) AS whole_matches,
					       count(*) FILTER (WHERE strength = 1) AS prefix_matches,
					       count(*) FILTER (WHERE strength = 0) AS missing_matches
					FROM (
						SELECT CASE WHEN term = ANY(f.metadata) THEN 2
						            WHEN EXISTS (SELECT 1 FROM unnest(f.metadata) AS word WHERE starts_with(word, term))
						            THEN 1 ELSE 0 END AS strength
						FROM unnest(f.tokens) AS term
					) matches
				) score
				WHERE score.missing_matches = 0
			), page_rows AS (
				SELECT * FROM ranked ORDER BY %s
				LIMIT :limit OFFSET :offset
			)
			SELECT result_count.total, page_rows.*
			FROM (SELECT count(*) AS total FROM ranked) result_count
			LEFT JOIN page_rows ON true
			ORDER BY %s
			""".formatted(ORDER, ORDER);

	private final JdbcClient jdbc;

	PaperSearch(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Page search(PaperSearchQuery query) {
		int limit = PaperSearchQuery.PAGE_SIZE;
		if (query.contradictory()) {
			return new Page(List.of(), 0, query.page(), limit);
		}
		return jdbc.sql(SQL)
				.param("program", query.program())
				.param("year", query.year())
				.param("season", query.season())
				.param("component", query.component())
				.param("variant", query.variant())
				.param("exactId", query.exactId())
				.param("tokens", query.tokens().toArray(String[]::new), Types.ARRAY)
				.param("limit", limit)
				.param("offset", (query.page() - 1) * limit)
				.query(rows -> {
					var items = new ArrayList<Paper>();
					long total = 0;
					while (rows.next()) {
						total = rows.getLong("total");
						if (rows.getString("id") != null) {
							items.add(PaperCatalogue.mapPaper(rows));
						}
					}
					return new Page(List.copyOf(items), total, query.page(), limit);
				});
	}

	record Page(List<Paper> items, long total, int page, int pageSize) {
	}
}
