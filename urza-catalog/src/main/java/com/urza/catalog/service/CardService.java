package com.urza.catalog.service;

import com.urza.catalog.dto.*;
import com.urza.catalog.entity.Card;
import com.urza.catalog.entity.CardFace;
import com.urza.catalog.entity.CardImage;
import com.urza.catalog.entity.CardPrinting;
import com.urza.catalog.repository.CardPrintingRepository;
import com.urza.catalog.repository.CardRepository;
import com.urza.catalog.repository.MagicSetRepository;
import com.urza.common.exception.ResourceNotFoundException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service for card-related operations.
 * Handles card search, retrieval, and autocomplete functionality with comprehensive metrics.
 */
@Slf4j
@Service
public class CardService {

    private final CardRepository cardRepository;
    private final CardPrintingRepository cardPrintingRepository;
    private final MagicSetRepository magicSetRepository;
    private final MeterRegistry meterRegistry;
    private final com.urza.catalog.publisher.CatalogPublisher catalogPublisher;

    // Metrics
    private final Counter autocompleteCounter;
    private final Counter cardDetailCounter;
    private final Counter cardSearchCounter;
    private final Counter printingsCounter;
    private final Counter notFoundCounter;
    private final Counter invalidSetCodeCounter;
    private final Counter shortNamesCounter;
    private final Timer autocompleteTimer;
    private final Timer cardDetailTimer;
    private final Timer searchTimer;
    private final Timer printingsTimer;
    private final Timer shortNamesTimer;

    public CardService(CardRepository cardRepository,
                      CardPrintingRepository cardPrintingRepository,
                      MagicSetRepository magicSetRepository,
                      MeterRegistry meterRegistry,
                      com.urza.catalog.publisher.CatalogPublisher catalogPublisher) {
        this.cardRepository = cardRepository;
        this.cardPrintingRepository = cardPrintingRepository;
        this.magicSetRepository = magicSetRepository;
        this.meterRegistry = meterRegistry;
        this.catalogPublisher = catalogPublisher;

        // Initialize counters
        this.autocompleteCounter = Counter.builder("urza.catalog.autocomplete.requests")
                .description("Number of autocomplete requests")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.cardDetailCounter = Counter.builder("urza.catalog.card.detail.requests")
                .description("Number of card detail requests")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.cardSearchCounter = Counter.builder("urza.catalog.card.search.requests")
                .description("Number of card search requests")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.printingsCounter = Counter.builder("urza.catalog.printings.requests")
                .description("Number of printings requests")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.notFoundCounter = Counter.builder("urza.catalog.notfound")
                .description("Number of resource not found errors")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.invalidSetCodeCounter = Counter.builder("urza.catalog.invalid.setcode")
                .description("Number of invalid set code requests")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.shortNamesCounter = Counter.builder("urza.catalog.shortnames.requests")
                .description("Number of short card names requests")
                .tag("service", "catalog")
                .register(meterRegistry);

        // Initialize timers
        this.autocompleteTimer = Timer.builder("urza.catalog.autocomplete.duration")
                .description("Autocomplete request duration")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.cardDetailTimer = Timer.builder("urza.catalog.card.detail.duration")
                .description("Card detail request duration")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.searchTimer = Timer.builder("urza.catalog.card.search.duration")
                .description("Card search request duration")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.printingsTimer = Timer.builder("urza.catalog.printings.duration")
                .description("Printings request duration")
                .tag("service", "catalog")
                .register(meterRegistry);

        this.shortNamesTimer = Timer.builder("urza.catalog.shortnames.duration")
                .description("Short card names request duration")
                .tag("service", "catalog")
                .register(meterRegistry);
    }

    /**
     * Autocomplete search for cards by name.
     * Fast typeahead search with minimal data for dropdown suggestions.
     *
     * @param query Search query (partial card name)
     * @param limit Maximum number of results (default 10, max 50)
     * @return List of card suggestions (oracle ID and name only)
     */
    @Transactional(readOnly = true)
    public List<CardAutocompleteDto> autocomplete(String query, Integer limit) {
        return autocompleteTimer.record(() -> {
            autocompleteCounter.increment();

            // Validate and sanitize inputs
            if (query == null || query.trim().isEmpty()) {
                log.debug("Autocomplete: empty query, returning empty result");
                return List.of();
            }

            // Limit to reasonable range (10 default, 50 max)
            int resultLimit = (limit == null) ? 10 : Math.min(limit, 50);

            log.debug("Autocomplete search: query='{}', limit={}", query, resultLimit);

            List<CardRepository.CardAutocompleteProjection> results =
                    cardRepository.findByNameContainingIgnoreCase(query.trim(), resultLimit);

            // Record result count metric
            meterRegistry.gauge("urza.catalog.autocomplete.results", results.size());

            log.info("Autocomplete completed: query='{}', results={}", query, results.size());

            return results.stream()
                    .map(this::mapToDto)
                    .collect(Collectors.toList());
        });
    }

    /**
     * Get full card details by Oracle ID.
     *
     * @param oracleId The card's Oracle ID
     * @return Card details with all faces
     * @throws ResourceNotFoundException if card is not found
     */
    @Transactional(readOnly = true)
    public CardDetailDto getCardDetail(UUID oracleId) {
        return cardDetailTimer.record(() -> {
            cardDetailCounter.increment();
            log.debug("Fetching card detail for oracle_id={}", oracleId);

            Card card = cardRepository.findByIdWithFaces(oracleId)
                    .orElseThrow(() -> {
                        notFoundCounter.increment();
                        log.warn("Card not found: oracle_id={}", oracleId);
                        return new ResourceNotFoundException(
                                String.format("Card not found with oracle_id: %s", oracleId)
                        );
                    });

            int printingCount = cardRepository.countPrintingsByOracleId(oracleId);

            CardDetailDto dto = mapToDetailDto(card, printingCount);
            log.info("Card detail fetched: oracle_id={}, name='{}', faces={}, printings={}",
                    oracleId, card.getName(), dto.getFaces().size(), printingCount);

            return dto;
        });
    }

    /**
     * Search cards by name with pagination.
     *
     * @param query Search query (partial card name, null/empty = all cards)
     * @param pageable Pagination parameters
     * @return Page of card summaries
     */
    @Transactional(readOnly = true)
    public Page<CardSummaryDto> searchCards(String query, Pageable pageable) {
        return searchTimer.record(() -> {
            cardSearchCounter.increment();
            String sanitizedQuery = (query == null || query.trim().isEmpty()) ? "ALL" : query;
            log.debug("Searching cards: query='{}', page={}, size={}", sanitizedQuery, pageable.getPageNumber(), pageable.getPageSize());

            Page<Card> cards;
            if (query == null || query.trim().isEmpty()) {
                cards = cardRepository.findAllOrdered(pageable);
            } else {
                cards = cardRepository.searchByName(query.trim(), pageable);
            }

            Page<CardSummaryDto> results = cards.map(this::mapToSummaryDto);

            // Record result metrics
            meterRegistry.gauge("urza.catalog.search.results.page", results.getNumberOfElements());

            log.info("Search completed: query='{}', page_results={}, total={}, pages={}",
                    sanitizedQuery, results.getNumberOfElements(), results.getTotalElements(), results.getTotalPages());

            return results;
        });
    }

    /**
     * Get all printings for a card with pagination.
     *
     * @param oracleId The card's Oracle ID
     * @param pageable Pagination parameters
     * @return Page of card printings
     * @throws ResourceNotFoundException if card is not found
     */
    @Transactional(readOnly = true)
    public Page<CardPrintingDto> getCardPrintings(UUID oracleId, Pageable pageable) {
        return printingsTimer.record(() -> {
            printingsCounter.increment();
            log.debug("Fetching printings for oracle_id={}, page={}, size={}",
                    oracleId, pageable.getPageNumber(), pageable.getPageSize());

            // Verify card exists
            if (!cardRepository.existsById(oracleId)) {
                notFoundCounter.increment();
                log.warn("Card not found for printings lookup: oracle_id={}", oracleId);
                throw new ResourceNotFoundException(
                        String.format("Card not found with oracle_id: %s", oracleId)
                );
            }

            Page<CardPrinting> printings = cardPrintingRepository.findByOracleIdWithImages(oracleId, pageable);

            Page<CardPrintingDto> results = printings.map(this::mapToPrintingDto);

            log.info("Printings fetched for oracle_id={}: page_results={}, total={}, pages={}",
                    oracleId, results.getNumberOfElements(), results.getTotalElements(), results.getTotalPages());

            return results;
        });
    }

    /**
     * Get distinct sets for a card.
     * Returns a summary of each set this card has printings in, ordered by release date (newest first).
     *
     * @param oracleId The Oracle ID of the card
     * @return List of set summaries with printing counts
     * @throws ResourceNotFoundException if card is not found
     */
    @Transactional(readOnly = true)
    public List<SetSummaryDto> getSetsForCard(UUID oracleId) {
        return printingsTimer.record(() -> {
            printingsCounter.increment();
            log.debug("Fetching distinct sets for oracle_id={}", oracleId);

            // Verify card exists
            if (!cardRepository.existsById(oracleId)) {
                notFoundCounter.increment();
                log.warn("Card not found for sets lookup: oracle_id={}", oracleId);
                throw new ResourceNotFoundException(
                        String.format("Card not found with oracle_id: %s", oracleId)
                );
            }

            List<CardPrintingRepository.SetProjection> sets =
                cardPrintingRepository.findDistinctSetsByOracleId(oracleId);

            List<SetSummaryDto> results = sets.stream()
                    .map(projection -> SetSummaryDto.builder()
                            .setCode(projection.getSetCode())
                            .setName(projection.getSetName())
                            .symbolUrl("/api/sets/" + projection.getSetCode() + "/symbol")
                            .printingCount(projection.getPrintingCount())
                            .build())
                    .collect(Collectors.toList());

            log.info("Sets fetched for oracle_id={}: total_sets={}", oracleId, results.size());

            return results;
        });
    }

    /**
     * Get a specific printing by printing ID.
     *
     * @param printingId The Scryfall printing ID
     * @return Printing details with images
     * @throws ResourceNotFoundException if printing is not found
     */
    @Transactional(readOnly = true)
    public CardPrintingDto getPrintingById(UUID printingId) {
        return printingsTimer.record(() -> {
            printingsCounter.increment();
            log.debug("Fetching printing detail for printing_id={}", printingId);

            CardPrinting printing = cardPrintingRepository.findByIdWithImages(printingId)
                    .orElseThrow(() -> {
                        notFoundCounter.increment();
                        log.warn("Printing not found: printing_id={}", printingId);
                        return new ResourceNotFoundException(
                                String.format("Printing not found with id: %s", printingId)
                        );
                    });

            CardPrintingDto dto = mapToPrintingDto(printing);
            log.info("Printing detail fetched: printing_id={}, set={}, collector_number={}",
                    printingId, printing.getSetCode(), printing.getCollectorNumber());

            return dto;
        });
    }

    /**
     * Get all printings in a specific set with pagination.
     *
     * @param setCode The Magic set code (e.g., "isd", "lea")
     * @param pageable Pagination parameters
     * @return Page of printings in the set
     * @throws ResourceNotFoundException if set code is not valid
     */
    @Transactional(readOnly = true)
    public Page<CardPrintingDto> getPrintingsBySet(String setCode, Pageable pageable) {
        return printingsTimer.record(() -> {
            printingsCounter.increment();

            String normalizedSetCode = setCode.toLowerCase().trim();
            log.debug("Fetching printings for set={}, page={}, size={}",
                    normalizedSetCode, pageable.getPageNumber(), pageable.getPageSize());

            // Validate set code exists before querying printings
            if (!magicSetRepository.existsByCode(normalizedSetCode)) {
                invalidSetCodeCounter.increment();
                log.warn("Invalid set code requested: setCode='{}' (normalized: '{}')",
                        setCode, normalizedSetCode);
                throw new ResourceNotFoundException(
                        String.format("Set not found with code: %s", setCode.toUpperCase())
                );
            }

            log.debug("Set code validated: set={}", normalizedSetCode);

            Page<CardPrinting> printings = cardPrintingRepository.findBySetCodeWithImages(normalizedSetCode, pageable);

            Page<CardPrintingDto> results = printings.map(this::mapToPrintingDto);

            // Record set-specific metric
            meterRegistry.gauge("urza.catalog.printings.set.results", results.getTotalElements());

            log.info("Printings fetched for set={}: page_results={}, total={}, pages={}",
                    normalizedSetCode.toUpperCase(), results.getNumberOfElements(), results.getTotalElements(), results.getTotalPages());

            return results;
        });
    }

    /**
     * Maps projection to autocomplete DTO.
     */
    private CardAutocompleteDto mapToDto(CardRepository.CardAutocompleteProjection projection) {
        return CardAutocompleteDto.builder()
                .oracleId(projection.getOracleId())
                .name(projection.getName())
                .build();
    }

    /**
     * Maps Card entity to detailed DTO with all faces.
     */
    private CardDetailDto mapToDetailDto(Card card, int printingCount) {
        return CardDetailDto.builder()
                .oracleId(card.getOracleId())
                .name(card.getName())
                .layout(card.getLayout() != null ? card.getLayout().name() : null)
                .category(card.getCategory() != null ? card.getCategory().name() : null)
                .manaValue(card.getManaValue())
                .colorIdentity(card.getColorIdentity() != null ? Arrays.asList(card.getColorIdentity()) : List.of())
                .colorIndicator(card.getColorIndicator() != null ? Arrays.asList(card.getColorIndicator()) : List.of())
                .isReserved(card.getIsReserved())
                .faces(card.getFaces().stream()
                        .map(this::mapToFaceDto)
                        .collect(Collectors.toList()))
                .totalPrintings(printingCount)
                .build();
    }

    /**
     * Maps Card entity to summary DTO (first face only).
     */
    private CardSummaryDto mapToSummaryDto(Card card) {
        CardFace firstFace = card.getFaces().isEmpty() ? null : card.getFaces().get(0);
        int printingCount = cardRepository.countPrintingsByOracleId(card.getOracleId());

        return CardSummaryDto.builder()
                .oracleId(card.getOracleId())
                .name(card.getName())
                .typeLine(firstFace != null ? firstFace.getTypeLine() : null)
                .manaCost(firstFace != null ? firstFace.getManaCost() : null)
                .manaValue(card.getManaValue())
                .colorIdentity(card.getColorIdentity() != null ? Arrays.asList(card.getColorIdentity()) : List.of())
                .layout(card.getLayout() != null ? card.getLayout().name() : null)
                .oracleText(firstFace != null ? firstFace.getOracleText() : null)
                .totalPrintings(printingCount)
                .imageUrl(null) // TODO: Add image URL from most recent printing
                .build();
    }

    /**
     * Maps CardFace entity to DTO.
     */
    private CardFaceDto mapToFaceDto(CardFace face) {
        return CardFaceDto.builder()
                .faceIndex(face.getFaceIndex())
                .name(face.getName())
                .manaCost(face.getManaCost())
                .typeLine(face.getTypeLine())
                .oracleText(face.getOracleText())
                .power(face.getPower())
                .toughness(face.getToughness())
                .loyalty(face.getLoyalty())
                .defense(face.getDefense())
                .colors(face.getColors() != null ? Arrays.asList(face.getColors()) : List.of())
                .keywords(face.getKeywords() != null ? face.getKeywords() : List.of())
                .supertypes(face.getSupertypes() != null ? face.getSupertypes() : List.of())
                .types(face.getTypes() != null ? face.getTypes() : List.of())
                .subtypes(face.getSubtypes() != null ? face.getSubtypes() : List.of())
                .build();
    }

    /**
     * Maps CardPrinting entity to DTO.
     */
    private CardPrintingDto mapToPrintingDto(CardPrinting printing) {
        Card card = printing.getCard();

        // Get first face for mana cost and type line
        CardFace firstFace = card != null && !card.getFaces().isEmpty()
                ? card.getFaces().get(0)
                : null;

        // Construct internal image URL: /api/images/{printingId}/0/normal
        String imageUrl = String.format("/api/images/%s/0/normal", printing.getId());

        return CardPrintingDto.builder()
                // Primary identifiers
                .id(printing.getId())
                .oracleId(card != null ? card.getOracleId() : null)
                .name(card != null ? card.getName() : null)
                .setCode(printing.getSetCode())
                .collectorNumber(printing.getCollectorNumber())
                .rarity(printing.getRarity() != null ? printing.getRarity().name() : null)
                .typeLine(firstFace != null ? firstFace.getTypeLine() : null)
                // Card details
                .manaCost(firstFace != null ? firstFace.getManaCost() : null)
                .manaValue(card != null ? card.getManaValue() : null)
                .colorSortOrder(card != null ? card.getColorSortOrder() : null)
                // Visual information
                .imageUrl(imageUrl)
                .lang(printing.getLang() != null ? printing.getLang().name() : null)
                .borderColor(printing.getBorderColor() != null ? printing.getBorderColor().name() : null)
                .frame(printing.getFrame() != null ? printing.getFrame().name() : null)
                .finishes(printing.getFinishes() != null ? Arrays.asList(printing.getFinishes()) : List.of())
                // Printing attributes
                .isFullArt(printing.getIsFullArt())
                .isPromo(printing.getIsPromo())
                .isReprint(printing.getIsReprint())
                .flavorName(printing.getFlavorName())
                .build();
    }

    /**
     * Maps CardImage entity to DTO.
     */
    private CardImageDto mapToImageDto(CardImage image) {
        return CardImageDto.builder()
                .faceIndex(image.getFaceIndex())
                .imageSize(image.getImageType() != null ? image.getImageType().name() : null)
                .imageUrl(image.getRemoteUrl())
                .status(image.getStatus() != null ? image.getStatus().name() : null)
                .build();
    }

    /**
     * Get all cards with 2 or fewer characters in their name.
     * Used by frontend to enable autocomplete for short card names like "X", "Ow", etc.
     * Returns oracle ID and name for client-side caching (avoids API calls for short queries).
     *
     * @return List of short card autocomplete DTOs
     */
    @Transactional(readOnly = true)
    public List<CardAutocompleteDto> getShortCardNames() {
        return shortNamesTimer.record(() -> {
            shortNamesCounter.increment();
            log.debug("Fetching short card names (2 chars or less)");

            List<CardRepository.CardAutocompleteProjection> shortCards = cardRepository.findShortCards();

            List<CardAutocompleteDto> results = shortCards.stream()
                    .map(this::mapToDto)
                    .collect(Collectors.toList());

            log.info("Short card names fetched: count={}", results.size());
            return results;
        });
    }

    /**
     * Republishes all card printings to RabbitMQ.
     * Forces Market and Collection to update their card_registry with complete data.
     * Useful for backfilling after opportunistic registration.
     *
     * @return Statistics about the republish operation
     */
    @Transactional(readOnly = true)
    public RepublishStats republishAllCards() {
        log.info("Starting republish of all card printings...");
        long startTime = System.currentTimeMillis();

        long totalCount = cardPrintingRepository.count();
        log.info("Total printings to republish: {}", totalCount);

        int published = 0;
        int errors = 0;

        // Stream all printings to avoid loading everything into memory
        List<CardPrinting> allPrintings = cardPrintingRepository.findAll();

        for (CardPrinting printing : allPrintings) {
            try {
                // Get set name by code
                String setName = magicSetRepository.findNameByCode(printing.getSetCode())
                        .orElse("Unknown");

                // Publish card.registered event
                catalogPublisher.publishCardRegistered(
                        printing.getId().toString(),
                        printing.getCard().getOracleId().toString(),
                        printing.getCard().getName(),
                        printing.getSetCode(),
                        setName,
                        printing.getCollectorNumber(),
                        printing.getRarity().name()
                );

                published++;

                // Log progress every 1000 cards
                if (published % 1000 == 0) {
                    log.info("Progress: {}/{} cards published", published, totalCount);
                }

            } catch (Exception e) {
                log.error("Failed to republish printing: {}", printing.getId(), e);
                errors++;
            }
        }

        long duration = System.currentTimeMillis() - startTime;

        log.info("Republish complete: published={}, errors={}, duration={}ms",
                published, errors, duration);

        return new RepublishStats(totalCount, published, errors, duration);
    }

    /**
     * Statistics from republish operation.
     */
    public record RepublishStats(long total, int published, int errors, long durationMs) {
    }
}
