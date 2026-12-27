package com.resumeanalyzer.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resumeanalyzer.dto.SkillMatchRequest;
import com.resumeanalyzer.dto.SkillMatchResponse;
import com.resumeanalyzer.exception.GeminiApiException;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.model.JobDescription;
import com.resumeanalyzer.repository.JobDescriptionRepository;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class SkillMatchService {

	private static final String MATCH_FORMULA = "(matchedSkillCount / totalRequiredSkills) * 100";
	private static final Pattern PARENTHETICAL_PATTERN = Pattern.compile("\\(([^)]+)\\)");
	private static final Pattern MULTIPLE_WHITESPACE_PATTERN = Pattern.compile("\\s+");

	private static final Map<String, Object> REQUIRED_SKILLS_SCHEMA = Map.of(
			"type", "OBJECT",
			"properties", Map.of(
					"requiredSkills", Map.of(
							"type", "ARRAY",
							"items", Map.of("type", "STRING")
					)
			),
			"required", List.of("requiredSkills")
	);

	private final JobDescriptionRepository jobDescriptionRepository;
	private final GeminiClient geminiClient;
	private final ObjectMapper objectMapper;

	public SkillMatchService(
			JobDescriptionRepository jobDescriptionRepository,
			GeminiClient geminiClient,
			ObjectMapper objectMapper) {
		this.jobDescriptionRepository = jobDescriptionRepository;
		this.geminiClient = geminiClient;
		this.objectMapper = objectMapper;
	}

	@Transactional(readOnly = true)
	public SkillMatchResponse calculateSkillMatch(SkillMatchRequest request) {
		JobDescription jobDescription = jobDescriptionRepository.findById(request.jobDescriptionId())
				.orElseThrow(() -> new ResourceNotFoundException(
						"Job description not found with id: " + request.jobDescriptionId()
				));

		String prompt = buildSkillExtractionPrompt(jobDescription.getTitle(), jobDescription.getDescription());
		String rawJson = geminiClient.generateJsonContent(prompt, REQUIRED_SKILLS_SCHEMA);

		List<String> requiredSkills = deduplicatePreservingOrder(parseRequiredSkills(rawJson));
		List<String> candidateSkills = deduplicatePreservingOrder(request.candidateSkills());

		Set<String> candidateKeys = new LinkedHashSet<>();
		for (String candidateSkill : candidateSkills) {
			candidateKeys.addAll(buildNormalizedKeys(candidateSkill));
		}

		List<String> matchedSkills = new ArrayList<>();
		List<String> missingSkills = new ArrayList<>();

		for (String requiredSkill : requiredSkills) {
			Set<String> requiredKeys = buildNormalizedKeys(requiredSkill);
			boolean matched = requiredKeys.stream().anyMatch(candidateKeys::contains);
			if (matched) {
				matchedSkills.add(requiredSkill);
			} else {
				missingSkills.add(requiredSkill);
			}
		}

		int totalRequired = requiredSkills.size();
		int matchedCount = matchedSkills.size();
		int missingCount = missingSkills.size();
		double matchPercentage = calculatePercentage(matchedCount, totalRequired);

		return new SkillMatchResponse(
				jobDescription.getId(),
				jobDescription.getTitle(),
				geminiClient.getModel(),
				Instant.now(),
				requiredSkills,
				candidateSkills,
				List.copyOf(matchedSkills),
				List.copyOf(missingSkills),
				totalRequired,
				matchedCount,
				missingCount,
				matchPercentage,
				MATCH_FORMULA
		);
	}

	String buildSkillExtractionPrompt(String jobTitle, String jobDescription) {
		return """
				You are a technical recruiter extracting required skills from a job description.
				Extract only concrete skills, technologies, programming languages, frameworks, tools, methodologies, and core competencies explicitly mentioned in the job title or description.
				Do not invent skills that are not stated in the input.
				Do NOT calculate or include any match percentage, score, or candidate evaluation.
				Keep each skill concise (for example: "Java", "Spring Boot", "REST APIs", "MySQL", "OOP", "Problem Solving").

				Return a JSON object with exactly this key:
				- requiredSkills: deduplicated array of required skill strings extracted from the job description

				Job Title:
				%s

				Job Description:
				%s
				""".formatted(jobTitle, jobDescription);
	}

	private List<String> parseRequiredSkills(String rawText) {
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

		JsonNode node = root.path("requiredSkills");
		if (!node.isArray()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI response field 'requiredSkills' must be an array of strings."
			);
		}

		List<String> skills = new ArrayList<>();
		for (JsonNode element : node) {
			if (!element.isString()) {
				throw new GeminiApiException(
						HttpStatus.BAD_GATEWAY,
						"Gemini AI response field 'requiredSkills' must contain only strings."
				);
			}
			String value = element.asString().trim();
			if (!value.isEmpty()) {
				skills.add(value);
			}
		}
		return skills;
	}

	private List<String> deduplicatePreservingOrder(List<String> rawSkills) {
		Map<String, String> unique = new LinkedHashMap<>();
		for (String rawSkill : rawSkills) {
			if (rawSkill == null) {
				continue;
			}
			String cleaned = MULTIPLE_WHITESPACE_PATTERN.matcher(rawSkill.trim()).replaceAll(" ");
			if (cleaned.isEmpty()) {
				continue;
			}
			String primaryKey = normalize(cleaned);
			unique.putIfAbsent(primaryKey, cleaned);
		}
		return List.copyOf(unique.values());
	}

	private Set<String> buildNormalizedKeys(String skill) {
		Set<String> keys = new LinkedHashSet<>();
		String fullNormalized = normalize(skill);
		if (!fullNormalized.isEmpty()) {
			keys.add(fullNormalized);
		}

		Matcher matcher = PARENTHETICAL_PATTERN.matcher(skill);
		boolean hasParenthetical = false;
		while (matcher.find()) {
			hasParenthetical = true;
			String inside = normalize(matcher.group(1));
			if (inside.length() >= 2) {
				keys.add(inside);
			}
		}

		if (hasParenthetical) {
			String outside = normalize(PARENTHETICAL_PATTERN.matcher(skill).replaceAll(" "));
			if (outside.length() >= 2) {
				keys.add(outside);
			}
		}

		return keys;
	}

	private String normalize(String value) {
		String trimmed = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
		return MULTIPLE_WHITESPACE_PATTERN.matcher(trimmed).replaceAll(" ");
	}

	private double calculatePercentage(int matchedCount, int totalRequired) {
		if (totalRequired == 0) {
			return 0.0;
		}
		return BigDecimal.valueOf(matchedCount)
				.multiply(BigDecimal.valueOf(100))
				.divide(BigDecimal.valueOf(totalRequired), 1, RoundingMode.HALF_UP)
				.doubleValue();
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
