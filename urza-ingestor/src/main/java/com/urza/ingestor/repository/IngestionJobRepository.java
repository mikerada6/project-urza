package com.urza.ingestor.repository;

import com.urza.common.enums.jobs.JobStatus;
import com.urza.ingestor.entity.IngestionJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IngestionJobRepository extends JpaRepository<IngestionJob, Long> {

    Optional<IngestionJob> findByJobId(UUID jobId);

    List<IngestionJob> findByStatusOrderByCreatedAtDesc(JobStatus status);

    List<IngestionJob> findTop10ByOrderByCreatedAtDesc();

    boolean existsByFilePathAndStatus(String filePath, JobStatus status);

    /**
     * Counts jobs by status (for active jobs gauge metric).
     */
    long countByStatus(JobStatus status);

    /**
     * Sets the sets_processed counter to a specific value.
     * Returns the number of rows updated (1 if successful, 0 if job not found).
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE IngestionJob j SET j.setsProcessed = :count WHERE j.jobId = :jobId")
    int updateSetsProcessedCount(@Param("jobId") UUID jobId, @Param("count") int count);

    /**
     * Finds all jobs for a given batch, ordered by file index.
     */
    List<IngestionJob> findByBatchIdOrderByFileIndexAsc(UUID batchId);

    /**
     * Finds the first job in a batch (fileIndex = 1).
     */
    Optional<IngestionJob> findFirstByBatchIdOrderByFileIndexAsc(UUID batchId);
}
