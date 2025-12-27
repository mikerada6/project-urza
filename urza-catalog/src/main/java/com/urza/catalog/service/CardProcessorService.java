package com.urza.catalog.service;

import com.urza.catalog.entity.*;
import com.urza.catalog.publisher.CatalogPublisher;
import com.urza.catalog.repository.CardPrintingRepository;
import com.urza.catalog.repository.CardRepository;
import com.urza.catalog.repository.MagicSetRepository;
import com.urza.catalog.util.ColorSortUtil;
import com.urza.catalog.util.HashUtil;
import com.urza.common.dto.CardMessage;
import com.urza.common.enums.base.EnumLookupService;
import com.urza.common.enums.card.*;
import com.urza.common.enums.printing.*;
import com.urza.common.enums.system.Game;
import com.urza.common.enums.system.Language;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Processes card messages from Ingestor using cache-first strategy.
 *
 * Processing flow:
 * 1. Check cache for card hash
 * 2. If not cached, check database
 * 3. If new or changed, update database + cache + publish event
 * 4. Process card faces (child data)
 * 5. Process printing (same cache-first strategy)
 * 6. Process images (same cache-first strategy)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CardProcessorService {

    private final CardRepository cardRepository;
    private final CardPrintingRepository printingRepository;
    private final MagicSetRepository magicSetRepository;
    private final HashCacheService hashCache;
    private final EnumLookupService enumLookup;
    private final CatalogPublisher publisher;
    private final EntityManager entityManager;

    @org.springframework.beans.factory.annotation.Value("${urza.catalog.log-card-changes:true}")
    private boolean logCardChanges;

    /**
     * Processes a complete card message.
     * Returns true if card was new or updated (for metrics).
     */
    @Transactional
    public boolean processCard(CardMessage message) {
        try {
            log.debug("Processing card: {} (oracle_id: {})", message.getName(), message.getOracleId());

            // Step 1: Process Card (oracle data)
            boolean cardWasNewOrUpdated = processCardCore(message);

            // Step 2: Process Card Faces
            processCardFaces(message);

            // Step 3: Process Card Printing
            boolean printingWasNewOrUpdated = processCardPrinting(message);

            // Step 4: Process Images
            processCardImages(message);

            // If card or printing was new/updated, publish event
            if (cardWasNewOrUpdated) {
                // Look up set name for denormalized cache
                String setCode = message.getPrinting().getSetCode();
                String setName = magicSetRepository.findNameByCode(setCode)
                        .orElse("Unknown Set");

                publisher.publishCardRegistered(
                        message.getPrinting().getPrintingId(),
                        message.getOracleId(),
                        message.getName(),
                        setCode,
                        setName,
                        message.getPrinting().getCollectorNumber(),
                        message.getPrinting().getRarity()
                );
                log.debug("Published card.registered for: {} ({}/{}) - {}",
                        message.getName(),
                        setCode,
                        message.getPrinting().getCollectorNumber(),
                        message.getPrinting().getRarity());
            }

            return cardWasNewOrUpdated || printingWasNewOrUpdated;

        } catch (Exception e) {
            log.error("Failed to process card: {} ({})", message.getName(), message.getOracleId(), e);
            throw new RuntimeException("Failed to process card: " + message.getOracleId(), e);
        }
    }

    /**
     * Step 1: Process card core data with cache-first lookup and timestamp checking.
     */
    private boolean processCardCore(CardMessage message) {
        UUID oracleId = UUID.fromString(message.getOracleId());

        // Calculate new hash
        String newHash = HashUtil.calculateCardHash(message);

        // Check cache first
        String cachedHash = hashCache.getCardHash(oracleId);
        if (cachedHash != null && cachedHash.equals(newHash)) {
            log.debug("Card {} unchanged (cache hit, hash match)", oracleId);
            return false;
        }

        // Not in cache or hash different - check database
        Optional<String> dbHash = cardRepository.findContentHashByOracleId(oracleId);

        if (dbHash.isPresent()) {
            // Check timestamp - don't overwrite fresh data with stale
            Optional<java.time.LocalDateTime> dbTimestamp = cardRepository.findDataTimestampByOracleId(oracleId);
            if (dbTimestamp.isPresent() && message.getFileTimestamp() != null) {
                if (!message.getFileTimestamp().isAfter(dbTimestamp.get())) {
                    log.debug("Card {} - skipping stale data (incoming: {}, existing: {})",
                            oracleId, message.getFileTimestamp(), dbTimestamp.get());
                    hashCache.putCardHash(oracleId, dbHash.get());  // Cache the existing hash
                    return false;
                }
            }

            // If hash matches (and timestamp is newer or missing), skip update
            if (dbHash.get().equals(newHash)) {
                hashCache.putCardHash(oracleId, newHash);
                log.debug("Card {} unchanged (cache miss, DB hit, hash match)", oracleId);
                return false;
            }
        }

        // New or changed - load existing or build new entity
        boolean isNew = !dbHash.isPresent();
        String oldHash = dbHash.orElse(null);

        Card card = cardRepository.findById(oracleId)
                .map(existingCard -> updateCardEntity(existingCard, message, newHash))
                .orElseGet(() -> buildCardEntity(message, newHash));

        cardRepository.save(card);

        // Update cache
        hashCache.putCardHash(oracleId, newHash);

        // Log card changes at INFO level (rare in production, significant when they occur)
        // Can be disabled via urza.catalog.log-card-changes=false for bulk operations
        if (logCardChanges) {
            if (isNew) {
                log.info("NEW card: {} ({})", card.getName(), oracleId);
            } else {
                log.info("UPDATED card: {} ({}) - oracle data changed", card.getName(), oracleId);
            }
        }
        return true;
    }

    /**
     * Step 2: Process card faces (always update/insert).
     */
    private void processCardFaces(CardMessage message) {
        // Card faces are child data - handled by cascade
        // They're built as part of the Card entity in buildCardEntity()
        log.debug("Processed {} faces for card {}",
                message.getFaces() != null ? message.getFaces().size() : 0,
                message.getOracleId());
    }

    /**
     * Step 3: Process card printing with cache-first lookup and timestamp checking.
     */
    private boolean processCardPrinting(CardMessage message) {
        UUID printingId = UUID.fromString(message.getPrinting().getPrintingId());
        UUID oracleId = UUID.fromString(message.getOracleId());

        // Calculate new hash
        String newHash = HashUtil.calculatePrintingHash(message);

        // Check cache first
        String cachedHash = hashCache.getPrintingHash(printingId);
        if (cachedHash != null && cachedHash.equals(newHash)) {
            log.debug("Printing {} unchanged (cache hit, hash match)", printingId);
            return false;
        }

        // Not in cache or hash different - check database
        Optional<String> dbHash = printingRepository.findContentHashById(printingId);

        if (dbHash.isPresent()) {
            // Check timestamp - don't overwrite fresh data with stale
            Optional<java.time.LocalDateTime> dbTimestamp = printingRepository.findDataTimestampById(printingId);
            if (dbTimestamp.isPresent() && message.getFileTimestamp() != null) {
                if (!message.getFileTimestamp().isAfter(dbTimestamp.get())) {
                    log.debug("Printing {} - skipping stale data (incoming: {}, existing: {})",
                            printingId, message.getFileTimestamp(), dbTimestamp.get());
                    hashCache.putPrintingHash(printingId, dbHash.get());  // Cache the existing hash
                    return false;
                }
            }

            // If hash matches (and timestamp is newer or missing), skip update
            if (dbHash.get().equals(newHash)) {
                hashCache.putPrintingHash(printingId, newHash);
                log.debug("Printing {} unchanged (cache miss, DB hit, hash match)", printingId);
                return false;
            }
        }

        // New or changed - load existing or build new entity
        boolean isNew = !dbHash.isPresent();
        String oldHash = dbHash.orElse(null);

        CardPrinting printing = printingRepository.findById(printingId)
                .map(existingPrinting -> updatePrintingEntity(existingPrinting, message, oracleId, newHash))
                .orElseGet(() -> buildPrintingEntity(message, printingId, oracleId, newHash));

        printingRepository.save(printing);

        // Update cache
        hashCache.putPrintingHash(printingId, newHash);

        // Log printing changes at DEBUG level (can be verbose during bulk operations)
        if (logCardChanges && log.isDebugEnabled()) {
            if (isNew) {
                log.debug("NEW printing: {} ({}) for card {}",
                        message.getPrinting().getSetCode(),
                        printingId,
                        message.getName());
            } else {
                log.debug("UPDATED printing: {} ({}) for card {}",
                        message.getPrinting().getSetCode(),
                        printingId,
                        message.getName());
            }
        }
        return true;
    }

    /**
     * Step 4: Process card images (always update/insert).
     */
    private void processCardImages(CardMessage message) {
        // Images are child data of printing - handled by cascade
        // They're built as part of the CardPrinting entity in buildPrintingEntity()
        log.debug("Processed {} images for printing {}",
                message.getImages() != null ? message.getImages().size() : 0,
                message.getPrinting().getPrintingId());
    }

    /**
     * Builds Card entity from message.
     */
    private Card buildCardEntity(CardMessage message, String contentHash) {
        UUID oracleId = UUID.fromString(message.getOracleId());

        // Convert enums
        Layout layout = enumLookup.fromScryfall(Layout.class, message.getLayout());
        CardCategory category = enumLookup.fromScryfall(CardCategory.class, message.getCategory());

        String[] colorIdentity = message.getColorIdentity() != null
                ? message.getColorIdentity().toArray(new String[0])
                : new String[0];

        String[] colorIndicator = message.getColorIndicator() != null
                ? message.getColorIndicator().toArray(new String[0])
                : new String[0];

        // Compute color sort order for WUBRG sorting
        int colorSortOrder = ColorSortUtil.computeColorSortOrder(colorIdentity, category);

        // Build card entity
        Card card = Card.builder()
                .oracleId(oracleId)
                .name(message.getName())
                .layout(layout)
                .category(category)
                .manaValue(message.getManaValue())
                .colorIdentity(colorIdentity)
                .colorIndicator(colorIndicator)
                .isReserved(message.getReserved() != null ? message.getReserved() : false)
                .colorSortOrder(colorSortOrder)
                .contentHash(contentHash)
                .dataTimestamp(message.getFileTimestamp())
                .faces(new ArrayList<>())
                .legalities(new ArrayList<>())
                .build();

        // Build faces if present
        if (message.getFaces() != null && !message.getFaces().isEmpty()) {
            List<CardFace> faces = message.getFaces().stream()
                    .map(faceData -> buildCardFaceEntity(faceData, card))
                    .collect(Collectors.toList());
            card.setFaces(faces);
        }

        return card;
    }

    /**
     * Updates existing Card entity from message.
     */
    private Card updateCardEntity(Card existingCard, CardMessage message, String contentHash) {
        // Convert enums
        Layout layout = enumLookup.fromScryfall(Layout.class, message.getLayout());
        CardCategory category = enumLookup.fromScryfall(CardCategory.class, message.getCategory());

        String[] colorIdentity = message.getColorIdentity() != null
                ? message.getColorIdentity().toArray(new String[0])
                : new String[0];

        String[] colorIndicator = message.getColorIndicator() != null
                ? message.getColorIndicator().toArray(new String[0])
                : new String[0];

        // Compute color sort order for WUBRG sorting
        int colorSortOrder = ColorSortUtil.computeColorSortOrder(colorIdentity, category);

        // Update fields
        existingCard.setName(message.getName());
        existingCard.setLayout(layout);
        existingCard.setCategory(category);
        existingCard.setManaValue(message.getManaValue());
        existingCard.setColorIdentity(colorIdentity);
        existingCard.setColorIndicator(colorIndicator);
        existingCard.setIsReserved(message.getReserved() != null ? message.getReserved() : false);
        existingCard.setColorSortOrder(colorSortOrder);
        existingCard.setContentHash(contentHash);
        existingCard.setDataTimestamp(message.getFileTimestamp());

        // Replace faces - clear old ones (triggers orphanRemoval) and add new ones
        existingCard.getFaces().clear();
        // Flush to ensure orphaned faces are deleted before inserting new ones
        // This prevents unique constraint violations on (oracle_id, face_index)
        entityManager.flush();

        if (message.getFaces() != null && !message.getFaces().isEmpty()) {
            List<CardFace> newFaces = message.getFaces().stream()
                    .map(faceData -> buildCardFaceEntity(faceData, existingCard))
                    .collect(Collectors.toList());
            existingCard.getFaces().addAll(newFaces);
        }

        return existingCard;
    }

    /**
     * Builds CardFace entity from face data (oracle data only).
     */
    private CardFace buildCardFaceEntity(CardMessage.CardFaceData faceData, Card card) {
        String[] colors = faceData.getColors() != null
                ? faceData.getColors().toArray(new String[0])
                : new String[0];

        return CardFace.builder()
                .card(card)
                .faceIndex(faceData.getFaceIndex())
                .name(faceData.getName())
                .manaCost(faceData.getManaCost())
                .typeLine(faceData.getTypeLine())
                .oracleText(faceData.getOracleText())
                .power(faceData.getPower())
                .toughness(faceData.getToughness())
                .loyalty(faceData.getLoyalty())
                .defense(faceData.getDefense())
                .colors(colors)
                .keywords(faceData.getKeywords() != null ? faceData.getKeywords() : new ArrayList<>())
                .supertypes(faceData.getSupertypes() != null ? faceData.getSupertypes() : new ArrayList<>())
                .types(faceData.getTypes() != null ? faceData.getTypes() : new ArrayList<>())
                .subtypes(faceData.getSubtypes() != null ? faceData.getSubtypes() : new ArrayList<>())
                .build();
    }

    /**
     * Builds CardPrintingFace entity from face data (printing-specific data).
     */
    private CardPrintingFace buildCardPrintingFaceEntity(CardMessage.CardFaceData faceData, CardPrinting printing) {
        return CardPrintingFace.builder()
                .cardPrinting(printing)
                .faceIndex(faceData.getFaceIndex())
                .flavorText(faceData.getFlavorText())
                .watermark(faceData.getWatermark())
                .artist(faceData.getArtist())
                .illustrationId(faceData.getIllustrationId() != null ? UUID.fromString(faceData.getIllustrationId()) : null)
                .build();
    }

    /**
     * Builds CardPrinting entity from message.
     */
    private CardPrinting buildPrintingEntity(CardMessage message, UUID printingId, UUID oracleId, String contentHash) {
        CardMessage.CardPrintingData printingData = message.getPrinting();

        // Convert enums
        Rarity rarity = enumLookup.fromScryfall(Rarity.class, printingData.getRarity());
        Language lang = enumLookup.fromScryfall(Language.class, printingData.getLang());
        BorderColor borderColor = enumLookup.fromScryfall(BorderColor.class, printingData.getBorderColor());
        Frame frame = enumLookup.fromScryfall(Frame.class, printingData.getFrame());

        // Security stamp is nullable - only convert if present
        SecurityStamp securityStamp = printingData.getSecurityStamp() != null && !printingData.getSecurityStamp().isBlank()
                ? enumLookup.fromScryfall(SecurityStamp.class, printingData.getSecurityStamp())
                : null;

        String[] finishes = printingData.getFinishes() != null
                ? printingData.getFinishes().toArray(new String[0])
                : new String[0];

        String[] games = printingData.getGames() != null
                ? printingData.getGames().toArray(new String[0])
                : new String[0];

        String[] promoTypes = printingData.getPromoTypes() != null
                ? printingData.getPromoTypes().toArray(new String[0])
                : new String[0];

        String[] frameEffects = printingData.getFrameEffects() != null
                ? printingData.getFrameEffects().toArray(new String[0])
                : new String[0];

        Integer[] attractionLights = printingData.getAttractionLights() != null
                ? printingData.getAttractionLights().toArray(new Integer[0])
                : new Integer[0];

        // Build printing entity
        CardPrinting printing = CardPrinting.builder()
                .id(printingId)
                .card(cardRepository.getReferenceById(oracleId))  // Use reference to avoid loading full card
                .setCode(printingData.getSetCode())
                .collectorNumber(printingData.getCollectorNumber())
                .rarity(rarity)
                .flavorName(printingData.getFlavorName())
                .lang(lang)
                .borderColor(borderColor)
                .frame(frame)
                .securityStamp(securityStamp)
                .finishes(finishes)
                .games(games)
                .promoTypes(promoTypes)
                .frameEffects(frameEffects)
                .attractionLights(attractionLights)
                .variationOf(printingData.getVariationOf() != null ? UUID.fromString(printingData.getVariationOf()) : null)
                .isFullArt(printingData.getFullArt() != null ? printingData.getFullArt() : false)
                .isTextless(printingData.getTextless() != null ? printingData.getTextless() : false)
                .isPromo(printingData.getPromo() != null ? printingData.getPromo() : false)
                .isReprint(printingData.getReprint() != null ? printingData.getReprint() : false)
                .isOversized(printingData.getOversized() != null ? printingData.getOversized() : false)
                .contentHash(contentHash)
                .dataTimestamp(message.getFileTimestamp())
                .images(new ArrayList<>())
                .printingFaces(new ArrayList<>())
                .build();

        // Build printing-specific face data if present
        if (message.getFaces() != null && !message.getFaces().isEmpty()) {
            List<CardPrintingFace> printingFaces = message.getFaces().stream()
                    .map(faceData -> buildCardPrintingFaceEntity(faceData, printing))
                    .collect(Collectors.toList());
            printing.setPrintingFaces(printingFaces);
        }

        // Build images if present
        if (message.getImages() != null && !message.getImages().isEmpty()) {
            List<CardImage> images = message.getImages().stream()
                    .map(imageData -> buildCardImageEntity(imageData, printing))
                    .collect(Collectors.toList());
            printing.setImages(images);
        }

        return printing;
    }

    /**
     * Updates existing CardPrinting entity from message.
     */
    private CardPrinting updatePrintingEntity(CardPrinting existingPrinting, CardMessage message, UUID oracleId, String contentHash) {
        CardMessage.CardPrintingData printingData = message.getPrinting();

        // Convert enums
        Rarity rarity = enumLookup.fromScryfall(Rarity.class, printingData.getRarity());
        Language lang = enumLookup.fromScryfall(Language.class, printingData.getLang());
        BorderColor borderColor = enumLookup.fromScryfall(BorderColor.class, printingData.getBorderColor());
        Frame frame = enumLookup.fromScryfall(Frame.class, printingData.getFrame());

        // Security stamp is nullable - only convert if present
        SecurityStamp securityStamp = printingData.getSecurityStamp() != null && !printingData.getSecurityStamp().isBlank()
                ? enumLookup.fromScryfall(SecurityStamp.class, printingData.getSecurityStamp())
                : null;

        String[] finishes = printingData.getFinishes() != null
                ? printingData.getFinishes().toArray(new String[0])
                : new String[0];

        String[] games = printingData.getGames() != null
                ? printingData.getGames().toArray(new String[0])
                : new String[0];

        String[] promoTypes = printingData.getPromoTypes() != null
                ? printingData.getPromoTypes().toArray(new String[0])
                : new String[0];

        String[] frameEffects = printingData.getFrameEffects() != null
                ? printingData.getFrameEffects().toArray(new String[0])
                : new String[0];

        Integer[] attractionLights = printingData.getAttractionLights() != null
                ? printingData.getAttractionLights().toArray(new Integer[0])
                : new Integer[0];

        // Update fields
        existingPrinting.setCard(cardRepository.getReferenceById(oracleId));
        existingPrinting.setSetCode(printingData.getSetCode());
        existingPrinting.setCollectorNumber(printingData.getCollectorNumber());
        existingPrinting.setRarity(rarity);
        existingPrinting.setFlavorName(printingData.getFlavorName());
        existingPrinting.setLang(lang);
        existingPrinting.setBorderColor(borderColor);
        existingPrinting.setFrame(frame);
        existingPrinting.setSecurityStamp(securityStamp);
        existingPrinting.setFinishes(finishes);
        existingPrinting.setGames(games);
        existingPrinting.setPromoTypes(promoTypes);
        existingPrinting.setFrameEffects(frameEffects);
        existingPrinting.setAttractionLights(attractionLights);
        existingPrinting.setVariationOf(printingData.getVariationOf() != null ? UUID.fromString(printingData.getVariationOf()) : null);
        existingPrinting.setIsFullArt(printingData.getFullArt() != null ? printingData.getFullArt() : false);
        existingPrinting.setIsTextless(printingData.getTextless() != null ? printingData.getTextless() : false);
        existingPrinting.setIsPromo(printingData.getPromo() != null ? printingData.getPromo() : false);
        existingPrinting.setIsReprint(printingData.getReprint() != null ? printingData.getReprint() : false);
        existingPrinting.setIsOversized(printingData.getOversized() != null ? printingData.getOversized() : false);
        existingPrinting.setContentHash(contentHash);
        existingPrinting.setDataTimestamp(message.getFileTimestamp());

        // Replace printing faces - clear old ones (triggers orphanRemoval) and add new ones
        existingPrinting.getPrintingFaces().clear();
        // Flush to ensure orphaned printing faces are deleted before inserting new ones
        entityManager.flush();

        if (message.getFaces() != null && !message.getFaces().isEmpty()) {
            List<CardPrintingFace> newPrintingFaces = message.getFaces().stream()
                    .map(faceData -> buildCardPrintingFaceEntity(faceData, existingPrinting))
                    .collect(Collectors.toList());
            existingPrinting.getPrintingFaces().addAll(newPrintingFaces);
        }

        // Replace images - clear old ones (triggers orphanRemoval) and add new ones
        existingPrinting.getImages().clear();
        // Flush to ensure orphaned images are deleted before inserting new ones
        entityManager.flush();

        if (message.getImages() != null && !message.getImages().isEmpty()) {
            List<CardImage> newImages = message.getImages().stream()
                    .map(imageData -> buildCardImageEntity(imageData, existingPrinting))
                    .collect(Collectors.toList());
            existingPrinting.getImages().addAll(newImages);
        }

        return existingPrinting;
    }

    /**
     * Builds CardImage entity from image data.
     * Initial status is PENDING - ready to be downloaded when requested via API.
     */
    private CardImage buildCardImageEntity(CardMessage.CardImageData imageData, CardPrinting printing) {
        ImageFormat imageFormat = enumLookup.fromScryfall(ImageFormat.class, imageData.getImageFormat());

        return CardImage.builder()
                .cardPrinting(printing)
                .faceIndex(imageData.getFaceIndex() != null ? imageData.getFaceIndex() : 0)
                .imageType(imageFormat)
                .remoteUrl(imageData.getImageUrl())
                .status(ImageStatus.PENDING)  // Ready for download-on-demand
                .build();
    }
}
