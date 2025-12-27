package com.urza.market.listener;

import com.urza.common.constants.RabbitConstants;
import com.urza.common.dto.CardRegisteredMessage;
import com.urza.market.service.CardRegistryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Listens for card.registered events from Catalog.
 * Populates the denormalized card registry for fast price lookups.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CardRegisteredListener {

    private final CardRegistryService cardRegistryService;

    /**
     * Handles card.registered event.
     * Receives full card reference data from Catalog.
     */
    @RabbitListener(queues = RabbitConstants.QUEUE_CARD_REGISTERED_MARKET)
    public void handleCardRegistered(CardRegisteredMessage message) {
        log.debug("Received card.registered event for: {} ({}/{})",
                message.getCardName(), message.getSetCode(), message.getCollectorNumber());

        try {
            // Register the card in the local cache
            cardRegistryService.registerCard(message);

            log.debug("Registered card in cache: {} ({}/{})",
                    message.getCardName(), message.getSetCode(), message.getCollectorNumber());

        } catch (Exception e) {
            log.error("Error processing card.registered for: {} ({}/{})",
                    message.getCardName(), message.getSetCode(), message.getCollectorNumber(), e);
            // In production, send to DLQ
            throw e;
        }
    }
}
