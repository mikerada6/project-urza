package com.urza.catalog.service;

import com.urza.catalog.entity.MagicSet;
import com.urza.catalog.publisher.CatalogPublisher;
import com.urza.catalog.repository.MagicSetRepository;
import com.urza.catalog.util.HashUtil;
import com.urza.common.dto.SetMessage;
import com.urza.common.enums.base.EnumLookupService;
import com.urza.common.enums.system.SetType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Processes set messages from Ingestor.
 * Handles content hash deduplication and publishes set.processed events.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SetProcessor {

    private final MagicSetRepository setRepository;
    private final EnumLookupService enumLookupService;
    private final CatalogPublisher publisher;

    /**
     * Processes a SetMessage from the ingestor.
     * Uses content hash for deduplication - only updates if changed.
     * Publishing happens AFTER transaction commits via @TransactionalEventListener pattern would be ideal,
     * but for now we publish within the transaction and rely on RabbitMQ's transaction support.
     */
    @Transactional
    public void processSet(SetMessage message) {
        String setCode = message.getCode();
        try {
            log.debug("Processing set: {} ({})", message.getName(), setCode);

            // Calculate content hash
            String newHash = HashUtil.calculateSetHash(message);

            // Check if set exists and if content changed
            Optional<String> existingHash = setRepository.findContentHashByCode(setCode);

            if (existingHash.isPresent() && existingHash.get().equals(newHash)) {
                log.debug("Set {} unchanged (hash match), skipping update", setCode);
                // Still publish set.processed even if skipped (already in DB = processed)
                publishSetProcessedSafely(setCode);
                return;
            }

            // Load existing or build new entity
            UUID setId = UUID.fromString(message.getId());
            MagicSet set = setRepository.findById(setId)
                    .map(existingSet -> updateSetEntity(existingSet, message, newHash))
                    .orElseGet(() -> buildSetEntity(message, newHash));

            // Save (will only trigger updated_at if actually changed)
            setRepository.save(set);

            log.debug("Saved set: {} ({})", set.getName(), setCode);

            // Publish set.processed event
            publishSetProcessedSafely(setCode);

        } catch (Exception e) {
            log.error("Failed to process set: {}", setCode, e);
            throw new RuntimeException("Failed to process set: " + setCode, e);
        }
    }

    /**
     * Builds new MagicSet entity from message.
     */
    private MagicSet buildSetEntity(SetMessage message, String contentHash) {
        SetType setType = enumLookupService.fromScryfall(SetType.class, message.getSetType());

        return MagicSet.builder()
                .id(UUID.fromString(message.getId()))
                .code(message.getCode())
                .mtgoCode(message.getMtgoCode())
                .arenaCode(message.getArenaCode())
                .tcgplayerId(message.getTcgplayerId())
                .name(message.getName())
                .setType(setType)
                .releasedAt(message.getReleasedAt())
                .blockCode(message.getBlockCode())
                .blockName(message.getBlockName())
                .parentSetCode(message.getParentSetCode())
                .cardCount(message.getCardCount())
                .printedSize(message.getPrintedSize())
                .isDigital(message.getDigital())
                .isFoilOnly(message.getFoilOnly())
                .isNonfoilOnly(message.getNonfoilOnly())
                .scryfallUri(message.getScryfallUri())
                .apiUri(message.getUri())
                .iconSvgUri(message.getIconSvgUri())
                .searchUri(message.getSearchUri())
                .contentHash(contentHash)
                .build();
    }

    /**
     * Updates existing MagicSet entity from message.
     */
    private MagicSet updateSetEntity(MagicSet existingSet, SetMessage message, String contentHash) {
        SetType setType = enumLookupService.fromScryfall(SetType.class, message.getSetType());

        existingSet.setCode(message.getCode());
        existingSet.setMtgoCode(message.getMtgoCode());
        existingSet.setArenaCode(message.getArenaCode());
        existingSet.setTcgplayerId(message.getTcgplayerId());
        existingSet.setName(message.getName());
        existingSet.setSetType(setType);
        existingSet.setReleasedAt(message.getReleasedAt());
        existingSet.setBlockCode(message.getBlockCode());
        existingSet.setBlockName(message.getBlockName());
        existingSet.setParentSetCode(message.getParentSetCode());
        existingSet.setCardCount(message.getCardCount());
        existingSet.setPrintedSize(message.getPrintedSize());
        existingSet.setIsDigital(message.getDigital());
        existingSet.setIsFoilOnly(message.getFoilOnly());
        existingSet.setIsNonfoilOnly(message.getNonfoilOnly());
        existingSet.setScryfallUri(message.getScryfallUri());
        existingSet.setApiUri(message.getUri());
        existingSet.setIconSvgUri(message.getIconSvgUri());
        existingSet.setSearchUri(message.getSearchUri());
        existingSet.setContentHash(contentHash);

        return existingSet;
    }

    /**
     * Publishes set.processed event with error handling.
     * Failures to publish don't fail the transaction - we log and continue.
     */
    private void publishSetProcessedSafely(String setCode) {
        try {
            publisher.publishSetProcessed(setCode);
            log.debug("Published set.processed for: {}", setCode);
        } catch (Exception e) {
            // Don't fail the transaction if publishing fails - just log it
            log.error("Failed to publish set.processed for {}, counter may be incorrect!", setCode, e);
        }
    }
}
