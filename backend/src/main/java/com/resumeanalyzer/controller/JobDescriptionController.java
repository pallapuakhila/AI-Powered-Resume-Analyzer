package com.resumeanalyzer.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resumeanalyzer.dto.JobDescriptionRequest;
import com.resumeanalyzer.dto.JobDescriptionResponse;
import com.resumeanalyzer.service.JobDescriptionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/job-descriptions")
public class JobDescriptionController {

	private final JobDescriptionService jobDescriptionService;

	public JobDescriptionController(JobDescriptionService jobDescriptionService) {
		this.jobDescriptionService = jobDescriptionService;
	}

	@PostMapping
	public ResponseEntity<JobDescriptionResponse> createJobDescription(
			@Valid @RequestBody JobDescriptionRequest request) {
		JobDescriptionResponse saved = jobDescriptionService.saveJobDescription(request);
		return ResponseEntity.status(HttpStatus.CREATED).body(saved);
	}

	@GetMapping
	public ResponseEntity<List<JobDescriptionResponse>> getAllJobDescriptions() {
		return ResponseEntity.ok(jobDescriptionService.getAllJobDescriptions());
	}

	@GetMapping("/{id}")
	public ResponseEntity<JobDescriptionResponse> getJobDescriptionById(@PathVariable Long id) {
		return ResponseEntity.ok(jobDescriptionService.getJobDescriptionById(id));
	}
}
