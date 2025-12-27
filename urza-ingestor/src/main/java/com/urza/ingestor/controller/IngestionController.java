package com.urza.ingestor.controller;

import com.urza.common.enums.jobs.JobStatus;
import com.urza.common.response.ApiResponse;
import com.urza.ingestor.entity.IngestionBatch;
import com.urza.ingestor.entity.IngestionJob;
import com.urza.ingestor.service.IngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * REST API for managing Scryfall data ingestion jobs.
 */
@Slf4j
@RestController
@RequestMapping("/api/ingestion")
@RequiredArgsConstructor
public class IngestionController {

    private final IngestionService ingestionService;
    private final com.urza.ingestor.service.IngestionBatchService batchService;
    private final com.urza.ingestor.service.BulkDirectoryProcessor bulkDirectoryProcessor;

    /**
     * Unified ingestion endpoint.
     * Auto-detects file vs. directory and creates appropriate batch.
     *
     * POST /api/ingestion/ingest
     * Body: {
     *   "path": "/path/to/file.json" OR "/path/to/directory",
     *   "pricesOnly": false
     * }
     */
    @PostMapping("/ingest")
    public ResponseEntity<ApiResponse<IngestResponse>> ingest(@RequestBody IngestRequest request) {
        try {
            String path = request.getPath();
            boolean pricesOnly = request.getPricesOnly() != null ? request.getPricesOnly() : false;

            if (path == null || path.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Path is required"));
            }

            Path inputPath = Paths.get(path);

            if (!Files.exists(inputPath)) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Path does not exist: " + path));
            }

            // Auto-detect file vs directory
            if (Files.isDirectory(inputPath)) {
                return handleBulkDirectory(path, pricesOnly);
            } else if (Files.isRegularFile(inputPath)) {
                return handleSingleFile(path, pricesOnly);
            } else {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Path is neither a file nor a directory: " + path));
            }

        } catch (Exception e) {
            log.error("Error processing ingestion request", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Failed to start ingestion: " + e.getMessage()));
        }
    }

    /**
     * Handles single file ingestion.
     */
    private ResponseEntity<ApiResponse<IngestResponse>> handleSingleFile(String filePath, boolean pricesOnly) {
        // Create batch with single job
        UUID batchId = batchService.createBatch(filePath, IngestionBatch.BatchType.SINGLE_FILE, pricesOnly, 1);

        // Create and start job
        UUID jobId = ingestionService.createJob(filePath, pricesOnly, batchId, 1);
        ingestionService.processJobAsync(jobId);

        String message = pricesOnly
                ? "Single file ingestion started (prices-only mode)"
                : "Single file ingestion started";

        IngestResponse response = new IngestResponse(batchId, "SINGLE_FILE", message, 1, filePath);

        return ResponseEntity.accepted()
                .body(ApiResponse.success(response));
    }

    /**
     * Handles bulk directory ingestion.
     */
    private ResponseEntity<ApiResponse<IngestResponse>> handleBulkDirectory(String rootDirectory, boolean pricesOnly) {
        // Count files first
        int fileCount = bulkDirectoryProcessor.countJsonFiles(rootDirectory);

        if (fileCount == 0) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("No JSON files found in directory: " + rootDirectory));
        }

        // Create batch
        UUID batchId = batchService.createBatch(rootDirectory, IngestionBatch.BatchType.BULK_DIRECTORY, pricesOnly, fileCount);

        // Start async processing
        bulkDirectoryProcessor.processBulkDirectoryAsync(rootDirectory, pricesOnly, batchId);

        String message = String.format("Bulk directory processing started (%d files found)", fileCount);

        IngestResponse response = new IngestResponse(batchId, "BULK_DIRECTORY", message, fileCount, rootDirectory);

        return ResponseEntity.accepted()
                .body(ApiResponse.success(response));
    }

    /**
     * Gets status of a specific job.
     *
     * GET /api/ingestion/status/{jobId}
     */
    @GetMapping("/status/{jobId}")
    public ResponseEntity<ApiResponse<IngestionJob>> getJobStatus(@PathVariable UUID jobId) {
        return ingestionService.getJobStatus(jobId)
                .map(job -> ResponseEntity.ok(ApiResponse.success(job)))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Lists recent ingestion jobs.
     *
     * GET /api/ingestion/jobs/recent
     */
    @GetMapping("/jobs/recent")
    public ResponseEntity<ApiResponse<List<IngestionJob>>> getRecentJobs() {
        List<IngestionJob> jobs = ingestionService.getRecentJobs();
        return ResponseEntity.ok(ApiResponse.success(jobs));
    }

    /**
     * Lists jobs by status.
     *
     * GET /api/ingestion/jobs?status=RUNNING
     */
    @GetMapping("/jobs")
    public ResponseEntity<ApiResponse<List<IngestionJob>>> getJobsByStatus(
            @RequestParam JobStatus status) {

        List<IngestionJob> jobs = ingestionService.getJobsByStatus(status);
        return ResponseEntity.ok(ApiResponse.success(jobs));
    }

    /**
     * Cancels a running job.
     *
     * POST /api/ingestion/cancel/{jobId}
     */
    @PostMapping("/cancel/{jobId}")
    public ResponseEntity<ApiResponse<String>> cancelJob(@PathVariable UUID jobId) {
        try {
            ingestionService.cancelJob(jobId);
            return ResponseEntity.ok(ApiResponse.success("Job cancelled successfully"));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();

        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getMessage()));

        } catch (Exception e) {
            log.error("Error cancelling job", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Failed to cancel job: " + e.getMessage()));
        }
    }

    /**
     * Gets detailed status of a batch and its child jobs.
     *
     * GET /api/ingestion/batch/{batchId}
     */
    @GetMapping("/batch/{batchId}")
    public ResponseEntity<ApiResponse<BatchStatusResponse>> getBatchStatus(@PathVariable UUID batchId) {
        return batchService.getBatchStatus(batchId)
                .map(batch -> {
                    List<IngestionJob> jobs = batchService.getBatchJobs(batchId);

                    // Build response
                    BatchStatusResponse.BatchStatistics stats = new BatchStatusResponse.BatchStatistics(
                            batch.getTotalCardsPublished(),
                            batch.getTotalPricesPublished(),
                            batch.getTotalSetsPublished()
                    );

                    List<BatchStatusResponse.JobSummary> jobSummaries = jobs.stream()
                            .map(job -> new BatchStatusResponse.JobSummary(
                                    job.getJobId(),
                                    job.getFileName(),
                                    job.getStatus().name(),
                                    job.getProcessedRecords(),
                                    job.getCardsPublished(),
                                    job.getPricesPublished()
                            ))
                            .toList();

                    BatchStatusResponse response = new BatchStatusResponse(
                            batch.getBatchId(),
                            batch.getInputPath(),
                            batch.getBatchType().name(),
                            batch.getPricesOnly(),
                            batch.getStatus().name(),
                            batch.getTotalJobs(),
                            batch.getCompletedJobs(),
                            batch.getFailedJobs(),
                            stats,
                            jobSummaries,
                            batch.getStartedAt(),
                            batch.getCompletedAt(),
                            batch.getErrorMessage()
                    );

                    return ResponseEntity.ok(ApiResponse.success(response));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Lists recent batches.
     *
     * GET /api/ingestion/batches/recent
     */
    @GetMapping("/batches/recent")
    public ResponseEntity<ApiResponse<List<IngestionBatch>>> getRecentBatches() {
        List<IngestionBatch> batches = batchService.getRecentBatches();
        return ResponseEntity.ok(ApiResponse.success(batches));
    }

    // DTOs - New Unified DTOs

    /**
     * Unified request for both single-file and bulk-directory ingestion.
     */
    public static class IngestRequest {
        private String path;  // File or directory path
        private Boolean pricesOnly;

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }

        public Boolean getPricesOnly() {
            return pricesOnly;
        }

        public void setPricesOnly(Boolean pricesOnly) {
            this.pricesOnly = pricesOnly;
        }
    }

    /**
     * Response for ingestion endpoint.
     */
    public static class IngestResponse {
        private UUID batchId;
        private String batchType;  // "SINGLE_FILE" or "BULK_DIRECTORY"
        private String message;
        private Integer totalFiles;
        private String inputPath;

        public IngestResponse(UUID batchId, String batchType, String message, Integer totalFiles, String inputPath) {
            this.batchId = batchId;
            this.batchType = batchType;
            this.message = message;
            this.totalFiles = totalFiles;
            this.inputPath = inputPath;
        }

        public UUID getBatchId() { return batchId; }
        public String getBatchType() { return batchType; }
        public String getMessage() { return message; }
        public Integer getTotalFiles() { return totalFiles; }
        public String getInputPath() { return inputPath; }
    }

    /**
     * Detailed batch status with child job summaries.
     */
    public static class BatchStatusResponse {
        private UUID batchId;
        private String inputPath;
        private String batchType;
        private Boolean pricesOnly;
        private String status;
        private Integer totalJobs;
        private Integer completedJobs;
        private Integer failedJobs;
        private BatchStatistics statistics;
        private List<JobSummary> jobs;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
        private String errorMessage;

        public BatchStatusResponse(UUID batchId, String inputPath, String batchType, Boolean pricesOnly,
                                   String status, Integer totalJobs, Integer completedJobs, Integer failedJobs,
                                   BatchStatistics statistics, List<JobSummary> jobs,
                                   LocalDateTime startedAt, LocalDateTime completedAt, String errorMessage) {
            this.batchId = batchId;
            this.inputPath = inputPath;
            this.batchType = batchType;
            this.pricesOnly = pricesOnly;
            this.status = status;
            this.totalJobs = totalJobs;
            this.completedJobs = completedJobs;
            this.failedJobs = failedJobs;
            this.statistics = statistics;
            this.jobs = jobs;
            this.startedAt = startedAt;
            this.completedAt = completedAt;
            this.errorMessage = errorMessage;
        }

        // Getters
        public UUID getBatchId() { return batchId; }
        public String getInputPath() { return inputPath; }
        public String getBatchType() { return batchType; }
        public Boolean getPricesOnly() { return pricesOnly; }
        public String getStatus() { return status; }
        public Integer getTotalJobs() { return totalJobs; }
        public Integer getCompletedJobs() { return completedJobs; }
        public Integer getFailedJobs() { return failedJobs; }
        public BatchStatistics getStatistics() { return statistics; }
        public List<JobSummary> getJobs() { return jobs; }
        public LocalDateTime getStartedAt() { return startedAt; }
        public LocalDateTime getCompletedAt() { return completedAt; }
        public String getErrorMessage() { return errorMessage; }

        public static class BatchStatistics {
            private Long totalCardsPublished;
            private Long totalPricesPublished;
            private Integer totalSetsPublished;

            public BatchStatistics(Long totalCardsPublished, Long totalPricesPublished, Integer totalSetsPublished) {
                this.totalCardsPublished = totalCardsPublished;
                this.totalPricesPublished = totalPricesPublished;
                this.totalSetsPublished = totalSetsPublished;
            }

            public Long getTotalCardsPublished() { return totalCardsPublished; }
            public Long getTotalPricesPublished() { return totalPricesPublished; }
            public Integer getTotalSetsPublished() { return totalSetsPublished; }
        }

        public static class JobSummary {
            private UUID jobId;
            private String fileName;
            private String status;
            private Integer processedRecords;
            private Integer cardsPublished;
            private Integer pricesPublished;

            public JobSummary(UUID jobId, String fileName, String status,
                              Integer processedRecords, Integer cardsPublished, Integer pricesPublished) {
                this.jobId = jobId;
                this.fileName = fileName;
                this.status = status;
                this.processedRecords = processedRecords;
                this.cardsPublished = cardsPublished;
                this.pricesPublished = pricesPublished;
            }

            public UUID getJobId() { return jobId; }
            public String getFileName() { return fileName; }
            public String getStatus() { return status; }
            public Integer getProcessedRecords() { return processedRecords; }
            public Integer getCardsPublished() { return cardsPublished; }
            public Integer getPricesPublished() { return pricesPublished; }
        }
    }
}
