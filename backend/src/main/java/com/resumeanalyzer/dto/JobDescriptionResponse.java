package com.resumeanalyzer.dto;

import java.time.Instant;

import com.resumeanalyzer.model.JobDescription;

public record JobDescriptionResponse(
		Long id,
		String title,
		String description,
		Instant createdAt
) {
	public static JobDescriptionResponse from(JobDescription entity) {
		return new JobDescriptionResponse(
				entity.getId(),
				entity.getTitle(),
				entity.getDescription(),
				entity.getCreatedAt()
		);
	}
}
