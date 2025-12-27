package com.urza.catalog.listener;

import com.urza.catalog.service.SetProcessor;
import com.urza.common.constants.RabbitConstants;
import com.urza.common.dto.SetMessage;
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

/**
 * Listens for set.found messages from Ingestor.
 *
 * Observability:
 * - Metrics: urza.catalog.messages.{received,processed,errors} for sets
 * - Tracing: Creates span for each set processing operation
 * - MDC Context: jobId, setCode for Loki filtering
 * - Latency: Tracks end-to-end latency from message publish to processing
 */
@Slf4j
@Component
public class SetListener {

    private final SetProcessor setProcessor;
    private final MeterRegistry meterRegistry;
    private final Tracer tracer;

    // Metrics
    private final Counter messagesReceivedCounter;
    private final Counter messagesProcessedCounter;
    private final Counter messagesErrorCounter;
    private final Timer messageProcessingTimer;
    private final Timer messageAgeTimer;

    // Progress tracking (per-listener instance, resets on service restart)
    private final AtomicInteger receivedCount = new AtomicInteger(0);
    private final AtomicInteger processedCount = new AtomicInteger(0);

    public SetListener(SetProcessor setProcessor, MeterRegistry meterRegistry, Tracer tracer) {
        this.setProcessor = setProcessor;
        this.meterRegistry = meterRegistry;
        this.tracer = tracer;

        // Initialize metrics
        this.messagesReceivedCounter = Counter.builder("urza.catalog.messages.received")
                .tag("type", "set")
                .description("Total set messages received from RabbitMQ")
                .register(meterRegistry);

        this.messagesProcessedCounter = Counter.builder("urza.catalog.messages.processed")
                .tag("type", "set")
                .description("Total set messages successfully processed")
                .register(meterRegistry);

        this.messagesErrorCounter = Counter.builder("urza.catalog.messages.errors")
                .tag("type", "set")
                .description("Total set messages that failed processing")
                .register(meterRegistry);

        this.messageProcessingTimer = Timer.builder("urza.catalog.message.processing.time")
                .tag("type", "set")
                .description("Time to process each set message")
                .serviceLevelObjectives(
                        Duration.ofMillis(10),
                        Duration.ofMillis(25),
                        Duration.ofMillis(50),
                        Duration.ofMillis(100)
                )
                .register(meterRegistry);

        this.messageAgeTimer = Timer.builder("urza.catalog.message.age")
                .tag("type", "set")
                .description("Age of message when received (time in queue)")
                .serviceLevelObjectives(
                        Duration.ofMillis(100),
                        Duration.ofMillis(500),
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(5)
                )
                .register(meterRegistry);
    }

    @RabbitListener(queues = RabbitConstants.QUEUE_SET_FOUND_CATALOG)
    public void handleSetFound(SetMessage message) {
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
        MDC.put("setCode", message.getCode() != null ? message.getCode() : "unknown");

        // Create distributed tracing span
        Span setSpan = tracer.nextSpan().name("catalog-process-set");

        try (Tracer.SpanInScope ws = tracer.withSpan(setSpan.start())) {
            // Add metadata to span
            setSpan.tag("set_code", message.getCode() != null ? message.getCode() : "unknown");
            setSpan.tag("set_name", message.getName() != null ? message.getName() : "unknown");
            if (message.getJobId() != null) {
                setSpan.tag("job_id", message.getJobId());
            }

            // Process set
            setProcessor.processSet(message);
            int processed = processedCount.incrementAndGet();

            // Record processing metrics
            long processingTime = System.nanoTime() - processingStartTime;
            messageProcessingTimer.record(processingTime, java.util.concurrent.TimeUnit.NANOSECONDS);
            messagesProcessedCounter.increment();

            setSpan.tag("result", "success");

            // Log progress every 100 sets (sets process quickly, ~688 total)
            if (processed % 100 == 0) {
                log.info("Progress: Processed {} sets", String.format("%,d", processed));
            }

            // Log completion when we hit typical set counts
            if (processed == 688 || processed == 700 || processed == 1000) {
                log.info("Set processing milestone: {} sets processed", String.format("%,d", processed));
            }

        } catch (Exception e) {
            messagesErrorCounter.increment();
            setSpan.tag("error", "true");
            setSpan.tag("error.message", e.getMessage());
            setSpan.error(e);

            log.error("Error processing set.found for: {}", message.getCode(), e);
            // In production, would send to DLQ or retry queue
            throw e;
        } finally {
            setSpan.end();
            // Clean up MDC context
            MDC.remove("jobId");
            MDC.remove("setCode");
        }
    }
}
