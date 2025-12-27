package com.urza.catalog.service;

import com.urza.catalog.entity.MagicSet;
import com.urza.catalog.repository.MagicSetRepository;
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
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Service for managing Magic set symbols.
 * Handles on-demand downloading and serving of set symbol SVGs.
 * No database tracking - uses filesystem as source of truth.
 */
@Slf4j
@Service
public class SetSymbolService {

    private final MagicSetRepository magicSetRepository;
    private final ScryfallHttpClient scryfallHttpClient;
    private final MeterRegistry meterRegistry;

    @Value("${urza.set-symbols.storage-path:./data/set-symbols}")
    private String symbolStoragePath;

    // Metrics
    private final Counter symbolRequestCounter;
    private final Counter cacheHitCounter;
    private final Counter cacheMissCounter;
    private final Counter downloadSuccessCounter;
    private final Counter downloadFailureCounter;
    private final Counter notFoundCounter;
    private final Timer symbolServeTimer;
    private final Timer downloadTimer;
    private final Timer diskReadTimer;

    public SetSymbolService(MagicSetRepository magicSetRepository,
                           ScryfallHttpClient scryfallHttpClient,
                           MeterRegistry meterRegistry) {
        this.magicSetRepository = magicSetRepository;
        this.scryfallHttpClient = scryfallHttpClient;
        this.meterRegistry = meterRegistry;

        // Initialize counters
        this.symbolRequestCounter = Counter.builder("urza.catalog.setsymbol.requests")
                .description("Number of set symbol requests")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.cacheHitCounter = Counter.builder("urza.catalog.setsymbol.cache.hits")
                .description("Number of set symbols served from disk cache")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.cacheMissCounter = Counter.builder("urza.catalog.setsymbol.cache.misses")
                .description("Number of set symbols not in cache (downloaded)")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.downloadSuccessCounter = Counter.builder("urza.catalog.setsymbol.download.success")
                .description("Number of successful set symbol downloads")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.downloadFailureCounter = Counter.builder("urza.catalog.setsymbol.download.failure")
                .description("Number of failed set symbol downloads")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.notFoundCounter = Counter.builder("urza.catalog.setsymbol.notfound")
                .description("Number of set not found errors")
                .tag("service", "catalog")
                .register(meterRegistry);

        // Initialize timers
        this.symbolServeTimer = Timer.builder("urza.catalog.setsymbol.serve.duration")
                .description("Set symbol serve duration (total)")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.downloadTimer = Timer.builder("urza.catalog.setsymbol.download.duration")
                .description("Set symbol download duration")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.diskReadTimer = Timer.builder("urza.catalog.setsymbol.disk.read.duration")
                .description("Disk read duration")
                .tag("service", "catalog")
                .register(meterRegistry);
    }

    /**
     * Gets set symbol SVG for the specified set code.
     * Downloads on-demand if not already cached.
     *
     * @param setCode Magic set code (e.g., "isd", "lea")
     * @return SVG bytes
     * @throws ResponseStatusException if set not found or download fails
     */
    @Transactional(readOnly = true)
    public byte[] getSetSymbol(String setCode) {
        return symbolServeTimer.record(() -> {
            symbolRequestCounter.increment();
            log.debug("Fetching set symbol: setCode={}", setCode.toUpperCase());

            // Look up set in database
            MagicSet set = magicSetRepository.findByCode(setCode.toLowerCase())
                    .orElseThrow(() -> {
                        notFoundCounter.increment();
                        log.warn("Set not found: setCode={}", setCode.toUpperCase());
                        return new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                String.format("Set not found: %s", setCode.toUpperCase())
                        );
                    });

            // Check if symbol already downloaded
            Path symbolPath = getSymbolPath(setCode);
            if (Files.exists(symbolPath)) {
                cacheHitCounter.increment();
                log.debug("Cache HIT: serving from disk - {}", symbolPath);
                byte[] symbolBytes = readSymbolFromDisk(symbolPath);
                log.info("Set symbol served from cache: setCode={}, size={}KB",
                        setCode.toUpperCase(), symbolBytes.length / 1024);
                return symbolBytes;
            }

            // Symbol not downloaded yet - download on-demand
            cacheMissCounter.increment();
            log.debug("Cache MISS: downloading on-demand");

            if (set.getIconSvgUri() == null || set.getIconSvgUri().isBlank()) {
                log.warn("Set has no icon URI: setCode={}", setCode.toUpperCase());
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        String.format("Set %s has no symbol available", setCode.toUpperCase())
                );
            }

            byte[] symbolBytes = downloadAndServeSymbol(set);
            log.info("Set symbol downloaded and served: setCode={}, size={}KB",
                    setCode.toUpperCase(), symbolBytes.length / 1024);
            return symbolBytes;
        });
    }

    /**
     * Bulk downloads all set symbols that aren't already cached.
     *
     * @return Summary of download results
     */
    @Transactional(readOnly = true)
    public BulkDownloadResult bulkDownloadSymbols() {
        log.info("Starting bulk set symbol download");

        List<MagicSet> allSets = magicSetRepository.findAll();
        AtomicInteger downloaded = new AtomicInteger(0);
        AtomicInteger cached = new AtomicInteger(0);
        AtomicInteger failed = new AtomicInteger(0);
        AtomicInteger noUri = new AtomicInteger(0);

        allSets.forEach(set -> {
            try {
                Path symbolPath = getSymbolPath(set.getCode());

                // Skip if already cached
                if (Files.exists(symbolPath)) {
                    cached.incrementAndGet();
                    log.debug("Set symbol already cached: {}", set.getCode().toUpperCase());
                    return;
                }

                // Skip if no icon URI
                if (set.getIconSvgUri() == null || set.getIconSvgUri().isBlank()) {
                    noUri.incrementAndGet();
                    log.debug("Set has no icon URI: {}", set.getCode().toUpperCase());
                    return;
                }

                // Download
                downloadAndServeSymbol(set);
                downloaded.incrementAndGet();
                log.info("Downloaded set symbol: {} ({}/{})",
                        set.getCode().toUpperCase(),
                        downloaded.get() + cached.get() + failed.get() + noUri.get(),
                        allSets.size());

            } catch (Exception e) {
                failed.incrementAndGet();
                log.error("Failed to download set symbol: {}", set.getCode().toUpperCase(), e);
            }
        });

        BulkDownloadResult result = new BulkDownloadResult(
                allSets.size(),
                downloaded.get(),
                cached.get(),
                failed.get(),
                noUri.get()
        );

        log.info("Bulk download complete: {}", result);
        return result;
    }

    /**
     * Downloads set symbol from Scryfall and saves to disk.
     */
    private byte[] downloadAndServeSymbol(MagicSet set) {
        return downloadTimer.record(() -> {
            try {
                log.info("Downloading set symbol on-demand: setCode={}, url={}",
                        set.getCode().toUpperCase(), set.getIconSvgUri());

                // Download from Scryfall (rate limiting handled by ScryfallHttpClient)
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(set.getIconSvgUri()))
                        .timeout(Duration.ofSeconds(30))
                        .GET()
                        .build();

                HttpResponse<InputStream> response = scryfallHttpClient.send(
                        request,
                        HttpResponse.BodyHandlers.ofInputStream()
                );

                if (response.statusCode() != 200) {
                    throw new IOException("HTTP " + response.statusCode() + " from Scryfall");
                }

                // Save to disk
                Path symbolPath = getSymbolPath(set.getCode());
                Files.createDirectories(symbolPath.getParent());

                byte[] symbolBytes;
                try (InputStream inputStream = response.body()) {
                    symbolBytes = inputStream.readAllBytes();
                    Files.write(symbolPath, symbolBytes);
                }

                downloadSuccessCounter.increment();
                log.info("Successfully downloaded set symbol: setCode={}, path={}, size={}KB",
                        set.getCode().toUpperCase(), symbolPath, symbolBytes.length / 1024);

                return symbolBytes;

            } catch (Exception e) {
                downloadFailureCounter.increment();
                log.error("Failed to download set symbol: setCode={}, url={}, error={}",
                        set.getCode().toUpperCase(), set.getIconSvgUri(), e.getMessage(), e);

                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        String.format("Failed to download set symbol from Scryfall: %s", e.getMessage())
                );
            }
        });
    }

    /**
     * Reads set symbol from local disk.
     */
    private byte[] readSymbolFromDisk(Path symbolPath) {
        return diskReadTimer.record(() -> {
            try {
                if (!Files.exists(symbolPath)) {
                    log.warn("Set symbol file missing on disk: {}", symbolPath);
                    throw new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Set symbol file not found on disk: " + symbolPath
                    );
                }

                byte[] symbolBytes = Files.readAllBytes(symbolPath);
                log.debug("Read from disk: path={}, size={}KB", symbolPath, symbolBytes.length / 1024);
                return symbolBytes;

            } catch (ResponseStatusException e) {
                throw e;
            } catch (IOException e) {
                log.error("Error reading set symbol from disk: path={}, error={}",
                        symbolPath, e.getMessage(), e);
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "Error reading set symbol from disk: " + e.getMessage()
                );
            }
        });
    }

    /**
     * Generates local file path for storing set symbol.
     * Format: {storage-path}/{setCode}.svg
     */
    private Path getSymbolPath(String setCode) {
        return Paths.get(symbolStoragePath, setCode.toLowerCase() + ".svg");
    }

    /**
     * Bulk download result DTO.
     */
    public record BulkDownloadResult(
            int totalSets,
            int downloaded,
            int alreadyCached,
            int failed,
            int noIconUri
    ) {
        @Override
        public String toString() {
            return String.format("total=%d, downloaded=%d, cached=%d, failed=%d, noUri=%d",
                    totalSets, downloaded, alreadyCached, failed, noIconUri);
        }
    }
}
