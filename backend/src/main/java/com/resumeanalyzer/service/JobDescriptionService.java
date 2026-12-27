package com.resumeanalyzer.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.resumeanalyzer.dto.JobDescriptionRequest;
import com.resumeanalyzer.dto.JobDescriptionResponse;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.model.JobDescription;
import com.resumeanalyzer.repository.JobDescriptionRepository;

@Service
public class JobDescriptionService {

	private final JobDescriptionRepository jobDescriptionRepository;

	public JobDescriptionService(JobDescriptionRepository jobDescriptionRepository) {
		this.jobDescriptionRepository = jobDescriptionRepository;
	}

	@Transactional
	public JobDescriptionResponse saveJobDescription(JobDescriptionRequest request) {
		String title = request.title() == null ? "" : request.title().trim();
		String description = request.description() == null ? "" : request.description().trim();

		JobDescription entity = new JobDescription(title, description);
		JobDescription saved = jobDescriptionRepository.save(entity);
		return JobDescriptionResponse.from(saved);
	}

	@Transactional(readOnly = true)
	public List<JobDescriptionResponse> getAllJobDescriptions() {
		return jobDescriptionRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
				.map(JobDescriptionResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public JobDescriptionResponse getJobDescriptionById(Long id) {
		JobDescription entity = jobDescriptionRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException(
						"Job description not found with id: " + id
				));
		return JobDescriptionResponse.from(entity);
	}
}
