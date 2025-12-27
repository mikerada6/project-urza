package com.urza.market.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import com.urza.common.dto.PriceUpdateMessage;
import com.urza.common.enums.card.Rarity;
import com.urza.market.controller.AdminController;
import com.urza.market.entity.CardRegistry;
import com.urza.market.entity.LatestPrice;
import com.urza.market.entity.PriceHistory;
import com.urza.market.repository.CardRegistryRepository;
import com.urza.market.repository.LatestPriceRepository;
import com.urza.market.repository.PriceHistoryRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PriceService {

    private final CardRegistryRepository cardRegistryRepository;
    private final PriceHistoryRepository priceHistoryRepository;
    private final LatestPriceRepository latestPriceRepository;
    private final MeterRegistry meterRegistry;
    private final Tracer tracer;

    @Value("${urza.market.update-latest-prices:false}")
    private boolean updateLatestPricesConfig;

    // Caffeine cache: Automatically evicts least-used items instead of hard-clearing
    private final Cache<UUID, Boolean> cardRegistryCache;
    private static final int MAX_CACHE_SIZE = 100_000;

    // High-volume ingestion controls
    private final AtomicLong totalMessagesProcessed = new AtomicLong(0);
    private static final int LOG_BATCH_INTERVAL = 1000;

    // Configurable flag: disable during historical backfill, enable for live operations
    private volatile boolean skipLatestPriceUpdates;

    // Metrics
    private final Counter priceUpdateCounter;
    private final Counter registrationCounter;
    private final Timer cardLookupTimerHit;
    private final Timer cardLookupTimerMiss;
    private final Timer priceWriteTimer;

    // Batch processing metrics
    private final Counter batchProcessedCounter;
    private final Counter batchErrorCounter;
    private final Counter individualMessageErrorCounter;
    private final Counter totalPricesWrittenCounter;
    private final Counter totalMessagesProcessedCounter;
    private final Timer batchProcessingTimer;
    private final Timer batchRegistryLookupTimer;
    private final Timer batchDbWriteTimer;
    private final Timer endToEndLatencyTimer;

    public PriceService(CardRegistryRepository cardRegistryRepository,
                        PriceHistoryRepository priceHistoryRepository,
                        LatestPriceRepository latestPriceRepository,
                        MeterRegistry meterRegistry,
                        Tracer tracer) {
        this.cardRegistryRepository = cardRegistryRepository;
        this.priceHistoryRepository = priceHistoryRepository;
        this.latestPriceRepository = latestPriceRepository;
        this.meterRegistry = meterRegistry;
        this.tracer = tracer;

        // Initialize Caffeine
        this.cardRegistryCache = Caffeine.newBuilder()
                .maximumSize(MAX_CACHE_SIZE)
                .expireAfterWrite(24, TimeUnit.HOURS)
                .recordStats() // Exposes hits/misses to Actuator/Prometheus
                .build();

        // Counters
        this.priceUpdateCounter = Counter.builder("urza.market.price.updates")
                .tag("service", "market").register(meterRegistry);
        this.registrationCounter = Counter.builder("urza.market.card.registrations")
                .tag("service", "market").register(meterRegistry);

        // Granular SLO Timers
        this.cardLookupTimerHit = buildTimer("urza.market.card.lookup", "hit");
        this.cardLookupTimerMiss = buildTimer("urza.market.card.lookup", "miss");
        this.priceWriteTimer = buildTimer("urza.market.price.write", "none");

        // Batch processing metrics
        this.batchProcessedCounter = Counter.builder("urza.market.batch.processed")
                .tag("service", "market")
                .description("Total batches processed successfully")
                .register(meterRegistry);
        this.batchErrorCounter = Counter.builder("urza.market.batch.errors")
                .tag("service", "market")
                .description("Total batches with errors")
                .register(meterRegistry);
        this.individualMessageErrorCounter = Counter.builder("urza.market.batch.message.errors")
                .tag("service", "market")
                .description("Individual messages that failed within batches")
                .register(meterRegistry);
        this.totalPricesWrittenCounter = Counter.builder("urza.market.prices.written.total")
                .tag("service", "market")
                .description("Total number of individual price records written (use rate() for prices/sec)")
                .register(meterRegistry);
        this.totalMessagesProcessedCounter = Counter.builder("urza.market.messages.processed.total")
                .tag("service", "market")
                .description("Total number of price update messages processed (use rate() for messages/sec)")
                .register(meterRegistry);
        this.batchProcessingTimer = Timer.builder("urza.market.batch.processing.time")
                .tag("service", "market")
                .description("Total time to process a batch")
                .serviceLevelObjectives(
                        Duration.ofMillis(500),   // 0.5s
                        Duration.ofMillis(600),   // 0.6s
                        Duration.ofMillis(700),   // 0.7s
                        Duration.ofMillis(750),   // 0.75s
                        Duration.ofMillis(800),   // 0.8s
                        Duration.ofMillis(850),   // 0.85s
                        Duration.ofMillis(900),   // 0.9s
                        Duration.ofMillis(950),   // 0.95s
                        Duration.ofMillis(1000),  // 1.0s - P90 target
                        Duration.ofMillis(1100),  // 1.1s
                        Duration.ofMillis(1250),  // 1.25s
                        Duration.ofMillis(1500),  // 1.5s - P95 target
                        Duration.ofMillis(2000),  // 2.0s - P99 target
                        Duration.ofMillis(3000),  // 3.0s
                        Duration.ofMillis(5000)   // 5.0s - outlier detection
                )
                .register(meterRegistry);
        this.batchRegistryLookupTimer = Timer.builder("urza.market.batch.registry.lookup")
                .tag("service", "market")
                .description("Time to lookup cards in registry (batch)")
                .register(meterRegistry);
        this.batchDbWriteTimer = Timer.builder("urza.market.batch.db.write")
                .tag("service", "market")
                .description("Time to write price history (batch)")
                .register(meterRegistry);
        this.endToEndLatencyTimer = Timer.builder("urza.market.message.e2e.latency")
                .tag("service", "market")
                .description("End-to-end latency from message publish to database write")
                .serviceLevelObjectives(
                        Duration.ofMillis(100),
                        Duration.ofMillis(250),
                        Duration.ofMillis(500),
                        Duration.ofMillis(750),
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(2),
                        Duration.ofSeconds(5),
                        Duration.ofSeconds(10),
                        Duration.ofSeconds(30)
                )
                .register(meterRegistry);
    }

    /**
     * Initialize configuration after dependency injection.
     * Sets skipLatestPriceUpdates based on application.yml configuration.
     */
    @PostConstruct
    public void init() {
        // Initialize from config (inverted logic: config says "update", field says "skip")
        this.skipLatestPriceUpdates = !updateLatestPricesConfig;
        log.info("Price Service initialized. Update latest prices: {} (skipLatestPriceUpdates={})",
                updateLatestPricesConfig, skipLatestPriceUpdates);
    }

    private Timer buildTimer(String name, String cacheStatus) {
        Timer.Builder builder = Timer.builder(name)
                .tag("service", "market")
                .tag("cache", cacheStatus);

        if ("hit".equals(cacheStatus)) {
            // High-speed internal cache path
            builder.serviceLevelObjectives(
                    Duration.ofNanos(5_000),   // 0.005ms
                    Duration.ofNanos(10_000),  // 0.01ms
                    Duration.ofNanos(25_000),  // 0.025ms
                    Duration.ofNanos(50_000),  // 0.05ms
                    Duration.ofNanos(100_000)  // 0.1ms
            );
        } else if ("miss".equals(cacheStatus)) {
            // Likely a faster read-path (e.g. Redis/Memcached)
            builder.serviceLevelObjectives(
                    Duration.ofNanos(200_000), // 0.2ms
                    Duration.ofNanos(300_000), // 0.3ms
                    Duration.ofNanos(400_000), // 0.4ms
                    Duration.ofNanos(500_000), // 0.5ms
                    Duration.ofNanos(750_000), // 0.75ms
                    Duration.ofMillis(1)       // 1.0ms
            );
        } else {
            // Write path: price.write (none)
            builder.serviceLevelObjectives(
                    Duration.ofNanos(400_000), // 0.4ms
                    Duration.ofNanos(500_000), // 0.5ms
                    Duration.ofNanos(600_000), // 0.6ms
                    Duration.ofNanos(700_000), // 0.7ms
                    Duration.ofNanos(800_000), // 0.8ms
                    Duration.ofNanos(900_000), // 0.9ms
                    Duration.ofMillis(1),      // 1.0ms
                    Duration.ofMillis(2),    // 2.0ms
                    Duration.ofMillis(3),    // 2.0ms
                    Duration.ofMillis(4),    // 2.0ms
                    Duration.ofMillis(5),    // 2.0ms
                    Duration.ofMillis(6),    // 2.0ms
                    Duration.ofMillis(10)    // 2.0ms
            );
        }

        return builder.register(meterRegistry);
    }

    @Transactional
    public void processPriceUpdate(PriceUpdateMessage message) {
        try {
            long currentCount = totalMessagesProcessed.incrementAndGet();
            priceUpdateCounter.increment();

            UUID printingId = UUID.fromString(message.getPrintingId());
            LocalDateTime priceDate = message.getTimestamp() != null ?
                    message.getTimestamp() : LocalDateTime.now();

            // 1. Check Registry (Using Caffeine)
            ensureCardInRegistry(message, printingId);

            // 2. Upsert Prices
            int rowsInserted = 0;
            for (Map.Entry<String, String> entry : message.getPrices().entrySet()) {
                long priceStart = System.nanoTime();
                try {
                    BigDecimal price = parsePrice(entry.getValue());
                    if (price == null) continue;

                    String priceType = entry.getKey();

                    priceHistoryRepository.save(PriceHistory.builder()
                            .printingId(printingId)
                            .priceType(priceType)
                            .price(price)
                            .priceDate(priceDate)
                            .build());

                    if (!skipLatestPriceUpdates) {
                        updateLatestPrice(printingId, priceType, price, priceDate);
                    }
                    rowsInserted++;
                } finally {
                    priceWriteTimer.record(System.nanoTime() - priceStart, TimeUnit.NANOSECONDS);
                }
            }

            // High-Volume Best Practice Logging
            if (log.isDebugEnabled()) {
                log.debug("Card {}: processed {} prices", printingId, rowsInserted);
            }

            if (currentCount % LOG_BATCH_INTERVAL == 0) {
                log.info("Ingestion Progress: {} cards handled. Cache Stats: [Hits={}, Misses={}]",
                        currentCount,
                        cardRegistryCache.stats().hitCount(),
                        cardRegistryCache.stats().missCount());
            }

        } catch (Exception e) {
            log.error("CRITICAL: Failed price update for ScryfallId {}: {}", message.getPrintingId(), e.getMessage(), e);
            throw new RuntimeException("Price processing failure", e);
        }
    }

    /**
     * Batch processing for high-volume price updates.
     * Processes multiple messages in a single transaction for optimal throughput.
     *
     * Performance characteristics (batch_size=500):
     * - 500x reduction in RabbitMQ acknowledgments
     * - 500x reduction in transactions
     * - Batch SQL operations (JDBC batch inserts)
     * - Single registry lookup for all cards in batch
     *
     * Error Handling:
     * - Validates each message individually
     * - One bad message doesn't fail entire batch
     * - Failed messages are logged and tracked in metrics
     * - Successful messages are processed in single transaction
     *
     * @param messages Batch of price update messages (typically 500)
     * @return BatchProcessingResult with success/failure statistics
     */
    @Transactional
    public BatchProcessingResult processPriceUpdateBatch(List<PriceUpdateMessage> messages) {
        long batchStartTime = System.nanoTime();
        BatchProcessingResult result = new BatchProcessingResult();
        result.batchSize = messages.size();

        try {
            log.info("Processing batch of {} price updates", messages.size());

            // Phase 1: Validate and prepare all messages
            Span validationSpan = tracer.nextSpan().name("batch-validation");
            List<ValidatedPriceUpdate> validatedUpdates = new ArrayList<>();
            try (Tracer.SpanInScope ws = tracer.withSpan(validationSpan.start())) {
                for (PriceUpdateMessage message : messages) {
                    try {
                        // Track end-to-end latency (message publish → now)
                        if (message.getPublishedAt() != null) {
                            Duration e2eLatency = Duration.between(message.getPublishedAt(), LocalDateTime.now());
                            endToEndLatencyTimer.record(e2eLatency);
                        }

                        ValidatedPriceUpdate validated = validateMessage(message);
                        validatedUpdates.add(validated);
                        result.validMessages++;
                    } catch (Exception e) {
                        log.warn("Invalid message in batch - ScryfallId: {}, CardName: {}, Error: {}",
                                message.getPrintingId(), message.getCardName(), e.getMessage());
                        result.invalidMessages++;
                        result.errors.add(new BatchError(message.getPrintingId(), message.getCardName(), e.getMessage()));
                        individualMessageErrorCounter.increment();
                    }
                }
                validationSpan.tag("valid", String.valueOf(result.validMessages));
                validationSpan.tag("invalid", String.valueOf(result.invalidMessages));
            } finally {
                validationSpan.end();
            }

            if (validatedUpdates.isEmpty()) {
                log.error("Entire batch of {} messages was invalid", messages.size());
                batchErrorCounter.increment();
                return result;
            }

            // Phase 2: Ensure all cards exist in registry (batch operation)
            Span registrySpan = tracer.nextSpan().name("batch-registry-lookup");
            try (Tracer.SpanInScope ws = tracer.withSpan(registrySpan.start())) {
                long registryStart = System.nanoTime();
                ensureCardsInRegistryBatch(validatedUpdates);
                batchRegistryLookupTimer.record(System.nanoTime() - registryStart, TimeUnit.NANOSECONDS);
                registrySpan.tag("cards", String.valueOf(validatedUpdates.size()));
            } finally {
                registrySpan.end();
            }

            // Phase 3: Build all price history entities
            Span buildSpan = tracer.nextSpan().name("batch-build-entities");
            List<PriceHistory> priceHistories = new ArrayList<>();
            try (Tracer.SpanInScope ws = tracer.withSpan(buildSpan.start())) {
                for (ValidatedPriceUpdate update : validatedUpdates) {
                    for (Map.Entry<String, BigDecimal> entry : update.validPrices.entrySet()) {
                        priceHistories.add(PriceHistory.builder()
                                .printingId(update.printingId)
                                .priceType(entry.getKey())
                                .price(entry.getValue())
                                .priceDate(update.priceDate)
                                .build());
                        result.pricesWritten++;
                    }
                }
                buildSpan.tag("entities", String.valueOf(priceHistories.size()));
            } finally {
                buildSpan.end();
            }

            // Phase 4: Batch insert all price history records
            Span dbWriteSpan = tracer.nextSpan().name("batch-db-write");
            try (Tracer.SpanInScope ws = tracer.withSpan(dbWriteSpan.start())) {
                long dbWriteStart = System.nanoTime();
                if (!priceHistories.isEmpty()) {
                    priceHistoryRepository.saveAll(priceHistories);
                    log.debug("Batch inserted {} price history records", priceHistories.size());
                }
                batchDbWriteTimer.record(System.nanoTime() - dbWriteStart, TimeUnit.NANOSECONDS);
                dbWriteSpan.tag("rows", String.valueOf(priceHistories.size()));
            } finally {
                dbWriteSpan.end();
            }

            // Phase 5: Update latest prices (if enabled)
            if (!skipLatestPriceUpdates && !validatedUpdates.isEmpty()) {
                Span latestPriceSpan = tracer.nextSpan().name("batch-latest-prices");
                try (Tracer.SpanInScope ws = tracer.withSpan(latestPriceSpan.start())) {
                    batchUpdateLatestPrices(validatedUpdates);
                } finally {
                    latestPriceSpan.end();
                }
            }

            // Update counters and metrics
            long messagesProcessed = totalMessagesProcessed.addAndGet(result.validMessages);
            batchProcessedCounter.increment();
            priceUpdateCounter.increment(result.validMessages);
            totalMessagesProcessedCounter.increment(result.validMessages);
            totalPricesWrittenCounter.increment(result.pricesWritten);

            // Logging
            CacheStats cacheStats = cardRegistryCache.stats();
            log.info("Batch complete: {} messages, {} prices written, {} invalid. " +
                            "Total processed: {}. Cache: [Hits={}, Misses={}, HitRate={}%]",
                    result.validMessages, result.pricesWritten, result.invalidMessages,
                    messagesProcessed, cacheStats.hitCount(), cacheStats.missCount(),
                    String.format("%.2f", cacheStats.hitRate() * 100));

            result.success = true;

        } catch (Exception e) {
            log.error("CRITICAL: Batch processing failed for batch of {} messages: {}",
                    messages.size(), e.getMessage(), e);
            batchErrorCounter.increment();
            result.success = false;
            result.batchLevelError = e.getMessage();
            throw new RuntimeException("Batch processing failure", e);
        } finally {
            batchProcessingTimer.record(System.nanoTime() - batchStartTime, TimeUnit.NANOSECONDS);
        }

        return result;
    }

    /**
     * Validates a single price update message.
     * @throws IllegalArgumentException if message is invalid
     */
    private ValidatedPriceUpdate validateMessage(PriceUpdateMessage message) {
        if (message.getPrintingId() == null || message.getPrintingId().isBlank()) {
            throw new IllegalArgumentException("Missing printingId");
        }

        UUID printingId;
        try {
            printingId = UUID.fromString(message.getPrintingId());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid printingId format: " + message.getPrintingId());
        }

        if (message.getPrices() == null || message.getPrices().isEmpty()) {
            throw new IllegalArgumentException("No prices in message");
        }

        // Parse and validate all prices
        Map<String, BigDecimal> validPrices = new HashMap<>();
        for (Map.Entry<String, String> entry : message.getPrices().entrySet()) {
            BigDecimal price = parsePrice(entry.getValue());
            if (price != null) {
                validPrices.put(entry.getKey(), price);
            }
        }

        if (validPrices.isEmpty()) {
            throw new IllegalArgumentException("No valid prices in message");
        }

        LocalDateTime priceDate = message.getTimestamp() != null ?
                message.getTimestamp() : LocalDateTime.now();

        return new ValidatedPriceUpdate(message, printingId, validPrices, priceDate);
    }

    /**
     * Ensures all cards in batch exist in registry.
     * Uses batch query to check existence, then batch insert for missing cards.
     */
    private void ensureCardsInRegistryBatch(List<ValidatedPriceUpdate> updates) {
        // Extract all unique scryfall IDs
        Set<UUID> printingIds = updates.stream()
                .map(u -> u.printingId)
                .collect(Collectors.toSet());

        // Check cache first
        Set<UUID> uncachedIds = new HashSet<>();
        for (UUID id : printingIds) {
            if (cardRegistryCache.getIfPresent(id) == null) {
                uncachedIds.add(id);
            }
        }

        if (uncachedIds.isEmpty()) {
            // All cards in cache
            return;
        }

        // Batch query: check which cards exist in DB
        Set<UUID> existingIds = new HashSet<>();
        cardRegistryRepository.findAllById(uncachedIds).forEach(card -> {
            existingIds.add(card.getPrintingId());
            cardRegistryCache.put(card.getPrintingId(), true);
        });

        // Identify missing cards
        Set<UUID> missingIds = new HashSet<>(uncachedIds);
        missingIds.removeAll(existingIds);

        if (!missingIds.isEmpty()) {
            // Build registry entries for missing cards
            List<CardRegistry> newCards = new ArrayList<>();
            Map<UUID, PriceUpdateMessage> messageMap = updates.stream()
                    .collect(Collectors.toMap(u -> u.printingId, u -> u.originalMessage, (a, b) -> a));

            for (UUID missingId : missingIds) {
                PriceUpdateMessage msg = messageMap.get(missingId);
                if (msg != null) {
                    CardRegistry registry = CardRegistry.builder()
                            .printingId(missingId)
                            .oracleId(msg.getOracleId() != null ? UUID.fromString(msg.getOracleId()) : null)
                            .cardName(msg.getCardName())
                            .setCode(msg.getSetCode())
                            .setName("Unknown")
                            .collectorNumber(msg.getCollectorNumber())
                            .rarity(Rarity.UNKNOWN)
                            .build();
                    newCards.add(registry);
                }
            }

            // Batch insert missing cards
            if (!newCards.isEmpty()) {
                cardRegistryRepository.saveAll(newCards);
                registrationCounter.increment(newCards.size());
                log.warn("Opportunistic batch registration: {} cards", newCards.size());

                // Update cache
                newCards.forEach(card -> cardRegistryCache.put(card.getPrintingId(), true));
            }
        }
    }

    /**
     * Batch update latest prices for all validated updates.
     */
    private void batchUpdateLatestPrices(List<ValidatedPriceUpdate> updates) {
        List<LatestPrice> latestPrices = new ArrayList<>();

        for (ValidatedPriceUpdate update : updates) {
            for (Map.Entry<String, BigDecimal> entry : update.validPrices.entrySet()) {
                String priceType = entry.getKey();
                BigDecimal newPrice = entry.getValue();
                UUID printingId = update.printingId;

                LatestPrice.LatestPriceId priceId = new LatestPrice.LatestPriceId(printingId, priceType);
                Optional<LatestPrice> existingOpt = latestPriceRepository.findById(priceId);

                BigDecimal previousPrice = null;
                BigDecimal changePct = null;

                if (existingOpt.isPresent()) {
                    previousPrice = existingOpt.get().getPrice();
                    if (previousPrice != null && previousPrice.compareTo(BigDecimal.ZERO) != 0) {
                        changePct = newPrice.subtract(previousPrice)
                                .divide(previousPrice, 4, RoundingMode.HALF_UP)
                                .multiply(new BigDecimal("100"))
                                .setScale(2, RoundingMode.HALF_UP);
                    }
                }

                latestPrices.add(LatestPrice.builder()
                        .id(priceId)
                        .price(newPrice)
                        .previousPrice(previousPrice)
                        .priceChangePct(changePct)
                        .priceDate(update.priceDate)
                        .build());
            }
        }

        if (!latestPrices.isEmpty()) {
            latestPriceRepository.saveAll(latestPrices);
        }
    }

    private void ensureCardInRegistry(PriceUpdateMessage message, UUID printingId) {
        long start = System.nanoTime();

        // Attempt fast cache lookup
        Boolean cached = cardRegistryCache.getIfPresent(printingId);

        if (cached != null) {
            cardLookupTimerHit.record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
            return;
        }

        // Cache Miss: Perform DB check or registration
        if (!cardRegistryRepository.existsByPrintingId(printingId)) {
            registrationCounter.increment();
            log.warn("Opportunistic Registration: {} ({})", message.getCardName(), printingId);

            CardRegistry registry = CardRegistry.builder()
                    .printingId(printingId)
                    .oracleId(message.getOracleId() != null ? UUID.fromString(message.getOracleId()) : null)
                    .cardName(message.getCardName())
                    .setCode(message.getSetCode())
                    .setName("Unknown")
                    .collectorNumber(message.getCollectorNumber())
                    .rarity(Rarity.UNKNOWN)
                    .build();
            cardRegistryRepository.save(registry);
        }

        cardRegistryCache.put(printingId, true);
        cardLookupTimerMiss.record(System.nanoTime() - start, TimeUnit.NANOSECONDS);
    }

    private void updateLatestPrice(UUID printingId, String priceType, BigDecimal newPrice, LocalDateTime priceDate) {
        LatestPrice.LatestPriceId priceId = new LatestPrice.LatestPriceId(printingId, priceType);
        Optional<LatestPrice> existingOpt = latestPriceRepository.findById(priceId);

        BigDecimal previousPrice = null;
        BigDecimal changePct = null;

        if (existingOpt.isPresent()) {
            previousPrice = existingOpt.get().getPrice();
            if (previousPrice != null && previousPrice.compareTo(BigDecimal.ZERO) != 0) {
                changePct = newPrice.subtract(previousPrice)
                        .divide(previousPrice, 4, RoundingMode.HALF_UP)
                        .multiply(new BigDecimal("100"))
                        .setScale(2, RoundingMode.HALF_UP);
            }
        }

        latestPriceRepository.save(LatestPrice.builder()
                .id(priceId)
                .price(newPrice)
                .previousPrice(previousPrice)
                .priceChangePct(changePct)
                .priceDate(priceDate)
                .build());
    }

    private BigDecimal parsePrice(String priceStr) {
        if (priceStr == null || priceStr.isBlank()) return null;
        try {
            return new BigDecimal(priceStr).setScale(2, RoundingMode.HALF_UP);
        } catch (Exception e) {
            log.warn("Malformed price value: {}", priceStr);
            return null;
        }
    }

    public void setSkipLatestPriceUpdates(boolean skip) {
        log.info("Price Service Mode change: skipLatestPriceUpdates = {}", skip);
        this.skipLatestPriceUpdates = skip;
    }

    public boolean isSkippingLatestPriceUpdates() {
        return skipLatestPriceUpdates;
    }

    public void clearCaches() {
        log.info("Invalidating all card registry cache entries.");
        cardRegistryCache.invalidateAll();
    }

    /**
     * Helper class for validated price updates.
     */
    private static class ValidatedPriceUpdate {
        final PriceUpdateMessage originalMessage;
        final UUID printingId;
        final Map<String, BigDecimal> validPrices;
        final LocalDateTime priceDate;

        ValidatedPriceUpdate(PriceUpdateMessage originalMessage, UUID printingId,
                             Map<String, BigDecimal> validPrices, LocalDateTime priceDate) {
            this.originalMessage = originalMessage;
            this.printingId = printingId;
            this.validPrices = validPrices;
            this.priceDate = priceDate;
        }
    }

    /**
     * Result object for batch processing operations.
     */
    public static class BatchProcessingResult {
        public int batchSize;
        public int validMessages;
        public int invalidMessages;
        public int pricesWritten;
        public boolean success;
        public String batchLevelError;
        public List<BatchError> errors = new ArrayList<>();

        @Override
        public String toString() {
            return String.format("BatchResult[size=%d, valid=%d, invalid=%d, prices=%d, success=%s]",
                    batchSize, validMessages, invalidMessages, pricesWritten, success);
        }
    }

    /**
     * Rebuild the latest_prices table from price_history.
     * Truncates existing data and repopulates with current prices from history.
     */
    @Transactional
    public AdminController.RebuildResult rebuildLatestPricesTable() {
        long startTime = System.currentTimeMillis();
        log.info("Starting latest_prices table rebuild");

        // Step 1: Truncate existing latest_prices
        log.info("Truncating latest_prices table");
        latestPriceRepository.deleteAll();
        latestPriceRepository.flush();
        log.info("Truncation complete");

        // Step 2: Query latest 2 prices for ALL combinations in ONE query (optimized with ROW_NUMBER window function)
        log.info("Querying latest 2 prices for all card/price_type combinations (single optimized query)...");
        long queryStart = System.currentTimeMillis();
        List<Object[]> rankedPrices = priceHistoryRepository.findLatestTwoPricesForAllCombinations();
        long queryDuration = System.currentTimeMillis() - queryStart;
        log.info("Query complete in {}ms - retrieved {} rows (up to 2 per combination)", queryDuration, rankedPrices.size());

        // Step 3: Process results in memory (group by printing_id + price_type)
        log.info("Processing results and building LatestPrice entities...");
        long processStart = System.currentTimeMillis();

        List<LatestPrice> latestPricesToInsert = new ArrayList<>();
        Map<String, PriceData> combinationMap = new LinkedHashMap<>(); // Preserve order

        // Parse query results
        // Format: printing_id, price_type, price, price_date, rank (1=latest, 2=previous)
        for (Object[] row : rankedPrices) {
            UUID printingId = (UUID) row[0];
            String priceType = (String) row[1];
            BigDecimal price = (BigDecimal) row[2];
            // Native SQL returns java.sql.Timestamp, convert to LocalDateTime
            LocalDateTime priceDate = row[3] instanceof java.sql.Timestamp
                ? ((java.sql.Timestamp) row[3]).toLocalDateTime()
                : (LocalDateTime) row[3];
            Integer rank = ((Number) row[4]).intValue();

            String key = printingId.toString() + "|" + priceType;

            if (rank == 1) {
                // Latest price (rank 1)
                PriceData data = combinationMap.computeIfAbsent(key, k -> new PriceData(printingId, priceType));
                data.latestPrice = price;
                data.latestDate = priceDate;
            } else if (rank == 2) {
                // Previous price (rank 2)
                PriceData data = combinationMap.computeIfAbsent(key, k -> new PriceData(printingId, priceType));
                data.previousPrice = price;
            }
        }

        // Build LatestPrice entities
        int processed = 0;
        for (PriceData data : combinationMap.values()) {
            if (data.latestPrice != null) {
                // Calculate price change percentage
                BigDecimal priceChangePct = BigDecimal.ZERO;
                if (data.previousPrice != null && data.previousPrice.compareTo(BigDecimal.ZERO) > 0) {
                    priceChangePct = data.latestPrice
                            .subtract(data.previousPrice)
                            .divide(data.previousPrice, 4, RoundingMode.HALF_UP)
                            .multiply(BigDecimal.valueOf(100))
                            .setScale(2, RoundingMode.HALF_UP);
                }

                LatestPrice latestPrice = LatestPrice.builder()
                        .id(new LatestPrice.LatestPriceId(data.printingId, data.priceType))
                        .price(data.latestPrice)
                        .previousPrice(data.previousPrice)
                        .priceChangePct(priceChangePct)
                        .priceDate(data.latestDate)
                        .build();

                latestPricesToInsert.add(latestPrice);
                processed++;

                // Batch insert every 5000 records (larger batches for better performance)
                if (latestPricesToInsert.size() >= 5000) {
                    latestPriceRepository.saveAll(latestPricesToInsert);
                    latestPriceRepository.flush();
                    log.info("Inserted {} records into latest_prices (progress: {}/{})",
                            latestPricesToInsert.size(), processed, combinationMap.size());
                    latestPricesToInsert.clear();
                }
            }
        }

        // Insert remaining records
        if (!latestPricesToInsert.isEmpty()) {
            latestPriceRepository.saveAll(latestPricesToInsert);
            latestPriceRepository.flush();
            log.info("Inserted final {} records into latest_prices", latestPricesToInsert.size());
        }

        long processDuration = System.currentTimeMillis() - processStart;
        long totalDuration = System.currentTimeMillis() - startTime;

        log.info("Latest_prices rebuild complete: {} records processed in {}ms (query: {}ms, processing: {}ms)",
                processed, totalDuration, queryDuration, processDuration);

        return new AdminController.RebuildResult(
                processed,
                processed,
                totalDuration,
                "SUCCESS"
        );
    }

    /**
     * Helper class to hold price data while processing rebuild results.
     */
    private static class PriceData {
        UUID printingId;
        String priceType;
        BigDecimal latestPrice;
        LocalDateTime latestDate;
        BigDecimal previousPrice;

        PriceData(UUID printingId, String priceType) {
            this.printingId = printingId;
            this.priceType = priceType;
        }
    }

    /**
     * Error information for individual message failures within a batch.
     */
    public static class BatchError {
        public String printingId;
        public String cardName;
        public String error;

        public BatchError(String printingId, String cardName, String error) {
            this.printingId = printingId;
            this.cardName = cardName;
            this.error = error;
        }

        @Override
        public String toString() {
            return String.format("BatchError[id=%s, card=%s, error=%s]", printingId, cardName, error);
        }
    }
}