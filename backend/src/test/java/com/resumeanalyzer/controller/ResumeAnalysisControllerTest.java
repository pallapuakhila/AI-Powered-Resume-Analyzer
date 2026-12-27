package com.resumeanalyzer.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.resumeanalyzer.dto.ResumeAnalysisResponse;
import com.resumeanalyzer.exception.GeminiApiException;
import com.resumeanalyzer.exception.GlobalExceptionHandler;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.service.ResumeAnalysisService;

@WebMvcTest(ResumeAnalysisController.class)
@Import({CorsConfig.class, GlobalExceptionHandler.class})
class ResumeAnalysisControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ResumeAnalysisService resumeAnalysisService;

	@Test
	void analyzeResumeReturnsStructuredResponseAndCorsHeader() throws Exception {
		ResumeAnalysisResponse response = new ResumeAnalysisResponse(
				1L,
				"Java Backend Developer",
				"gemini-3.5-flash-lite",
				Instant.parse("2026-12-27T06:00:00Z"),
				"Strong entry-level Java backend candidate.",
				List.of("Java", "Spring Boot", "MySQL"),
				List.of("Resume Analyzer Backend"),
				"B.Tech CS matches backend role expectations.",
				List.of("REST API development"),
				List.of("Add cloud deployment experience")
		);
		when(resumeAnalysisService.analyzeResume(any())).thenReturn(response);

		mockMvc.perform(post("/api/analysis")
						.header("Origin", "http://localhost:5173")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "Jane Doe - Java, Spring Boot, MySQL"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
				.andExpect(jsonPath("$.jobDescriptionId").value(1))
				.andExpect(jsonPath("$.jobTitle").value("Java Backend Developer"))
				.andExpect(jsonPath("$.model").value("gemini-3.5-flash-lite"))
				.andExpect(jsonPath("$.candidateSummary").value("Strong entry-level Java backend candidate."))
				.andExpect(jsonPath("$.relevantSkills[0]").value("Java"))
				.andExpect(jsonPath("$.relevantExperienceProjects[0]").value("Resume Analyzer Backend"))
				.andExpect(jsonPath("$.educationRelevance").value("B.Tech CS matches backend role expectations."))
				.andExpect(jsonPath("$.strengths[0]").value("REST API development"))
				.andExpect(jsonPath("$.areasNeedingImprovement[0]").value("Add cloud deployment experience"));
	}

	@Test
	void rejectsBlankResumeText() throws Exception {
		mockMvc.perform(post("/api/analysis")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "resumeText": "   "
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("Resume text is required")));

		verifyNoInteractions(resumeAnalysisService);
	}

	@Test
	void rejectsInvalidJobDescriptionId() throws Exception {
		mockMvc.perform(post("/api/analysis")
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

		verifyNoInteractions(resumeAnalysisService);
	}

	@Test
	void returnsNotFoundWhenJobDescriptionMissing() throws Exception {
		when(resumeAnalysisService.analyzeResume(any()))
				.thenThrow(new ResourceNotFoundException("Job description not found with id: 99"));

		mockMvc.perform(post("/api/analysis")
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
		when(resumeAnalysisService.analyzeResume(any()))
				.thenThrow(new GeminiApiException(
						HttpStatus.SERVICE_UNAVAILABLE,
						"Gemini API key is not configured on the backend. Set the GEMINI_API_KEY environment variable."
				));

		mockMvc.perform(post("/api/analysis")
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
		when(resumeAnalysisService.analyzeResume(any()))
				.thenThrow(new GeminiApiException(
						HttpStatus.TOO_MANY_REQUESTS,
						"Gemini API rate limit exceeded. Please wait and try again."
				));

		mockMvc.perform(post("/api/analysis")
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
		when(resumeAnalysisService.analyzeResume(any()))
				.thenThrow(new GeminiApiException(
						HttpStatus.BAD_GATEWAY,
						"Gemini AI returned invalid JSON that could not be parsed."
				));

		mockMvc.perform(post("/api/analysis")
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
