package com.urza.ingestor.service;

import com.urza.common.enums.jobs.JobStatus;
import com.urza.ingestor.entity.IngestionBatch;
import com.urza.ingestor.entity.IngestionJob;
import com.urza.ingestor.repository.IngestionBatchRepository;
import com.urza.ingestor.repository.IngestionJobRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Manages ingestion batches and aggregates child job statistics.
 */
@Slf4j
@Service
public class IngestionBatchService {

    private final IngestionBatchRepository batchRepository;
    private final IngestionJobRepository jobRepository;

    // Metrics
    private final Counter batchesStartedCounter;
    private final Counter batchesCompletedCounter;
    private final Counter batchesFailedCounter;
    private final Timer batchDurationTimer;

    public IngestionBatchService(
            IngestionBatchRepository batchRepository,
            IngestionJobRepository jobRepository,
            MeterRegistry meterRegistry) {

        this.batchRepository = batchRepository;
        this.jobRepository = jobRepository;

        // Batch-level metrics
        this.batchesStartedCounter = Counter.builder("urza.ingest.batches.started")
                .description("Total batches started")
                .register(meterRegistry);

        this.batchesCompletedCounter = Counter.builder("urza.ingest.batches.completed")
                .description("Total batches completed successfully")
                .register(meterRegistry);

        this.batchesFailedCounter = Counter.builder("urza.ingest.batches.failed")
                .description("Total batches that failed")
                .register(meterRegistry);

        this.batchDurationTimer = Timer.builder("urza.ingest.batch.duration")
                .description("End-to-end batch processing time")
                .register(meterRegistry);

        // Active batches gauge
        Gauge.builder("urza.ingest.batches.active", batchRepository,
                        repo -> repo.countByStatus(JobStatus.RUNNING))
                .description("Number of currently running batches")
                .register(meterRegistry);
    }

    /**
     * Creates a new batch record.
     */
    @Transactional
    public UUID createBatch(String inputPath, IngestionBatch.BatchType batchType, boolean pricesOnly, int totalJobs) {
        IngestionBatch batch = IngestionBatch.builder()
                .inputPath(inputPath)
                .batchType(batchType)
                .pricesOnly(pricesOnly)
                .status(JobStatus.QUEUED)
                .totalJobs(totalJobs)
                .build();

        batch = batchRepository.save(batch);
        batchesStartedCounter.increment();

        log.info("Created ingestion batch: {} (type={}, pricesOnly={}, totalJobs={})",
                batch.getBatchId(), batchType, pricesOnly, totalJobs);

        return batch.getBatchId();
    }

    /**
     * Updates batch status and calculates aggregate statistics from child jobs.
     */
    @Transactional
    public void updateBatchProgress(UUID batchId) {
        IngestionBatch batch = batchRepository.findByBatchId(batchId)
                .orElseThrow(() -> new IllegalArgumentException("Batch not found: " + batchId));

        List<IngestionJob> jobs = jobRepository.findByBatchIdOrderByFileIndexAsc(batchId);

        // Count job statuses
        long completed = jobs.stream().filter(j -> j.getStatus() == JobStatus.COMPLETED).count();
        long failed = jobs.stream().filter(j -> j.getStatus() == JobStatus.FAILED).count();

        batch.setCompletedJobs((int) completed);
        batch.setFailedJobs((int) failed);
        batch.setTotalFilesProcessed((int) (completed + failed));

        // Aggregate statistics
        batch.setTotalCardsPublished(jobs.stream().mapToLong(j -> j.getCardsPublished() != null ? j.getCardsPublished() : 0).sum());
        batch.setTotalPricesPublished(jobs.stream().mapToLong(j -> j.getPricesPublished() != null ? j.getPricesPublished() : 0).sum());
        batch.setTotalSetsPublished(jobs.stream().mapToInt(j -> j.getSetsPublished() != null ? j.getSetsPublished() : 0).sum());

        // Update batch status
        if (completed + failed >= batch.getTotalJobs()) {
            if (failed > 0) {
                batch.setStatus(JobStatus.FAILED);
                batch.setErrorMessage(String.format("%d of %d jobs failed", failed, batch.getTotalJobs()));
                batchesFailedCounter.increment();
            } else {
                batch.setStatus(JobStatus.COMPLETED);
                batchesCompletedCounter.increment();

                // Record batch duration
                if (batch.getStartedAt() != null && batch.getCompletedAt() == null) {
                    batch.setCompletedAt(LocalDateTime.now());
                    long duration = Duration.between(batch.getStartedAt(), batch.getCompletedAt()).toNanos();
                    batchDurationTimer.record(duration, TimeUnit.NANOSECONDS);
                }
            }
            if (batch.getCompletedAt() == null) {
                batch.setCompletedAt(LocalDateTime.now());
            }
        } else if (completed > 0 || failed > 0) {
            batch.setStatus(JobStatus.RUNNING);
            if (batch.getStartedAt() == null) {
                batch.setStartedAt(LocalDateTime.now());
            }
        }

        batchRepository.save(batch);
    }

    /**
     * Gets batch status by batch ID.
     */
    public Optional<IngestionBatch> getBatchStatus(UUID batchId) {
        return batchRepository.findByBatchId(batchId);
    }

    /**
     * Lists recent batches.
     */
    public List<IngestionBatch> getRecentBatches() {
        return batchRepository.findTop20ByOrderByCreatedAtDesc();
    }

    /**
     * Gets all jobs for a batch.
     */
    public List<IngestionJob> getBatchJobs(UUID batchId) {
        return jobRepository.findByBatchIdOrderByFileIndexAsc(batchId);
    }
}
