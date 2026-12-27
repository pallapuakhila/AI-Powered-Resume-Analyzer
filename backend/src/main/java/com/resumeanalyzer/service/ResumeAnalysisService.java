package com.resumeanalyzer.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resumeanalyzer.dto.ResumeAnalysisRequest;
import com.resumeanalyzer.dto.ResumeAnalysisResponse;
import com.resumeanalyzer.exception.GeminiApiException;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.model.JobDescription;
import com.resumeanalyzer.repository.JobDescriptionRepository;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ResumeAnalysisService {

	private static final Map<String, Object> ANALYSIS_RESPONSE_SCHEMA = Map.of(
			"type", "OBJECT",
			"properties", Map.of(
					"candidateSummary", Map.of("type", "STRING"),
					"relevantSkills", Map.of(
							"type", "ARRAY",
							"items", Map.of("type", "STRING")
					),
					"relevantExperienceProjects", Map.of(
							"type", "ARRAY",
							"items", Map.of("type", "STRING")
					),
					"educationRelevance", Map.of("type", "STRING"),
					"strengths", Map.of(
							"type", "ARRAY",
							"items", Map.of("type", "STRING")
					),
					"areasNeedingImprovement", Map.of(
							"type", "ARRAY",
							"items", Map.of("type", "STRING")
					)
			),
			"required", List.of(
					"candidateSummary",
					"relevantSkills",
					"relevantExperienceProjects",
					"educationRelevance",
					"strengths",
					"areasNeedingImprovement"
			)
	);

	private final JobDescriptionRepository jobDescriptionRepository;
	private final GeminiClient geminiClient;
	private final ObjectMapper objectMapper;

	public ResumeAnalysisService(
			JobDescriptionRepository jobDescriptionRepository,
			GeminiClient geminiClient,
			ObjectMapper objectMapper) {
		this.jobDescriptionRepository = jobDescriptionRepository;
		this.geminiClient = geminiClient;
		this.objectMapper = objectMapper;
	}

	@Transactional(readOnly = true)
	public ResumeAnalysisResponse analyzeResume(ResumeAnalysisRequest request) {
		JobDescription jobDescription = jobDescriptionRepository.findById(request.jobDescriptionId())
				.orElseThrow(() -> new ResourceNotFoundException(
						"Job description not found with id: " + request.jobDescriptionId()
				));

		String prompt = buildAnalysisPrompt(
				request.resumeText().trim(),
				jobDescription.getTitle(),
				jobDescription.getDescription()
		);

		String rawJson = geminiClient.generateJsonContent(prompt, ANALYSIS_RESPONSE_SCHEMA);
		return parseAnalysisResponse(rawJson, jobDescription);
	}

	String buildAnalysisPrompt(String resumeText, String jobTitle, String jobDescription) {
		return """
				You are an experienced technical recruiter and resume reviewer.
				Analyze the candidate's resume strictly against the provided job description.
				Use only facts present in the resume and job description; do not invent skills, degrees, or experience.
				Do NOT calculate or include any match percentage or numeric score.

				Return a JSON object with exactly these keys:
				- candidateSummary: concise summary of the candidate's fit and background (string)
				- relevantSkills: skills explicitly mentioned in the resume that relate to the role (array of strings)
				- relevantExperienceProjects: work experience or projects from the resume relevant to the role (array of strings)
				- educationRelevance: assessment of how the candidate's education relates to the role (string)
				- strengths: key strengths demonstrated in the resume for this role (array of strings)
				- areasNeedingImprovement: specific gaps or resume improvements grounded in the job description (array of strings)

				Job Title:
				%s

				Job Description:
				%s

				Resume Text:
				%s
				""".formatted(jobTitle, jobDescription, resumeText);
	}

	private ResumeAnalysisResponse parseAnalysisResponse(String rawText, JobDescription jobDescription) {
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

		String candidateSummary = requireNonBlankString(root, "candidateSummary");
		List<String> relevantSkills = requireStringArray(root, "relevantSkills");
		List<String> relevantExperienceProjects = requireStringArray(root, "relevantExperienceProjects");
		String educationRelevance = requireNonBlankString(root, "educationRelevance");
		List<String> strengths = requireStringArray(root, "strengths");
		List<String> areasNeedingImprovement = requireStringArray(root, "areasNeedingImprovement");

		return new ResumeAnalysisResponse(
				jobDescription.getId(),
				jobDescription.getTitle(),
				geminiClient.getModel(),
				Instant.now(),
				candidateSummary,
				relevantSkills,
				relevantExperienceProjects,
				educationRelevance,
				strengths,
				areasNeedingImprovement
		);
	}

	private String requireNonBlankString(JsonNode root, String fieldName) {
		JsonNode node = root.path(fieldName);
		if (!node.isString() || node.asString().isBlank()) {
			throw new GeminiApiException(
					HttpStatus.BAD_GATEWAY,
					"Gemini AI response is missing required field '" + fieldName + "'."
			);
		}
		return node.asString().trim();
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
