package com.csrevision.attempts;

import com.csrevision.attempts.Attempts.Attempt;
import com.csrevision.attempts.Attempts.History;
import com.csrevision.attempts.Attempts.Trend;
import com.csrevision.papers.PaperId;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The signed-in user's attempts. The contract is in openapi/attempts.yml. The
 * user ID comes only from the verified token.
 */
@RestController
@RequestMapping("/api/v1/me/attempts")
class AttemptController {

	private final Attempts attempts;
	private final Clock clock;

	AttemptController(Attempts attempts, Clock clock) {
		this.attempts = attempts;
		this.clock = clock;
	}

	@GetMapping
	History history(@AuthenticationPrincipal Jwt token, @RequestParam String paperId) {
		PaperId.require(paperId);
		return attempts.history(token.getSubject(), paperId);
	}

	@GetMapping("/trends")
	List<Trend> trends(@AuthenticationPrincipal Jwt token) {
		return attempts.trends(token.getSubject());
	}

	@PutMapping("/{id}")
	ResponseEntity<Attempt> save(@AuthenticationPrincipal Jwt token, @PathVariable UUID id,
			@RequestBody NewAttempt body) {
		PaperId.require(body.paperId());
		int marks = requireMarks(body.marks());
		LocalDate attemptedOn = requireDate(body.attemptedOn());
		try {
			var saved = attempts.save(token.getSubject(), id, body.paperId(), marks, attemptedOn);
			return ResponseEntity.status(saved.created() ? HttpStatus.CREATED : HttpStatus.OK).body(saved.attempt());
		} catch (DataIntegrityViolationException e) {
			if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("attempt_user_id_fkey")) {
				throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The account no longer exists", e);
			}
			throw e;
		}
	}

	@PatchMapping("/{id}")
	Attempt edit(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @RequestBody Score body) {
		return attempts.edit(token.getSubject(), id, requireMarks(body.marks()), requireDate(body.attemptedOn()));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		attempts.delete(token.getSubject(), id);
	}

	private static int requireMarks(Integer marks) {
		if (marks == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Marks are missing");
		}
		return marks;
	}

	/**
	 * Accepts a date up to tomorrow in UTC, because it may already be tomorrow
	 * where the student is.
	 */
	private LocalDate requireDate(String value) {
		if (value == null || !value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The date must look like 2027-01-31");
		}
		LocalDate date;
		try {
			date = LocalDate.parse(value);
		} catch (DateTimeException e) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This date does not exist", e);
		}
		if (date.isAfter(LocalDate.now(clock.withZone(ZoneOffset.UTC)).plusDays(1))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The date is in the future");
		}
		return date;
	}

	record NewAttempt(String paperId, Integer marks, String attemptedOn) {
	}

	record Score(Integer marks, String attemptedOn) {
	}
}
