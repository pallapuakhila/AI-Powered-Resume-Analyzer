package com.resumeanalyzer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import com.resumeanalyzer.dto.ResumeAnalysisRequest;
import com.resumeanalyzer.dto.ResumeAnalysisResponse;
import com.resumeanalyzer.exception.GeminiApiException;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.model.JobDescription;
import com.resumeanalyzer.repository.JobDescriptionRepository;

import tools.jackson.databind.ObjectMapper;

class ResumeAnalysisServiceTest {

	private JobDescriptionRepository jobDescriptionRepository;
	private GeminiClient geminiClient;
	private ResumeAnalysisService service;

	@BeforeEach
	void setUp() {
		jobDescriptionRepository = mock(JobDescriptionRepository.class);
		geminiClient = mock(GeminiClient.class);
		when(geminiClient.getModel()).thenReturn("gemini-3.5-flash-lite");
		service = new ResumeAnalysisService(jobDescriptionRepository, geminiClient, new ObjectMapper());
	}

	@Test
	void analyzesResumeAndParsesStructuredJson() {
		JobDescription jd = createJobDescription(1L, "Java Backend Developer", "Spring Boot, REST APIs, MySQL.");
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "candidateSummary": "Junior Java developer with hands-on Spring Boot and MySQL project experience.",
				  "relevantSkills": ["Java", "Spring Boot", "MySQL", "REST APIs"],
				  "relevantExperienceProjects": ["Resume Analyzer API built with Spring Boot and JPA"],
				  "educationRelevance": "B.Tech in Computer Science aligns directly with backend engineering fundamentals.",
				  "strengths": ["Clear Spring Boot REST API experience", "Familiarity with relational databases"],
				  "areasNeedingImprovement": ["Add measurable outcomes for project impact", "Highlight automated testing experience"]
				}
				""");

		ResumeAnalysisResponse response = service.analyzeResume(
				new ResumeAnalysisRequest(1L, "Jane Doe. Skills: Java, Spring Boot, MySQL.")
		);

		assertThat(response.jobDescriptionId()).isEqualTo(1L);
		assertThat(response.jobTitle()).isEqualTo("Java Backend Developer");
		assertThat(response.model()).isEqualTo("gemini-3.5-flash-lite");
		assertThat(response.analyzedAt()).isNotNull();
		assertThat(response.candidateSummary()).contains("Spring Boot");
		assertThat(response.relevantSkills()).containsExactly("Java", "Spring Boot", "MySQL", "REST APIs");
		assertThat(response.relevantExperienceProjects()).hasSize(1);
		assertThat(response.educationRelevance()).contains("Computer Science");
		assertThat(response.strengths()).hasSize(2);
		assertThat(response.areasNeedingImprovement()).hasSize(2);

		ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
		verify(geminiClient).generateJsonContent(promptCaptor.capture(), anyMap());
		assertThat(promptCaptor.getValue())
				.contains("Java Backend Developer")
				.contains("Spring Boot, REST APIs, MySQL.")
				.contains("Jane Doe. Skills: Java, Spring Boot, MySQL.")
				.contains("Do NOT calculate or include any match percentage");
	}

	@Test
	void stripsMarkdownCodeFencesBeforeParsing() {
		JobDescription jd = createJobDescription(2L, "Backend Engineer", "Java and SQL.");
		when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				```json
				{
				  "candidateSummary": "Solid backend fundamentals.",
				  "relevantSkills": ["Java"],
				  "relevantExperienceProjects": ["Order service"],
				  "educationRelevance": "Relevant CS degree.",
				  "strengths": ["Java fluency"],
				  "areasNeedingImprovement": ["Mention SQL tuning"]
				}
				```
				""");

		ResumeAnalysisResponse response = service.analyzeResume(new ResumeAnalysisRequest(2L, "Java developer"));

		assertThat(response.candidateSummary()).isEqualTo("Solid backend fundamentals.");
		assertThat(response.relevantSkills()).containsExactly("Java");
	}

	@Test
	void throwsNotFoundWhenJobDescriptionDoesNotExist() {
		when(jobDescriptionRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.analyzeResume(new ResumeAnalysisRequest(99L, "Resume text")))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("99");

		verifyNoInteractions(geminiClient);
	}

	@Test
	void throwsBadGatewayWhenAiReturnsInvalidJson() {
		JobDescription jd = createJobDescription(1L, "Backend Developer", "Java.");
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("Here is my analysis: not JSON");

		assertThatThrownBy(() -> service.analyzeResume(new ResumeAnalysisRequest(1L, "Resume text")))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("invalid JSON")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	void throwsBadGatewayWhenRequiredFieldIsMissing() {
		JobDescription jd = createJobDescription(1L, "Backend Developer", "Java.");
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "candidateSummary": "Summary present.",
				  "relevantSkills": ["Java"],
				  "relevantExperienceProjects": ["API project"],
				  "strengths": ["Java"],
				  "areasNeedingImprovement": ["Tests"]
				}
				""");

		assertThatThrownBy(() -> service.analyzeResume(new ResumeAnalysisRequest(1L, "Resume text")))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("educationRelevance")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	void throwsBadGatewayWhenArrayFieldHasWrongType() {
		JobDescription jd = createJobDescription(1L, "Backend Developer", "Java.");
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "candidateSummary": "Summary present.",
				  "relevantSkills": "Java, Spring Boot",
				  "relevantExperienceProjects": ["API project"],
				  "educationRelevance": "Relevant degree.",
				  "strengths": ["Java"],
				  "areasNeedingImprovement": ["Tests"]
				}
				""");

		assertThatThrownBy(() -> service.analyzeResume(new ResumeAnalysisRequest(1L, "Resume text")))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("relevantSkills")
				.hasMessageContaining("array of strings")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	private JobDescription createJobDescription(Long id, String title, String description) {
		JobDescription jd = new JobDescription(title, description);
		jd.setId(id);
		return jd;
	}
}
