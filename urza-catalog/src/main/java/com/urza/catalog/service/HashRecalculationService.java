package com.urza.catalog.service;

import com.urza.catalog.entity.*;
import com.urza.catalog.repository.CardPrintingRepository;
import com.urza.catalog.repository.CardRepository;
import com.urza.catalog.repository.HashRecalculationJobRepository;
import com.urza.catalog.util.HashUtil;
import com.urza.common.dto.CardMessage;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service for recalculating content hashes when hash logic changes.
 * Processes existing database records and updates hashes without re-ingesting files.
 */
@Slf4j
@Service
public class HashRecalculationService {

    private final HashRecalculationJobRepository jobRepository;
    private final CardRepository cardRepository;
    private final CardPrintingRepository printingRepository;
    private final MeterRegistry meterRegistry;

    // Metrics
    private final Counter jobsStartedCounter;
    private final Counter jobsCompletedCounter;
    private final Counter jobsFailedCounter;

    public HashRecalculationService(
            HashRecalculationJobRepository jobRepository,
            CardRepository cardRepository,
            CardPrintingRepository printingRepository,
            MeterRegistry meterRegistry) {
        this.jobRepository = jobRepository;
        this.cardRepository = cardRepository;
        this.printingRepository = printingRepository;
        this.meterRegistry = meterRegistry;

        // Initialize metrics
        this.jobsStartedCounter = Counter.builder("urza.catalog.hash.recalculation.jobs.started")
                .description("Total hash recalculation jobs started")
                .register(meterRegistry);

        this.jobsCompletedCounter = Counter.builder("urza.catalog.hash.recalculation.jobs.completed")
                .description("Total hash recalculation jobs completed successfully")
                .register(meterRegistry);

        this.jobsFailedCounter = Counter.builder("urza.catalog.hash.recalculation.jobs.failed")
                .description("Total hash recalculation jobs failed")
                .register(meterRegistry);
    }

    /**
     * Starts a new hash recalculation job.
     */
    public UUID startRecalculation(HashRecalculationJob.TargetType targetType) {
        log.info("Starting hash recalculation job for target: {}", targetType);

        // Count total records to process
        int totalRecords = calculateTotalRecords(targetType);

        // Create job
        HashRecalculationJob job = HashRecalculationJob.builder()
                .targetType(targetType)
                .status(HashRecalculationJob.JobStatus.QUEUED)
                .totalRecords(totalRecords)
                .build();

        job = jobRepository.save(job);
        log.info("Created hash recalculation job: jobId={}, target={}, totalRecords={}",
                job.getJobId(), targetType, totalRecords);

        // Start async processing
        processJobAsync(job.getJobId());

        return job.getJobId();
    }

    /**
     * Gets status of a recalculation job.
     */
    public Optional<HashRecalculationJob> getJobStatus(UUID jobId) {
        return jobRepository.findByJobId(jobId);
    }

    /**
     * Lists recent recalculation jobs.
     */
    public List<HashRecalculationJob> getRecentJobs() {
        return jobRepository.findTop10ByOrderByCreatedAtDesc();
    }

    /**
     * Calculates total number of records to process based on target type.
     */
    private int calculateTotalRecords(HashRecalculationJob.TargetType targetType) {
        return switch (targetType) {
            case CARDS -> (int) cardRepository.count();
            case PRINTINGS -> (int) printingRepository.count();
            case BOTH -> (int) (cardRepository.count() + printingRepository.count());
        };
    }

    /**
     * Processes the recalculation job asynchronously.
     */
    @Async
    public void processJobAsync(UUID jobId) {
        HashRecalculationJob job = jobRepository.findByJobId(jobId)
                .orElseThrow(() -> new IllegalArgumentException("Job not found: " + jobId));

        try {
            log.warn("HASH RECALCULATION STARTED: jobId={}, target={}, totalRecords={}",
                    jobId, job.getTargetType(), job.getTotalRecords());

            // Update status to RUNNING
            job.setStatus(HashRecalculationJob.JobStatus.RUNNING);
            job.setStartedAt(LocalDateTime.now());
            jobRepository.save(job);
            jobsStartedCounter.increment();

            // Process based on target type
            switch (job.getTargetType()) {
                case CARDS -> recalculateCardHashes(job);
                case PRINTINGS -> recalculatePrintingHashes(job);
                case BOTH -> {
                    recalculateCardHashes(job);
                    recalculatePrintingHashes(job);
                }
            }

            // Mark as completed
            job.setStatus(HashRecalculationJob.JobStatus.COMPLETED);
            job.setCompletedAt(LocalDateTime.now());
            jobRepository.save(job);
            jobsCompletedCounter.increment();

            log.warn("HASH RECALCULATION COMPLETED: jobId={}, processed={}, updated={}, unchanged={}, errors={}, duration={}s",
                    jobId, job.getProcessedRecords(), job.getHashesUpdated(),
                    job.getHashesUnchanged(), job.getErrorsEncountered(),
                    job.getDurationSeconds());

        } catch (Exception e) {
            job.setStatus(HashRecalculationJob.JobStatus.FAILED);
            job.setErrorMessage(e.getMessage());
            job.setCompletedAt(LocalDateTime.now());
            jobRepository.save(job);
            jobsFailedCounter.increment();

            log.error("Hash recalculation job failed: jobId={}", jobId, e);
        }
    }

    /**
     * Recalculates hashes for all cards using efficient batch processing.
     * Each batch is processed in its own transaction to avoid long-running transactions.
     */
    private void recalculateCardHashes(HashRecalculationJob job) {
        log.info("Starting card hash recalculation...");

        int pageSize = 1000;
        int pageNum = 0;
        long totalCards = cardRepository.count();

        while (true) {
            Pageable pageable = PageRequest.of(pageNum, pageSize);
            Page<Card> page = cardRepository.findAll(pageable);

            if (page.isEmpty()) {
                break;
            }

            // Process this batch in its own transaction
            processBatchOfCards(page.getContent(), job);

            // Save progress
            jobRepository.save(job);

            // Log progress every 10,000 cards
            if (job.getProcessedRecords() % 10000 == 0) {
                log.info("Progress: {}/{} cards - Updated: {}, Unchanged: {}, Errors: {}",
                        String.format("%,d", job.getProcessedRecords()),
                        String.format("%,d", totalCards),
                        String.format("%,d", job.getHashesUpdated()),
                        String.format("%,d", job.getHashesUnchanged()),
                        job.getErrorsEncountered());
            }

            pageNum++;
        }

        log.info("Card hash recalculation complete: total={}, updated={}, unchanged={}",
                job.getProcessedRecords(), job.getHashesUpdated(), job.getHashesUnchanged());
    }

    /**
     * Processes a batch of cards in a single transaction.
     */
    @Transactional
    protected void processBatchOfCards(List<Card> cards, HashRecalculationJob job) {
        // Collect cards that need updating
        List<Card> cardsToUpdate = new ArrayList<>();

        for (Card card : cards) {
            try {
                boolean needsUpdate = recalculateCardHash(card, job);
                if (needsUpdate) {
                    cardsToUpdate.add(card);
                }
                job.setProcessedRecords(job.getProcessedRecords() + 1);
            } catch (Exception e) {
                log.error("Error recalculating hash for card: oracleId={}", card.getOracleId(), e);
                job.setErrorsEncountered(job.getErrorsEncountered() + 1);
            }
        }

        // Batch save all updated cards (uses Hibernate batch_size from application.yml)
        if (!cardsToUpdate.isEmpty()) {
            cardRepository.saveAll(cardsToUpdate);
            log.debug("Batch saved {} cards", cardsToUpdate.size());
        }
    }

    /**
     * Recalculates hash for a single card.
     * Returns true if hash changed and entity needs saving.
     */
    protected boolean recalculateCardHash(Card card, HashRecalculationJob job) {
        // Convert Card entity to minimal CardMessage for hash calculation
        CardMessage message = convertCardToMessage(card);

        // Calculate new hash
        String newHash = HashUtil.calculateCardHash(message);

        // Compare with existing hash
        if (card.getContentHash() != null && card.getContentHash().equals(newHash)) {
            // Hash unchanged
            job.setHashesUnchanged(job.getHashesUnchanged() + 1);
            return false;
        }

        // Update hash (entity will be saved in batch)
        card.setContentHash(newHash);
        job.setHashesUpdated(job.getHashesUpdated() + 1);

        log.debug("Updated card hash: {} ({})", card.getName(), card.getOracleId());
        return true;
    }

    /**
     * Recalculates hashes for all printings using efficient batch processing.
     * Each batch is processed in its own transaction to avoid long-running transactions.
     */
    private void recalculatePrintingHashes(HashRecalculationJob job) {
        log.info("Starting printing hash recalculation...");

        int pageSize = 1000;
        int pageNum = 0;
        long totalPrintings = printingRepository.count();

        while (true) {
            Pageable pageable = PageRequest.of(pageNum, pageSize);
            Page<CardPrinting> page = printingRepository.findAll(pageable);

            if (page.isEmpty()) {
                break;
            }

            // Process this batch in its own transaction
            processBatchOfPrintings(page.getContent(), job);

            // Save progress
            jobRepository.save(job);

            // Log progress every 10,000 printings
            if (job.getProcessedRecords() % 10000 == 0) {
                log.info("Progress: {}/{} printings - Updated: {}, Unchanged: {}, Errors: {}",
                        String.format("%,d", job.getProcessedRecords()),
                        String.format("%,d", totalPrintings),
                        String.format("%,d", job.getHashesUpdated()),
                        String.format("%,d", job.getHashesUnchanged()),
                        job.getErrorsEncountered());
            }

            pageNum++;
        }

        log.info("Printing hash recalculation complete: total={}, updated={}, unchanged={}",
                job.getProcessedRecords(), job.getHashesUpdated(), job.getHashesUnchanged());
    }

    /**
     * Processes a batch of printings in a single transaction.
     */
    @Transactional
    protected void processBatchOfPrintings(List<CardPrinting> printings, HashRecalculationJob job) {
        // Collect printings that need updating
        List<CardPrinting> printingsToUpdate = new ArrayList<>();

        for (CardPrinting printing : printings) {
            try {
                boolean needsUpdate = recalculatePrintingHash(printing, job);
                if (needsUpdate) {
                    printingsToUpdate.add(printing);
                }
                job.setProcessedRecords(job.getProcessedRecords() + 1);
            } catch (Exception e) {
                log.error("Error recalculating hash for printing: id={}", printing.getId(), e);
                job.setErrorsEncountered(job.getErrorsEncountered() + 1);
            }
        }

        // Batch save all updated printings (uses Hibernate batch_size from application.yml)
        if (!printingsToUpdate.isEmpty()) {
            printingRepository.saveAll(printingsToUpdate);
            log.debug("Batch saved {} printings", printingsToUpdate.size());
        }
    }

    /**
     * Recalculates hash for a single printing.
     * Returns true if hash changed and entity needs saving.
     */
    protected boolean recalculatePrintingHash(CardPrinting printing, HashRecalculationJob job) {
        // Convert CardPrinting entity to minimal CardMessage for hash calculation
        CardMessage message = convertPrintingToMessage(printing);

        // Calculate new hash
        String newHash = HashUtil.calculatePrintingHash(message);

        // Compare with existing hash
        if (printing.getContentHash() != null && printing.getContentHash().equals(newHash)) {
            // Hash unchanged
            job.setHashesUnchanged(job.getHashesUnchanged() + 1);
            return false;
        }

        // Update hash (entity will be saved in batch)
        printing.setContentHash(newHash);
        job.setHashesUpdated(job.getHashesUpdated() + 1);

        log.debug("Updated printing hash: {}/{}", printing.getSetCode(), printing.getCollectorNumber());
        return true;
    }

    /**
     * Converts Card entity to minimal CardMessage for hash calculation.
     */
    private CardMessage convertCardToMessage(Card card) {
        CardMessage message = new CardMessage();
        message.setOracleId(card.getOracleId().toString());
        message.setName(card.getName());
        message.setLayout(card.getLayout() != null ? card.getLayout().name().toLowerCase() : null);
        message.setCategory(card.getCategory() != null ? card.getCategory().name().toLowerCase() : null);
        message.setManaValue(card.getManaValue());
        message.setColorIdentity(card.getColorIdentity() != null ? List.of(card.getColorIdentity()) : null);
        message.setColorIndicator(card.getColorIndicator() != null ? List.of(card.getColorIndicator()) : null);
        message.setReserved(card.getIsReserved());

        // Convert faces
        if (card.getFaces() != null && !card.getFaces().isEmpty()) {
            List<CardMessage.CardFaceData> faces = card.getFaces().stream()
                    .map(this::convertCardFaceToMessage)
                    .collect(Collectors.toList());
            message.setFaces(faces);
        }

        return message;
    }

    /**
     * Converts CardFace entity to CardFaceData message.
     */
    private CardMessage.CardFaceData convertCardFaceToMessage(CardFace face) {
        CardMessage.CardFaceData faceData = new CardMessage.CardFaceData();
        faceData.setFaceIndex(face.getFaceIndex());
        faceData.setName(face.getName());
        faceData.setManaCost(face.getManaCost());
        faceData.setTypeLine(face.getTypeLine());
        faceData.setOracleText(face.getOracleText());
        faceData.setPower(face.getPower());
        faceData.setToughness(face.getToughness());
        faceData.setLoyalty(face.getLoyalty());
        faceData.setDefense(face.getDefense());
        faceData.setColors(face.getColors() != null ? List.of(face.getColors()) : null);
        faceData.setKeywords(face.getKeywords());
        faceData.setSupertypes(face.getSupertypes());
        faceData.setTypes(face.getTypes());
        faceData.setSubtypes(face.getSubtypes());
        return faceData;
    }

    /**
     * Converts CardPrinting entity to minimal CardMessage for hash calculation.
     */
    private CardMessage convertPrintingToMessage(CardPrinting printing) {
        CardMessage message = new CardMessage();

        // Set printing data
        CardMessage.CardPrintingData printingData = new CardMessage.CardPrintingData();
        printingData.setPrintingId(printing.getId().toString());
        printingData.setSetCode(printing.getSetCode());
        printingData.setCollectorNumber(printing.getCollectorNumber());
        printingData.setRarity(printing.getRarity() != null ? printing.getRarity().name().toLowerCase() : null);
        printingData.setLang(printing.getLang() != null ? printing.getLang().name().toLowerCase() : null);
        printingData.setBorderColor(printing.getBorderColor() != null ? printing.getBorderColor().name().toLowerCase() : null);
        printingData.setFrame(printing.getFrame() != null ? printing.getFrame().name().toLowerCase() : null);
        printingData.setSecurityStamp(printing.getSecurityStamp() != null ? printing.getSecurityStamp().name().toLowerCase() : null);
        printingData.setFinishes(printing.getFinishes() != null ? List.of(printing.getFinishes()) : null);
        printingData.setGames(printing.getGames() != null ? List.of(printing.getGames()) : null);
        printingData.setPromoTypes(printing.getPromoTypes() != null ? List.of(printing.getPromoTypes()) : null);
        printingData.setFrameEffects(printing.getFrameEffects() != null ? List.of(printing.getFrameEffects()) : null);
        printingData.setAttractionLights(printing.getAttractionLights() != null ? List.of(printing.getAttractionLights()) : null);
        printingData.setVariationOf(printing.getVariationOf() != null ? printing.getVariationOf().toString() : null);
        printingData.setFullArt(printing.getIsFullArt());
        printingData.setTextless(printing.getIsTextless());
        printingData.setPromo(printing.getIsPromo());
        printingData.setReprint(printing.getIsReprint());
        printingData.setOversized(printing.getIsOversized());
        printingData.setFlavorName(printing.getFlavorName());

        message.setPrinting(printingData);

        // Convert printing faces (for hash calculation)
        if (printing.getPrintingFaces() != null && !printing.getPrintingFaces().isEmpty()) {
            List<CardMessage.CardFaceData> faces = printing.getPrintingFaces().stream()
                    .map(this::convertPrintingFaceToMessage)
                    .collect(Collectors.toList());
            message.setFaces(faces);
        }

        // Convert images (for hash calculation)
        if (printing.getImages() != null && !printing.getImages().isEmpty()) {
            List<CardMessage.CardImageData> images = printing.getImages().stream()
                    .map(this::convertImageToMessage)
                    .collect(Collectors.toList());
            message.setImages(images);
        }

        return message;
    }

    /**
     * Converts CardPrintingFace entity to CardFaceData message.
     */
    private CardMessage.CardFaceData convertPrintingFaceToMessage(CardPrintingFace face) {
        CardMessage.CardFaceData faceData = new CardMessage.CardFaceData();
        faceData.setFaceIndex(face.getFaceIndex());
        faceData.setFlavorText(face.getFlavorText());
        faceData.setWatermark(face.getWatermark());
        faceData.setArtist(face.getArtist());
        faceData.setIllustrationId(face.getIllustrationId() != null ? face.getIllustrationId().toString() : null);
        return faceData;
    }

    /**
     * Converts CardImage entity to CardImageData message.
     */
    private CardMessage.CardImageData convertImageToMessage(CardImage image) {
        CardMessage.CardImageData imageData = new CardMessage.CardImageData();
        imageData.setFaceIndex(image.getFaceIndex());
        imageData.setImageFormat(image.getImageType() != null ? image.getImageType().name().toLowerCase() : null);
        imageData.setImageUrl(image.getRemoteUrl());
        return imageData;
    }
}
