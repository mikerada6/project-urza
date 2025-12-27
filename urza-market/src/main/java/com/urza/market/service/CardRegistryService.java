package com.urza.market.service;

import com.urza.common.dto.CardRegisteredMessage;
import com.urza.common.enums.base.EnumLookupService;
import com.urza.common.enums.card.Rarity;
import com.urza.market.entity.CardRegistry;
import com.urza.market.repository.CardRegistryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Manages the card registry (denormalized cache from Catalog).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CardRegistryService {

    private final CardRegistryRepository cardRegistryRepository;
    private final EnumLookupService enumLookupService;

    /**
     * Registers a card from CardRegisteredMessage event.
     */
    @Transactional
    public void registerCard(CardRegisteredMessage message) {
        registerCard(
                UUID.fromString(message.getPrintingId()),
                UUID.fromString(message.getOracleId()),
                message.getCardName(),
                message.getSetCode(),
                message.getSetName(),
                message.getCollectorNumber(),
                message.getRarity()
        );
    }

    /**
     * Registers a card from card.registered event.
     * Payload contains comprehensive card information for denormalized caching.
     *
     * Note: This method handles both new registrations and updates.
     * If card was opportunistically registered by price.update (with "Unknown" values),
     * this will update it with the full data from Catalog.
     */
    @Transactional
    public void registerCard(UUID printingId, UUID oracleId, String cardName,
                              String setCode, String setName, String collectorNumber, String rarity) {
        // Load existing or create new
        CardRegistry registry = cardRegistryRepository.findById(printingId)
                .orElse(CardRegistry.builder()
                        .printingId(printingId)
                        .build());

        // Convert rarity string to enum
        Rarity rarityEnum = enumLookupService.fromScryfall(Rarity.class, rarity);

        // Update all fields (handles both new and update cases)
        registry.setOracleId(oracleId);
        registry.setCardName(cardName);
        registry.setSetCode(setCode);
        registry.setSetName(setName);
        registry.setCollectorNumber(collectorNumber);
        registry.setRarity(rarityEnum);

        cardRegistryRepository.save(registry);

        log.debug("Registered card: {} ({}/{}) - {}", cardName, setCode, collectorNumber, rarity);
    }
}
