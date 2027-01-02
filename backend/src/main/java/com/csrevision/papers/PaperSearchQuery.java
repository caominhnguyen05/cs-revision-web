package com.csrevision.papers;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.util.MultiValueMap;

record PaperSearchQuery(String program, Integer year, String season, Integer component,
		Integer variant, String exactId, List<String> tokens, boolean contradictory, int page) {

	static final int PAGE_SIZE = 20;
	private static final Pattern PAPER_ID = Pattern.compile("(0478|9618)_([sw][0-9]{2})_qp_([1-4][1-3])");
	private static final Pattern SERIES = Pattern.compile("[sw][0-9]{2}");
	private static final Pattern FULL_YEAR = Pattern.compile("20[0-9]{2}");
	private static final Pattern PAPER_NUMBER = Pattern.compile("[1-4][1-3]");
	private static final Pattern SEPARATORS = Pattern.compile("[\\s/,.:;()·\\-]+|(?<=[\\p{L}0-9])_(?=[\\p{L}0-9])",
			Pattern.UNICODE_CHARACTER_CLASS);
	/** Words that end a season. Cambridge prints May/June 2024 as M/J/24. */
	private static final Set<String> SEASON_ENDS = Set.of(
			"may", "june", "j", "oct", "october", "nov", "november", "n");
	private static final Pattern FULL_IDENTITIES = Pattern.compile(
			"(?<![\\p{L}0-9_])" + PAPER_ID + "(?![\\p{L}0-9_])");

	static PaperSearchQuery parse(MultiValueMap<String, String> params) {
		String q = single(params, "q");
		if (q != null && q.codePointCount(0, q.length()) > 100) {
			throw new InvalidParameter("q", "too_long");
		}
		if (q != null && q.indexOf('\0') >= 0) {
			throw new InvalidParameter("q", "invalid"); // PostgreSQL text cannot hold it
		}
		var terms = new Terms();
		String program = single(params, "program");
		if (program != null) {
			terms.program = switch (program) {
				case "a-level" -> "A_LEVEL";
				case "igcse" -> "IGCSE";
				default -> throw new InvalidParameter("program", "invalid");
			};
		}
		String year = single(params, "year");
		terms.year = number(year, "year", 2000, 2099);
		if (year != null && year.length() != 4) {
			throw new InvalidParameter("year", "invalid");
		}
		String season = single(params, "season");
		if (season != null) {
			terms.season = switch (season) {
				case "mj" -> "MAY_JUNE";
				case "on" -> "OCT_NOV";
				default -> throw new InvalidParameter("season", "invalid");
			};
		}
		terms.component = number(single(params, "component"), "component", 1,
				"IGCSE".equals(terms.program) ? 2 : 4);
		terms.variant = number(single(params, "variant"), "variant", 1, 3);
		Integer page = number(single(params, "page"), "page", 1, 10_000);
		if (q != null) {
			terms.parse(q.toLowerCase(Locale.ROOT));
		}
		return terms.toQuery(page == null ? 1 : page);
	}

	private static String single(MultiValueMap<String, String> params, String field) {
		var values = params.get(field);
		if (values == null) {
			return null;
		}
		if (values.size() != 1) {
			throw new InvalidParameter(field, "duplicate");
		}
		return values.getFirst();
	}

	private static Integer number(String value, String field, int min, int max) {
		if (value == null) {
			return null;
		}
		if (value.matches("[0-9]+")) {
			try {
				int number = Integer.parseInt(value);
				if (number >= min && number <= max) {
					return number;
				}
			} catch (NumberFormatException ignored) {
				// Report overflow the same way as other out-of-range values.
			}
		}
		throw new InvalidParameter(field, "invalid");
	}

	static final class InvalidParameter extends RuntimeException {
		final String field;
		final String reason;

		InvalidParameter(String field, String reason) {
			this.field = field;
			this.reason = reason;
		}
	}

	private static final class Terms {
		private String program;
		private Integer year;
		private String season;
		private Integer component;
		private Integer variant;
		private final Set<String> tokens = new LinkedHashSet<>();
		private boolean contradictory;

		void parse(String text) {
			var identities = FULL_IDENTITIES.matcher(text);
			var remainder = new StringBuilder();
			while (identities.find()) {
				program = merge(program, databaseProgram(identities.group(1)));
				series(identities.group(2));
				paperNumber(identities.group(3));
				identities.appendReplacement(remainder, " ");
			}
			identities.appendTail(remainder);
			String[] words = SEPARATORS.split(remainder.toString());
			for (int index = 0; index < words.length; index++) {
				String word = words[index];
				String next = index + 1 < words.length ? words[index + 1] : "";
				switch (word + " " + next) {
					case "a level" -> program = merge(program, "A_LEVEL");
					case "may june", "m j" -> season = merge(season, "MAY_JUNE");
					case "oct nov", "october november", "o n" -> season = merge(season, "OCT_NOV");
					default -> {
						if (index > 0 && SEASON_ENDS.contains(words[index - 1]) && isShortYear(word, words)) {
							year = merge(year, 2000 + Integer.parseInt(word));
						} else if (Set.of("paper", "component").contains(word)
								&& (next.matches("[1-4]") || PAPER_NUMBER.matcher(next).matches())) {
							paperTerm(next);
							index++;
						} else if (word.equals("variant") && next.matches("[0-9]")) {
							variant = merge(variant, Integer.parseInt(next));
							index++;
						} else {
							parseWord(word);
						}
						continue;
					}
				}
				index++;
			}
			// Punctuation alone is a literal search rather than a request for the whole catalogue.
			if (words.length == 0 && !text.matches("(?U)\\s*") && remainder.toString().equals(text)) {
				tokens.add(text);
			}
		}

		/**
		 * Whether two digits after a season are its year. In "May June 12 2024" they are
		 * a paper number, because the search names another year.
		 */
		private boolean isShortYear(String word, String[] words) {
			if (!word.matches("[0-9]{2}")) {
				return false;
			}
			int shortYear = 2000 + Integer.parseInt(word);
			if (year != null) {
				return year == shortYear;
			}
			for (String other : words) {
				if (FULL_YEAR.matcher(other).matches() && Integer.parseInt(other) != shortYear
						|| SERIES.matcher(other).matches() && !other.endsWith(word)) {
					return false;
				}
			}
			return true;
		}

		private void parseWord(String word) {
			switch (word) {
				case "" -> { }
				case "0478", "igcse" -> program = merge(program, "IGCSE");
				case "9618", "alevel" -> program = merge(program, "A_LEVEL");
				default -> {
					if (SERIES.matcher(word).matches()) {
						series(word);
					} else if (FULL_YEAR.matcher(word).matches()) {
						year = merge(year, Integer.parseInt(word));
					} else if (word.matches("[1-4]") || PAPER_NUMBER.matcher(word).matches()) {
						paperTerm(word);
					} else {
						tokens.add(word);
					}
				}
			}
		}

		private void paperTerm(String term) {
			if (term.length() == 1) {
				component = merge(component, term.charAt(0) - '0');
			} else {
				paperNumber(term);
			}
		}

		private void paperNumber(String number) {
			component = merge(component, number.charAt(0) - '0');
			variant = merge(variant, number.charAt(1) - '0');
		}

		private void series(String series) {
			year = merge(year, 2000 + Integer.parseInt(series.substring(1)));
			season = merge(season, series.startsWith("s") ? "MAY_JUNE" : "OCT_NOV");
		}

		private <T> T merge(T current, T next) {
			if (current != null && !current.equals(next)) {
				contradictory = true;
				return current;
			}
			return next;
		}

		PaperSearchQuery toQuery(int page) {
			String exactId = program != null && year != null && season != null && component != null && variant != null
					? String.format(Locale.ROOT, "%s_%s%02d_qp_%d%d", program.equals("IGCSE") ? "0478" : "9618",
							season.equals("MAY_JUNE") ? "s" : "w", year % 100, component, variant)
					: null;
			return new PaperSearchQuery(program, year, season, component, variant, exactId, List.copyOf(tokens),
					contradictory, page);
		}

		private static String databaseProgram(String syllabus) {
			return syllabus.equals("0478") ? "IGCSE" : "A_LEVEL";
		}
	}
}
