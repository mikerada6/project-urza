package com.urza.market.listener;

import com.urza.common.constants.RabbitConstants;
import com.urza.common.dto.PriceUpdateMessage;
import com.urza.market.service.PriceService;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Listens for price.update messages from Ingestor.
 *
 * BATCH PROCESSING MODE (Default):
 * - Uses batchListenerFactory to process messages in batches (default: 500)
 * - Reduces 300k+ individual transactions to ~600 batch transactions
 * - 5-10x throughput improvement for bulk ingestion
 * - Robust error handling: one bad message doesn't fail entire batch
 *
 * Processing workflow:
 * 1. Validate each message individually (bad messages logged, not failed)
 * 2. Batch registry lookup for all cards
 * 3. Batch INSERT for missing cards (opportunistic registration)
 * 4. Batch INSERT for all price history records (JDBC batch)
 * 5. Batch UPDATE for latest prices (if enabled)
 *
 * Metrics tracked:
 * - urza.market.batch.processed (batches completed)
 * - urza.market.batch.errors (batches with failures)
 * - urza.market.batch.message.errors (individual message failures)
 * - urza.market.batch.processing.time (batch processing duration)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PriceUpdateListener {

    private final PriceService priceService;
    private final Tracer tracer;

    /**
     * Batch listener for high-volume price updates.
     * Processes 500 messages per batch (configurable via urza.market.batch.size).
     *
     * Error handling:
     * - Invalid messages are logged and skipped
     * - Valid messages are processed in a single transaction
     * - Batch-level failures are logged and re-thrown for DLQ routing
     */
    @RabbitListener(
            queues = RabbitConstants.QUEUE_PRICE_UPDATE_MARKET,
            containerFactory = "batchListenerFactory"
    )
    public void handlePriceUpdateBatch(List<PriceUpdateMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            log.warn("Received empty batch");
            return;
        }

        // Generate unique batch ID for Loki filtering
        String batchId = UUID.randomUUID().toString().substring(0, 8);

        // Set MDC context for enhanced Loki labels
        MDC.put("batchId", batchId);
        MDC.put("batchSize", String.valueOf(messages.size()));

        // Create a span for this batch processing operation
        Span batchSpan = tracer.nextSpan().name("price-update-batch");

        try (Tracer.SpanInScope ws = tracer.withSpan(batchSpan.start())) {
            // Add batch metadata to span
            batchSpan.tag("batch.id", batchId);
            batchSpan.tag("batch.size", String.valueOf(messages.size()));
            batchSpan.tag("queue", RabbitConstants.QUEUE_PRICE_UPDATE_MARKET);
            batchSpan.tag("service", "urza-market");

            log.info("Received batch of {} price updates", messages.size());

            // Delegate to service for batch processing
            PriceService.BatchProcessingResult result = priceService.processPriceUpdateBatch(messages);

            // Add result metadata to span and MDC
            batchSpan.tag("batch.valid", String.valueOf(result.validMessages));
            batchSpan.tag("batch.invalid", String.valueOf(result.invalidMessages));
            batchSpan.tag("batch.prices_written", String.valueOf(result.pricesWritten));
            batchSpan.tag("batch.success", String.valueOf(result.success));

            MDC.put("validMessages", String.valueOf(result.validMessages));
            MDC.put("pricesWritten", String.valueOf(result.pricesWritten));

            // Log individual message errors (already tracked in metrics)
            if (!result.errors.isEmpty()) {
                log.warn("Batch had {} invalid messages out of {}", result.errors.size(), messages.size());
                if (log.isDebugEnabled()) {
                    result.errors.forEach(error -> log.debug("Invalid message: {}", error));
                }
            }

        } catch (Exception e) {
            batchSpan.tag("error", "true");
            batchSpan.tag("error.message", e.getMessage());
            batchSpan.error(e);

            log.error("CRITICAL: Batch processing failed for {} messages: {}",
                    messages.size(), e.getMessage(), e);
            // Re-throw to trigger DLQ routing
            throw e;
        } finally {
            batchSpan.end();
            // Clean up MDC context
            MDC.remove("batchId");
            MDC.remove("batchSize");
            MDC.remove("validMessages");
            MDC.remove("pricesWritten");
        }
    }

    /**
     * LEGACY: Single-message listener (disabled by default).
     * Only used for debugging or if batch processing is disabled.
     * To enable: comment out batch listener and uncomment this method.
     */
    /*
    @RabbitListener(queues = RabbitConstants.QUEUE_PRICE_UPDATE_MARKET)
    public void handlePriceUpdate(PriceUpdateMessage message) {
        log.debug("Received price.update for printingId: {}", message.getPrintingId());

        try {
            priceService.processPriceUpdate(message);
        } catch (Exception e) {
            log.error("Error processing price.update for printingId: {} ({})",
                    message.getPrintingId(), message.getCardName(), e);
            throw e;
        }
    }
    */
}
