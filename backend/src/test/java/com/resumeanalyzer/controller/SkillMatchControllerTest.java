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
import com.resumeanalyzer.dto.SkillMatchResponse;
import com.resumeanalyzer.exception.GeminiApiException;
import com.resumeanalyzer.exception.GlobalExceptionHandler;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.service.SkillMatchService;

@WebMvcTest(SkillMatchController.class)
@Import({CorsConfig.class, GlobalExceptionHandler.class})
class SkillMatchControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private SkillMatchService skillMatchService;

	@Test
	void calculatesSkillMatchAndReturnsCorsHeader() throws Exception {
		SkillMatchResponse response = new SkillMatchResponse(
				1L,
				"Java Backend Developer",
				"gemini-3.5-flash-lite",
				Instant.parse("2026-12-27T09:00:00Z"),
				List.of("Java", "Spring Boot", "REST APIs", "MySQL", "OOP", "Problem Solving"),
				List.of("Java", "Spring Boot", "REST APIs", "MySQL", "Object-Oriented Programming (OOP)"),
				List.of("Java", "Spring Boot", "REST APIs", "MySQL", "OOP"),
				List.of("Problem Solving"),
				6,
				5,
				1,
				83.3,
				"(matchedSkillCount / totalRequiredSkills) * 100"
		);

		when(skillMatchService.calculateSkillMatch(any())).thenReturn(response);

		mockMvc.perform(post("/api/skill-match")
						.header("Origin", "http://localhost:5173")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "candidateSkills": ["Java", "Spring Boot", "REST APIs", "MySQL", "Object-Oriented Programming (OOP)"]
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
				.andExpect(jsonPath("$.jobDescriptionId").value(1))
				.andExpect(jsonPath("$.jobTitle").value("Java Backend Developer"))
				.andExpect(jsonPath("$.model").value("gemini-3.5-flash-lite"))
				.andExpect(jsonPath("$.requiredSkills.length()").value(6))
				.andExpect(jsonPath("$.matchedSkills.length()").value(5))
				.andExpect(jsonPath("$.missingSkills[0]").value("Problem Solving"))
				.andExpect(jsonPath("$.totalRequiredSkills").value(6))
				.andExpect(jsonPath("$.matchedSkillCount").value(5))
				.andExpect(jsonPath("$.missingSkillCount").value(1))
				.andExpect(jsonPath("$.matchPercentage").value(83.3))
				.andExpect(jsonPath("$.formula").value("(matchedSkillCount / totalRequiredSkills) * 100"));
	}

	@Test
	void rejectsEmptyCandidateSkillsList() throws Exception {
		mockMvc.perform(post("/api/skill-match")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "candidateSkills": []
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("Candidate skills list is required")));

		verifyNoInteractions(skillMatchService);
	}

	@Test
	void rejectsBlankCandidateSkillEntry() throws Exception {
		mockMvc.perform(post("/api/skill-match")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "candidateSkills": ["Java", "   "]
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("blank")));

		verifyNoInteractions(skillMatchService);
	}

	@Test
	void rejectsInvalidJobDescriptionId() throws Exception {
		mockMvc.perform(post("/api/skill-match")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 0,
								  "candidateSkills": ["Java"]
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("positive number")));

		verifyNoInteractions(skillMatchService);
	}

	@Test
	void returnsNotFoundWhenJobDescriptionMissing() throws Exception {
		when(skillMatchService.calculateSkillMatch(any()))
				.thenThrow(new ResourceNotFoundException("Job description not found with id: 99"));

		mockMvc.perform(post("/api/skill-match")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 99,
								  "candidateSkills": ["Java"]
								}
								"""))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.message", containsString("99")));
	}

	@Test
	void returnsServiceUnavailableWhenApiKeyMissing() throws Exception {
		when(skillMatchService.calculateSkillMatch(any()))
				.thenThrow(new GeminiApiException(
						HttpStatus.SERVICE_UNAVAILABLE,
						"Gemini API key is not configured on the backend. Set the GEMINI_API_KEY environment variable."
				));

		mockMvc.perform(post("/api/skill-match")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "candidateSkills": ["Java"]
								}
								"""))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.message", containsString("GEMINI_API_KEY")));
	}

	@Test
	void returnsTooManyRequestsWhenRateLimited() throws Exception {
		when(skillMatchService.calculateSkillMatch(any()))
				.thenThrow(new GeminiApiException(
						HttpStatus.TOO_MANY_REQUESTS,
						"Gemini API rate limit exceeded. Please wait and try again."
				));

		mockMvc.perform(post("/api/skill-match")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "candidateSkills": ["Java"]
								}
								"""))
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.status").value(429))
				.andExpect(jsonPath("$.message", containsString("rate limit")));
	}

	@Test
	void returnsBadGatewayWhenAiResponseIsInvalid() throws Exception {
		when(skillMatchService.calculateSkillMatch(any()))
				.thenThrow(new GeminiApiException(
						HttpStatus.BAD_GATEWAY,
						"Gemini AI returned invalid JSON that could not be parsed."
				));

		mockMvc.perform(post("/api/skill-match")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "jobDescriptionId": 1,
								  "candidateSkills": ["Java"]
								}
								"""))
				.andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.status").value(502))
				.andExpect(jsonPath("$.message", containsString("invalid JSON")));
	}
}
