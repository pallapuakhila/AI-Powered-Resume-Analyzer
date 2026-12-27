package com.resumeanalyzer.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resumeanalyzer.dto.SuggestionsRequest;
import com.resumeanalyzer.dto.SuggestionsResponse;
import com.resumeanalyzer.dto.SuggestionsResponse.InterviewQuestion;
import com.resumeanalyzer.dto.SuggestionsResponse.MissingSkillRecommendation;
import com.resumeanalyzer.exception.GeminiApiException;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.model.JobDescription;
import com.resumeanalyzer.repository.JobDescriptionRepository;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class SuggestionsService {

	private static final Pattern MULTIPLE_WHITESPACE_PATTERN = Pattern.compile("\\s+");

	private static final Map<String, Object> SUGGESTIONS_RESPONSE_SCHEMA = Map.of(
			"type", "OBJECT",
			"properties", Map.of(
					"resumeImprovementSuggestions", Map.of(
							"type", "ARRAY",
							"items", Map.of("type", "STRING")
					),
					"missingSkillRecommendations", Map.of(
							"type", "ARRAY",
							"items", Map.of(
									"type", "OBJECT",
									"properties", Map.of(
											"skill", Map.of("type", "STRING"),
											"recommendation", Map.of("type", "STRING")
									),
									"required", List.of("skill", "recommendation")
							)
					),
					"interviewQuestions", Map.of(
							"type", "ARRAY",
							"items", Map.of(
									"type", "OBJECT",
									"properties", Map.of(
											"question", Map.of("type", "STRING"),
											"category", Map.of("type", "STRING"),
											"answerGuidance", Map.of("type", "STRING")
									),
									"required", List.of("question", "category", "answerGuidance")
							)
					)
			),
			"required", List.of(
					"resumeImprovementSuggestions",
					"missingSkillRecommendations",
					"interviewQuestions"
			)
	);

	private final JobDescriptionRepository jobDescriptionRepository;
	private final GeminiClient geminiClient;
	private final ObjectMapper objectMapper;

	public SuggestionsService(
			JobDescriptionRepository jobDescriptionRepository,
			GeminiClient geminiClient,
			ObjectMapper objectMapper) {
		this.jobDescriptionRepository = jobDescriptionRepository;
		this.geminiClient = geminiClient;
		this.objectMapper = objectMapper;
	}

	@Transactional(readOnly = true)
	public SuggestionsResponse generateSuggestions(SuggestionsRequest request) {
		JobDescription jobDescription = jobDescriptionRepository.findById(request.jobDescriptionId())
				.orElseThrow(() -> new ResourceNotFoundException(
						"Job description not found with id: " + request.jobDescriptionId()
				));

		List<String> missingSkills = deduplicateSkills(request.missingSkills());
		String prompt = buildPrompt(
				request.resumeText().trim(),
				jobDescription.getTitle(),
				jobDescription.getDescription(),
				missingSkills
		);

		String rawJson = geminiClient.generateJsonContent(prompt, SUGGESTIONS_RESPONSE_SCHEMA);
		return parseResponse(rawJson, jobDescription, missingSkills);
	}

	String buildPrompt(
			String resumeText,
			String jobTitle,
			String jobDescription,
			List<String> missingSkills) {
		String missingSkillsSection = missingSkills.isEmpty()
				? "None (the candidate matched all extracted required skills)."
				: String.join(", ", missingSkills);

		return """
				You are a senior technical recruiter and interview coach.
				Generate personalized, actionable resume improvement suggestions, missing-skill recommendations, and interview preparation questions grounded strictly in the provided resume text, job description, and missing skills list.
				Use only facts present in the inputs; do NOT invent degrees, jobs, projects, metrics, or skills the candidate does not have.
				Do NOT calculate or include any match percentage or numeric score.

				Return a JSON object with exactly these keys:
				- resumeImprovementSuggestions: array of concise, specific resume improvement suggestions tailored to this resume and job description (3 to 6 items)
				- missingSkillRecommendations: array of objects with "skill" and "recommendation" explaining practical ways to build or demonstrate each skill in the Missing Skills list below. If Missing Skills is "None", return an empty array [].
				- interviewQuestions: array of 5 to 7 relevant technical and project-based interview questions based on the resume and job description. Each object must have:
				  - "question": the interview question string
				  - "category": e.g. "Technical" or "Project"
				  - "answerGuidance": clear sample answer guidance grounded in the candidate's actual projects/skills and the job requirements

				Job Title:
				%s

				Job Description:
				%s

				Missing Skills:
				%s

				Resume Text:
				%s
				""".formatted(jobTitle, jobDescription, missingSkillsSection, resumeText);
	}

	private SuggestionsResponse parseResponse(
			String rawText,
			JobDescription jobDescription,
			List<String> requestedMissingSkills) {
		String cleanedJson = stripCodeFences(rawText);
		JsonNode root;
		try {
			root = objectMapper.readTree(cleanedJson);
		} catch (JacksonException ex) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI returned invalid JSON that could not be parsed.",
					ex
			);
		}

		if (root == null || !root.isObject()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI returned an unexpected JSON structure."
			);
		}

		List<String> resumeImprovementSuggestions = requireStringArray(root, "resumeImprovementSuggestions");
		List<MissingSkillRecommendation> parsedRecommendations = parseMissingSkillRecommendations(root);
		List<MissingSkillRecommendation> missingSkillRecommendations = requestedMissingSkills.isEmpty()
				? List.of()
				: parsedRecommendations;
		List<InterviewQuestion> interviewQuestions = parseInterviewQuestions(root);

		return new SuggestionsResponse(
				jobDescription.getId(),
				jobDescription.getTitle(),
				geminiClient.getModel(),
				Instant.now(),
				resumeImprovementSuggestions,
				missingSkillRecommendations,
				interviewQuestions
		);
	}

	private List<String> requireStringArray(JsonNode root, String fieldName) {
		JsonNode node = root.path(fieldName);
		if (!node.isArray()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI response field '" + fieldName + "' must be an array of strings."
			);
		}
		List<String> items = new ArrayList<>();
		for (JsonNode element : node) {
			if (!element.isString()) {
				throw new GeminiApiException(
						HttpStatus.BAD_GATEWAY,
						"Gemini AI response field '" + fieldName + "' must contain only strings."
				);
			}
			String value = element.asString().trim();
			if (!value.isEmpty()) {
				items.add(value);
			}
		}
		return List.copyOf(items);
	}

	private List<MissingSkillRecommendation> parseMissingSkillRecommendations(JsonNode root) {
		JsonNode node = root.path("missingSkillRecommendations");
		if (!node.isArray()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI response field 'missingSkillRecommendations' must be an array."
			);
		}

		List<MissingSkillRecommendation> recommendations = new ArrayList<>();
		for (JsonNode item : node) {
			if (!item.isObject()) {
				throw new GeminiApiException(
						HttpStatus.BAD_GATEWAY,
						"Each entry in 'missingSkillRecommendations' must be an object."
				);
			}
			String skill = requireNonBlankField(item, "skill", "missingSkillRecommendations");
			String recommendation = requireNonBlankField(item, "recommendation", "missingSkillRecommendations");
			recommendations.add(new MissingSkillRecommendation(skill, recommendation));
		}
		return List.copyOf(recommendations);
	}

	private List<InterviewQuestion> parseInterviewQuestions(JsonNode root) {
		JsonNode node = root.path("interviewQuestions");
		if (!node.isArray()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI response field 'interviewQuestions' must be an array."
			);
		}

		List<InterviewQuestion> questions = new ArrayList<>();
		for (JsonNode item : node) {
			if (!item.isObject()) {
				throw new GeminiApiException(
						HttpStatus.BAD_GATEWAY,
						"Each entry in 'interviewQuestions' must be an object."
				);
			}
			String question = requireNonBlankField(item, "question", "interviewQuestions");
			String category = requireNonBlankField(item, "category", "interviewQuestions");
			String answerGuidance = requireNonBlankField(item, "answerGuidance", "interviewQuestions");
			questions.add(new InterviewQuestion(question, category, answerGuidance));
		}
		return List.copyOf(questions);
	}

	private String requireNonBlankField(JsonNode parent, String fieldName, String containerName) {
		JsonNode node = parent.path(fieldName);
		if (!node.isString() || node.asString().isBlank()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI response field '" + containerName + "' is missing required '" + fieldName + "'."
			);
		}
		return node.asString().trim();
	}

	private List<String> deduplicateSkills(List<String> rawSkills) {
		if (rawSkills == null || rawSkills.isEmpty()) {
			return List.of();
		}
		Map<String, String> unique = new LinkedHashMap<>();
		for (String rawSkill : rawSkills) {
			if (rawSkill == null) {
				continue;
			}
			String cleaned = MULTIPLE_WHITESPACE_PATTERN.matcher(rawSkill.trim()).replaceAll(" ");
			if (!cleaned.isEmpty()) {
				unique.putIfAbsent(cleaned.toLowerCase(Locale.ROOT), cleaned);
			}
		}
		return List.copyOf(unique.values());
	}

	private String stripCodeFences(String rawText) {
		String trimmed = rawText == null ? "" : rawText.trim();
		if (trimmed.startsWith("```")) {
			int firstNewline = trimmed.indexOf('\n');
			int lastFence = trimmed.lastIndexOf("```");
			if (firstNewline >= 0 && lastFence > firstNewline) {
				return trimmed.substring(firstNewline + 1, lastFence).trim();
			}
		}
		return trimmed;
	}
}
