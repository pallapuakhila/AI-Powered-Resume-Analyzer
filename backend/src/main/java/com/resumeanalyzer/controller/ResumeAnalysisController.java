package com.resumeanalyzer.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resumeanalyzer.dto.ResumeAnalysisRequest;
import com.resumeanalyzer.dto.ResumeAnalysisResponse;
import com.resumeanalyzer.service.ResumeAnalysisService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/analysis")
public class ResumeAnalysisController {

	private final ResumeAnalysisService resumeAnalysisService;

	public ResumeAnalysisController(ResumeAnalysisService resumeAnalysisService) {
		this.resumeAnalysisService = resumeAnalysisService;
	}

	@PostMapping
	public ResponseEntity<ResumeAnalysisResponse> analyzeResume(
			@Valid @RequestBody ResumeAnalysisRequest request) {
		return ResponseEntity.ok(resumeAnalysisService.analyzeResume(request));
	}
}
