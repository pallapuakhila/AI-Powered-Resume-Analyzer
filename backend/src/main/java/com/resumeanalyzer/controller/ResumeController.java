package com.resumeanalyzer.controller;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.resumeanalyzer.dto.ResumeExtractionResponse;
import com.resumeanalyzer.service.ResumeTextExtractionService;

@RestController
@RequestMapping("/api/resumes")
public class ResumeController {

	private final ResumeTextExtractionService resumeTextExtractionService;

	public ResumeController(ResumeTextExtractionService resumeTextExtractionService) {
		this.resumeTextExtractionService = resumeTextExtractionService;
	}

	@PostMapping(value = "/extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<ResumeExtractionResponse> extractResumeText(
			@RequestParam("file") MultipartFile file) {
		ResumeExtractionResponse response = resumeTextExtractionService.extractText(file);
		return ResponseEntity.ok(response);
	}
}
