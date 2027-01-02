package com.csrevision.web;

import org.springframework.http.HttpStatus;

/**
 * A request that the API understood and refuses. The site reads the reason, a
 * fixed code, to tell the user what to do.
 */
public class Refused extends RuntimeException {

	private final HttpStatus status;
	private final String reason;

	public Refused(HttpStatus status, String reason) {
		super(reason);
		this.status = status;
		this.reason = reason;
	}

	HttpStatus status() {
		return status;
	}

	String reason() {
		return reason;
	}
}
