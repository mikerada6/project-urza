package com.urza.catalog.service;

import com.urza.catalog.dto.BulkDownloadRequest;
import com.urza.catalog.entity.BulkDownloadJob;
import com.urza.catalog.entity.CardImage;
import com.urza.catalog.repository.BulkDownloadJobRepository;
import com.urza.catalog.repository.CardImageRepository;
import com.urza.catalog.repository.CardImageSpecifications;
import com.urza.common.enums.base.EnumLookupService;
import com.urza.common.exception.RateLimitException;
import com.urza.common.enums.printing.ImageFormat;
import com.urza.common.enums.printing.ImageStatus;
import com.urza.common.http.ScryfallHttpClient;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Service for bulk downloading card images with rate limiting and progress tracking.
 */
@Slf4j
@Service
public class BulkDownloadService {

    private final BulkDownloadJobRepository jobRepository;
    private final CardImageRepository imageRepository;
    private final EnumLookupService enumLookupService;
    private final ScryfallHttpClient scryfallHttpClient;
    private final MeterRegistry meterRegistry;

    // Self-injection to enable @Transactional proxy for internal method calls
    @Autowired
    @Lazy
    private BulkDownloadService self;

    public BulkDownloadService(BulkDownloadJobRepository jobRepository,
                                CardImageRepository imageRepository,
                                EnumLookupService enumLookupService,
                                ScryfallHttpClient scryfallHttpClient,
                                MeterRegistry meterRegistry) {
        this.jobRepository = jobRepository;
        this.imageRepository = imageRepository;
        this.enumLookupService = enumLookupService;
        this.scryfallHttpClient = scryfallHttpClient;
        this.meterRegistry = meterRegistry;
    }

    /**
     * Starts a bulk download job asynchronously.
     *
     * @param request Download configuration with filters and limits
     * @return Job ID for tracking progress
     */
    @Transactional
    public UUID startBulkDownload(BulkDownloadRequest request) {
        log.info("Starting bulk download job with filters: format={}, set={}, limit={}",
                request.getImageFormat(), request.getSetCode(), request.getLimit());

        // Create job record
        BulkDownloadJob job = BulkDownloadJob.builder()
                .status(BulkDownloadJob.JobStatus.PENDING)
                .imageFormat(request.getImageFormat())
                .setCode(request.getSetCode())
                .delayMs((int) scryfallHttpClient.getMinimumDelayMs()) // Record configured rate limit
                .build();

        job = jobRepository.save(job);
        UUID jobId = job.getId();

        // Schedule async execution AFTER transaction commits
        // This ensures the job exists in DB before async thread tries to read it
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                executeBulkDownload(jobId, request);
            }
        });

        return jobId;
    }

    /**
     * Executes bulk download asynchronously.
     * Updates job progress in real-time.
     */
    @Async
    public void executeBulkDownload(UUID jobId, BulkDownloadRequest request) {
        BulkDownloadJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Job not found: " + jobId));

        // Declare counters outside try block so they're accessible in catch blocks
        int downloaded = 0;
        int failed = 0;
        int skipped = 0;

        try {
            // Update status to IN_PROGRESS (in new transaction)
            self.updateJobStatus(jobId, BulkDownloadJob.JobStatus.IN_PROGRESS, null);

            // Build query with filters
            List<CardImage> images = findImagesToDownload(request);

            log.info("Found {} images to download for job {}", String.format("%,d", images.size()), jobId);

            // Update total images count (in new transaction)
            self.updateJobTotalImages(jobId, images.size());

            if (images.isEmpty()) {
                self.updateJobStatus(jobId, BulkDownloadJob.JobStatus.COMPLETED, null);
                return;
            }

            // Download images with rate limiting
            int totalImages = images.size();
            int progressInterval = Math.max(100, totalImages / 20); // Log every 100 images or every 5%
            long lastProgressLog = System.currentTimeMillis();

            for (CardImage image : images) {
                try {
                    // Check if already downloaded
                    if (image.getStatus() == ImageStatus.DOWNLOADED && image.getLocalPath() != null) {
                        skipped++;
                        meterRegistry.counter("urza.image.download.total", "result", "skipped").increment();
                        log.debug("Skipping already downloaded image: {}", image.getId());
                        continue;
                    }

                    // Download image (rate limiting handled by ScryfallHttpClient)
                    boolean success = downloadImage(image);

                    if (success) {
                        downloaded++;
                    } else {
                        failed++;
                    }

                    // Update job progress every 10 images (commits to DB immediately)
                    if ((downloaded + failed + skipped) % 10 == 0) {
                        self.updateJobProgress(jobId, downloaded, failed, skipped);
                    }

                    // Log progress periodically
                    int processed = downloaded + failed + skipped;
                    if (processed % progressInterval == 0 || processed == totalImages) {
                        double percentage = (processed * 100.0) / totalImages;
                        long now = System.currentTimeMillis();
                        long elapsedSeconds = (now - lastProgressLog) / 1000;
                        double imagesPerSecond = elapsedSeconds > 0 ? progressInterval / (double) elapsedSeconds : 0;

                        log.info("Job {}: Progress {}/{} ({}%) - Downloaded: {}, Failed: {}, Skipped: {} - Rate: {} img/s",
                                jobId,
                                String.format("%,d", processed),
                                String.format("%,d", totalImages),
                                String.format("%.1f", percentage),
                                String.format("%,d", downloaded),
                                String.format("%,d", failed),
                                String.format("%,d", skipped),
                                String.format("%.1f", imagesPerSecond));

                        lastProgressLog = now;
                    }

                } catch (Exception e) {
                    log.error("Error downloading image {}: {}", image.getId(), e.getMessage(), e);
                    failed++;
                    meterRegistry.counter("urza.image.download.total", "result", "error").increment();
                }
            }

            // Final update
            self.updateJobProgress(jobId, downloaded, failed, skipped);
            self.updateJobStatus(jobId, BulkDownloadJob.JobStatus.COMPLETED, null);

            log.info("Bulk download job {} completed: downloaded={}, failed={}, skipped={}",
                    jobId,
                    String.format("%,d", downloaded),
                    String.format("%,d", failed),
                    String.format("%,d", skipped));

        } catch (RateLimitException e) {
            log.error("Bulk download job {} aborted due to rate limiting after {} images",
                    jobId, String.format("%,d", downloaded + failed + skipped));

            self.updateJobProgress(jobId, downloaded, failed, skipped);
            self.updateJobStatus(jobId, BulkDownloadJob.JobStatus.FAILED,
                    "Rate limited by Scryfall (429). Aborted to prevent further violations. " +
                            "Consider increasing urza.scryfall.image-rate-limit-ms in configuration.");

        } catch (Exception e) {
            log.error("Bulk download job {} failed: {}", jobId, e.getMessage(), e);

            self.updateJobProgress(jobId, downloaded, failed, skipped);
            self.updateJobStatus(jobId, BulkDownloadJob.JobStatus.FAILED, e.getMessage());
        }
    }

    /**
     * Finds images to download based on request filters.
     * Uses Spring Data JPA Specifications for clean, composable queries.
     */
    private List<CardImage> findImagesToDownload(BulkDownloadRequest request) {
        // Build specification dynamically based on filters
        Specification<CardImage> spec = Specification.where(null);

        // Filter by status (only downloadable images if requested)
        if (request.getOnlyPending() != null && request.getOnlyPending()) {
            spec = spec.and(CardImageSpecifications.needsDownload());
        }

        // Filter by image format
        if (request.getImageFormat() != null && !request.getImageFormat().isBlank()) {
            ImageFormat format = enumLookupService.fromScryfall(ImageFormat.class, request.getImageFormat());
            if (format != ImageFormat.UNKNOWN) {
                spec = spec.and(CardImageSpecifications.hasImageType(format));
            } else {
                log.warn("Image format '{}' resolved to UNKNOWN, skipping filter", request.getImageFormat());
            }
        }

        // Filter by set code
        if (request.getSetCode() != null && !request.getSetCode().isBlank()) {
            spec = spec.and(CardImageSpecifications.hasSetCode(request.getSetCode()));
        }

        // Apply limit using PageRequest if specified, otherwise get all
        if (request.getLimit() != null && request.getLimit() > 0) {
            PageRequest pageRequest = PageRequest.of(0, request.getLimit(), Sort.by("id").ascending());
            return imageRepository.findAll(spec, pageRequest).getContent();
        }

        return imageRepository.findAll(spec, Sort.by("id").ascending());
    }

    /**
     * Downloads a single image from Scryfall.
     *
     * @return true if successful, false otherwise
     */
    private boolean downloadImage(CardImage image) {
        String cardContext = String.format("%s [%s #%s] face:%d format:%s",
                image.getCardPrinting().getCard().getName(),
                image.getCardPrinting().getSetCode().toUpperCase(),
                image.getCardPrinting().getCollectorNumber(),
                image.getFaceIndex(),
                image.getImageType().name().toLowerCase());

        Timer.Sample sample = Timer.start(meterRegistry);

        try {
            log.debug("Downloading image: {} - {}", cardContext, image.getRemoteUrl());

            // Download from Scryfall (rate limiting handled by ScryfallHttpClient)
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(image.getRemoteUrl()))
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build();

            HttpResponse<InputStream> response = scryfallHttpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

            // Check for rate limiting - abort entire job if we get 429
            if (response.statusCode() == 429) {
                log.error("Rate limited by Scryfall (429) on {} - Aborting job to prevent further violations.", cardContext);
                image.setStatus(ImageStatus.PENDING); // Reset to pending for future retry
                self.saveImage(image);
                meterRegistry.counter("urza.image.download.total", "result", "rate_limited").increment();
                sample.stop(Timer.builder("urza.image.download.duration")
                        .tag("result", "rate_limited")
                        .register(meterRegistry));
                throw new RateLimitException("Received 429 from Scryfall. Job aborted to prevent further rate limit violations.");
            }

            if (response.statusCode() != 200) {
                // 404 = Image doesn't exist (permanent failure)
                if (response.statusCode() == 404) {
                    log.warn("HTTP 404 from Scryfall for {} - Image does not exist, marking as MISSING - URL: {}",
                            cardContext, image.getRemoteUrl());
                    image.setStatus(ImageStatus.MISSING);
                    image.setErrorLog("HTTP 404 - Image not found on Scryfall");
                    // Keep remote_url (has NOT NULL constraint) - status=MISSING indicates it's invalid
                } else {
                    // Other errors (5xx, etc) might be temporary
                    log.warn("HTTP {} from Scryfall for {} - URL: {}",
                            response.statusCode(), cardContext, image.getRemoteUrl());
                    image.setStatus(ImageStatus.DOWNLOAD_FAILED);
                    image.setErrorLog("HTTP " + response.statusCode());
                }

                self.saveImage(image);
                meterRegistry.counter("urza.image.download.total", "result", "failed",
                        "status_code", String.valueOf(response.statusCode())).increment();
                sample.stop(Timer.builder("urza.image.download.duration")
                        .tag("result", "failed")
                        .register(meterRegistry));
                return false;
            }

            // Generate local file path
            String localPath = generateLocalPath(image);

            // Save to disk
            Path imagePath = Paths.get(localPath);
            Files.createDirectories(imagePath.getParent());

            byte[] imageBytes;
            try (InputStream inputStream = response.body()) {
                imageBytes = inputStream.readAllBytes();
                Files.write(imagePath, imageBytes);
            }

            // Update database (commits immediately via REQUIRES_NEW transaction)
            image.setLocalPath(localPath);
            image.setFileSize((long) imageBytes.length);
            image.setStatus(ImageStatus.DOWNLOADED);
            image.setErrorLog(null);
            self.saveImage(image);

            // Record metrics
            meterRegistry.counter("urza.image.download.total", "result", "success").increment();
            meterRegistry.summary("urza.image.download.bytes",
                    "format", image.getImageType().name().toLowerCase()).record(imageBytes.length);
            sample.stop(Timer.builder("urza.image.download.duration")
                    .tag("result", "success")
                    .register(meterRegistry));

            log.debug("Successfully downloaded image: {}", localPath);
            return true;

        } catch (Exception e) {
            log.error("Failed to download {}: {}", cardContext, e.getMessage());

            image.setStatus(ImageStatus.DOWNLOAD_FAILED);
            image.setErrorLog(e.getMessage());
            self.saveImage(image);

            sample.stop(Timer.builder("urza.image.download.duration")
                    .tag("result", "exception")
                    .register(meterRegistry));

            return false;
        }
    }

    /**
     * Generates local file path for storing image using 2-level UUID sharding.
     */
    private String generateLocalPath(CardImage image) {
        UUID printingId = image.getCardPrinting().getId();
        String uuidStr = printingId.toString();
        String uuidNoDashes = uuidStr.replace("-", "");
        String shard1 = uuidNoDashes.substring(0, 2);
        String shard2 = uuidNoDashes.substring(2, 4);

        String filename = String.format("face_%d_%s.png",
                image.getFaceIndex(),
                image.getImageType().name().toLowerCase()
        );

        // Use hardcoded path for now - should match application.yml
        return String.format("D:/magic/images/%s/%s/%s/%s",
                shard1, shard2, uuidStr, filename
        );
    }

    /**
     * Gets job status by ID.
     */
    @Transactional(readOnly = true)
    public BulkDownloadJob getJobStatus(UUID jobId) {
        return jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Job not found: " + jobId));
    }

    /**
     * Gets recent jobs.
     */
    @Transactional(readOnly = true)
    public List<BulkDownloadJob> getRecentJobs() {
        return jobRepository.findTop10ByOrderByCreatedAtDesc();
    }

    /**
     * Updates job progress in a new transaction (commits immediately).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateJobProgress(UUID jobId, int downloaded, int failed, int skipped) {
        BulkDownloadJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Job not found: " + jobId));

        job.setDownloadedCount(downloaded);
        job.setFailedCount(failed);
        job.setSkippedCount(skipped);
        jobRepository.save(job);
    }

    /**
     * Updates job status in a new transaction (commits immediately).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateJobStatus(UUID jobId, BulkDownloadJob.JobStatus status, String errorMessage) {
        BulkDownloadJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Job not found: " + jobId));

        job.setStatus(status);

        if (status == BulkDownloadJob.JobStatus.IN_PROGRESS) {
            job.setStartedAt(LocalDateTime.now());
        } else if (status == BulkDownloadJob.JobStatus.COMPLETED || status == BulkDownloadJob.JobStatus.FAILED) {
            job.setCompletedAt(LocalDateTime.now());
        }

        if (errorMessage != null) {
            job.setErrorMessage(errorMessage);
        }

        jobRepository.save(job);
    }

    /**
     * Updates total images count in a new transaction (commits immediately).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateJobTotalImages(UUID jobId, int totalImages) {
        BulkDownloadJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Job not found: " + jobId));

        job.setTotalImages(totalImages);
        jobRepository.save(job);
    }

    /**
     * Updates card image in a new transaction (commits immediately).
     * This ensures image status changes are visible in database queries in real-time.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveImage(CardImage image) {
        imageRepository.save(image);
    }
}
