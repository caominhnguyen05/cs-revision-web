package com.csrevision.papers;

import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PaperSearchController {
	private final PaperSearch search;

	PaperSearchController(PaperSearch search) {
		this.search = search;
	}

	@GetMapping("/api/v1/papers/search")
	PaperSearch.Page search(@RequestParam MultiValueMap<String, String> params) {
		return search.search(PaperSearchQuery.parse(params));
	}

	@ExceptionHandler(PaperSearchQuery.InvalidParameter.class)
	ResponseEntity<SearchError> invalid(PaperSearchQuery.InvalidParameter error) {
		return ResponseEntity.badRequest().body(new SearchError(error.field, error.reason));
	}

	record SearchError(String field, String reason) {
	}
}
