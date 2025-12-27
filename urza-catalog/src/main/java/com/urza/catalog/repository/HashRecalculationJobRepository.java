package com.urza.catalog.repository;

import com.urza.catalog.entity.HashRecalculationJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for hash recalculation job tracking.
 */
@Repository
public interface HashRecalculationJobRepository extends JpaRepository<HashRecalculationJob, Long> {

    Optional<HashRecalculationJob> findByJobId(UUID jobId);

    List<HashRecalculationJob> findTop10ByOrderByCreatedAtDesc();

    long countByStatus(HashRecalculationJob.JobStatus status);

    List<HashRecalculationJob> findByStatus(HashRecalculationJob.JobStatus status);
}
