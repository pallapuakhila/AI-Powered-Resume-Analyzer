package com.resumeanalyzer.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.resumeanalyzer.config.CorsConfig;

@WebMvcTest(HealthController.class)
@Import(CorsConfig.class)
class HealthControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void healthEndpointReturnsUpAndCorsHeader() throws Exception {
		mockMvc.perform(get("/api/health")
						.header("Origin", "http://localhost:5173"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.service").value("AI-Powered Resume Analyzer & Job Matcher"))
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void healthEndpointRejectsUnlistedOriginHeader() throws Exception {
		mockMvc.perform(get("/api/health")
						.header("Origin", "http://evil.example.com"))
				.andExpect(status().isForbidden());
	}
}
