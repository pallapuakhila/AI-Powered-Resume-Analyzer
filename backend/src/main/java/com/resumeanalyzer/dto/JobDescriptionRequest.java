package com.resumeanalyzer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JobDescriptionRequest(
		@NotBlank(message = "Job title is required.")
		@Size(max = 200, message = "Job title must not exceed 200 characters.")
		String title,

		@NotBlank(message = "Job description is required.")
		@Size(max = 20000, message = "Job description must not exceed 20,000 characters.")
		String description
) {
}
