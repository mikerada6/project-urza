package com.urza.ingestor.repository;

import com.urza.common.enums.jobs.JobStatus;
import com.urza.ingestor.entity.IngestionBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for managing ingestion batches.
 */
@Repository
public interface IngestionBatchRepository extends JpaRepository<IngestionBatch, Long> {

    /**
     * Finds a batch by its unique batch ID.
     */
    Optional<IngestionBatch> findByBatchId(UUID batchId);

    /**
     * Finds all batches with a specific status, ordered by creation time (newest first).
     */
    List<IngestionBatch> findByStatusOrderByCreatedAtDesc(JobStatus status);

    /**
     * Finds the 20 most recent batches.
     */
    List<IngestionBatch> findTop20ByOrderByCreatedAtDesc();

    /**
     * Counts batches with a specific status.
     */
    long countByStatus(JobStatus status);
}
