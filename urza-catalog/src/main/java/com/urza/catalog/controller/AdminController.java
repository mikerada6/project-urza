package com.urza.catalog.controller;

import com.urza.catalog.entity.HashRecalculationJob;
import com.urza.catalog.service.HashRecalculationService;
import com.urza.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Admin endpoints for catalog management operations.
 */
@Slf4j
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "Administrative operations for catalog maintenance")
public class AdminController {

    private final HashRecalculationService hashRecalculationService;

    /**
     * Starts a hash recalculation job.
     *
     * POST /api/admin/recalculate-hashes
     * Body: {"target": "cards" | "printings" | "both"}
     *
     * Use cases:
     * - Hash calculation logic changed (e.g., removed legalities from hash)
     * - Database hash integrity verification
     * - Fixing corrupted hashes without re-ingesting files
     */
    @PostMapping("/recalculate-hashes")
    @Operation(
        summary = "Recalculate content hashes",
        description = """
            Recalculates content hashes for cards and/or printings in the database.

            **When to use:**
            - Hash calculation logic changed (e.g., removed legalities field from hash)
            - Database hash integrity verification
            - Fixing corrupted hashes without re-ingesting files

            **Target options:**
            - `cards`: Recalculate oracle card hashes (card definitions: name, mana cost, oracle text, power/toughness, etc.)
            - `printings`: Recalculate printing hashes (set-specific data: artist, flavor text, watermark, rarity, etc.)
            - `both`: Recalculate both card and printing hashes

            **Process:**
            1. Job is created and queued
            2. Processing runs asynchronously in background
            3. Progress logged every 10,000 records
            4. Check job status with GET /api/admin/recalculate-hashes/{jobId}

            **Performance:**
            - Cards: ~36,000 cards in ~30-45 seconds
            - Printings: ~160,000+ printings in ~2-3 minutes
            - Both: Combined time
            """
    )
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "202",
            description = "Hash recalculation job started successfully",
            content = @Content(
                mediaType = "application/json",
                schema = @Schema(implementation = ApiResponse.class),
                examples = @ExampleObject(value = """
                    {
                      "success": true,
                      "data": {
                        "jobId": "550e8400-e29b-41d4-a716-446655440000",
                        "status": "QUEUED",
                        "message": "Hash recalculation job started. Check status at GET /api/admin/recalculate-hashes/550e8400-e29b-41d4-a716-446655440000"
                      }
                    }
                    """)
            )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400",
            description = "Invalid target type provided",
            content = @Content(
                mediaType = "application/json",
                examples = @ExampleObject(value = """
                    {
                      "success": false,
                      "error": "Invalid target type. Must be: cards, printings, or both"
                    }
                    """)
            )
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "500",
            description = "Server error starting recalculation",
            content = @Content(mediaType = "application/json")
        )
    })
    public ResponseEntity<ApiResponse<RecalculationResponse>> recalculateHashes(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                description = "Recalculation target specification",
                required = true,
                content = @Content(
                    mediaType = "application/json",
                    schema = @Schema(implementation = RecalculationRequest.class),
                    examples = {
                        @ExampleObject(
                            name = "Recalculate cards only",
                            description = "Recalculate oracle card hashes (card definitions)",
                            value = "{\"target\": \"cards\"}"
                        ),
                        @ExampleObject(
                            name = "Recalculate printings only",
                            description = "Recalculate printing hashes (set-specific data)",
                            value = "{\"target\": \"printings\"}"
                        ),
                        @ExampleObject(
                            name = "Recalculate both",
                            description = "Recalculate both card and printing hashes",
                            value = "{\"target\": \"both\"}"
                        )
                    }
                )
            )
            @RequestBody RecalculationRequest request) {

        try {
            // Validate target type
            HashRecalculationJob.TargetType targetType;
            try {
                targetType = HashRecalculationJob.TargetType.valueOf(request.getTarget().toUpperCase());
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Invalid target type. Must be: cards, printings, or both"));
            }

            // Start recalculation job
            UUID jobId = hashRecalculationService.startRecalculation(targetType);

            RecalculationResponse response = new RecalculationResponse(
                    jobId,
                    "QUEUED",
                    "Hash recalculation job started. Check status at GET /api/admin/recalculate-hashes/" + jobId
            );

            return ResponseEntity.accepted()
                    .body(ApiResponse.success(response));

        } catch (Exception e) {
            log.error("Error starting hash recalculation", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Failed to start hash recalculation: " + e.getMessage()));
        }
    }

    /**
     * Gets status of a hash recalculation job.
     *
     * GET /api/admin/recalculate-hashes/{jobId}
     */
    @GetMapping("/recalculate-hashes/{jobId}")
    @Operation(
        summary = "Get hash recalculation job status",
        description = """
            Retrieves detailed status of a hash recalculation job including:
            - Current status (QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED)
            - Progress (processed records, percentage complete)
            - Statistics (hashes updated, unchanged, errors)
            - Timing (started at, completed at, duration)
            """
    )
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "Job status retrieved successfully",
            content = @Content(mediaType = "application/json")
        ),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404",
            description = "Job not found"
        )
    })
    public ResponseEntity<ApiResponse<JobStatusResponse>> getRecalculationStatus(
            @Parameter(description = "Job ID returned from POST /api/admin/recalculate-hashes", required = true)
            @PathVariable UUID jobId) {
        return hashRecalculationService.getJobStatus(jobId)
                .map(job -> {
                    JobStatusResponse response = new JobStatusResponse(
                            job.getJobId(),
                            job.getTargetType().name(),
                            job.getStatus().name(),
                            job.getTotalRecords(),
                            job.getProcessedRecords(),
                            job.getHashesUpdated(),
                            job.getHashesUnchanged(),
                            job.getErrorsEncountered(),
                            job.getProgressPercentage(),
                            job.getStartedAt(),
                            job.getCompletedAt(),
                            job.getDurationSeconds(),
                            job.getErrorMessage()
                    );
                    return ResponseEntity.ok(ApiResponse.success(response));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Lists recent hash recalculation jobs.
     *
     * GET /api/admin/recalculate-hashes
     */
    @GetMapping("/recalculate-hashes")
    @Operation(
        summary = "List recent hash recalculation jobs",
        description = "Returns the 10 most recent hash recalculation jobs with summary information (jobId, status, target type, statistics)"
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
        responseCode = "200",
        description = "List of recent jobs retrieved successfully",
        content = @Content(mediaType = "application/json")
    )
    public ResponseEntity<ApiResponse<List<JobSummary>>> getRecentJobs() {
        List<HashRecalculationJob> jobs = hashRecalculationService.getRecentJobs();

        List<JobSummary> summaries = jobs.stream()
                .map(job -> new JobSummary(
                        job.getJobId(),
                        job.getTargetType().name(),
                        job.getStatus().name(),
                        job.getProcessedRecords(),
                        job.getHashesUpdated(),
                        job.getStartedAt(),
                        job.getCompletedAt()
                ))
                .toList();

        return ResponseEntity.ok(ApiResponse.success(summaries));
    }

    // DTOs

    /**
     * Request to start hash recalculation.
     */
    @Schema(description = "Hash recalculation request")
    public static class RecalculationRequest {

        @Schema(
            description = """
                Target type for hash recalculation:
                - `cards`: Recalculate oracle card hashes (name, mana cost, oracle text, power/toughness, etc.)
                - `printings`: Recalculate printing hashes (artist, flavor text, watermark, rarity, etc.)
                - `both`: Recalculate both card and printing hashes
                """,
            allowableValues = {"cards", "printings", "both"},
            example = "cards",
            required = true
        )
        private String target;

        public String getTarget() {
            return target;
        }

        public void setTarget(String target) {
            this.target = target;
        }
    }

    /**
     * Response when starting recalculation.
     */
    public record RecalculationResponse(
            UUID jobId,
            String status,
            String message
    ) {}

    /**
     * Detailed job status response.
     */
    public record JobStatusResponse(
            UUID jobId,
            String targetType,
            String status,
            Integer totalRecords,
            Integer processedRecords,
            Integer hashesUpdated,
            Integer hashesUnchanged,
            Integer errorsEncountered,
            Integer progressPercentage,
            java.time.LocalDateTime startedAt,
            java.time.LocalDateTime completedAt,
            Long durationSeconds,
            String errorMessage
    ) {}

    /**
     * Summary of a job for listing.
     */
    public record JobSummary(
            UUID jobId,
            String targetType,
            String status,
            Integer processedRecords,
            Integer hashesUpdated,
            java.time.LocalDateTime startedAt,
            java.time.LocalDateTime completedAt
    ) {}
}
