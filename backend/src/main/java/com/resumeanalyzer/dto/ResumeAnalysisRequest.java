package com.resumeanalyzer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ResumeAnalysisRequest(
		@NotNull(message = "Job description ID is required.")
		@Positive(message = "Job description ID must be a positive number.")
		Long jobDescriptionId,

		@NotBlank(message = "Resume text is required.")
		@Size(max = 50000, message = "Resume text must not exceed 50,000 characters.")
		String resumeText
) {
}
