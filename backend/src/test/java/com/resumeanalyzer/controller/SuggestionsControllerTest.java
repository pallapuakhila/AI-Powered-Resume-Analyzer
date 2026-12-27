package com.resumeanalyzer.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.resumeanalyzer.config.CorsConfig;
import com.resumeanalyzer.dto.SuggestionsResponse;
import com.resumeanalyzer.dto.SuggestionsResponse.InterviewQuestion;
import com.resumeanalyzer.dto.SuggestionsResponse.MissingSkillRecommendation;
import com.resumeanalyzer.exception.GeminiApiException;
import com.resumeanalyzer.exception.GlobalExceptionHandler;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.service.SuggestionsService;

@WebMvcTest(SuggestionsController.class)
@Import({CorsConfig.class, GlobalExceptionHandler.class})
class SuggestionsControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private SuggestionsService suggestionsService;

	@Test
	void generatesSuggestionsAndReturnsCorsHeader() throws Exception {
		SuggestionsResponse response = new SuggestionsResponse(
				1L,
				"Java Backend Developer",
				"gemini-3.5-flash-lite",
				Instant.parse("2026-12-27T10:00:00Z"),
				List.of("Add metrics for SQL query optimization."),
				List.of(new MissingSkillRecommendation(
						"Problem Solving",
						"Highlight a concrete debugging challenge from your API project."
				)),
				List.of(new InterviewQuestion(
						"How did you handle validation in your Task Manager API?",
						"Project",
						"Discuss @Valid DTO constraints and @RestControllerAdvice error mapping."
				))
		);

		when(suggestionsService.generateSuggestions(any())).thenReturn(response);

		mockMvc.perform(post("/api/suggestions")
						.header("Origin", "http://localhost:5173")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Alex Sample - Java, Spring Boot, MySQL.",
								  "missingSkills": ["Problem Solving"]
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
				.andExpect(jsonPath("$.jobDescriptionId").value(1))
				.andExpect(jsonPath("$.jobTitle").value("Java Backend Developer"))
				.andExpect(jsonPath("$.model").value("gemini-3.5-flash-lite"))
				.andExpect(jsonPath("$.resumeImprovementSuggestions[0]").value("Add metrics for SQL query optimization."))
				.andExpect(jsonPath("$.missingSkillRecommendations[0].skill").value("Problem Solving"))
				.andExpect(jsonPath("$.interviewQuestions[0].category").value("Project"))
				.andExpect(jsonPath("$.interviewQuestions[0].answerGuidance").value(containsString("@RestControllerAdvice")));
	}

	@Test
	void allowsEmptyMissingSkillsList() throws Exception {
		SuggestionsResponse response = new SuggestionsResponse(
				1L,
				"Java Backend Developer",
				"gemini-3.5-flash-lite",
				Instant.parse("2026-12-27T10:00:00Z"),
				List.of("Keep descriptions concise."),
				List.of(),
				List.of(new InterviewQuestion("Explain REST principles.", "Technical", "Cover statelessness and HTTP methods."))
		);
		when(suggestionsService.generateSuggestions(any())).thenReturn(response);

		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Alex Sample - Java, Spring Boot, MySQL.",
								  "missingSkills": []
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.missingSkillRecommendations").isEmpty());
	}

	@Test
	void rejectsBlankResumeText() throws Exception {
		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "   ",
								  "missingSkills": []
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("Resume text is required")));

		verifyNoInteractions(suggestionsService);
	}

	@Test
	void rejectsBlankEntryInMissingSkills() throws Exception {
		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Valid resume text",
								  "missingSkills": ["Docker", "  "]
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("missingSkills[1]")))
				.andExpect(jsonPath("$.message", containsString("blank")));

		verifyNoInteractions(suggestionsService);
	}

	@Test
	void allowsNullMissingSkills() throws Exception {
		SuggestionsResponse response = new SuggestionsResponse(
				1L,
				"Java Backend Developer",
				"gemini-3.5-flash-lite",
				Instant.parse("2026-12-27T10:00:00Z"),
				List.of("Keep descriptions concise."),
				List.of(),
				List.of(new InterviewQuestion("Explain REST principles.", "Technical", "Cover statelessness and HTTP methods."))
		);
		when(suggestionsService.generateSuggestions(any())).thenReturn(response);

		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Alex Sample - Java, Spring Boot, MySQL.",
								  "missingSkills": null
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.missingSkillRecommendations").isEmpty());
	}

	@Test
	void allowsOmittedMissingSkills() throws Exception {
		SuggestionsResponse response = new SuggestionsResponse(
				1L,
				"Java Backend Developer",
				"gemini-3.5-flash-lite",
				Instant.parse("2026-12-27T10:00:00Z"),
				List.of("Keep descriptions concise."),
				List.of(),
				List.of(new InterviewQuestion("Explain REST principles.", "Technical", "Cover statelessness and HTTP methods."))
		);
		when(suggestionsService.generateSuggestions(any())).thenReturn(response);

		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Alex Sample - Java, Spring Boot, MySQL."
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.missingSkillRecommendations").isEmpty());
	}

	@Test
	void rejectsScalarStringForMissingSkillsWithFieldDetails() throws Exception {
		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Valid resume text",
								  "missingSkills": "Problem Solving"
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("missingSkills")))
				.andExpect(jsonPath("$.message", containsString("JSON array")));

		verifyNoInteractions(suggestionsService);
	}

	@Test
	void rejectsNonNumericJobDescriptionIdWithFieldDetails() throws Exception {
		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": "abc",
								  "resumeText": "Valid resume text"
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("jobDescriptionId")))
				.andExpect(jsonPath("$.message", containsString("Long")));

		verifyNoInteractions(suggestionsService);
	}

	@Test
	void rejectsInvalidUtf8ByteSequenceWithClearEncodingMessage() throws Exception {
		byte[] prefix = "{\"jobDescriptionId\":1,\"resumeText\":\"Alex ".getBytes(StandardCharsets.UTF_8);
		byte[] suffix = " Dev\",\"missingSkills\":[\"problem-solving\"]}".getBytes(StandardCharsets.UTF_8);
		byte[] iso88591NbspBody = new byte[prefix.length + 1 + suffix.length];
		System.arraycopy(prefix, 0, iso88591NbspBody, 0, prefix.length);
		iso88591NbspBody[prefix.length] = (byte) 0xA0; // ISO-8859-1 non-breaking space from PowerShell 5.1
		System.arraycopy(suffix, 0, iso88591NbspBody, prefix.length + 1, suffix.length);

		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(iso88591NbspBody))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("invalid UTF-8")));

		verifyNoInteractions(suggestionsService);
	}

	@Test
	void acceptsUtf8EncodedNonBreakingSpaceInResumeText() throws Exception {
		SuggestionsResponse response = new SuggestionsResponse(
				1L,
				"Java Backend Developer",
				"gemini-3.5-flash-lite",
				Instant.parse("2026-12-27T10:00:00Z"),
				List.of("Add project metrics."),
				List.of(new MissingSkillRecommendation("problem-solving", "Highlight debugging examples.")),
				List.of(new InterviewQuestion("Explain Spring DI.", "Technical", "Discuss constructor injection."))
		);
		when(suggestionsService.generateSuggestions(any())).thenReturn(response);

		byte[] utf8Body = "{\"jobDescriptionId\":1,\"resumeText\":\"Alex\u00A0Dev\",\"missingSkills\":[\"problem-solving\"]}"
				.getBytes(StandardCharsets.UTF_8);

		mockMvc.perform(post("/api/suggestions")
						.contentType(new MediaType("application", "json", StandardCharsets.UTF_8))
						.content(utf8Body))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.missingSkillRecommendations[0].skill").value("problem-solving"));
	}

	@Test
	void rejectsUnescapedControlCharacterWithClearMessage() throws Exception {
		byte[] bodyWithControlChar = "{\"jobDescriptionId\":1,\"resumeText\":\"Alex\u0001Dev\",\"missingSkills\":[]}"
				.getBytes(StandardCharsets.UTF_8);

		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(bodyWithControlChar))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("control character")));

		verifyNoInteractions(suggestionsService);
	}

	@Test
	void rejectsInvalidJobDescriptionId() throws Exception {
		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 0,
								  "resumeText": "Valid resume text"
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("positive number")));

		verifyNoInteractions(suggestionsService);
	}

	@Test
	void returnsNotFoundWhenJobDescriptionMissing() throws Exception {
		when(suggestionsService.generateSuggestions(any()))
				.thenThrow(new ResourceNotFoundException("Job description not found with id: 99"));

		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 99,
								  "resumeText": "Valid resume text"
								}
								"""))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.message", containsString("99")));
	}

	@Test
	void returnsServiceUnavailableWhenApiKeyMissing() throws Exception {
		when(suggestionsService.generateSuggestions(any()))
				.thenThrow(new GeminiApiException(
						HttpStatus.SERVICE_UNAVAILABLE,
						"Gemini API key is not configured on the backend. Set the GEMINI_API_KEY environment variable."
				));

		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Valid resume text"
								}
								"""))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.message", containsString("GEMINI_API_KEY")));
	}

	@Test
	void returnsTooManyRequestsWhenRateLimited() throws Exception {
		when(suggestionsService.generateSuggestions(any()))
				.thenThrow(new GeminiApiException(
						HttpStatus.TOO_MANY_REQUESTS,
						"Gemini API rate limit exceeded. Please wait and try again."
				));

		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Valid resume text"
								}
								"""))
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.status").value(429))
				.andExpect(jsonPath("$.message", containsString("rate limit")));
	}

	@Test
	void returnsBadGatewayWhenAiResponseIsInvalid() throws Exception {
		when(suggestionsService.generateSuggestions(any()))
				.thenThrow(new GeminiApiException(
						HttpStatus.BAD_GATEWAY,
						"Gemini AI returned invalid JSON that could not be parsed."
				));

		mockMvc.perform(post("/api/suggestions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Valid resume text"
								}
								"""))
				.andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.status").value(502))
				.andExpect(jsonPath("$.message", containsString("invalid JSON")));
	}
}
