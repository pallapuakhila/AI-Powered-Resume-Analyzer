package com.resumeanalyzer.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.resumeanalyzer.config.CorsConfig;
import com.resumeanalyzer.dto.JobDescriptionResponse;
import com.resumeanalyzer.exception.GlobalExceptionHandler;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.service.JobDescriptionService;

@WebMvcTest(JobDescriptionController.class)
@Import({CorsConfig.class, GlobalExceptionHandler.class})
class JobDescriptionControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private JobDescriptionService jobDescriptionService;

	@Test
	void createValidJobDescriptionReturnsCreatedAndCorsHeader() throws Exception {
		Instant now = Instant.parse("2026-12-27T05:45:00Z");
		JobDescriptionResponse saved = new JobDescriptionResponse(
				1L,
				"Java Backend Developer",
				"Build REST APIs using Spring Boot and MySQL.",
				now
		);

		when(jobDescriptionService.saveJobDescription(any())).thenReturn(saved);

		mockMvc.perform(post("/api/job-descriptions")
						.header("Origin", "http://localhost:5173")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "title": "Java Backend Developer",
								  "description": "Build REST APIs using Spring Boot and MySQL."
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
				.andExpect(jsonPath("$.id").value(1))
				.andExpect(jsonPath("$.title").value("Java Backend Developer"))
				.andExpect(jsonPath("$.description").value("Build REST APIs using Spring Boot and MySQL."))
				.andExpect(jsonPath("$.createdAt").value("2026-12-27T05:45:00Z"));
	}

	@Test
	void createWithBlankTitleReturnsBadRequest() throws Exception {
		mockMvc.perform(post("/api/job-descriptions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "title": "   ",
								  "description": "Build REST APIs using Spring Boot."
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("Job title is required")));

		verifyNoInteractions(jobDescriptionService);
	}

	@Test
	void createWithBlankDescriptionReturnsBadRequest() throws Exception {
		mockMvc.perform(post("/api/job-descriptions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "title": "Java Backend Developer",
								  "description": ""
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("Job description is required")));

		verifyNoInteractions(jobDescriptionService);
	}

	@Test
	void createWithInvalidJsonReturnsBadRequest() throws Exception {
		mockMvc.perform(post("/api/job-descriptions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{invalid-json"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("invalid JSON")));

		verifyNoInteractions(jobDescriptionService);
	}

	@Test
	void createWithOversizedTitleReturnsBadRequest() throws Exception {
		String longTitle = "A".repeat(201);
		mockMvc.perform(post("/api/job-descriptions")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"title\":\"" + longTitle + "\",\"description\":\"Valid description.\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("200 characters")));

		verifyNoInteractions(jobDescriptionService);
	}

	@Test
	void getAllJobDescriptionsReturnsList() throws Exception {
		JobDescriptionResponse first = new JobDescriptionResponse(
				2L,
				"Backend Engineer",
				"Java, Spring Boot, MySQL",
				Instant.parse("2026-12-27T06:00:00Z")
		);
		JobDescriptionResponse second = new JobDescriptionResponse(
				1L,
				"React Developer",
				"React, Vite, JavaScript",
				Instant.parse("2026-12-27T05:00:00Z")
		);

		when(jobDescriptionService.getAllJobDescriptions()).thenReturn(List.of(first, second));

		mockMvc.perform(get("/api/job-descriptions"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value(2))
				.andExpect(jsonPath("$[0].title").value("Backend Engineer"))
				.andExpect(jsonPath("$[1].id").value(1))
				.andExpect(jsonPath("$[1].title").value("React Developer"));
	}

	@Test
	void getJobDescriptionByIdReturnsOkWhenFound() throws Exception {
		JobDescriptionResponse response = new JobDescriptionResponse(
				3L,
				"Full Stack Engineer",
				"Spring Boot and React",
				Instant.parse("2026-12-27T06:15:00Z")
		);

		when(jobDescriptionService.getJobDescriptionById(3L)).thenReturn(response);

		mockMvc.perform(get("/api/job-descriptions/3"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(3))
				.andExpect(jsonPath("$.title").value("Full Stack Engineer"));
	}

	@Test
	void getJobDescriptionByIdReturnsNotFoundWhenMissing() throws Exception {
		when(jobDescriptionService.getJobDescriptionById(99L))
				.thenThrow(new ResourceNotFoundException("Job description not found with id: 99"));

		mockMvc.perform(get("/api/job-descriptions/99"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.message", containsString("99")));
	}

	@Test
	void getJobDescriptionByInvalidIdReturnsBadRequest() throws Exception {
		mockMvc.perform(get("/api/job-descriptions/not-a-number"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("Invalid value")));
	}
}
