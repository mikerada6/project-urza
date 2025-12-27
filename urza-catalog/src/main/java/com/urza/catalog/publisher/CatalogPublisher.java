package com.urza.catalog.publisher;

import com.urza.common.constants.RabbitConstants;
import com.urza.common.dto.CardRegisteredMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes events from Catalog service.
 * Primary event: set.processed (tells Ingestor that a set was saved)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CatalogPublisher {

    private final RabbitTemplate rabbitTemplate;

    /**
     * Publishes set.processed event to notify Ingestor that set processing is complete.
     * Payload is just the set code (String).
     */
    public void publishSetProcessed(String setCode) {
        try {
            log.debug("Publishing set.processed: exchange={}, routingKey={}, setCode={}",
                    RabbitConstants.CATALOG_EXCHANGE,
                    RabbitConstants.ROUTING_KEY_SET_PROCESSED,
                    setCode);

            rabbitTemplate.convertAndSend(
                    RabbitConstants.CATALOG_EXCHANGE,
                    RabbitConstants.ROUTING_KEY_SET_PROCESSED,
                    setCode
            );

            log.debug("Successfully published set.processed for set: {}", setCode);
        } catch (Exception e) {
            log.error("Failed to publish set.processed for set: {}", setCode, e);
            throw new RuntimeException("Failed to publish set.processed event", e);
        }
    }

    /**
     * Publishes card.registered event (for Market and Collection services).
     * Sends comprehensive card reference data for populating denormalized caches.
     */
    public void publishCardRegistered(String printingId, String oracleId, String cardName,
                                       String setCode, String setName, String collectorNumber, String rarity) {
        try {
            CardRegisteredMessage message = CardRegisteredMessage.builder()
                    .printingId(printingId)
                    .oracleId(oracleId)
                    .cardName(cardName)
                    .setCode(setCode)
                    .setName(setName)
                    .collectorNumber(collectorNumber)
                    .rarity(rarity)
                    .build();

            rabbitTemplate.convertAndSend(
                    RabbitConstants.CATALOG_EXCHANGE,
                    RabbitConstants.ROUTING_KEY_CARD_REGISTERED,
                    message
            );
            log.debug("Published card.registered for card: {} ({}/{}) - {}", cardName, setCode, collectorNumber, rarity);
        } catch (Exception e) {
            log.error("Failed to publish card.registered for card: {}", printingId, e);
            // Don't throw - this is non-critical
        }
    }
}
