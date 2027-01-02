package com.csrevision.classrooms;

import com.csrevision.classrooms.Joining.Preview;
import com.csrevision.web.Refused;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Invitations, joining, leaving and removing. The contract is in
 * openapi/classrooms.yml. The user ID comes only from the verified token.
 */
@RestController
@RequestMapping("/api/v1")
class JoiningController {

	/** The stored forms. The site converts what people type. */
	private static final Pattern CODE = Pattern.compile("[A-HJKMNP-Z2-9]{8}");
	private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{22}");

	private final Joining joining;

	JoiningController(Joining joining) {
		this.joining = joining;
	}

	@GetMapping("/invitations/{token}")
	Preview invitation(@AuthenticationPrincipal Jwt jwt, @PathVariable String token) {
		// A damaged link is just one that no classroom has.
		if (!TOKEN.matcher(token).matches()) {
			throw new Refused(HttpStatus.NOT_FOUND, "UNKNOWN_INVITATION");
		}
		return joining.preview(jwt.getSubject(), token);
	}

	@PostMapping("/me/classrooms")
	Joined join(@AuthenticationPrincipal Jwt jwt, @RequestBody Invited body) {
		if ((body.code() == null) == (body.token() == null)
				|| !hasForm(body.code(), CODE) || !hasForm(body.token(), TOKEN)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Send a join code or a link token");
		}
		return new Joined(joining.join(jwt.getSubject(), body.code(), body.token()));
	}

	@DeleteMapping("/classrooms/{id}/students/{studentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable String studentId) {
		joining.remove(jwt.getSubject(), id, studentId);
	}

	private static boolean hasForm(String value, Pattern form) {
		return value == null || form.matcher(value).matches();
	}

	record Invited(String code, String token) {
	}

	record Joined(UUID classroomId) {
	}
}
