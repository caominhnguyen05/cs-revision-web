package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the examples that the site's tests also use, and compares every ID in order.
 * It has its own database, because the examples need exact sets of papers.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@DirtiesContext // closes the connections before the database is deleted
class PaperSearchFixtureTest {

	private static final String DATABASE = "search_test_" + UUID.randomUUID().toString().replace("-", "");
	private static final String URL = TestDatabase.urlOf(DATABASE);
	private static final JsonMapper JSON = new JsonMapper();
	private static final JsonNode FIXTURES = JSON.readTree(Path.of("../tests/fixtures/paper-search/cases.json"));
	private static String loaded;

	@LocalServerPort
	int port;

	@DynamicPropertySource
	static void createDatabase(DynamicPropertyRegistry registry) throws SQLException {
		TestDatabase.execute(TestDatabase.URL, "CREATE DATABASE " + DATABASE);
		Flyway.configure().dataSource(URL, TestDatabase.USERNAME, TestDatabase.PASSWORD).load().migrate();
		registry.add("spring.datasource.url", () -> URL);
		registry.add("spring.datasource.username", () -> TestDatabase.USERNAME);
		registry.add("spring.datasource.password", () -> TestDatabase.PASSWORD);
	}

	@AfterAll
	static void dropDatabase() throws SQLException {
		TestDatabase.execute(TestDatabase.URL, "DROP DATABASE IF EXISTS " + DATABASE + " WITH (FORCE)");
	}

	static Stream<Arguments> cases() {
		return FIXTURES.get("cases").valueStream()
				.map(example -> Arguments.of(example.get("name").asString(), example));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("cases")
	void answersTheSharedExample(String name, JsonNode example) throws Exception {
		load(example.get("dataset").asString());
		var response = HttpProbe.get(port, "/api/v1/papers/search?" + example.get("query").asString());
		var body = JSON.readTree(response.body());
		var expected = example.get("expected");

		assertThat(response.statusCode()).isEqualTo(example.get("status").asInt());
		if (response.statusCode() != 200) {
			assertThat(body).isEqualTo(expected);
			return;
		}
		assertThat(ids(body)).containsExactlyElementsOf(
				expected.get("ids").valueStream().map(JsonNode::asString).toList());
		for (String field : List.of("total", "page", "pageSize")) {
			assertThat(body.get(field).asInt()).as(field).isEqualTo(expected.get(field).asInt());
		}
	}

	@Test
	void allPagesTogetherListEveryPaperOnceInOrder() throws Exception {
		var expected = new ArrayList<>(load("synthetic"));
		expected.sort(Comparator.comparing((String id) -> id.substring(6, 8), Comparator.reverseOrder()) // year
				.thenComparing(id -> id.charAt(5), Comparator.reverseOrder()) // w, then s
				.thenComparing(id -> id.substring(0, 4)) // syllabus
				.thenComparing(id -> id.substring(12))); // component and variant

		var found = new ArrayList<String>();
		for (int page = 1; page <= Math.ceilDiv(expected.size(), 20); page++) {
			var response = HttpProbe.get(port, "/api/v1/papers/search?page=" + page);
			found.addAll(ids(JSON.readTree(response.body())));
		}
		assertThat(found).containsExactlyElementsOf(expected);
	}

	/** Replaces all papers with a dataset, in a mixed order so that no result is in order by chance. */
	private static List<String> load(String dataset) throws SQLException {
		var ids = new ArrayList<>(idsOf(FIXTURES.get("datasets").get(dataset)));
		if (!dataset.equals(loaded)) {
			Collections.shuffle(ids, new Random(1));
			String rows = ids.stream().map(PaperSearchFixtureTest::row).collect(Collectors.joining(", "));
			TestDatabase.execute(URL, """
					DELETE FROM "paper";
					INSERT INTO "paper" ("id", "program", "year", "season", "component", "variant", "max_mark") VALUES
					""" + rows);
			loaded = dataset;
		}
		return ids;
	}

	private static List<String> idsOf(JsonNode dataset) {
		if (dataset.has("ids")) {
			return dataset.get("ids").valueStream().map(JsonNode::asString).toList();
		}
		var ids = new ArrayList<String>();
		for (var syllabus : dataset.get("syllabusCodes")) {
			for (int year = dataset.get("firstYear").asInt(); year <= dataset.get("lastYear").asInt(); year++) {
				for (var season : dataset.get("seasonCodes")) {
					for (var component : dataset.get("components")) {
						for (var variant : dataset.get("variants")) {
							ids.add("%s_%s%02d_qp_%d%d".formatted(syllabus.asString(), season.asString(), year % 100,
									component.asInt(), variant.asInt()));
						}
					}
				}
			}
		}
		return ids;
	}

	private static String row(String id) {
		return "('%s', '%s', 20%s, '%s', %s, %s, 75)".formatted(id,
				id.startsWith("0478") ? "IGCSE" : "A_LEVEL", id.substring(6, 8),
				id.charAt(5) == 's' ? "MAY_JUNE" : "OCT_NOV", id.charAt(12), id.charAt(13));
	}

	private static List<String> ids(JsonNode page) {
		return page.get("items").valueStream().map(item -> item.get("id").asString()).toList();
	}
}
