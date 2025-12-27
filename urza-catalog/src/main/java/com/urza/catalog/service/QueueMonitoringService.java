package com.urza.catalog.service;

import com.urza.common.constants.RabbitConstants;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Monitors RabbitMQ queue depths for Catalog service queues.
 * Exposes queue depth as Prometheus gauges for alerting and dashboards.
 *
 * Observability:
 * - Metrics: urza.catalog.queue.depth{queue="..."} - Current message count
 * - Scheduled: Runs every 10 seconds
 */
@Slf4j
@Service
public class QueueMonitoringService {

    private final RabbitAdmin rabbitAdmin;
    private final MeterRegistry meterRegistry;

    // Atomic holders for queue depths (updated by scheduled task)
    private final AtomicInteger cardQueueDepth = new AtomicInteger(0);
    private final AtomicInteger setQueueDepth = new AtomicInteger(0);

    public QueueMonitoringService(RabbitAdmin rabbitAdmin, MeterRegistry meterRegistry) {
        this.rabbitAdmin = rabbitAdmin;
        this.meterRegistry = meterRegistry;

        // Register Prometheus gauges
        Gauge.builder("urza.catalog.queue.depth", cardQueueDepth, AtomicInteger::get)
                .tag("queue", "card")
                .tag("queue_name", RabbitConstants.QUEUE_CARD_FOUND_CATALOG)
                .description("Current message count in catalog.card-found.queue")
                .register(meterRegistry);

        Gauge.builder("urza.catalog.queue.depth", setQueueDepth, AtomicInteger::get)
                .tag("queue", "set")
                .tag("queue_name", RabbitConstants.QUEUE_SET_FOUND_CATALOG)
                .description("Current message count in catalog.set-found.queue")
                .register(meterRegistry);

        log.info("Queue monitoring service initialized for Catalog queues");
    }

    /**
     * Scheduled task to poll RabbitMQ queue depths.
     * Runs every 10 seconds (10000ms).
     */
    @Scheduled(fixedRate = 10000, initialDelay = 5000)
    public void updateQueueDepths() {
        try {
            // Poll card queue
            Properties cardProps = rabbitAdmin.getQueueProperties(RabbitConstants.QUEUE_CARD_FOUND_CATALOG);
            if (cardProps != null) {
                int cardDepth = (Integer) cardProps.get(RabbitAdmin.QUEUE_MESSAGE_COUNT);
                cardQueueDepth.set(cardDepth);

                if (cardDepth > 10000) {
                    log.warn("High queue depth for card queue: {} messages", cardDepth);
                }
            }

            // Poll set queue
            Properties setProps = rabbitAdmin.getQueueProperties(RabbitConstants.QUEUE_SET_FOUND_CATALOG);
            if (setProps != null) {
                int setDepth = (Integer) setProps.get(RabbitAdmin.QUEUE_MESSAGE_COUNT);
                setQueueDepth.set(setDepth);

                if (setDepth > 1000) {
                    log.warn("High queue depth for set queue: {} messages", setDepth);
                }
            }

            log.debug("Queue depths updated: card={}, set={}", cardQueueDepth.get(), setQueueDepth.get());

        } catch (Exception e) {
            log.error("Failed to update queue depths", e);
        }
    }

    /**
     * Gets the current card queue depth (for programmatic access).
     */
    public int getCardQueueDepth() {
        return cardQueueDepth.get();
    }

    /**
     * Gets the current set queue depth (for programmatic access).
     */
    public int getSetQueueDepth() {
        return setQueueDepth.get();
    }
}
