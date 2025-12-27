package com.urza.catalog.controller;

import com.urza.catalog.dto.*;
import com.urza.catalog.service.CardService;
import com.urza.common.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * REST controller for card-related operations.
 * Provides endpoints for searching, retrieving, and autocompleting card data.
 */
@Slf4j
@RestController
@RequestMapping("/api/cards")
@RequiredArgsConstructor
@Tag(name = "Cards", description = "API for searching and retrieving Magic: The Gathering card data")
public class CardController {

    private final CardService cardService;

    /**
     * Get all cards with 2 or fewer characters in their name.
     * Used by frontend to optimize autocomplete for very short card names.
     */
    @GetMapping("/short-names")
    @Operation(
            summary = "Get short card names",
            description = """
                Retrieve all cards with names of 2 or fewer characters.

                Used by frontend to enable autocomplete for very short card names like:
                - "X" (from Alpha/Beta/Unlimited)
                - "Ow" (from Unfinity)

                Returns oracle ID and name for each card so the frontend can:
                1. Cache the results client-side
                2. Show suggestions for 1-2 character queries without API calls
                3. Emit card selections without additional lookups

                The list is small (usually < 10 cards) and should be fetched once on app initialization.
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "List of short cards retrieved successfully",
                    content = @Content(
                            mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = CardAutocompleteDto.class))
                    )
            )
    })
    public ResponseEntity<List<CardAutocompleteDto>> getShortCardNames() {
        log.info("GET /api/cards/short-names");

        List<CardAutocompleteDto> shortCards = cardService.getShortCardNames();

        log.debug("Short cards returned: count={}", shortCards.size());
        return ResponseEntity.ok(shortCards);
    }

    /**
     * Autocomplete endpoint for fast typeahead search.
     * Returns minimal card info for dropdown suggestions as users type.
     */
    @GetMapping("/autocomplete")
    @Operation(
            summary = "Autocomplete card search",
            description = """
                Fast typeahead search for cards by name (case-insensitive partial match).
                Returns minimal card info optimized for dropdown suggestions.

                Example: searching for 'ligh' will return 'Lightning Bolt', 'Lightning Strike', etc.

                Results are ordered alphabetically by card name.
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Successful search (returns empty list if no matches)",
                    content = @Content(
                            mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = CardAutocompleteDto.class))
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid request parameters"
            )
    })
    public ResponseEntity<List<CardAutocompleteDto>> autocomplete(
            @Parameter(
                    description = "Search query (partial card name)",
                    example = "ligh",
                    required = true
            )
            @RequestParam(name = "query") String query,

            @Parameter(
                    description = "Maximum number of results to return (default: 10, max: 50)",
                    example = "10"
            )
            @RequestParam(name = "limit", required = false) Integer limit
    ) {
        log.info("GET /api/cards/autocomplete - query='{}', limit={}", query, limit);

        List<CardAutocompleteDto> results = cardService.autocomplete(query, limit);

        log.debug("Autocomplete returned {} results", results.size());
        return ResponseEntity.ok(results);
    }

    /**
     * Get detailed card information by Oracle ID.
     */
    @GetMapping("/{oracleId}")
    @Operation(
            summary = "Get card details",
            description = """
                Retrieve complete card information including all faces, legalities, and metadata.

                Use this endpoint after a user selects a card from autocomplete results to display full details.

                The Oracle ID uniquely identifies a card across all printings and languages.
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Card found",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = CardDetailDto.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Card not found"
            )
    })
    public ResponseEntity<CardDetailDto> getCardDetail(
            @Parameter(
                    description = "Oracle ID of the card",
                    example = "5089ec1a-f881-4d55-af14-5d996171203b",
                    required = true
            )
            @PathVariable UUID oracleId
    ) {
        log.info("GET /api/cards/{}", oracleId);

        CardDetailDto card = cardService.getCardDetail(oracleId);

        log.debug("Retrieved card: name='{}', faces={}", card.getName(), card.getFaces().size());
        return ResponseEntity.ok(card);
    }

    /**
     * Search cards with pagination.
     */
    @GetMapping("/search")
    @Operation(
            summary = "Search cards",
            description = """
                Search cards by name with pagination and sorting support.

                - If no query is provided, returns all cards
                - Supports partial name matching (case-insensitive)
                - Results are paginated for performance
                - Returns summary information (use GET /api/cards/{oracleId} for full details)

                **Sorting options:**
                - `color` - WUBRG color order (White→Blue→Black→Red→Green→Colorless→Multicolor→Non-Basic Lands→Basic Lands)
                - `name` - Alphabetical by card name
                - `manaValue` - By converted mana cost (CMC)

                **Sort examples:**
                - `?sort=color,asc` - WUBRG order (standard set collation)
                - `?sort=color,asc&sort=name,asc` - WUBRG, then alphabetical (recommended)
                - `?sort=name,asc` - Alphabetical A-Z
                - `?sort=manaValue,asc` - Low to high CMC
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Search completed successfully",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PageResponse.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid pagination or sort parameters"
            )
    })
    public ResponseEntity<PageResponse<CardSummaryDto>> searchCards(
            @Parameter(
                    description = "Search query (partial card name). Omit to browse all cards.",
                    example = "lightning"
            )
            @RequestParam(name = "query", required = false) String query,

            @Parameter(
                    description = "Page number (0-indexed)",
                    example = "0"
            )
            @RequestParam(name = "page", defaultValue = "0") int page,

            @Parameter(
                    description = "Page size (default: 20, max: 100)",
                    example = "20"
            )
            @RequestParam(name = "size", defaultValue = "20") int size,

            @Parameter(
                    description = "Sort criteria (can be used multiple times). Format: property,direction. Default: name,asc",
                    example = "name,asc"
            )
            @RequestParam(name = "sort", required = false) String[] sort
    ) {
        String queryDisplay = (query == null || query.trim().isEmpty()) ? "ALL" : query;
        log.info("GET /api/cards/search - query='{}', page={}, size={}", queryDisplay, page, size);

        // Limit page size to prevent excessive load
        int limitedSize = Math.min(size, 100);

        // Build pageable with sorting
        Pageable pageable = buildPageable(page, limitedSize, sort, "name");

        Page<CardSummaryDto> results = cardService.searchCards(query, pageable);
        PageResponse<CardSummaryDto> response = PageResponse.of(results);

        log.debug("Search returned: page_size={}, total={}", response.getNumberOfElements(), response.getTotalElements());
        return ResponseEntity.ok(response);
    }

    /**
     * Get all printings for a specific card.
     */
    @GetMapping("/{oracleId}/printings")
    @Operation(
            summary = "Get card printings",
            description = """
                Retrieve all printings of a card across different sets with pagination and sorting.

                Each printing represents a specific release of the card in a particular set,
                with its own collector number, rarity, images, and other printing-specific details.

                **Sorting options:**
                - `setCode` - By set code alphabetically
                - `rarity` - By rarity (common → mythic)
                - `collectorNumber` - By collector number
                - `createdAt` - By ingestion date (default: newest first)

                **Sort examples:**
                - `?sort=setCode,asc` - Alphabetical by set
                - `?sort=rarity,desc` - Mythic to common
                - `?sort=collectorNumber,asc` - By collector number
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Printings retrieved successfully",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PageResponse.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Card not found"
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid pagination or sort parameters"
            )
    })
    public ResponseEntity<PageResponse<CardPrintingDto>> getCardPrintings(
            @Parameter(
                    description = "Oracle ID of the card",
                    example = "5089ec1a-f881-4d55-af14-5d996171203b",
                    required = true
            )
            @PathVariable UUID oracleId,

            @Parameter(
                    description = "Page number (0-indexed)",
                    example = "0"
            )
            @RequestParam(name = "page", defaultValue = "0") int page,

            @Parameter(
                    description = "Page size (default: 20, max: 100)",
                    example = "20"
            )
            @RequestParam(name = "size", defaultValue = "20") int size,

            @Parameter(
                    description = "Sort criteria (can be used multiple times). Default: createdAt,desc",
                    example = "setCode,asc"
            )
            @RequestParam(name = "sort", required = false) String[] sort
    ) {
        log.info("GET /api/cards/{}/printings - page={}, size={}", oracleId, page, size);

        // Limit page size to prevent excessive load
        int limitedSize = Math.min(size, 100);
        Pageable pageable = buildPageable(page, limitedSize, sort, "createdAt");

        Page<CardPrintingDto> results = cardService.getCardPrintings(oracleId, pageable);
        PageResponse<CardPrintingDto> response = PageResponse.of(results);

        log.debug("Printings returned: page_size={}, total={}", response.getNumberOfElements(), response.getTotalElements());
        return ResponseEntity.ok(response);
    }

    /**
     * Get distinct sets for a card.
     * Returns a summary of each set this card has printings in.
     */
    @GetMapping("/{oracleId}/sets")
    @Operation(
            summary = "Get sets for a card",
            description = """
                Retrieve a list of all Magic sets that have printings of this card.

                Returns set code, set name, and symbol URL for each set, ordered by release date (newest first).
                Useful for populating set selection dropdowns in collection management UIs.

                **Response includes:**
                - Set code (e.g., "lea", "2ed")
                - Set name (e.g., "Limited Edition Alpha")
                - Symbol URL for fetching the set symbol SVG
                - Printing count (how many versions of this card exist in that set)
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Sets retrieved successfully"
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Card not found"
            )
    })
    public ResponseEntity<com.urza.common.response.ApiResponse<List<SetSummaryDto>>> getSetsForCard(
            @Parameter(
                    description = "Oracle ID of the card",
                    example = "5089ec1a-f881-4d55-af14-5d996171203b",
                    required = true
            )
            @PathVariable UUID oracleId
    ) {
        log.info("GET /api/cards/{}/sets", oracleId);

        List<SetSummaryDto> sets = cardService.getSetsForCard(oracleId);

        log.debug("Sets returned: total={}", sets.size());
        return ResponseEntity.ok(com.urza.common.response.ApiResponse.success(sets));
    }

    /**
     * Get a specific printing by printing ID.
     */
    @GetMapping("/printings/{printingId}")
    @Operation(
            summary = "Get printing details",
            description = """
                Retrieve detailed information about a specific printing of a card.

                A printing represents a unique release of a card in a particular set.
                For example, Black Lotus has been printed in Alpha, Beta, Unlimited, etc.
                Each printing has its own Scryfall ID, images, and printing-specific details.

                Use this endpoint to get full details about a specific printing including all images.
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Printing found",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = CardPrintingDto.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Printing not found"
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid printing ID format"
            )
    })
    public ResponseEntity<CardPrintingDto> getPrintingById(
            @Parameter(
                    description = "Scryfall printing ID",
                    example = "b0faa7f2-b547-42c4-a810-839da50dadfe",
                    required = true
            )
            @PathVariable UUID printingId
    ) {
        log.info("GET /api/cards/printings/{}", printingId);

        CardPrintingDto printing = cardService.getPrintingById(printingId);

        log.debug("Retrieved printing: set={}, number={}, name='{}'",
                printing.getSetCode(), printing.getCollectorNumber(), printing.getName());
        return ResponseEntity.ok(printing);
    }

    /**
     * Browse all printings in a specific Magic set.
     */
    @GetMapping("/sets/{setCode}/printings")
    @Operation(
            summary = "Browse printings in a set",
            description = """
                Retrieve all card printings in a specific Magic: The Gathering set with pagination and sorting.

                Example sets:
                - "lea" - Limited Edition Alpha
                - "isd" - Innistrad
                - "neo" - Kamigawa: Neon Dynasty

                Set codes are case-insensitive.

                **Sorting options:**
                - `collectorNumber` - By collector number (default, follows set order)
                - `color` - WUBRG color order (White→Blue→Black→Red→Green→Colorless→Multicolor→Non-Basic Lands→Basic Lands)
                - `rarity` - By rarity (common → mythic)
                - `name` - Alphabetically by card name

                **Sort examples:**
                - `?sort=collectorNumber,asc` - Set order (default)
                - `?sort=color,asc&sort=name,asc` - WUBRG order, then alphabetical
                - `?sort=rarity,desc&sort=name,asc` - By rarity (mythic first), then alphabetical
                - `?sort=name,asc` - Alphabetical
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Printings retrieved successfully (returns empty list if set not found)",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PageResponse.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid pagination or sort parameters"
            )
    })
    public ResponseEntity<PageResponse<CardPrintingDto>> getPrintingsBySet(
            @Parameter(
                    description = "Magic set code (case-insensitive)",
                    example = "isd",
                    required = true
            )
            @PathVariable String setCode,

            @Parameter(
                    description = "Page number (0-indexed)",
                    example = "0"
            )
            @RequestParam(name = "page", defaultValue = "0") int page,

            @Parameter(
                    description = "Page size (default: 20, max: 100)",
                    example = "20"
            )
            @RequestParam(name = "size", defaultValue = "20") int size,

            @Parameter(
                    description = "Sort criteria (can be used multiple times). Default: collectorNumber,asc",
                    example = "collectorNumber,asc"
            )
            @RequestParam(name = "sort", required = false) String[] sort
    ) {
        log.info("GET /api/cards/sets/{}/printings - page={}, size={}", setCode.toUpperCase(), page, size);

        // Limit page size to prevent excessive load
        int limitedSize = Math.min(size, 100);
        Pageable pageable = buildPrintingPageable(page, limitedSize, sort, "collectorNumber");

        Page<CardPrintingDto> results = cardService.getPrintingsBySet(setCode, pageable);
        PageResponse<CardPrintingDto> response = PageResponse.of(results);

        log.debug("Set printings returned: set={}, page_size={}, total={}",
                setCode.toUpperCase(), response.getNumberOfElements(), response.getTotalElements());
        return ResponseEntity.ok(response);
    }

    /**
     * Helper method to build Pageable with sorting support.
     * Maps user-friendly sort names to entity properties.
     *
     * @param page Page number
     * @param size Page size
     * @param sortParams Array of sort parameters in format "property,direction"
     * @param defaultSort Default sort property if none provided
     * @return Pageable with sorting configured
     */
    private Pageable buildPageable(int page, int size, String[] sortParams, String defaultSort) {
        List<Sort.Order> orders = new ArrayList<>();

        if (sortParams != null && sortParams.length > 0) {
            log.debug("Building pageable with {} sort parameters: {}", sortParams.length, String.join(", ", sortParams));

            for (String sortParam : sortParams) {
                log.debug("Processing sort parameter: '{}'", sortParam);

                String[] parts = sortParam.split(",");
                String property = parts[0].trim();

                // Validate that property is not a direction keyword
                if ("asc".equalsIgnoreCase(property) || "desc".equalsIgnoreCase(property)) {
                    log.warn("Invalid sort parameter - direction keyword used as property: '{}'", sortParam);
                    continue; // Skip this invalid sort parameter
                }

                Sort.Direction direction = parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim())
                        ? Sort.Direction.DESC
                        : Sort.Direction.ASC;

                // Map user-friendly names to actual entity properties
                String mappedProperty = mapSortProperty(property);

                log.debug("Mapped sort: property='{}' -> '{}', direction={}", property, mappedProperty, direction);

                orders.add(new Sort.Order(direction, mappedProperty));
            }
        }

        // If no valid orders were added, use default
        if (orders.isEmpty()) {
            log.debug("No valid sort parameters, using default: {}", defaultSort);
            orders.add(Sort.Order.asc(mapSortProperty(defaultSort)));
        }

        return PageRequest.of(page, size, Sort.by(orders));
    }

    /**
     * Map user-friendly sort property names to actual entity property names.
     * This allows for more intuitive API parameters while maintaining proper entity field names.
     *
     * @param property User-provided sort property
     * @return Mapped entity property name
     */
    private String mapSortProperty(String property) {
        return switch (property.toLowerCase()) {
            case "color" -> "colorSortOrder";  // For Card entities
            case "cmc" -> "manaValue";
            default -> property;
        };
    }

    /**
     * Build Pageable specifically for printings (which require card relationship access for some fields).
     */
    private Pageable buildPrintingPageable(int page, int size, String[] sortParams, String defaultSort) {
        List<Sort.Order> orders = new ArrayList<>();

        if (sortParams != null && sortParams.length > 0) {
            log.debug("Building pageable with {} sort parameters: {}", sortParams.length, String.join(", ", sortParams));

            for (String sortParam : sortParams) {
                log.debug("Processing sort parameter: '{}'", sortParam);

                String[] parts = sortParam.split(",");
                String property = parts[0].trim();

                // Validate that property is not a direction keyword
                if ("asc".equalsIgnoreCase(property) || "desc".equalsIgnoreCase(property)) {
                    log.warn("Invalid sort parameter - direction keyword used as property: '{}'", sortParam);
                    continue; // Skip this invalid sort parameter
                }

                Sort.Direction direction = parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim())
                        ? Sort.Direction.DESC
                        : Sort.Direction.ASC;

                // Map user-friendly names to printing entity properties
                String mappedProperty = mapPrintingSortProperty(property);

                log.debug("Mapped sort: property='{}' -> '{}', direction={}", property, mappedProperty, direction);

                orders.add(new Sort.Order(direction, mappedProperty));
            }
        }

        // If no valid orders were added, use default
        if (orders.isEmpty()) {
            log.debug("No valid sort parameters, using default: {}", defaultSort);
            orders.add(Sort.Order.asc(mapPrintingSortProperty(defaultSort)));
        }

        return PageRequest.of(page, size, Sort.by(orders));
    }

    /**
     * Map sort property for printings (which reference Card via relationship).
     * For printings, color sorting requires accessing the card relationship.
     */
    private String mapPrintingSortProperty(String property) {
        return switch (property.toLowerCase()) {
            case "color" -> "card.colorSortOrder";  // Access via card relationship
            case "cmc" -> "card.manaValue";
            case "name" -> "card.name";
            default -> property;
        };
    }

    /**
     * Admin endpoint: Republish all card registrations to RabbitMQ.
     * Forces Market and Collection to update their card_registry with complete data.
     * Useful for backfilling after opportunistic registration during prices-only ingestion.
     *
     * WARNING: This will publish hundreds of thousands of messages. Use with caution.
     */
    @PostMapping("/admin/republish-all")
    @Operation(
            summary = "[ADMIN] Republish all card registrations",
            description = """
                Republishes card.registered events for ALL card printings to RabbitMQ.

                **Use case:**
                After running prices-only ingestion, Market has sparse card_registry entries
                (setName="Unknown", rarity=UNKNOWN). This endpoint forces a full backfill
                with complete card data from Catalog.

                **What it does:**
                1. Queries all CardPrinting entities from Catalog database
                2. For each printing, publishes card.registered event with complete data
                3. Market and Collection listeners update their local card_registry

                **Performance:**
                - ~700k printings will be published
                - Processes ~1000 cards/second
                - Estimated duration: 10-15 minutes
                - Safe to call multiple times (Market will update existing entries)

                **Response:**
                Returns statistics: total count, published count, errors, and duration.
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Republish completed successfully",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = CardService.RepublishStats.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "Republish failed"
            )
    })
    public ResponseEntity<CardService.RepublishStats> republishAllCards() {
        log.warn("ADMIN: Republish all cards requested");

        CardService.RepublishStats stats = cardService.republishAllCards();

        log.info("ADMIN: Republish complete - total={}, published={}, errors={}, duration={}ms",
                stats.total(), stats.published(), stats.errors(), stats.durationMs());

        return ResponseEntity.ok(stats);
    }
}
