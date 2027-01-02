package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import com.csrevision.papers.PaperCatalogue.Paper;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Anyone may list the papers. The site's browser tests compare every link. */
class PapersApiTest extends ApiTest {

	private static final Comparator<Paper> NEWEST_FIRST = Comparator
			.comparing(Paper::year).reversed()
			.thenComparing(Paper::season, Comparator.reverseOrder())
			.thenComparing(Paper::component)
			.thenComparing(Paper::variant);

	@ParameterizedTest
	@CsvSource({ "a-level,9618,106", "igcse,0478,102" })
	void listsEveryPaperOfTheProgramNewestFirst(String program, String subject, int count) throws Exception {
		var papers = papers(program);

		assertThat(papers).hasSize(count).isSortedAccordingTo(NEWEST_FIRST);
		assertThat(papers).allSatisfy(paper -> {
			assertThat(paper.program()).isEqualTo(program);
			assertThat(paper.id()).isEqualTo("%s_%s%02d_qp_%d%d".formatted(subject,
					paper.season().equals("MAY_JUNE") ? "s" : "w", paper.year() % 100, paper.component(), paper.variant()));
		});
	}

	@Test
	void describesAPaper() throws Exception {
		assertThat(send("GET", "/api/v1/papers?program=igcse", null).body())
				.contains("{\"id\":\"0478_s24_qp_11\",\"program\":\"igcse\",\"year\":2024,"
						+ "\"season\":\"MAY_JUNE\",\"component\":1,\"variant\":1,\"maxMark\":75}");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "?program=", "?program=IGCSE", "?program=banana" })
	void refusesAnUnknownProgram(String query) throws Exception {
		assertThat(send("GET", "/api/v1/papers" + query, null).statusCode()).isEqualTo(400);
	}

	@Test
	void onlyReadingIsPublic() throws Exception {
		assertThat(send("POST", "/api/v1/papers?program=igcse", null).statusCode()).isEqualTo(401);
		assertThat(send("GET", "/api/v1/papers/0478_s24_qp_11", null).statusCode()).isEqualTo(401);
	}

	@Test
	void onlyTheExactSearchGetIsPublic() throws Exception {
		assertThat(send("GET", "/api/v1/papers/search", null).statusCode()).isNotIn(401, 403);
		assertThat(send("POST", "/api/v1/papers/search", null).statusCode()).isEqualTo(401);
		assertThat(send("GET", "/api/v1/papers/search/extra", null).statusCode()).isEqualTo(401);
		assertThat(send("GET", "/api/v1/me/progress", null).statusCode()).isEqualTo(401);
	}

	private List<Paper> papers(String program) throws Exception {
		var response = send("GET", "/api/v1/papers?program=" + program, null);
		assertThat(response.statusCode()).isEqualTo(200);
		return new JsonMapper().readValue(response.body(), new TypeReference<>() {
		});
	}
}
