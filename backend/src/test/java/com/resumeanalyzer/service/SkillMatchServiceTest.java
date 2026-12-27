package com.resumeanalyzer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import com.resumeanalyzer.dto.SkillMatchRequest;
import com.resumeanalyzer.dto.SkillMatchResponse;
import com.resumeanalyzer.exception.GeminiApiException;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.model.JobDescription;
import com.resumeanalyzer.repository.JobDescriptionRepository;

import tools.jackson.databind.ObjectMapper;

class SkillMatchServiceTest {

	private JobDescriptionRepository jobDescriptionRepository;
	private GeminiClient geminiClient;
	private SkillMatchService service;

	@BeforeEach
	void setUp() {
		jobDescriptionRepository = mock(JobDescriptionRepository.class);
		geminiClient = mock(GeminiClient.class);
		when(geminiClient.getModel()).thenReturn("gemini-3.5-flash-lite");
		service = new SkillMatchService(jobDescriptionRepository, geminiClient, new ObjectMapper());
	}

	@Test
	void calculatesPartialMatchWithCaseAndParentheticalNormalization() {
		JobDescription jd = createJobDescription(
				1L,
				"Java Backend Developer",
				"Looking for Java, Spring Boot, REST APIs, MySQL, OOP, and Problem Solving."
		);
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "requiredSkills": ["Java", "Spring Boot", "REST APIs", "MySQL", "OOP", "Problem Solving"]
				}
				""");

		SkillMatchRequest request = new SkillMatchRequest(
				1L,
				List.of("java", "Spring  Boot", "rest apis", "MySQL", "Object-Oriented Programming (OOP)")
		);

		SkillMatchResponse response = service.calculateSkillMatch(request);

		assertThat(response.jobDescriptionId()).isEqualTo(1L);
		assertThat(response.jobTitle()).isEqualTo("Java Backend Developer");
		assertThat(response.model()).isEqualTo("gemini-3.5-flash-lite");
		assertThat(response.evaluatedAt()).isNotNull();
		assertThat(response.requiredSkills())
				.containsExactly("Java", "Spring Boot", "REST APIs", "MySQL", "OOP", "Problem Solving");
		assertThat(response.matchedSkills())
				.containsExactly("Java", "Spring Boot", "REST APIs", "MySQL", "OOP");
		assertThat(response.missingSkills()).containsExactly("Problem Solving");
		assertThat(response.totalRequiredSkills()).isEqualTo(6);
		assertThat(response.matchedSkillCount()).isEqualTo(5);
		assertThat(response.missingSkillCount()).isEqualTo(1);
		assertThat(response.matchPercentage()).isEqualTo(83.3);
		assertThat(response.formula()).isEqualTo("(matchedSkillCount / totalRequiredSkills) * 100");

		ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
		verify(geminiClient).generateJsonContent(promptCaptor.capture(), anyMap());
		assertThat(promptCaptor.getValue())
				.contains("Java Backend Developer")
				.contains("Do NOT calculate or include any match percentage");
	}

	@Test
	void calculatesFullMatchAndDeduplicatesSkills() {
		JobDescription jd = createJobDescription(2L, "Backend Engineer", "Java, Java, MySQL, C++");
		when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "requiredSkills": ["Java", "java", "MySQL", "C++"]
				}
				""");

		SkillMatchResponse response = service.calculateSkillMatch(
				new SkillMatchRequest(2L, List.of("Java", "JAVA", "MySQL", "C++", "Docker"))
		);

		assertThat(response.requiredSkills()).containsExactly("Java", "MySQL", "C++");
		assertThat(response.candidateSkills()).containsExactly("Java", "MySQL", "C++", "Docker");
		assertThat(response.matchedSkills()).containsExactly("Java", "MySQL", "C++");
		assertThat(response.missingSkills()).isEmpty();
		assertThat(response.matchPercentage()).isEqualTo(100.0);
	}

	@Test
	void distinguishesCSharpCPlusPlusAndNet() {
		JobDescription jd = createJobDescription(3L, "Systems Engineer", "C++, C#, .NET");
		when(jobDescriptionRepository.findById(3L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "requiredSkills": ["C++", "C#", ".NET"]
				}
				""");

		SkillMatchResponse response = service.calculateSkillMatch(
				new SkillMatchRequest(3L, List.of("C", "Java"))
		);

		assertThat(response.matchedSkills()).isEmpty();
		assertThat(response.missingSkills()).containsExactly("C++", "C#", ".NET");
		assertThat(response.matchPercentage()).isEqualTo(0.0);
	}

	@Test
	void handlesEmptyRequiredSkillsWithoutDivisionByZero() {
		JobDescription jd = createJobDescription(4L, "Generalist Role", "Open to applicants.");
		when(jobDescriptionRepository.findById(4L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap()))
				.thenReturn("{\"requiredSkills\":[]}");

		SkillMatchResponse response = service.calculateSkillMatch(
				new SkillMatchRequest(4L, List.of("Java"))
		);

		assertThat(response.totalRequiredSkills()).isZero();
		assertThat(response.matchedSkillCount()).isZero();
		assertThat(response.missingSkillCount()).isZero();
		assertThat(response.matchPercentage()).isEqualTo(0.0);
	}

	@Test
	void stripsMarkdownCodeFencesBeforeParsing() {
		JobDescription jd = createJobDescription(5L, "API Developer", "Spring Boot");
		when(jobDescriptionRepository.findById(5L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				```json
				{
				  "requiredSkills": ["Spring Boot"]
				}
				```
				""");

		SkillMatchResponse response = service.calculateSkillMatch(
				new SkillMatchRequest(5L, List.of("Spring Boot"))
		);

		assertThat(response.matchedSkills()).containsExactly("Spring Boot");
		assertThat(response.matchPercentage()).isEqualTo(100.0);
	}

	@Test
	void throwsNotFoundWhenJobDescriptionMissing() {
		when(jobDescriptionRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.calculateSkillMatch(new SkillMatchRequest(99L, List.of("Java"))))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("99");

		verifyNoInteractions(geminiClient);
	}

	@Test
	void throwsBadGatewayWhenAiReturnsInvalidJson() {
		JobDescription jd = createJobDescription(1L, "Java Dev", "Java");
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("not json");

		assertThatThrownBy(() -> service.calculateSkillMatch(new SkillMatchRequest(1L, List.of("Java"))))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("invalid JSON")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	void throwsBadGatewayWhenRequiredSkillsFieldMissingOrWrongType() {
		JobDescription jd = createJobDescription(1L, "Java Dev", "Java");
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap()))
				.thenReturn("{\"requiredSkills\":\"Java, Spring Boot\"}");

		assertThatThrownBy(() -> service.calculateSkillMatch(new SkillMatchRequest(1L, List.of("Java"))))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("requiredSkills")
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
