package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class PaperSearchApiTest extends ApiTest {
	private static final String PATH = "/api/v1/papers/search";
	private final JsonMapper json = new JsonMapper();

	@ParameterizedTest
	@CsvSource({
		"q=9618%2F12,9618_s25_qp_12",
		"q=9618+s24+12,9618_s24_qp_12",
		"q=0478_s24_qp_11,0478_s24_qp_11",
		"q=May+June+2024+paper+1,0478_s24_qp_11",
		"q=May+June+2024+paper+1&program=a-level&variant=3,9618_s24_qp_13",
		"q=+9618++S24+12+&utm_source=shared,9618_s24_qp_12"
	})
	void findsPapersAnonymously(String query, String firstId) throws Exception {
		assertThat(ids(page(query))).first().isEqualTo(firstId);
	}

	@Test
	void filtersEveryMatchAndOrdersSeriesTies() throws Exception {
		assertThat(ids(page("q=May+June+2024+paper+1"))).containsExactly(
				"0478_s24_qp_11", "0478_s24_qp_12", "0478_s24_qp_13",
				"9618_s24_qp_11", "9618_s24_qp_12", "9618_s24_qp_13");
		assertThat(ids(page("q=0478_s24_qp_11&program=a-level"))).isEmpty();
		assertThat(ids(page("q=9618+unrelated"))).isEmpty();
		assertThat(ids(page("q=9618+%25"))).isEmpty();
		assertThat(ids(page("q=ma&year=2024&program=igcse&component=1"))).containsExactly(
				"0478_s24_qp_11", "0478_s24_qp_12", "0478_s24_qp_13");
	}

	/** Searches that read a number wrongly unless the words around it count. */
	@ParameterizedTest
	@CsvSource({
		"q=paper+1+variant+2+2024&program=a-level, 9618_w24_qp_12 9618_s24_qp_12",
		"q=Component+1+%C2%B7+Variant+2&year=2024&season=mj, 0478_s24_qp_12 9618_s24_qp_12",
		"q=component+12+9618+s24, 9618_s24_qp_12",
		"q=9618+s24+variant+2&component=1, 9618_s24_qp_12",
		"q=9618+s24+variant+4, ''",
		"q=9618%2F12%2FM%2FJ%2F24, 9618_s24_qp_12",
		"q=9618%2F12%2FM%2FJ%2F23, 9618_s23_qp_12",
		"q=9618%2F12%2FO%2FN%2F24, 9618_w24_qp_12",
		"q=9618%2F12%2FM%2FJ%2F2024, 9618_s24_qp_12",
		"q=9618%2F12%2FM%2FJ%2F24&year=2024, 9618_s24_qp_12",
		"q=9618%2F12%2FM%2FJ%2F24&year=2023, ''",
		"q=May%2FJune+23+paper+1&program=igcse, 0478_s23_qp_11 0478_s23_qp_12 0478_s23_qp_13",
		"q=June+23+paper+11&program=igcse, 0478_s23_qp_11",
		"q=9618+May+June+12+2024, 9618_s24_qp_12",
		"q=9618+May+June+12&year=2024, 9618_s24_qp_12",
		"q=9618+s24+May+June+12, 9618_s24_qp_12"
	})
	void readsNumbersByTheWordsAroundThem(String query, String expectedIds) throws Exception {
		var expected = expectedIds.isEmpty() ? List.<String>of() : List.of(expectedIds.split(" "));
		assertThat(ids(page(query))).containsExactlyElementsOf(expected);
	}

	@Test
	void describesAPaperLikeTheListing() throws Exception {
		var listing = json.readTree(send("GET", "/api/v1/papers?program=a-level", null).body());
		var found = page("q=9618_s24_qp_12").get("items").get(0);
		assertThat(found.get("maxMark").asInt()).isPositive();
		assertThat(listing).contains(found);
	}

	@Test
	void rejectsTextThatPostgresCannotStore() throws Exception {
		assertError("q=a%00b", "q", "invalid");
		assertError("q=%00", "q", "invalid");
	}

	@Test
	void pagesInOrderAndReturnsTotalEvenPastTheEnd() throws Exception {
		var first = page("component=1");
		var second = page("component=1&page=2");
		var pastEnd = page("component=1&page=10000");
		assertThat(ids(first)).hasSize(20).doesNotContainAnyElementsOf(ids(second));
		assertThat(ids(second)).hasSize(20);
		assertThat(first.get("pageSize").asInt()).isEqualTo(20);
		assertThat(second.get("page").asInt()).isEqualTo(2);
		assertThat(pastEnd.get("total").asLong()).isEqualTo(first.get("total").asLong()).isGreaterThan(40);
		assertThat(ids(pastEnd)).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({
		"page=1&page=1,page,duplicate",
		"program=igcse&component=3,component,invalid",
		"page=2147483648,page,invalid",
		"page=1.5,page,invalid",
		"year=,year,invalid",
		"season=nov,season,invalid"
	})
	void reportsTheInvalidField(String query, String field, String reason) throws Exception {
		assertError(query, field, reason);
	}

	@Test
	void measuresRawQueryInCodePoints() throws Exception {
		String emoji = "%F0%9F%93%84";
		assertThat(ids(page("q=" + emoji.repeat(100)))).isEmpty();
		assertError("q=+" + emoji.repeat(100), "q", "too_long");
	}

	private JsonNode page(String query) throws Exception {
		var response = send("GET", PATH + "?" + query, null);
		assertThat(response.statusCode()).isEqualTo(200);
		return json.readTree(response.body());
	}

	private void assertError(String query, String field, String reason) throws Exception {
		var response = send("GET", PATH + "?" + query, null);
		assertThat(response.statusCode()).isEqualTo(400);
		assertThat(json.readTree(response.body())).isEqualTo(
				json.readTree("{\"field\":\"%s\",\"reason\":\"%s\"}".formatted(field, reason)));
	}

	private static List<String> ids(JsonNode page) {
		var ids = new ArrayList<String>();
		for (var item : page.get("items")) {
			ids.add(item.get("id").asString());
		}
		return ids;
	}
}
