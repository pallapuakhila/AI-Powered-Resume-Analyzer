package com.resumeanalyzer.dto;

import java.time.Instant;
import java.util.List;

public record SuggestionsResponse(
		Long jobDescriptionId,
		String jobTitle,
		String model,
		Instant generatedAt,
		List<String> resumeImprovementSuggestions,
		List<MissingSkillRecommendation> missingSkillRecommendations,
		List<InterviewQuestion> interviewQuestions
) {
	public record MissingSkillRecommendation(
			String skill,
			String recommendation
	) {
	}

	public record InterviewQuestion(
			String question,
			String category,
			String answerGuidance
	) {
	}
}
