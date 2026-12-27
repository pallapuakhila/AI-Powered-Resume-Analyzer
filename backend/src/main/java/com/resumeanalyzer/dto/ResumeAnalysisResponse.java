package com.resumeanalyzer.dto;

import java.time.Instant;
import java.util.List;

public record ResumeAnalysisResponse(
		Long jobDescriptionId,
		String jobTitle,
		String model,
		Instant analyzedAt,
		String candidateSummary,
		List<String> relevantSkills,
		List<String> relevantExperienceProjects,
		String educationRelevance,
		List<String> strengths,
		List<String> areasNeedingImprovement
) {
}
