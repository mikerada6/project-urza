package com.urza.catalog.listener;

import com.urza.catalog.service.CardProcessorService;
import com.urza.common.constants.RabbitConstants;
import com.urza.common.dto.CardMessage;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Listens for card.found messages from Ingestor.
 * Processes card data with cache-first hash-based deduplication.
 *
 * Observability:
 * - Metrics: urza.catalog.messages.{received,processed,skipped,errors}
 * - Tracing: Creates span for each card processing operation
 * - MDC Context: jobId, oracleId, printingId, setCode for Loki filtering
 * - Latency: Tracks end-to-end latency from message publish to processing
 */
@Slf4j
@Component
public class CardListener {

    private final CardProcessorService cardProcessor;
    private final MeterRegistry meterRegistry;
    private final Tracer tracer;

    // Metrics
    private final Counter messagesReceivedCounter;
    private final Counter messagesProcessedCounter;
    private final Counter messagesSkippedCounter;  // Hash match, no update needed
    private final Counter messagesErrorCounter;
    private final Timer messageProcessingTimer;
    private final Timer messageAgeTimer;

    // Progress tracking (per-listener instance, resets on service restart)
    private final AtomicInteger receivedCount = new AtomicInteger(0);
    private final AtomicInteger newOrUpdatedCount = new AtomicInteger(0);
    private final AtomicInteger skippedCount = new AtomicInteger(0);

    public CardListener(CardProcessorService cardProcessor, MeterRegistry meterRegistry, Tracer tracer) {
        this.cardProcessor = cardProcessor;
        this.meterRegistry = meterRegistry;
        this.tracer = tracer;

        // Initialize metrics
        this.messagesReceivedCounter = Counter.builder("urza.catalog.messages.received")
                .tag("type", "card")
                .description("Total card messages received from RabbitMQ")
                .register(meterRegistry);

        this.messagesProcessedCounter = Counter.builder("urza.catalog.messages.processed")
                .tag("type", "card")
                .tag("result", "new_or_updated")
                .description("Total card messages that resulted in new or updated cards")
                .register(meterRegistry);

        this.messagesSkippedCounter = Counter.builder("urza.catalog.messages.processed")
                .tag("type", "card")
                .tag("result", "skipped")
                .description("Total card messages skipped (hash match, no changes)")
                .register(meterRegistry);

        this.messagesErrorCounter = Counter.builder("urza.catalog.messages.errors")
                .tag("type", "card")
                .description("Total card messages that failed processing")
                .register(meterRegistry);

        this.messageProcessingTimer = Timer.builder("urza.catalog.message.processing.time")
                .tag("type", "card")
                .description("Time to process each card message")
                .serviceLevelObjectives(
                        Duration.ofMillis(10),
                        Duration.ofMillis(25),
                        Duration.ofMillis(50),
                        Duration.ofMillis(100),
                        Duration.ofMillis(250),
                        Duration.ofMillis(500),
                        Duration.ofSeconds(1)
                )
                .register(meterRegistry);

        this.messageAgeTimer = Timer.builder("urza.catalog.message.age")
                .tag("type", "card")
                .description("Age of message when received (time in queue)")
                .serviceLevelObjectives(
                        Duration.ofMillis(100),
                        Duration.ofMillis(250),
                        Duration.ofMillis(500),
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(2),
                        Duration.ofSeconds(5),
                        Duration.ofSeconds(10)
                )
                .register(meterRegistry);
    }

    @RabbitListener(queues = RabbitConstants.QUEUE_CARD_FOUND_CATALOG)
    public void handleCardFound(CardMessage message) {
        long processingStartTime = System.nanoTime();
        int received = receivedCount.incrementAndGet();

        // Record message received
        messagesReceivedCounter.increment();

        // Track message age (time in queue)
        if (message.getPublishedAt() != null) {
            Duration messageAge = Duration.between(message.getPublishedAt(), LocalDateTime.now());
            messageAgeTimer.record(messageAge);
        }

        // Set MDC context for Loki filtering
        if (message.getJobId() != null) {
            MDC.put("jobId", message.getJobId());
        }
        MDC.put("oracleId", message.getOracleId() != null ? message.getOracleId() : "unknown");
        MDC.put("printingId", message.getPrinting() != null ? message.getPrinting().getPrintingId() : "unknown");
        MDC.put("setCode", message.getPrinting() != null ? message.getPrinting().getSetCode() : "unknown");

        // Create distributed tracing span
        Span cardSpan = tracer.nextSpan().name("catalog-process-card");

        try (Tracer.SpanInScope ws = tracer.withSpan(cardSpan.start())) {
            // Add metadata to span
            cardSpan.tag("oracle_id", message.getOracleId() != null ? message.getOracleId() : "unknown");
            cardSpan.tag("printing_id", message.getPrinting() != null ? message.getPrinting().getPrintingId() : "unknown");
            cardSpan.tag("set_code", message.getPrinting() != null ? message.getPrinting().getSetCode() : "unknown");
            if (message.getJobId() != null) {
                cardSpan.tag("job_id", message.getJobId());
            }

            // Process card
            boolean wasNewOrUpdated = cardProcessor.processCard(message);

            // Record processing metrics
            long processingTime = System.nanoTime() - processingStartTime;
            messageProcessingTimer.record(processingTime, java.util.concurrent.TimeUnit.NANOSECONDS);

            if (wasNewOrUpdated) {
                messagesProcessedCounter.increment();
                cardSpan.tag("result", "new_or_updated");
                newOrUpdatedCount.incrementAndGet();
                // Detailed NEW vs UPDATED logging handled in CardProcessorService
            } else {
                messagesSkippedCounter.increment();
                cardSpan.tag("result", "skipped");
                skippedCount.incrementAndGet();
            }

            // Log progress every 10,000 cards (major milestone)
            if (received % 10000 == 0) {
                log.info("Progress: Processed {}/{} cards - New/Updated: {}, Skipped: {} ({}% skip rate)",
                        String.format("%,d", newOrUpdatedCount.get() + skippedCount.get()),
                        String.format("%,d", received),
                        String.format("%,d", newOrUpdatedCount.get()),
                        String.format("%,d", skippedCount.get()),
                        skippedCount.get() * 100 / received);
            }

        } catch (Exception e) {
            messagesErrorCounter.increment();
            cardSpan.tag("error", "true");
            cardSpan.tag("error.message", e.getMessage());
            cardSpan.error(e);

            log.error("Error processing card.found for: {} ({})",
                    message.getName(), message.getOracleId(), e);
            // In production, would send to DLQ or retry queue
            throw e;
        } finally {
            cardSpan.end();
            // Clean up MDC context
            MDC.remove("jobId");
            MDC.remove("oracleId");
            MDC.remove("printingId");
            MDC.remove("setCode");
        }
    }
}
