package com.csrevision.roles;

import com.csrevision.roles.Roles.Role;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The signed-in user's role. The contract is in openapi/roles.yml. The user ID
 * comes only from the verified token.
 */
@RestController
@RequestMapping("/api/v1/me/role")
class RoleController {

	private final Roles roles;

	RoleController(Roles roles) {
		this.roles = roles;
	}

	@GetMapping
	Choice role(@AuthenticationPrincipal Jwt token) {
		return new Choice(roles.find(token.getSubject()).orElse(null));
	}

	@PutMapping
	Choice choose(@AuthenticationPrincipal Jwt token, @RequestBody Choice body) {
		if (body.role() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The role is missing");
		}
		try {
			return new Choice(roles.choose(token.getSubject(), body.role()));
		} catch (DataIntegrityViolationException e) {
			if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("user_role_user_id_fkey")) {
				throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The account no longer exists", e);
			}
			throw e;
		}
	}

	/** The role is null until the user has chosen. */
	record Choice(Role role) {
	}
}
