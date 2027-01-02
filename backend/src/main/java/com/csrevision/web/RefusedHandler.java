package com.csrevision.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class RefusedHandler {

	@ExceptionHandler
	ResponseEntity<Body> refused(Refused refused) {
		return ResponseEntity.status(refused.status()).body(new Body(refused.reason()));
	}

	record Body(String reason) {
	}
}
