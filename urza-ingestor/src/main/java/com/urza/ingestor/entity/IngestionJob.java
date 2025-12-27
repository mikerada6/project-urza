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

@Entity
@Table(name = "ingestion_jobs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false, unique = true, updatable = false)
    private UUID jobId;

    @Column(name = "batch_id")
    private UUID batchId;

    @Column(name = "file_index")
    private Integer fileIndex;

    @Column(name = "file_path")
    private String filePath;

    @Column(name = "file_name")
    private String fileName;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "job_status")
    private JobStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_phase", nullable = false, columnDefinition = "job_phase")
    private JobPhase currentPhase;

    // Phase 1: Sets
    @Column(name = "total_sets")
    private Integer totalSets;

    @Column(name = "sets_published")
    private Integer setsPublished;

    @Column(name = "sets_processed")
    private Integer setsProcessed;

    // Phase 2: Cards
    @Column(name = "total_records")
    private Integer totalRecords;

    @Column(name = "processed_records")
    private Integer processedRecords;

    @Column(name = "failed_records")
    private Integer failedRecords;

    @Column(name = "cards_published")
    private Integer cardsPublished;

    @Column(name = "prices_published")
    private Integer pricesPublished;

    // Processing mode
    @Column(name = "prices_only")
    private Boolean pricesOnly;

    // Timestamps
    @Column(name = "phase1_started_at")
    private LocalDateTime phase1StartedAt;

    @Column(name = "phase1_completed_at")
    private LocalDateTime phase1CompletedAt;

    @Column(name = "phase2_started_at")
    private LocalDateTime phase2StartedAt;

    @Column(name = "phase2_completed_at")
    private LocalDateTime phase2CompletedAt;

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
        if (jobId == null) {
            jobId = UUID.randomUUID();
        }
        if (status == null) {
            status = JobStatus.QUEUED;
        }
        if (currentPhase == null) {
            currentPhase = JobPhase.PHASE_1_SETS;
        }
        if (fileIndex == null) fileIndex = 1;
        if (totalSets == null) totalSets = 0;
        if (setsPublished == null) setsPublished = 0;
        if (setsProcessed == null) setsProcessed = 0;
        if (totalRecords == null) totalRecords = 0;
        if (processedRecords == null) processedRecords = 0;
        if (failedRecords == null) failedRecords = 0;
        if (cardsPublished == null) cardsPublished = 0;
        if (pricesPublished == null) pricesPublished = 0;
        if (pricesOnly == null) pricesOnly = false;
    }

    public enum JobPhase {
        PHASE_1_SETS,
        PHASE_2_CARDS,
        COMPLETE
    }
}
