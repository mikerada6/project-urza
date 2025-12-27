package com.urza.catalog.service;

import com.urza.catalog.entity.CardImage;
import com.urza.catalog.entity.CardPrinting;
import com.urza.catalog.repository.CardImageRepository;
import com.urza.catalog.repository.CardPrintingRepository;
import com.urza.common.enums.base.EnumLookupService;
import com.urza.common.enums.printing.ImageFormat;
import com.urza.common.enums.printing.ImageStatus;
import com.urza.common.http.ScryfallHttpClient;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Service for managing card images.
 * Handles image lookup, download-on-demand, and serving with comprehensive metrics.
 */
@Slf4j
@Service
public class ImageService {

    private final CardImageRepository cardImageRepository;
    private final CardPrintingRepository cardPrintingRepository;
    private final EnumLookupService enumLookupService;
    private final ScryfallHttpClient scryfallHttpClient;
    private final MeterRegistry meterRegistry;

    @Value("${urza.images.storage-path:./data/images}")
    private String imageStoragePath;

    // Metrics
    private final Counter imageRequestCounter;
    private final Counter cacheHitCounter;
    private final Counter cacheMissCounter;
    private final Counter downloadSuccessCounter;
    private final Counter downloadFailureCounter;
    private final Counter notFoundCounter;
    private final Counter validationErrorCounter;
    private final Timer imageServeTimer;
    private final Timer downloadTimer;
    private final Timer diskReadTimer;

    public ImageService(CardImageRepository cardImageRepository,
                       CardPrintingRepository cardPrintingRepository,
                       EnumLookupService enumLookupService,
                       ScryfallHttpClient scryfallHttpClient,
                       MeterRegistry meterRegistry) {
        this.cardImageRepository = cardImageRepository;
        this.cardPrintingRepository = cardPrintingRepository;
        this.enumLookupService = enumLookupService;
        this.scryfallHttpClient = scryfallHttpClient;
        this.meterRegistry = meterRegistry;

        // Initialize counters
        this.imageRequestCounter = Counter.builder("urza.catalog.image.requests")
                .description("Number of image requests")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.cacheHitCounter = Counter.builder("urza.catalog.image.cache.hits")
                .description("Number of images served from disk cache")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.cacheMissCounter = Counter.builder("urza.catalog.image.cache.misses")
                .description("Number of images not in cache (downloaded)")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.downloadSuccessCounter = Counter.builder("urza.catalog.image.download.success")
                .description("Number of successful image downloads")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.downloadFailureCounter = Counter.builder("urza.catalog.image.download.failure")
                .description("Number of failed image downloads")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.notFoundCounter = Counter.builder("urza.catalog.image.notfound")
                .description("Number of image not found errors")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.validationErrorCounter = Counter.builder("urza.catalog.image.validation.errors")
                .description("Number of validation errors")
                .tag("service", "catalog")
                .register(meterRegistry);

        // Initialize timers
        this.imageServeTimer = Timer.builder("urza.catalog.image.serve.duration")
                .description("Image serve duration (total)")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.downloadTimer = Timer.builder("urza.catalog.image.download.duration")
                .description("Image download duration")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.diskReadTimer = Timer.builder("urza.catalog.image.disk.read.duration")
                .description("Disk read duration")
                .tag("service", "catalog")
                .register(meterRegistry);
    }

    /**
     * Gets image bytes for the specified printing, face, and format.
     * Accepts string parameters and performs validation.
     * Downloads on-demand if not already downloaded.
     *
     * @param printingIdStr Scryfall ID as string (will be parsed to UUID)
     * @param faceIndexStr Face index as string (will be parsed to Integer)
     * @param imageFormatStr Image format as string (will be converted to enum)
     * @return Image bytes
     * @throws ResponseStatusException if parameters invalid, image not found, or download fails
     */
    @Transactional
    public byte[] getImage(String printingIdStr, String faceIndexStr, String imageFormatStr) {
        // Parse and validate printing ID
        UUID printingId;
        try {
            printingId = UUID.fromString(printingIdStr);
        } catch (IllegalArgumentException e) {
            validationErrorCounter.increment();
            log.warn("Invalid printing ID format: {}", printingIdStr);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid printing ID format. Expected UUID."
            );
        }

        // Parse and validate face index
        Integer faceIndex;
        try {
            faceIndex = Integer.parseInt(faceIndexStr);
        } catch (NumberFormatException e) {
            validationErrorCounter.increment();
            log.warn("Invalid face index format: {}", faceIndexStr);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid face index. Expected integer."
            );
        }

        if (faceIndex < 0 || faceIndex > 1) {
            validationErrorCounter.increment();
            log.warn("Face index out of range: {}", faceIndex);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Face index must be 0 or 1"
            );
        }

        // Convert and validate image format
        ImageFormat imageFormat;
        try {
            imageFormat = enumLookupService.fromScryfall(ImageFormat.class, imageFormatStr);
            if (imageFormat == ImageFormat.UNKNOWN) {
                validationErrorCounter.increment();
                log.warn("Invalid image format: {}", imageFormatStr);
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid image format: " + imageFormatStr +
                                ". Valid formats: png, large, normal, small, art_crop, border_crop"
                );
            }
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            validationErrorCounter.increment();
            log.warn("Error parsing image format: {}", imageFormatStr, e);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid image format: " + imageFormatStr
            );
        }

        // Delegate to typed method
        return getImage(printingId, faceIndex, imageFormat);
    }

    /**
     * Gets image bytes for the specified printing, face, and format.
     * Downloads on-demand if not already downloaded.
     * Performs granular validation with helpful error messages.
     *
     * @param printingId Scryfall ID (card printing UUID)
     * @param faceIndex Face index (0 for single-face cards, 0/1 for double-faced)
     * @param imageFormat Image format (PNG, LARGE, NORMAL, SMALL, etc.)
     * @return Image bytes
     * @throws ResponseStatusException with specific error messages for each failure case
     */
    @Transactional
    public byte[] getImage(UUID printingId, Integer faceIndex, ImageFormat imageFormat) {
        return imageServeTimer.record(() -> {
            imageRequestCounter.increment();
            log.debug("Fetching image: printingId={}, faceIndex={}, format={}", printingId, faceIndex, imageFormat);

            // Step 1: Validate printing exists
            CardPrinting printing = cardPrintingRepository.findById(printingId)
                    .orElseThrow(() -> {
                        notFoundCounter.increment();
                        log.warn("Printing not found: printingId={}", printingId);
                        return new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                String.format("Printing not found: %s", printingId)
                        );
                    });

            log.debug("Printing found: printingId={}, setCode={}, collectorNumber={}",
                    printingId, printing.getSetCode(), printing.getCollectorNumber());

            // Step 2: Validate face index is valid for this card
            int numFaces = printing.getCard().getFaces().size();
            if (faceIndex >= numFaces) {
                validationErrorCounter.increment();
                log.warn("Invalid face index for printing: printingId={}, requested={}, available={}",
                        printingId, faceIndex, numFaces);
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        String.format("This printing only has %d face(s) (valid indices: 0-%d), but face %d was requested",
                                numFaces, numFaces - 1, faceIndex)
                );
            }

            log.debug("Face index validated: faceIndex={}, numFaces={}", faceIndex, numFaces);

            // Step 3: Validate image format exists for this printing/face
            Optional<CardImage> imageOpt = cardImageRepository.findByPrintingIdAndFaceIndexAndImageType(
                    printingId, faceIndex, imageFormat
            );

            if (imageOpt.isEmpty()) {
                notFoundCounter.increment();
                log.warn("Image format not available: printingId={}, faceIndex={}, format={}",
                        printingId, faceIndex, imageFormat);
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        String.format("Image format '%s' is not available for this printing (printing: %s, face: %d). " +
                                        "This format may not exist in Scryfall's data for this card.",
                                imageFormat.name().toLowerCase(), printingId, faceIndex)
                );
            }

            CardImage image = imageOpt.get();
            log.debug("Image record found: status={}, localPath={}", image.getStatus(), image.getLocalPath());

            // Step 4: Check if image download previously failed
            if (image.getStatus() == ImageStatus.DOWNLOAD_FAILED) {
                downloadFailureCounter.increment();
                String errorDetail = image.getErrorLog() != null ? image.getErrorLog() : "Unknown error";
                log.warn("Image download previously failed: printingId={}, faceIndex={}, format={}, error={}",
                        printingId, faceIndex, imageFormat, errorDetail);
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        String.format("Unable to retrieve image - previous download failed: %s. " +
                                "The image may be unavailable from Scryfall or there was a network issue.", errorDetail)
                );
            }

            // Step 5: Serve from cache if already downloaded
            if (image.getStatus() == ImageStatus.DOWNLOADED && image.getLocalPath() != null) {
                cacheHitCounter.increment();
                byte[] imageBytes = readImageFromDisk(image.getLocalPath());
                log.debug("Cache HIT: served from disk - printingId={}, faceIndex={}, format={}, size={}KB",
                        printingId, faceIndex, imageFormat, imageBytes.length / 1024);
                return imageBytes;
            }

            // Step 6: Download on-demand if not yet downloaded
            cacheMissCounter.increment();
            log.debug("Cache MISS: downloading on-demand");
            byte[] imageBytes = downloadAndServeImage(image);
            log.info("Image downloaded and served: printingId={}, faceIndex={}, format={}, size={}KB",
                    printingId, faceIndex, imageFormat, imageBytes.length / 1024);
            return imageBytes;
        });
    }

    /**
     * Downloads image from Scryfall and saves to disk.
     * Updates database with download status and local path.
     */
    private byte[] downloadAndServeImage(CardImage image) {
        return downloadTimer.record(() -> {
            try {
                log.info("Downloading image on-demand: url={}", image.getRemoteUrl());

                // Update status to DOWNLOADING
                image.setStatus(ImageStatus.DOWNLOADING);
                cardImageRepository.save(image);

                // Download from Scryfall (rate limiting handled by ScryfallHttpClient)
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(image.getRemoteUrl()))
                        .timeout(Duration.ofSeconds(30))
                        .GET()
                        .build();

                HttpResponse<InputStream> response = scryfallHttpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

                if (response.statusCode() != 200) {
                    throw new IOException("HTTP " + response.statusCode() + " from Scryfall");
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

                // Update database
                image.setLocalPath(localPath);
                image.setFileSize((long) imageBytes.length);
                image.setStatus(ImageStatus.DOWNLOADED);
                image.setErrorLog(null);
                cardImageRepository.save(image);

                downloadSuccessCounter.increment();
                log.info("Successfully downloaded image: path={}, size={}KB", localPath, imageBytes.length / 1024);

                return imageBytes;

            } catch (Exception e) {
                downloadFailureCounter.increment();
                log.error("Failed to download image: url={}, error={}", image.getRemoteUrl(), e.getMessage(), e);

                // Update status to DOWNLOAD_FAILED
                image.setStatus(ImageStatus.DOWNLOAD_FAILED);
                image.setErrorLog(e.getMessage());
                cardImageRepository.save(image);

                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        String.format("Failed to download image from Scryfall: %s", e.getMessage())
                );
            }
        });
    }

    /**
     * Reads image from local disk.
     * Provides specific error messages if file is missing or unreadable.
     */
    private byte[] readImageFromDisk(String localPath) {
        return diskReadTimer.record(() -> {
            try {
                Path imagePath = Paths.get(localPath);

                if (!Files.exists(imagePath)) {
                    log.error("Image file missing on disk (corrupted cache): path={}", localPath);
                    throw new ResponseStatusException(
                            HttpStatus.INTERNAL_SERVER_ERROR,
                            "Unable to retrieve image - file is missing from disk cache. " +
                                    "The image may have been deleted or the cache is corrupted. " +
                                    "Please contact support if this persists."
                    );
                }

                byte[] imageBytes = Files.readAllBytes(imagePath);
                log.debug("Read from disk: path={}, size={}KB", localPath, imageBytes.length / 1024);
                return imageBytes;

            } catch (ResponseStatusException e) {
                throw e;
            } catch (IOException e) {
                log.error("Error reading image from disk: path={}, error={}", localPath, e.getMessage(), e);
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        String.format("Unable to retrieve image - disk read error: %s. " +
                                "There may be a file system permission issue or disk error.", e.getMessage())
                );
            }
        });
    }

    /**
     * Generates local file path for storing image using 2-level UUID sharding.
     *
     * With 687,930+ card printings, we use sharding to avoid too many folders in one directory.
     *
     * Sharding strategy: First 2 chars / Next 2 chars / Full UUID / filename
     * - 256 top-level folders (00-ff)
     * - ~256 second-level folders per top (00-ff)
     * - = 65,536 leaf folders total
     * - ~10-11 printing folders per leaf (687,930 / 65,536)
     *
     * Filename format: face_{faceIndex}_{imageType}.png
     *
     * Example:
     * UUID: 550e8400-e29b-41d4-a716-446655440000
     * Path: ./data/images/55/0e/550e8400-e29b-41d4-a716-446655440000/face_0_png.png
     *
     * Benefits:
     * - File system friendly (avoids massive single directories)
     * - Descriptive filenames (easy to identify face and format)
     * - Organized by printing (all formats for a card together)
     */
    private String generateLocalPath(CardImage image) {
        UUID printingId = image.getCardPrinting().getId();
        String uuidStr = printingId.toString();

        // Extract first 4 characters for 2-level sharding (without dashes)
        String uuidNoDashes = uuidStr.replace("-", "");
        String shard1 = uuidNoDashes.substring(0, 2);  // First 2 chars
        String shard2 = uuidNoDashes.substring(2, 4);  // Next 2 chars

        // Build descriptive filename: face_{index}_{format}.png
        String filename = String.format("face_%d_%s.png",
                image.getFaceIndex(),
                image.getImageType().name().toLowerCase()
        );

        return String.format("%s/%s/%s/%s/%s",
                imageStoragePath,
                shard1,
                shard2,
                uuidStr,
                filename
        );
    }
}
