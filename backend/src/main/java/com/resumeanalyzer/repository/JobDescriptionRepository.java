package com.resumeanalyzer.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.resumeanalyzer.model.JobDescription;

public interface JobDescriptionRepository extends JpaRepository<JobDescription, Long> {

	List<JobDescription> findAllByOrderByCreatedAtDescIdDesc();
}
