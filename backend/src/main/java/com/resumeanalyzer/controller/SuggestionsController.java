package com.resumeanalyzer.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resumeanalyzer.dto.SuggestionsRequest;
import com.resumeanalyzer.dto.SuggestionsResponse;
import com.resumeanalyzer.service.SuggestionsService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/suggestions")
public class SuggestionsController {

	private final SuggestionsService suggestionsService;

	public SuggestionsController(SuggestionsService suggestionsService) {
		this.suggestionsService = suggestionsService;
	}

	@PostMapping
	public ResponseEntity<SuggestionsResponse> generateSuggestions(
			@Valid @RequestBody SuggestionsRequest request) {
		return ResponseEntity.ok(suggestionsService.generateSuggestions(request));
	}
}
