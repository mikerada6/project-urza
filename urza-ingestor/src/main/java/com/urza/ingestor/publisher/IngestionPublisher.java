package com.urza.ingestor.publisher;

import com.urza.common.constants.RabbitConstants;
import com.urza.common.dto.CardMessage;
import com.urza.common.dto.PriceUpdateMessage;
import com.urza.common.dto.SetMessage;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

/**
 * Publisher service for broadcasting Scryfall data to RabbitMQ.
 * Handles sets, cards, and price updates.
 */
@Slf4j
@Service
public class IngestionPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final Counter setCounter;
    private final Counter cardCounter;
    private final Counter priceUpdateCounter;

    public IngestionPublisher(RabbitTemplate rabbitTemplate, MeterRegistry meterRegistry) {
        this.rabbitTemplate = rabbitTemplate;

        this.setCounter = Counter.builder("urza.ingest.published.sets")
                .description("Total set messages published")
                .register(meterRegistry);

        this.cardCounter = Counter.builder("urza.ingest.published.cards")
                .description("Total card messages published")
                .register(meterRegistry);

        this.priceUpdateCounter = Counter.builder("urza.ingest.published.prices")
                .description("Total price update messages published")
                .register(meterRegistry);
    }

    /**
     * Publishes set message to Catalog for processing.
     */
    public void publishSet(SetMessage message) {
        try {
            rabbitTemplate.convertAndSend(
                    RabbitConstants.INGEST_EXCHANGE,
                    RabbitConstants.ROUTING_KEY_SET_FOUND,
                    message
            );
            setCounter.increment();
            log.debug("Published set: {} ({})", message.getName(), message.getCode());
        } catch (Exception e) {
            log.error("Failed to publish set: {}", message.getCode(), e);
            throw e;
        }
    }

    /**
     * Publishes normalized card message to Catalog.
     */
    public void publishCard(CardMessage message) {
        try {
            rabbitTemplate.convertAndSend(
                    RabbitConstants.INGEST_EXCHANGE,
                    RabbitConstants.ROUTING_KEY_CARD_FOUND,
                    message
            );
            cardCounter.increment();
            log.debug("Published card: {}", message.getName());
        } catch (Exception e) {
            log.error("Failed to publish card: {}", message.getName(), e);
            throw e;
        }
    }

    /**
     * Publishes price update to Market (for history) and Collection (for valuation cache).
     */
    public void publishPriceUpdate(PriceUpdateMessage message) {
        try {
            rabbitTemplate.convertAndSend(
                    RabbitConstants.INGEST_EXCHANGE,
                    RabbitConstants.ROUTING_KEY_PRICE_UPDATE,
                    message
            );
            priceUpdateCounter.increment();
            log.debug("Published price update for card: {}", message.getPrintingId());
        } catch (Exception e) {
            log.error("Failed to publish price update: {}", message.getPrintingId(), e);
            throw e;
        }
    }
}
