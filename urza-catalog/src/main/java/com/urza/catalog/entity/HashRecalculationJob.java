package com.urza.catalog.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Tracks hash recalculation jobs.
 * Used when hash calculation logic changes and existing hashes need to be updated.
 */
@Entity
@Table(name = "hash_recalculation_jobs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HashRecalculationJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Builder.Default
    @Column(name = "job_id", nullable = false, unique = true, updatable = false)
    private UUID jobId = UUID.randomUUID();

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false)
    private TargetType targetType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private JobStatus status;

    @Column(name = "total_records")
    private Integer totalRecords;

    @Column(name = "processed_records")
    @Builder.Default
    private Integer processedRecords = 0;

    @Column(name = "hashes_updated")
    @Builder.Default
    private Integer hashesUpdated = 0;

    @Column(name = "hashes_unchanged")
    @Builder.Default
    private Integer hashesUnchanged = 0;

    @Column(name = "errors_encountered")
    @Builder.Default
    private Integer errorsEncountered = 0;

    @Column(name = "error_message", length = 2000)
    private String errorMessage;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public enum TargetType {
        CARDS,      // Recalculate card (oracle) hashes
        PRINTINGS,  // Recalculate printing hashes
        BOTH        // Recalculate both cards and printings
    }

    public enum JobStatus {
        QUEUED,
        RUNNING,
        COMPLETED,
        FAILED,
        CANCELLED
    }

    @PrePersist
    protected void onCreate() {
        if (jobId == null) {
            jobId = UUID.randomUUID();
        }
        if (status == null) {
            status = JobStatus.QUEUED;
        }
        if (processedRecords == null) {
            processedRecords = 0;
        }
        if (hashesUpdated == null) {
            hashesUpdated = 0;
        }
        if (hashesUnchanged == null) {
            hashesUnchanged = 0;
        }
        if (errorsEncountered == null) {
            errorsEncountered = 0;
        }
    }

    /**
     * Calculates duration of job in seconds.
     * Returns null if job hasn't completed.
     */
    public Long getDurationSeconds() {
        if (startedAt == null || completedAt == null) {
            return null;
        }
        return java.time.Duration.between(startedAt, completedAt).getSeconds();
    }

    /**
     * Calculates progress percentage.
     * Returns 0 if totalRecords is null or 0.
     */
    public int getProgressPercentage() {
        if (totalRecords == null || totalRecords == 0) {
            return 0;
        }
        return (int) ((processedRecords * 100.0) / totalRecords);
    }
}
