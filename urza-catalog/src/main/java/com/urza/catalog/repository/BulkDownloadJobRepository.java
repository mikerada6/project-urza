package com.urza.catalog.repository;

import com.urza.catalog.entity.BulkDownloadJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Repository for bulk download job tracking.
 */
@Repository
public interface BulkDownloadJobRepository extends JpaRepository<BulkDownloadJob, UUID> {

    /**
     * Find recent jobs ordered by creation time.
     */
    List<BulkDownloadJob> findTop10ByOrderByCreatedAtDesc();

    /**
     * Find jobs by status.
     */
    List<BulkDownloadJob> findByStatus(BulkDownloadJob.JobStatus status);
}
