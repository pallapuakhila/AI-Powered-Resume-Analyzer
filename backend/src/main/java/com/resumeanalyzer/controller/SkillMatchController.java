package com.resumeanalyzer.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resumeanalyzer.dto.SkillMatchRequest;
import com.resumeanalyzer.dto.SkillMatchResponse;
import com.resumeanalyzer.service.SkillMatchService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/skill-match")
public class SkillMatchController {

	private final SkillMatchService skillMatchService;

	public SkillMatchController(SkillMatchService skillMatchService) {
		this.skillMatchService = skillMatchService;
	}

	@PostMapping
	public ResponseEntity<SkillMatchResponse> calculateSkillMatch(
			@Valid @RequestBody SkillMatchRequest request) {
		return ResponseEntity.ok(skillMatchService.calculateSkillMatch(request));
	}
}
