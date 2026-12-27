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

import com.resumeanalyzer.dto.SuggestionsRequest;
import com.resumeanalyzer.dto.SuggestionsResponse;
import com.resumeanalyzer.exception.GeminiApiException;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.model.JobDescription;
import com.resumeanalyzer.repository.JobDescriptionRepository;

import tools.jackson.databind.ObjectMapper;

class SuggestionsServiceTest {

	private JobDescriptionRepository jobDescriptionRepository;
	private GeminiClient geminiClient;
	private SuggestionsService service;

	@BeforeEach
	void setUp() {
		jobDescriptionRepository = mock(JobDescriptionRepository.class);
		geminiClient = mock(GeminiClient.class);
		when(geminiClient.getModel()).thenReturn("gemini-3.5-flash-lite");
		service = new SuggestionsService(jobDescriptionRepository, geminiClient, new ObjectMapper());
	}

	@Test
	void generatesStructuredSuggestionsAndInterviewQuestions() {
		JobDescription jd = createJobDescription(
				1L,
				"Java Backend Developer",
				"Java, Spring Boot, REST APIs, MySQL, OOP, Problem Solving."
		);
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "resumeImprovementSuggestions": [
				    "Quantify the performance improvement from SQL query optimization in your Student Course Tracker project."
				  ],
				  "missingSkillRecommendations": [
				    {
				      "skill": "Problem Solving",
				      "recommendation": "Describe a concrete debugging or algorithmic challenge you resolved in your Task Manager API."
				    }
				  ],
				  "interviewQuestions": [
				    {
				      "question": "How did you implement global exception handling in your Task Manager Backend API?",
				      "category": "Project",
				      "answerGuidance": "Explain @RestControllerAdvice, consistent error DTOs, and HTTP status mapping using examples from your project."
				    },
				    {
				      "question": "What is the difference between JPA Lazy and Eager fetching?",
				      "category": "Technical",
				      "answerGuidance": "Define both fetch strategies, note N+1 query risks, and explain when to use each with Spring Data JPA."
				    }
				  ]
				}
				""");

		SuggestionsRequest request = new SuggestionsRequest(
				1L,
				"Alex Sample. Skills: Java, Spring Boot, MySQL. Projects: Task Manager Backend API, Student Course Tracker.",
				List.of("Problem Solving", "problem solving")
		);

		SuggestionsResponse response = service.generateSuggestions(request);

		assertThat(response.jobDescriptionId()).isEqualTo(1L);
		assertThat(response.jobTitle()).isEqualTo("Java Backend Developer");
		assertThat(response.model()).isEqualTo("gemini-3.5-flash-lite");
		assertThat(response.generatedAt()).isNotNull();
		assertThat(response.resumeImprovementSuggestions()).hasSize(1);
		assertThat(response.missingSkillRecommendations()).hasSize(1);
		assertThat(response.missingSkillRecommendations().get(0).skill()).isEqualTo("Problem Solving");
		assertThat(response.interviewQuestions()).hasSize(2);
		assertThat(response.interviewQuestions().get(0).category()).isEqualTo("Project");
		assertThat(response.interviewQuestions().get(0).answerGuidance()).contains("@RestControllerAdvice");

		ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
		verify(geminiClient).generateJsonContent(promptCaptor.capture(), anyMap());
		assertThat(promptCaptor.getValue())
				.contains("Java Backend Developer")
				.contains("Problem Solving")
				.contains("Task Manager Backend API")
				.contains("Do NOT calculate or include any match percentage");
	}

	@Test
	void handlesEmptyMissingSkillsListAndReturnsEmptyRecommendations() {
		JobDescription jd = createJobDescription(2L, "Java Developer", "Java, Spring Boot.");
		when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "resumeImprovementSuggestions": ["Add test coverage metrics for your Spring Boot API."],
				  "missingSkillRecommendations": [],
				  "interviewQuestions": [
				    {
				      "question": "How does Spring Boot auto-configuration work?",
				      "category": "Technical",
				      "answerGuidance": "Mention @EnableAutoConfiguration, conditional beans, and classpath scanning."
				    }
				  ]
				}
				""");

		SuggestionsResponse response = service.generateSuggestions(
				new SuggestionsRequest(2L, "Jane Doe. Java, Spring Boot.", List.of())
		);

		assertThat(response.missingSkillRecommendations()).isEmpty();
		assertThat(response.resumeImprovementSuggestions()).hasSize(1);
		assertThat(response.interviewQuestions()).hasSize(1);

		ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
		verify(geminiClient).generateJsonContent(promptCaptor.capture(), anyMap());
		assertThat(promptCaptor.getValue()).contains("None (the candidate matched all extracted required skills).");
	}

	@Test
	void handlesNullMissingSkillsListAndDiscardsUnexpectedRecommendations() {
		JobDescription jd = createJobDescription(3L, "Java Developer", "Java.");
		when(jobDescriptionRepository.findById(3L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "resumeImprovementSuggestions": ["Clarify project scope."],
				  "missingSkillRecommendations": [
				    { "skill": "Kubernetes", "recommendation": "Unrequested skill." }
				  ],
				  "interviewQuestions": [
				    {
				      "question": "Explain OOP encapsulation.",
				      "category": "Technical",
				      "answerGuidance": "Describe access modifiers and hiding internal state."
				    }
				  ]
				}
				""");

		SuggestionsResponse response = service.generateSuggestions(
				new SuggestionsRequest(3L, "Jane Doe. Java.", null)
		);

		assertThat(response.missingSkillRecommendations()).isEmpty();
	}

	@Test
	void stripsMarkdownCodeFencesBeforeParsing() {
		JobDescription jd = createJobDescription(4L, "Backend Dev", "Spring Boot.");
		when(jobDescriptionRepository.findById(4L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				```json
				{
				  "resumeImprovementSuggestions": ["Include API response times."],
				  "missingSkillRecommendations": [],
				  "interviewQuestions": [
				    {
				      "question": "What is dependency injection in Spring?",
				      "category": "Technical",
				      "answerGuidance": "Explain constructor injection and testability."
				    }
				  ]
				}
				```
				""");

		SuggestionsResponse response = service.generateSuggestions(
				new SuggestionsRequest(4L, "Spring Boot project", List.of())
		);

		assertThat(response.resumeImprovementSuggestions()).containsExactly("Include API response times.");
		assertThat(response.interviewQuestions()).hasSize(1);
	}

	@Test
	void throwsNotFoundWhenJobDescriptionMissing() {
		when(jobDescriptionRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.generateSuggestions(new SuggestionsRequest(99L, "Resume text", List.of())))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("99");

		verifyNoInteractions(geminiClient);
	}

	@Test
	void throwsBadGatewayWhenAiReturnsInvalidJson() {
		JobDescription jd = createJobDescription(1L, "Java Dev", "Java.");
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("not json");

		assertThatThrownBy(() -> service.generateSuggestions(new SuggestionsRequest(1L, "Resume text", List.of())))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("invalid JSON")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	void throwsBadGatewayWhenInterviewQuestionMissingAnswerGuidance() {
		JobDescription jd = createJobDescription(1L, "Java Dev", "Java.");
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "resumeImprovementSuggestions": ["Add details."],
				  "missingSkillRecommendations": [],
				  "interviewQuestions": [
				    {
				      "question": "Explain HashMap.",
				      "category": "Technical"
				    }
				  ]
				}
				""");

		assertThatThrownBy(() -> service.generateSuggestions(new SuggestionsRequest(1L, "Resume text", List.of())))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("answerGuidance")
				.extracting(ex -> ((GeminiApiException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_GATEWAY);
	}

	@Test
	void throwsBadGatewayWhenSuggestionsFieldWrongType() {
		JobDescription jd = createJobDescription(1L, "Java Dev", "Java.");
		when(jobDescriptionRepository.findById(1L)).thenReturn(Optional.of(jd));
		when(geminiClient.generateJsonContent(anyString(), anyMap())).thenReturn("""
				{
				  "resumeImprovementSuggestions": "Should be an array",
				  "missingSkillRecommendations": [],
				  "interviewQuestions": []
				}
				""");

		assertThatThrownBy(() -> service.generateSuggestions(new SuggestionsRequest(1L, "Resume text", List.of())))
				.isInstanceOf(GeminiApiException.class)
				.hasMessageContaining("resumeImprovementSuggestions")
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
