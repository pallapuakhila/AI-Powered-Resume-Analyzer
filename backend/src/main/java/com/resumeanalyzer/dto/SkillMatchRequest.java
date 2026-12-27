package com.resumeanalyzer.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SkillMatchRequest(
		@NotNull(message = "Job description ID is required.")
		@Positive(message = "Job description ID must be a positive number.")
		Long jobDescriptionId,

		@NotEmpty(message = "Candidate skills list is required.")
		@Size(max = 200, message = "Candidate skills list must not exceed 200 items.")
		List<
				@NotBlank(message = "Candidate skills must not contain blank entries.")
				@Size(max = 150, message = "Each candidate skill must not exceed 150 characters.")
				String> candidateSkills
) {
}
