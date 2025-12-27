package com.urza.catalog.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Entity for tracking bulk image download jobs.
 */
@Entity
@Table(name = "bulk_download_jobs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BulkDownloadJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "status", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private JobStatus status;

    @Column(name = "image_format", length = 50)
    private String imageFormat;

    @Column(name = "set_code", length = 10)
    private String setCode;

    @Column(name = "total_images")
    private Integer totalImages;

    @Column(name = "downloaded_count")
    private Integer downloadedCount;

    @Column(name = "failed_count")
    private Integer failedCount;

    @Column(name = "skipped_count")
    private Integer skippedCount;

    @Column(name = "delay_ms")
    private Integer delayMs;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (status == null) {
            status = JobStatus.PENDING;
        }
        if (downloadedCount == null) {
            downloadedCount = 0;
        }
        if (failedCount == null) {
            failedCount = 0;
        }
        if (skippedCount == null) {
            skippedCount = 0;
        }
    }

    public enum JobStatus {
        PENDING,
        IN_PROGRESS,
        COMPLETED,
        FAILED,
        CANCELLED
    }
}
