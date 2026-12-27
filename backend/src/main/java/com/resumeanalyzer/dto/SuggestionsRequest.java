package com.resumeanalyzer.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SuggestionsRequest(
		@NotNull(message = "Job description ID is required.")
		@Positive(message = "Job description ID must be a positive number.")
		Long jobDescriptionId,

		@NotBlank(message = "Resume text is required.")
		@Size(max = 50000, message = "Resume text must not exceed 50,000 characters.")
		String resumeText,

		@Size(max = 100, message = "Missing skills list must not exceed 100 items.")
		List<
				@NotBlank(message = "Missing skills must not contain blank entries.")
				@Size(max = 150, message = "Each missing skill must not exceed 150 characters.")
				String> missingSkills
) {
}
