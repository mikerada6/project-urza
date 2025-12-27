package com.urza.catalog.controller;

import com.urza.catalog.dto.BulkDownloadRequest;
import com.urza.catalog.entity.BulkDownloadJob;
import com.urza.catalog.service.BulkDownloadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REST API for bulk image download operations.
 * Supports filtering by format, set, and limiting batch size.
 */
@Slf4j
@RestController
@RequestMapping("/api/images/bulk")
@RequiredArgsConstructor
@Tag(name = "Bulk Image Download", description = "API for bulk downloading card images with rate limiting and progress tracking")
public class BulkDownloadController {

    private final BulkDownloadService bulkDownloadService;

    /**
     * Start a bulk image download job.
     *
     * Example requests:
     * - Download all pending images (limited to 100):
     *   POST /api/images/bulk/download
     *   {"limit": 100}
     *
     * - Download only 'normal' format from 'mkm' set:
     *   POST /api/images/bulk/download
     *   {"imageFormat": "normal", "setCode": "mkm", "limit": 500}
     *
     * - Download all 'art_crop' images with slower rate limiting:
     *   POST /api/images/bulk/download
     *   {"imageFormat": "art_crop", "delayMs": 200}
     */
    @Operation(
            summary = "Start bulk image download",
            description = "Starts an asynchronous job to download card images based on filters. " +
                         "Respects Scryfall rate limits (100ms default delay between requests). " +
                         "Images from *.scryfall.io have relaxed rate limits compared to API calls."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "202",
                    description = "Job started successfully",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = Map.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid request parameters",
                    content = @Content(mediaType = "application/json")
            )
    })
    @PostMapping("/download")
    public ResponseEntity<Map<String, Object>> startBulkDownload(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Bulk download configuration with optional filters",
                    required = true
            )
            @RequestBody BulkDownloadRequest request
    ) {
        log.info("Received bulk download request: {}", request);

        // Validate request
        if (request.getLimit() != null && (request.getLimit() < 1 || request.getLimit() > 10000)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Limit must be between 1 and 10000"
            ));
        }

        // Start job
        UUID jobId = bulkDownloadService.startBulkDownload(request);

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of(
                "jobId", jobId.toString(),
                "message", "Bulk download job started",
                "statusUrl", "/api/images/bulk/status/" + jobId
        ));
    }

    /**
     * Get status of a bulk download job.
     */
    @Operation(
            summary = "Get job status",
            description = "Retrieves the current status and progress of a bulk download job"
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Job status retrieved successfully",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = BulkDownloadJob.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Job not found",
                    content = @Content(mediaType = "application/json")
            )
    })
    @GetMapping("/status/{jobId}")
    public ResponseEntity<BulkDownloadJob> getJobStatus(
            @Parameter(
                    name = "jobId",
                    description = "UUID of the bulk download job",
                    required = true,
                    example = "550e8400-e29b-41d4-a716-446655440000"
            )
            @PathVariable("jobId") String jobId
    ) {
        try {
            UUID uuid = UUID.fromString(jobId);
            BulkDownloadJob job = bulkDownloadService.getJobStatus(uuid);
            return ResponseEntity.ok(job);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * List recent bulk download jobs.
     */
    @Operation(
            summary = "List recent jobs",
            description = "Retrieves the 10 most recent bulk download jobs"
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Recent jobs retrieved successfully",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = BulkDownloadJob.class)
                    )
            )
    })
    @GetMapping("/jobs/recent")
    public ResponseEntity<List<BulkDownloadJob>> getRecentJobs() {
        List<BulkDownloadJob> jobs = bulkDownloadService.getRecentJobs();
        return ResponseEntity.ok(jobs);
    }

    /**
     * Health check endpoint.
     */
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Bulk download API is running");
    }
}
