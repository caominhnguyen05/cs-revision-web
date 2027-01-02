package com.csrevision.web;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Checks of what users type. Each answers 400. */
public final class Input {

	private static final int MAX_LINKS = 10;
	private static final int MAX_LINK_LENGTH = 2000;

	private Input() {
	}

	/** The trimmed text, which must not be empty. */
	public static String requireText(String value, int max) {
		String text = optionalText(value, max);
		if (text.isEmpty()) {
			throw invalid("Text is missing");
		}
		return text;
	}

	/** The trimmed text, or "" if there is none. */
	public static String optionalText(String value, int max) {
		if (value == null) {
			return "";
		}
		// The database cannot store this character.
		if (value.indexOf('\0') >= 0) {
			throw invalid("Text must not contain NUL characters");
		}
		String text = trim(value);
		// Characters as the database counts them, not UTF-16 units.
		if (text.codePointCount(0, text.length()) > max) {
			throw invalid("Text is longer than " + max + " characters");
		}
		return text;
	}

	/** Like strip(), but non-breaking spaces are spaces too. */
	private static String trim(String value) {
		int start = 0;
		int end = value.length();
		while (start < end && isSpace(value.charAt(start))) {
			start++;
		}
		while (end > start && isSpace(value.charAt(end - 1))) {
			end--;
		}
		return value.substring(start, end);
	}

	private static boolean isSpace(char c) {
		return Character.isWhitespace(c) || Character.isSpaceChar(c);
	}

	/** Only web links, because a link such as "javascript:" would run on the site. */
	public static List<String> links(List<String> links) {
		if (links == null) {
			return List.of();
		}
		if (links.size() > MAX_LINKS) {
			throw invalid("There are more than " + MAX_LINKS + " links");
		}
		return links.stream().map(Input::link).toList();
	}

	private static String link(String value) {
		String link = requireText(value, MAX_LINK_LENGTH);
		try {
			var uri = new URI(link);
			String scheme = uri.getScheme();
			// Not getHost(), which is null for names with "_" or letters outside ASCII.
			String authority = uri.getRawAuthority();
			if (scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
					&& authority != null && !authority.matches("(.*@)?(:.*)?")) {
				return link;
			}
		} catch (URISyntaxException e) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This is not a link", e);
		}
		throw invalid("A link must start with http:// or https://");
	}

	private static ResponseStatusException invalid(String message) {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}
}
