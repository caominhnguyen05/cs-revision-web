package com.csrevision.progress;

import com.csrevision.progress.PaperProgress.PaperLists;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The signed-in user's papers. The contract is in openapi/progress.yml. The user
 * ID comes only from the verified token.
 */
@RestController
@RequestMapping("/api/v1/me/progress")
class ProgressController {

	private static final Pattern PAPER_ID = Pattern.compile("[0-9]{4}_[a-z][0-9]{2}_qp_[0-9]{2}");

	private final PaperProgress progress;

	ProgressController(PaperProgress progress) {
		this.progress = progress;
	}

	@GetMapping
	PaperLists lists(@AuthenticationPrincipal Jwt token) {
		return progress.getPaperLists(token.getSubject());
	}

	@PutMapping("/{paperId}/todo")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void addTodo(@AuthenticationPrincipal Jwt token, @PathVariable String paperId) {
		requirePaperId(paperId);
		save(() -> progress.addTodo(token.getSubject(), paperId));
	}

	@PutMapping("/{paperId}/completed")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void complete(@AuthenticationPrincipal Jwt token, @PathVariable String paperId) {
		requirePaperId(paperId);
		save(() -> progress.complete(token.getSubject(), paperId));
	}

	@DeleteMapping("/{paperId}/todo")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void removeTodo(@AuthenticationPrincipal Jwt token, @PathVariable String paperId) {
		requirePaperId(paperId);
		progress.removeTodo(token.getSubject(), paperId);
	}

	@DeleteMapping("/{paperId}/completed")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void removeCompleted(@AuthenticationPrincipal Jwt token, @PathVariable String paperId) {
		requirePaperId(paperId);
		progress.removeCompleted(token.getSubject(), paperId);
	}

	private static void requirePaperId(String paperId) {
		if (!PAPER_ID.matcher(paperId).matches()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed paper ID");
		}
	}

	/** The foreign keys know whether the paper and the user exist. */
	private static void save(Runnable write) {
		try {
			write.run();
		} catch (DataIntegrityViolationException e) {
			String cause = String.valueOf(e.getMostSpecificCause().getMessage());
			if (cause.contains("user_paper_paperId_fkey")) {
				throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown paper", e);
			}
			if (cause.contains("user_paper_userId_fkey")) {
				throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The account no longer exists", e);
			}
			throw e;
		}
	}
}
