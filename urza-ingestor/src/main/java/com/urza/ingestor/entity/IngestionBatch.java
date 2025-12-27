package com.urza.ingestor.entity;

import com.urza.common.enums.jobs.JobStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Represents a group of related ingestion jobs.
 * Used for tracking both single-file and bulk-directory operations.
 */
@Entity
@Table(name = "ingestion_batches")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "batch_id", nullable = false, unique = true, updatable = false)
    private UUID batchId;

    @Column(name = "input_path", nullable = false)
    private String inputPath;

    @Enumerated(EnumType.STRING)
    @Column(name = "batch_type", nullable = false, columnDefinition = "batch_type")
    private BatchType batchType;

    @Column(name = "prices_only", nullable = false)
    private Boolean pricesOnly;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "job_status")
    private JobStatus status;

    // Job tracking
    @Column(name = "total_jobs")
    private Integer totalJobs;

    @Column(name = "completed_jobs")
    private Integer completedJobs;

    @Column(name = "failed_jobs")
    private Integer failedJobs;

    @Column(name = "total_files_processed")
    private Integer totalFilesProcessed;

    // Aggregate statistics (sum across all child jobs)
    @Column(name = "total_cards_published")
    private Long totalCardsPublished;

    @Column(name = "total_prices_published")
    private Long totalPricesPublished;

    @Column(name = "total_sets_published")
    private Integer totalSetsPublished;

    // Timestamps
    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (batchId == null) {
            batchId = UUID.randomUUID();
        }
        if (status == null) {
            status = JobStatus.QUEUED;
        }
        if (totalJobs == null) totalJobs = 0;
        if (completedJobs == null) completedJobs = 0;
        if (failedJobs == null) failedJobs = 0;
        if (totalFilesProcessed == null) totalFilesProcessed = 0;
        if (totalCardsPublished == null) totalCardsPublished = 0L;
        if (totalPricesPublished == null) totalPricesPublished = 0L;
        if (totalSetsPublished == null) totalSetsPublished = 0;
        if (pricesOnly == null) pricesOnly = false;
    }

    /**
     * Type of batch operation
     */
    public enum BatchType {
        /**
         * Single file ingestion
         */
        SINGLE_FILE,

        /**
         * Bulk directory processing (multiple files)
         */
        BULK_DIRECTORY
    }
}
