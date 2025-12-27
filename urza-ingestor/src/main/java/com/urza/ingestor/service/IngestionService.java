package com.urza.ingestor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.urza.common.dto.SetMessage;
import com.urza.common.enums.jobs.JobStatus;
import com.urza.common.util.FileTimestampUtil;
import com.urza.ingestor.entity.IngestionJob;
import com.urza.ingestor.entity.IngestionJob.JobPhase;
import com.urza.ingestor.publisher.IngestionPublisher;
import com.urza.ingestor.repository.IngestionJobRepository;
import io.micrometer.context.ContextSnapshot;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * Main ingestion orchestration service with 2-phase processing.
 * Phase 1: Fetch and publish sets from Scryfall API, wait for Catalog to process
 * Phase 2: Stream JSON file and publish normalized card messages
 *
 * Observability:
 * - Metrics: urza.ingest.jobs.{started,completed,failed}, urza.ingest.job.duration, urza.ingest.jobs.active
 */
@Slf4j
@Service
public class IngestionService {

    private final IngestionJobRepository jobRepository;
    private final IngestionBatchService batchService;
    private final ScryfallApiClient scryfallClient;
    private final ScryfallJsonParser jsonParser;
    private final SetProcessor setProcessor;
    private final CardProcessor cardProcessor;
    private final IngestionPublisher publisher;
    private final SetCounterService counterService;
    private final Executor asyncExecutor;

    // Metrics
    private final Counter jobsStartedCounter;
    private final Counter jobsStartedPricesOnlyCounter;
    private final Counter jobsCompletedCounter;
    private final Counter jobsCompletedPricesOnlyCounter;
    private final Counter jobsFailedCounter;
    private final Counter jobsCancelledCounter;
    private final Timer jobDurationTimer;

    public IngestionService(
            IngestionJobRepository jobRepository,
            IngestionBatchService batchService,
            ScryfallApiClient scryfallClient,
            ScryfallJsonParser jsonParser,
            SetProcessor setProcessor,
            CardProcessor cardProcessor,
            IngestionPublisher publisher,
            SetCounterService counterService,
            @Qualifier("asyncExecutor") Executor asyncExecutor,
            MeterRegistry meterRegistry) {

        this.jobRepository = jobRepository;
        this.batchService = batchService;
        this.scryfallClient = scryfallClient;
        this.jsonParser = jsonParser;
        this.setProcessor = setProcessor;
        this.cardProcessor = cardProcessor;
        this.publisher = publisher;
        this.counterService = counterService;
        this.asyncExecutor = asyncExecutor;

        // Initialize job-level metrics
        this.jobsStartedCounter = Counter.builder("urza.ingest.jobs.started")
                .description("Total ingestion jobs started")
                .tag("mode", "full")
                .register(meterRegistry);

        this.jobsStartedPricesOnlyCounter = Counter.builder("urza.ingest.jobs.started")
                .description("Total ingestion jobs started (prices-only mode)")
                .tag("mode", "prices_only")
                .register(meterRegistry);

        this.jobsCompletedCounter = Counter.builder("urza.ingest.jobs.completed")
                .description("Total ingestion jobs completed successfully")
                .tag("mode", "full")
                .register(meterRegistry);

        this.jobsCompletedPricesOnlyCounter = Counter.builder("urza.ingest.jobs.completed")
                .description("Total ingestion jobs completed successfully (prices-only mode)")
                .tag("mode", "prices_only")
                .register(meterRegistry);

        this.jobsFailedCounter = Counter.builder("urza.ingest.jobs.failed")
                .description("Total ingestion jobs that failed")
                .register(meterRegistry);

        this.jobsCancelledCounter = Counter.builder("urza.ingest.jobs.cancelled")
                .description("Total ingestion jobs that were cancelled")
                .register(meterRegistry);

        this.jobDurationTimer = Timer.builder("urza.ingest.job.duration")
                .description("End-to-end job processing time (from start to completion)")
                .serviceLevelObjectives(
                        Duration.ofSeconds(10),
                        Duration.ofSeconds(30),
                        Duration.ofMinutes(1),
                        Duration.ofMinutes(2),
                        Duration.ofMinutes(5),
                        Duration.ofMinutes(10),
                        Duration.ofMinutes(15),
                        Duration.ofMinutes(30),
                        Duration.ofMinutes(60)
                )
                .register(meterRegistry);

        // Active jobs gauge
        Gauge.builder("urza.ingest.jobs.active", jobRepository,
                        repo -> repo.countByStatus(JobStatus.RUNNING))
                .description("Number of currently running ingestion jobs")
                .register(meterRegistry);
    }

    /**
     * Starts a 2-phase ingestion job.
     *
     * @param filePath Path to Scryfall bulk JSON file (for Phase 2)
     * @param pricesOnly If true, only publishes price data (skips Phase 1 sets and Phase 2 card data)
     * @return UUID of the created job
     */
    public UUID startIngestion(String filePath, boolean pricesOnly) {
        if (pricesOnly) {
            log.info("Starting PRICES-ONLY ingestion. File: {}", filePath);
        } else {
            log.info("Starting 2-phase ingestion. File: {}", filePath);
        }

        // Validate file exists (for Phase 2)
        if (filePath != null && !jsonParser.validateJsonFile(filePath)) {
            throw new IllegalArgumentException("Invalid JSON file or file not found: " + filePath);
        }

        // Create job record in a separate transaction
        UUID jobId = createJob(filePath, pricesOnly);

        // Start processing asynchronously AFTER transaction commits
        processJobAsync(jobId);

        return jobId;
    }

    /**
     * Creates the ingestion job in the database with optional batch association.
     * Separated into its own transactional method to ensure commit before async processing.
     *
     * @param filePath Path to JSON file
     * @param pricesOnly If true, only publishes prices
     * @param batchId Optional parent batch ID
     * @param fileIndex Position in batch (1-based), determines if sets should be published
     * @return Job UUID
     */
    @Transactional
    public UUID createJob(String filePath, boolean pricesOnly, UUID batchId, Integer fileIndex) {
        File file = filePath != null ? new File(filePath) : null;
        IngestionJob job = IngestionJob.builder()
                .filePath(filePath)
                .fileName(file != null ? file.getName() : null)
                .fileSizeBytes(file != null ? jsonParser.getFileSize(filePath) : null)
                .status(JobStatus.QUEUED)
                .currentPhase(pricesOnly ? JobPhase.PHASE_2_CARDS : JobPhase.PHASE_1_SETS)
                .pricesOnly(pricesOnly)
                .batchId(batchId)
                .fileIndex(fileIndex != null ? fileIndex : 1)
                .build();

        job = jobRepository.save(job);
        log.info("Created ingestion job: {} (batchId={}, fileIndex={}, pricesOnly={})",
                job.getJobId(), batchId, fileIndex, pricesOnly);

        return job.getJobId();
    }

    /**
     * Creates the ingestion job without batch association (backward compatibility).
     */
    @Transactional
    public UUID createJob(String filePath, boolean pricesOnly) {
        return createJob(filePath, pricesOnly, null, 1);
    }

    /**
     * Processes a job asynchronously (submit to thread pool).
     */
    public void processJobAsync(UUID jobId) {
        // Use trace-aware executor to preserve trace context across threads
        asyncExecutor.execute(ContextSnapshot.captureAll().wrap(() -> processJob(jobId)));
    }

    /**
     * Main 2-phase job processing logic.
     * If pricesOnly mode: skips Phase 1 (sets) and only publishes prices in Phase 2.
     */
    public void processJob(UUID jobId) {
        IngestionJob job = jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Job not found: " + jobId));

        // Set MDC context for logging
        MDC.put("jobId", jobId.toString());
        if (job.getFileName() != null) {
            MDC.put("fileName", job.getFileName());
        }

        long jobStartTime = System.nanoTime();
        boolean pricesOnly = job.getPricesOnly() != null && job.getPricesOnly();

        // Record job started metric
        if (pricesOnly) {
            jobsStartedPricesOnlyCounter.increment();
        } else {
            jobsStartedCounter.increment();
        }

        try {
            // Mark as running
            job.setStatus(JobStatus.RUNNING);
            job.setStartedAt(LocalDateTime.now());
            jobRepository.save(job);

            if (pricesOnly) {
                log.info("Job {}: Running in PRICES-ONLY mode (skipping Phase 1)", jobId);
            } else {
                log.info("Job {}: Starting Phase 1 (Sets)", jobId);
                executePhase1Sets(job);

                log.info("Job {}: Waiting for Catalog to process all sets...", jobId);
                waitForSetsToBeProcessed(job);
            }

            log.info("Job {}: Starting Phase 2 (Cards{})", jobId, pricesOnly ? " - prices only" : "");
            executePhase2Cards(job);

            // Mark as completed
            job.setStatus(JobStatus.COMPLETED);
            job.setCurrentPhase(JobPhase.COMPLETE);
            job.setCompletedAt(LocalDateTime.now());
            jobRepository.save(job);

            // Record success metrics
            long duration = System.nanoTime() - jobStartTime;
            jobDurationTimer.record(duration, java.util.concurrent.TimeUnit.NANOSECONDS);

            if (pricesOnly) {
                jobsCompletedPricesOnlyCounter.increment();
            } else {
                jobsCompletedCounter.increment();
            }

            // Notify batch service to update aggregate stats
            if (job.getBatchId() != null) {
                try {
                    batchService.updateBatchProgress(job.getBatchId());
                } catch (Exception e) {
                    log.error("Failed to update batch progress for batchId={}", job.getBatchId(), e);
                }
            }

            log.info("Job {} completed successfully{}", jobId, pricesOnly ? " (prices-only mode)" : "");

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Job {} interrupted", jobId);
            job.setStatus(JobStatus.CANCELLED);
            job.setErrorMessage("Job interrupted");
            job.setCompletedAt(LocalDateTime.now());
            jobRepository.save(job);

            // Record cancellation metric
            jobsCancelledCounter.increment();

            // Notify batch service to update aggregate stats
            if (job.getBatchId() != null) {
                try {
                    batchService.updateBatchProgress(job.getBatchId());
                } catch (Exception ex) {
                    log.error("Failed to update batch progress for batchId={}", job.getBatchId(), ex);
                }
            }

        } catch (Exception e) {
            log.error("Job {} failed: {}", jobId, e.getMessage(), e);
            job.setStatus(JobStatus.FAILED);
            job.setCompletedAt(LocalDateTime.now());
            job.setErrorMessage(e.getMessage());
            jobRepository.save(job);

            // Record failure metric
            jobsFailedCounter.increment();

            // Notify batch service to update aggregate stats
            if (job.getBatchId() != null) {
                try {
                    batchService.updateBatchProgress(job.getBatchId());
                } catch (Exception ex) {
                    log.error("Failed to update batch progress for batchId={}", job.getBatchId(), ex);
                }
            }
        } finally {
            // Clean up MDC context
            MDC.remove("jobId");
            MDC.remove("fileName");
        }
    }

    /**
     * Phase 1: Fetch sets from Scryfall API and publish.
     * Only executes if fileIndex == 1 (first file in batch).
     */
    private void executePhase1Sets(IngestionJob job) {
        // Skip Phase 1 if this is NOT the first file in a batch
        if (job.getFileIndex() != null && job.getFileIndex() > 1) {
            log.info("Job {}: Skipping Phase 1 (not first file in batch, fileIndex={})",
                    job.getJobId(), job.getFileIndex());
            job.setPhase1StartedAt(LocalDateTime.now());
            job.setPhase1CompletedAt(LocalDateTime.now());
            job.setTotalSets(0);
            job.setSetsPublished(0);
            job.setSetsProcessed(0);
            jobRepository.save(job);
            return;  // SKIP Phase 1
        }

        job.setPhase1StartedAt(LocalDateTime.now());
        jobRepository.save(job);

        // Fetch sets from Scryfall API
        List<JsonNode> sets = scryfallClient.fetchAllSets();
        job.setTotalSets(sets.size());
        jobRepository.save(job);

        log.info("Job {}: Publishing {} sets (first file in batch, fileIndex={})",
                job.getJobId(), String.format("%,d", sets.size()), job.getFileIndex());

        // Initialize the counter for this job BEFORE publishing messages
        counterService.initializeCounter(job.getJobId(), sets.size());

        // Publish each set
        for (JsonNode setNode : sets) {
            SetMessage setMessage = setProcessor.buildSetMessage(setNode, job.getJobId().toString());
            publisher.publishSet(setMessage);

            job.setSetsPublished(job.getSetsPublished() + 1);

            // Save progress every 10 sets
            if (job.getSetsPublished() % 10 == 0) {
                jobRepository.save(job);
            }
        }

        job.setPhase1CompletedAt(LocalDateTime.now());
        jobRepository.save(job);

        log.info("Job {}: Phase 1 complete. Published {} sets", job.getJobId(), String.format("%,d", job.getSetsPublished()));
    }

    /**
     * Wait for Catalog to process all sets.
     * Polls the IN-MEMORY counter until setsProcessed == totalSets.
     */
    private void waitForSetsToBeProcessed(IngestionJob job) throws InterruptedException {
        long maxWaitMs = 300_000; // 5 minutes max wait
        long startTime = System.currentTimeMillis();
        long pollIntervalMs = 1000; // Poll every 1 second

        while (true) {
            // Read from in-memory counter (no database query!)
            int currentCount = counterService.getCount(job.getJobId());

            log.debug("Job {}: Sets processed: {}/{}", job.getJobId(), currentCount, job.getTotalSets());

            if (currentCount >= job.getTotalSets()) {
                log.info("Job {}: All sets processed by Catalog ({}/{})",
                        job.getJobId(),
                        String.format("%,d", currentCount),
                        String.format("%,d", job.getTotalSets()));
                // Clean up the counter
                counterService.removeCounter(job.getJobId());
                return;
            }

            // Check timeout
            if (System.currentTimeMillis() - startTime > maxWaitMs) {
                counterService.removeCounter(job.getJobId());
                throw new RuntimeException("Timeout waiting for sets to be processed. Processed: "
                        + String.format("%,d", currentCount) + "/" + String.format("%,d", job.getTotalSets()));
            }

            Thread.sleep(pollIntervalMs);
        }
    }

    /**
     * Phase 2: Stream JSON file and publish normalized cards.
     */
    private void executePhase2Cards(IngestionJob job) throws Exception {
        if (job.getFilePath() == null) {
            log.warn("Job {}: No file path specified, skipping Phase 2", job.getJobId());
            return;
        }

        job.setCurrentPhase(JobPhase.PHASE_2_CARDS);
        job.setPhase2StartedAt(LocalDateTime.now());
        jobRepository.save(job);

        // Extract file timestamp from filename for staleness checking
        LocalDateTime fileTimestamp = FileTimestampUtil.extractTimestamp(job.getFilePath());
        if (fileTimestamp == null) {
            log.warn("Job {}: Could not extract timestamp from file: {}", job.getJobId(), job.getFilePath());
        } else {
            log.info("Job {}: File timestamp: {}", job.getJobId(), fileTimestamp);
        }

        log.info("Job {}: Streaming JSON file: {}", job.getJobId(), job.getFilePath());

        // Stream and process the JSON file
        int totalProcessed = jsonParser.streamJsonFile(job.getFilePath(), cardNode -> {
            processCardNode(cardNode, job, fileTimestamp);
        });

        job.setTotalRecords(totalProcessed);
        job.setPhase2CompletedAt(LocalDateTime.now());
        jobRepository.save(job);

        log.info("Job {}: Phase 2 complete. Processed {} cards, published {} cards, {} prices",
                job.getJobId(),
                String.format("%,d", totalProcessed),
                String.format("%,d", job.getCardsPublished()),
                String.format("%,d", job.getPricesPublished()));
    }

    /**
     * Processes a single card node and updates job stats.
     */
    private void processCardNode(JsonNode cardNode, IngestionJob job, LocalDateTime fileTimestamp) {
        boolean pricesOnly = job.getPricesOnly() != null && job.getPricesOnly();
        CardProcessor.ProcessingResult result = cardProcessor.processCard(cardNode, fileTimestamp, pricesOnly, job.getJobId().toString());

        synchronized (job) {
            job.setProcessedRecords(job.getProcessedRecords() + 1);
            job.setCardsPublished(job.getCardsPublished() + result.cardsPublished);
            job.setPricesPublished(job.getPricesPublished() + result.pricesPublished);

            if (result.failed) {
                job.setFailedRecords(job.getFailedRecords() + 1);
            }

            // Periodically flush to DB (every 500 cards)
            if (job.getProcessedRecords() % 500 == 0) {
                jobRepository.save(job);
            }
        }
    }

    /**
     * Gets job status by job ID.
     */
    public Optional<IngestionJob> getJobStatus(UUID jobId) {
        return jobRepository.findByJobId(jobId);
    }

    /**
     * Lists recent jobs.
     */
    public List<IngestionJob> getRecentJobs() {
        return jobRepository.findTop10ByOrderByCreatedAtDesc();
    }

    /**
     * Lists jobs by status.
     */
    public List<IngestionJob> getJobsByStatus(JobStatus status) {
        return jobRepository.findByStatusOrderByCreatedAtDesc(status);
    }

    /**
     * Cancels a running job.
     */
    @Transactional
    public void cancelJob(UUID jobId) {
        IngestionJob job = jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Job not found: " + jobId));

        if (job.getStatus() == JobStatus.RUNNING || job.getStatus() == JobStatus.QUEUED) {
            job.setStatus(JobStatus.CANCELLED);
            job.setCompletedAt(LocalDateTime.now());
            jobRepository.save(job);
            log.info("Job {} marked as cancelled", jobId);
        } else {
            throw new IllegalStateException("Cannot cancel job in status: " + job.getStatus());
        }
    }
}
