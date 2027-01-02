package com.csrevision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.csrevision.web.Input;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class InputTest {

	@Test
	void requiredTextIsTrimmed() {
		assertThat(Input.requireText("  Logic \n gates ", 200)).isEqualTo("Logic \n gates");
		assertThat(Input.requireText(" " + "a".repeat(200) + " ", 200)).hasSize(200);
		// A character outside the basic plane counts once, as in the database.
		assertThat(Input.requireText("\uD83D\uDE00".repeat(200), 200)).hasSize(400);
	}

	/** Pasted text often has non-breaking spaces. */
	@Test
	void nonBreakingSpacesAreSpaces() {
		assertThat(Input.requireText("\u00A0\u2007 Logic\u00A0gates \u202F", 200)).isEqualTo("Logic\u00A0gates");
		assertBadRequest(() -> Input.requireText("\u00A0 \u00A0", 200));
	}

	static Stream<String> unusableText() {
		return Stream.of("   ", "", null, "a\u0000b", "a\u0000", "a".repeat(201));
	}

	@ParameterizedTest
	@MethodSource("unusableText")
	void refusesUnusableRequiredText(String value) {
		assertBadRequest(() -> Input.requireText(value, 200));
	}

	@Test
	void optionalTextMayBeEmpty() {
		assertThat(Input.optionalText(null, 200)).isEmpty();
		assertThat(Input.optionalText("  ", 200)).isEmpty();
		assertThat(Input.optionalText(" Notes ", 200)).isEqualTo("Notes");
		assertBadRequest(() -> Input.optionalText("a\u0000", 200));
		assertBadRequest(() -> Input.optionalText("a".repeat(201), 200));
	}

	@Test
	void linksAreTrimmed() {
		assertThat(Input.links(null)).isEmpty();
		assertThat(Input.links(List.of(" https://docs.google.com/d/1 ", "HTTP://my_school.example.test:80/a?b=c#d")))
				.containsExactly("https://docs.google.com/d/1", "HTTP://my_school.example.test:80/a?b=c#d");
		assertThat(Input.links(Collections.nCopies(10, "https://a.b/" + "c".repeat(1988)))).hasSize(10);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"", "javascript:alert(1)", "ftp://a.b", "docs.google.com/x", "https://", "//a.b", "https:a.b",
			"https:///path", "https://user@", "https://:443", "https://a b", "https://a.b/\u0000" })
	void refusesOtherLinks(String link) {
		assertBadRequest(() -> Input.links(List.of(link)));
	}

	@Test
	void refusesTooManyOrTooLongLinks() {
		assertBadRequest(() -> Input.links(Collections.nCopies(11, "https://a.b")));
		assertBadRequest(() -> Input.links(List.of("https://a.b/" + "c".repeat(1989))));
		assertBadRequest(() -> Input.links(Arrays.asList("https://a.b", null)));
	}

	private static void assertBadRequest(ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class,
				e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
	}
}
