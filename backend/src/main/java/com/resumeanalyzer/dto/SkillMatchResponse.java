package com.resumeanalyzer.dto;

import java.time.Instant;
import java.util.List;

public record SkillMatchResponse(
		Long jobDescriptionId,
		String jobTitle,
		String model,
		Instant evaluatedAt,
		List<String> requiredSkills,
		List<String> candidateSkills,
		List<String> matchedSkills,
		List<String> missingSkills,
		int totalRequiredSkills,
		int matchedSkillCount,
		int missingSkillCount,
		double matchPercentage,
		String formula
) {
}
