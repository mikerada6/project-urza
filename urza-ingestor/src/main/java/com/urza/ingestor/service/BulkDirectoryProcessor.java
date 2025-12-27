package com.urza.ingestor.service;

import com.urza.common.constants.RabbitConstants;
import com.urza.common.enums.jobs.JobStatus;
import com.urza.ingestor.entity.IngestionJob;
import com.urza.ingestor.repository.IngestionJobRepository;
import io.micrometer.core.instrument.*;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Processes bulk historical Scryfall data from directory structure.
 * Scans folders organized as /{year}/{month}/{file}.json and processes chronologically.
 *
 * Observability:
 * - Metrics: urza.bulk.files.processed, urza.bulk.file.processing.time, urza.bulk.queue.depth, urza.bulk.last.file.processed.timestamp
 * - Tracing: Creates spans for bulk-directory-job and individual file processing
 * - Logging: Enhanced with MDC context (fileName, yearMonth) for Loki filtering
 */
@Slf4j
@Service
public class BulkDirectoryProcessor {

    private final IngestionService ingestionService;
    private final IngestionBatchService batchService;
    private final IngestionJobRepository jobRepository;
    private final RabbitAdmin rabbitAdmin;
    private final MeterRegistry meterRegistry;
    private final Tracer tracer;

    // Metrics
    private final Counter filesProcessedCounter;
    private final Counter filesFailedCounter;
    private final Timer fileProcessingTimer;
    private final Timer queueDrainTimer;

    // Heartbeat tracking for stall detection
    private final AtomicLong lastFileProcessedTimestamp;

    @Value("${ingestion.bulk.queue-threshold:30000}")
    private int queueThreshold;

    @Value("${ingestion.bulk.poll-interval-ms:10000}")
    private int pollIntervalMs;

    // Pattern to extract year/month from path: /2022/01/scryfall-cards-2022-01-15.json
    private static final Pattern DATE_PATTERN = Pattern.compile(".*/(\\d{4})/(\\d{2})/.*");

    public BulkDirectoryProcessor(
            IngestionService ingestionService,
            IngestionBatchService batchService,
            IngestionJobRepository jobRepository,
            RabbitAdmin rabbitAdmin,
            MeterRegistry meterRegistry,
            Tracer tracer) {

        this.ingestionService = ingestionService;
        this.batchService = batchService;
        this.jobRepository = jobRepository;
        this.rabbitAdmin = rabbitAdmin;
        this.meterRegistry = meterRegistry;
        this.tracer = tracer;

        // Initialize metrics
        this.filesProcessedCounter = Counter.builder("urza.bulk.files.processed")
                .description("Total files processed in bulk directory operations")
                .tag("status", "success")
                .register(meterRegistry);

        this.filesFailedCounter = Counter.builder("urza.bulk.files.processed")
                .description("Total files failed in bulk directory operations")
                .tag("status", "failed")
                .register(meterRegistry);

        this.fileProcessingTimer = Timer.builder("urza.bulk.file.processing.time")
                .description("Time to process each file (including parsing and queue drain)")
                .register(meterRegistry);

        this.queueDrainTimer = Timer.builder("urza.bulk.queue.drain.time")
                .description("Time waiting for RabbitMQ queue to drain below threshold")
                .register(meterRegistry);

        // Initialize heartbeat timestamp
        this.lastFileProcessedTimestamp = new AtomicLong(System.currentTimeMillis());

        // Heartbeat gauge for stall detection
        Gauge.builder("urza.bulk.last.file.processed.timestamp.seconds", this.lastFileProcessedTimestamp,
                        timestamp -> (System.currentTimeMillis() - timestamp.get()) / 1000.0)
                .description("Seconds since last file was processed (for stall detection)")
                .register(meterRegistry);
    }

    /**
     * Entry point for the controller to trigger the job in the background.
     * Creates a distributed tracing span for the entire bulk processing operation.
     */
    @Async
    public void processBulkDirectoryAsync(String rootDirectory, boolean pricesOnly, UUID batchId) {
        Span bulkJobSpan = tracer.nextSpan().name("bulk-directory-job");

        try (Tracer.SpanInScope ws = tracer.withSpan(bulkJobSpan.start())) {
            bulkJobSpan.tag("root.directory", rootDirectory);
            bulkJobSpan.tag("prices.only", String.valueOf(pricesOnly));
            bulkJobSpan.tag("batch.id", batchId.toString());

            BulkProcessingStats stats = processBulkDirectory(rootDirectory, pricesOnly, batchId);

            // Tag span with results
            bulkJobSpan.tag("total.files", String.valueOf(stats.totalFiles));
            bulkJobSpan.tag("processed.files", String.valueOf(stats.processedFiles));
            bulkJobSpan.tag("failed.files", String.valueOf(stats.failedFiles));
            bulkJobSpan.tag("duration.ms", String.valueOf(stats.durationMs));

        } catch (Exception e) {
            bulkJobSpan.tag("error", "true");
            bulkJobSpan.tag("error.message", e.getMessage());
            bulkJobSpan.error(e);
            throw e;
        } finally {
            bulkJobSpan.end();
        }
    }

    /**
     * Processes all JSON files in a directory tree, sorted chronologically.
     * Creates a parent batch to track all jobs.
     */
    public BulkProcessingStats processBulkDirectory(String rootDirectory, boolean pricesOnly, UUID batchId) {
        log.warn("Starting bulk directory processing: directory={}, pricesOnly={}, batchId={}", rootDirectory, pricesOnly, batchId);
        long startTime = System.currentTimeMillis();

        List<JsonFileEntry> jsonFiles = scanDirectory(rootDirectory);

        if (jsonFiles.isEmpty()) {
            log.warn("No JSON files found in directory: {}", rootDirectory);
            return new BulkProcessingStats(0, 0, 0, 0, 0);
        }

        // Sort chronologically (oldest to newest)
        jsonFiles.sort(Comparator.comparing(JsonFileEntry::yearMonth)
                .thenComparing(JsonFileEntry::filePath));

        log.info("Found {} JSON files. Processing oldest to newest...", jsonFiles.size());
        logDateRange(jsonFiles);

        int totalFiles = jsonFiles.size();
        int processedFiles = 0;
        int failedFiles = 0;
        List<UUID> jobIds = new ArrayList<>();

        for (int i = 0; i < jsonFiles.size(); i++) {
            JsonFileEntry entry = jsonFiles.get(i);
            int fileIndex = i + 1;  // 1-based index

            // Set MDC context for enhanced Loki labels
            MDC.put("fileName", entry.fileName);
            MDC.put("yearMonth", entry.yearMonth);
            MDC.put("batchId", batchId.toString());

            // Create span for this file's processing
            Span fileSpan = tracer.nextSpan().name("bulk-directory-file");
            long fileStartTime = System.nanoTime();

            try (Tracer.SpanInScope ws = tracer.withSpan(fileSpan.start())) {
                // Tag span with file metadata
                fileSpan.tag("file.name", entry.fileName);
                fileSpan.tag("file.year_month", entry.yearMonth);
                fileSpan.tag("file.index", String.valueOf(fileIndex));
                fileSpan.tag("file.total", String.valueOf(totalFiles));
                fileSpan.tag("batch.id", batchId.toString());
                fileSpan.tag("is.first.file", String.valueOf(fileIndex == 1));

                log.info("FILE START [{} / {}]: {} ({}) - Sets will {}be published",
                        fileIndex, totalFiles, entry.fileName, entry.yearMonth,
                        fileIndex == 1 ? "" : "NOT ");

                // 1. Create job with batch context (fileIndex determines set publishing)
                UUID jobId = ingestionService.createJob(entry.filePath, pricesOnly, batchId, fileIndex);
                jobIds.add(jobId);
                fileSpan.tag("job.id", jobId.toString());

                // 2. Process job asynchronously
                ingestionService.processJobAsync(jobId);

                // 3. Wait for the Ingestor service to finish its DB job and the RabbitMQ queue to drain
                waitForJobAndQueueCompletion(jobId);

                processedFiles++;

                // Record success metrics
                long processingTime = System.nanoTime() - fileStartTime;
                fileProcessingTimer.record(processingTime, TimeUnit.NANOSECONDS);
                filesProcessedCounter.increment();
                fileSpan.tag("status", "success");

                // Update heartbeat timestamp
                lastFileProcessedTimestamp.set(System.currentTimeMillis());

                log.info("FILE COMPLETE [{} / {}]: {}", processedFiles, totalFiles, entry.fileName);

            } catch (Exception e) {
                // Record failure metrics
                filesFailedCounter.increment();
                fileSpan.tag("status", "failed");
                fileSpan.tag("error.message", e.getMessage());
                fileSpan.error(e);

                log.error("Failed to process file: {}", entry.filePath, e);
                failedFiles++;
            } finally {
                fileSpan.end();
                // Clean up MDC context
                MDC.remove("fileName");
                MDC.remove("yearMonth");
                MDC.remove("batchId");
            }
        }

        long duration = System.currentTimeMillis() - startTime;
        log.warn("Bulk processing complete: batchId={}, total={}, processed={}, failed={}, duration={}ms",
                batchId, totalFiles, processedFiles, failedFiles, duration);

        return new BulkProcessingStats(totalFiles, processedFiles, failedFiles, jobIds.size(), duration);
    }

    /**
     * Counts JSON files in directory without processing them.
     * Used to pre-calculate batch size.
     */
    public int countJsonFiles(String rootDirectory) {
        List<JsonFileEntry> files = scanDirectory(rootDirectory);
        return files.size();
    }

    /**
     * Blocks until the specific Job is COMPLETED and the RabbitMQ queue drains below threshold.
     */
    private void waitForJobAndQueueCompletion(UUID jobId) throws InterruptedException {
        long maxWaitMs = 7_200_000; // 2 hour max per file for extremely large historical sets
        long startTime = System.currentTimeMillis();
        long statusPollInterval = 5000; // Poll DB every 5 seconds

        // Phase 1: Wait for IngestionJob status to hit COMPLETED in Database
        while (true) {
            Optional<IngestionJob> jobOpt = ingestionService.getJobStatus(jobId);
            if (jobOpt.isEmpty()) throw new RuntimeException("Job not found: " + jobId);

            IngestionJob job = jobOpt.get();
            JobStatus status = job.getStatus();

            if (status == JobStatus.COMPLETED) {
                log.info("Job {} parsed successfully. Now checking RabbitMQ back-pressure...", jobId);
                break;
            }

            if (status == JobStatus.FAILED || status == JobStatus.CANCELLED) {
                throw new RuntimeException("Job " + jobId + " stopped with status: " + status);
            }

            if (System.currentTimeMillis() - startTime > maxWaitMs) {
                throw new RuntimeException("Timeout waiting for job " + jobId);
            }

            Thread.sleep(statusPollInterval);
        }

        // Phase 2: Wait for RabbitMQ queue to drain below threshold
        String targetQueue = RabbitConstants.QUEUE_PRICE_UPDATE_MARKET;
        long queueDrainStartTime = System.nanoTime();

        int previousCount = -1;
        long previousCheckTime = System.currentTimeMillis();

        while (true) {
            Properties props = rabbitAdmin.getQueueProperties(targetQueue);
            if (props == null) {
                log.warn("Queue {} not found. Skipping drain check.", targetQueue);
                break;
            }

            int messageCount = (Integer) props.get(RabbitAdmin.QUEUE_MESSAGE_COUNT);

            // Record queue depth as a gauge metric
            meterRegistry.gauge("urza.bulk.queue.depth",
                    Tags.of("queue", targetQueue),
                    messageCount);

            // Calculate consumption rate if we have a previous measurement
            if (previousCount >= 0) {
                long currentTime = System.currentTimeMillis();
                long elapsedMs = currentTime - previousCheckTime;
                int consumed = previousCount - messageCount;

                if (consumed > 0 && elapsedMs > 0) {
                    double ratePerSecond = (consumed * 1000.0) / elapsedMs;
                    double remainingSeconds = messageCount / ratePerSecond;

                    log.info("Back-pressure: Queue {} has {} messages | Rate: {}/sec | ETA: {}s | Threshold: {}",
                            targetQueue,
                            String.format("%,d", messageCount),
                            String.format("%,.0f", ratePerSecond),
                            String.format("%.1f", remainingSeconds),
                            String.format("%,d", queueThreshold));
                }
            }

            // Check if queue is below threshold
            if (messageCount < queueThreshold) {
                // Record queue drain time
                long queueDrainTime = System.nanoTime() - queueDrainStartTime;
                queueDrainTimer.record(queueDrainTime, TimeUnit.NANOSECONDS);

                log.info("Queue {} below threshold (count: {} < {}). Proceeding to next file.",
                        targetQueue, String.format("%,d", messageCount), String.format("%,d", queueThreshold));
                break;
            }

            previousCount = messageCount;
            previousCheckTime = System.currentTimeMillis();
            Thread.sleep(pollIntervalMs);
        }
    }

    private List<JsonFileEntry> scanDirectory(String rootDirectory) {
        List<JsonFileEntry> jsonFiles = new ArrayList<>();
        Path root = Paths.get(rootDirectory);

        if (!Files.exists(root)) {
            log.error("Directory does not exist: {}", rootDirectory);
            return jsonFiles;
        }

        try {
            Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (file.toString().toLowerCase().endsWith(".json")) {
                        String pathStr = file.toString().replace("\\", "/");
                        Matcher matcher = DATE_PATTERN.matcher(pathStr);

                        String yearMonth = "0000-00";
                        if (matcher.matches()) {
                            yearMonth = matcher.group(1) + "-" + matcher.group(2);
                        }

                        jsonFiles.add(new JsonFileEntry(
                                file.toString(),
                                file.getFileName().toString(),
                                yearMonth
                        ));
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            log.error("Error scanning directory: {}", rootDirectory, e);
        }
        return jsonFiles;
    }

    private void logDateRange(List<JsonFileEntry> files) {
        if (files.isEmpty()) return;
        String firstDate = files.get(0).yearMonth;
        String lastDate = files.get(files.size() - 1).yearMonth;
        log.info("Date range: {} to {} ({} unique months)",
                firstDate, lastDate, files.stream().map(f -> f.yearMonth).distinct().count());
    }

    private record JsonFileEntry(String filePath, String fileName, String yearMonth) {}

    public record BulkProcessingStats(
            int totalFiles,
            int processedFiles,
            int failedFiles,
            int totalJobs,
            long durationMs
    ) {}
}