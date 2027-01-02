package com.csrevision.classrooms;

import com.csrevision.classrooms.Classrooms.Classroom;
import com.csrevision.classrooms.Classrooms.ClassroomSummary;
import com.csrevision.web.Input;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The signed-in user's classrooms. The contract is in openapi/classrooms.yml.
 * The user ID comes only from the verified token.
 */
@RestController
@RequestMapping("/api/v1/classrooms")
class ClassroomController {

	private static final int MAX_NAME_LENGTH = 200;

	private final Classrooms classrooms;

	ClassroomController(Classrooms classrooms) {
		this.classrooms = classrooms;
	}

	@GetMapping
	List<ClassroomSummary> list(@AuthenticationPrincipal Jwt token) {
		return classrooms.list(token.getSubject());
	}

	@GetMapping("/{id}")
	Classroom get(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		return classrooms.get(token.getSubject(), id);
	}

	@PutMapping("/{id}")
	ResponseEntity<Classroom> create(@AuthenticationPrincipal Jwt token, @PathVariable UUID id,
			@RequestBody Details body) {
		var saved = classrooms.create(token.getSubject(), id, requireName(body), requireSubjects(body));
		return ResponseEntity.status(saved.created() ? HttpStatus.CREATED : HttpStatus.OK).body(saved.classroom());
	}

	@PatchMapping("/{id}")
	Classroom update(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @RequestBody Details body) {
		return classrooms.update(token.getSubject(), id, requireName(body), requireSubjects(body));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		classrooms.delete(token.getSubject(), id);
	}

	@PostMapping("/{id}/invitation")
	Classroom replaceInvitation(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
		return classrooms.replaceInvitation(token.getSubject(), id);
	}

	private static String requireName(Details body) {
		return Input.requireText(body.name(), MAX_NAME_LENGTH);
	}

	/** At least one. A subject that is sent twice counts once. */
	private static Set<Subject> requireSubjects(Details body) {
		if (body.subjects() == null || body.subjects().isEmpty()
				|| body.subjects().stream().anyMatch(Objects::isNull)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at least one subject");
		}
		return EnumSet.copyOf(body.subjects());
	}

	record Details(String name, List<Subject> subjects) {
	}
}
