package com.resumeanalyzer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.resumeanalyzer.dto.JobDescriptionRequest;
import com.resumeanalyzer.dto.JobDescriptionResponse;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.model.JobDescription;
import com.resumeanalyzer.repository.JobDescriptionRepository;

@ExtendWith(MockitoExtension.class)
class JobDescriptionServiceTest {

	@Mock
	private JobDescriptionRepository jobDescriptionRepository;

	@InjectMocks
	private JobDescriptionService jobDescriptionService;

	@Test
	void saveJobDescriptionTrimsFieldsAndReturnsSavedResponse() {
		Instant now = Instant.parse("2026-12-27T05:45:00Z");
		JobDescription savedEntity = new JobDescription("Java Backend Developer", "Experience with Spring Boot and MySQL.");
		savedEntity.setId(1L);
		savedEntity.setCreatedAt(now);

		when(jobDescriptionRepository.save(any(JobDescription.class))).thenReturn(savedEntity);

		JobDescriptionRequest request = new JobDescriptionRequest(
				"  Java Backend Developer  ",
				"  Experience with Spring Boot and MySQL.  "
		);

		JobDescriptionResponse response = jobDescriptionService.saveJobDescription(request);

		ArgumentCaptor<JobDescription> captor = ArgumentCaptor.forClass(JobDescription.class);
		verify(jobDescriptionRepository).save(captor.capture());
		assertThat(captor.getValue().getTitle()).isEqualTo("Java Backend Developer");
		assertThat(captor.getValue().getDescription()).isEqualTo("Experience with Spring Boot and MySQL.");

		assertThat(response.id()).isEqualTo(1L);
		assertThat(response.title()).isEqualTo("Java Backend Developer");
		assertThat(response.description()).isEqualTo("Experience with Spring Boot and MySQL.");
		assertThat(response.createdAt()).isEqualTo(now);
	}

	@Test
	void getAllJobDescriptionsReturnsMappedList() {
		JobDescription first = new JobDescription("Backend Engineer", "Spring Boot, REST, MySQL");
		first.setId(2L);
		first.setCreatedAt(Instant.parse("2026-12-27T06:00:00Z"));

		JobDescription second = new JobDescription("Frontend Engineer", "React, Vite, CSS");
		second.setId(1L);
		second.setCreatedAt(Instant.parse("2026-12-27T05:00:00Z"));

		when(jobDescriptionRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of(first, second));

		List<JobDescriptionResponse> results = jobDescriptionService.getAllJobDescriptions();

		assertThat(results).hasSize(2);
		assertThat(results.get(0).id()).isEqualTo(2L);
		assertThat(results.get(0).title()).isEqualTo("Backend Engineer");
		assertThat(results.get(1).id()).isEqualTo(1L);
		assertThat(results.get(1).title()).isEqualTo("Frontend Engineer");
	}

	@Test
	void getJobDescriptionByIdReturnsResponseWhenFound() {
		Instant now = Instant.parse("2026-12-27T05:45:00Z");
		JobDescription entity = new JobDescription("Full Stack Developer", "React and Spring Boot");
		entity.setId(5L);
		entity.setCreatedAt(now);

		when(jobDescriptionRepository.findById(5L)).thenReturn(Optional.of(entity));

		JobDescriptionResponse response = jobDescriptionService.getJobDescriptionById(5L);

		assertThat(response.id()).isEqualTo(5L);
		assertThat(response.title()).isEqualTo("Full Stack Developer");
		assertThat(response.createdAt()).isEqualTo(now);
	}

	@Test
	void getJobDescriptionByIdThrowsWhenMissing() {
		when(jobDescriptionRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> jobDescriptionService.getJobDescriptionById(99L))
				.isInstanceOf(ResourceNotFoundException.class)
				.hasMessageContaining("99");
	}
}
