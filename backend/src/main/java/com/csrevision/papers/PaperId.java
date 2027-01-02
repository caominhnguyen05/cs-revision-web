package com.csrevision.papers;

import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class PaperId {

	private static final Pattern FORM = Pattern.compile("[0-9]{4}_[a-z][0-9]{2}_qp_[0-9]{2}");

	private PaperId() {
	}

	/** Checks only the form: the database knows which papers exist. */
	public static void require(String paperId) {
		if (paperId == null || !FORM.matcher(paperId).matches()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed paper ID");
		}
	}
}
