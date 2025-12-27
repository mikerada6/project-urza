package com.urza.catalog.controller;

import com.urza.catalog.dto.MagicSetDto;
import com.urza.catalog.service.MagicSetService;
import com.urza.common.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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

/**
 * REST controller for Magic set operations.
 * Provides endpoints for browsing and retrieving Magic: The Gathering set data.
 */
@Slf4j
@RestController
@RequestMapping("/api/sets")
@RequiredArgsConstructor
@Tag(name = "Sets", description = "API for browsing and retrieving Magic: The Gathering set information")
public class MagicSetController {

    private final MagicSetService magicSetService;

    /**
     * Get all Magic sets with pagination and sorting.
     */
    @GetMapping
    @Operation(
            summary = "Get all Magic sets",
            description = """
                Retrieve a paginated list of all Magic: The Gathering sets.

                **Sorting options:**
                - `releasedAt` - By release date (default: newest first)
                - `name` - Alphabetically by name
                - `code` - By set code
                - `cardCount` - By number of cards

                **Sort examples:**
                - `?sort=releasedAt,desc` - Newest sets first (default)
                - `?sort=name,asc` - Alphabetical by name
                - `?sort=cardCount,desc` - Largest sets first

                **Common use cases:**
                - Populate a "Browse by Set" dropdown
                - Display recent releases
                - Show all sets for filtering
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Sets retrieved successfully",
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
    public ResponseEntity<PageResponse<MagicSetDto>> getAllSets(
            @Parameter(
                    description = "Page number (0-indexed)",
                    example = "0"
            )
            @RequestParam(name = "page", defaultValue = "0") int page,

            @Parameter(
                    description = "Page size (default: 50, max: 200)",
                    example = "50"
            )
            @RequestParam(name = "size", defaultValue = "50") int size,

            @Parameter(
                    description = "Sort criteria (can be used multiple times). Default: releasedAt,desc",
                    example = "releasedAt,desc"
            )
            @RequestParam(name = "sort", required = false) String[] sort
    ) {
        log.info("GET /api/sets - page={}, size={}", page, size);

        // Limit page size to prevent excessive load
        int limitedSize = Math.min(size, 200);
        Pageable pageable = buildPageable(page, limitedSize, sort, "releasedAt");

        Page<MagicSetDto> results = magicSetService.getAllSets(pageable);
        PageResponse<MagicSetDto> response = PageResponse.of(results);

        log.debug("Sets returned: page_size={}, total={}", response.getNumberOfElements(), response.getTotalElements());
        return ResponseEntity.ok(response);
    }

    /**
     * Get a specific Magic set by set code.
     */
    @GetMapping("/{setCode}")
    @Operation(
            summary = "Get set details",
            description = """
                Retrieve detailed information about a specific Magic set.

                Returns set name, release date, card count, set type, and other metadata.

                **Example set codes:**
                - `lea` - Limited Edition Alpha
                - `mkm` - Murders at Karlov Manor
                - `neo` - Kamigawa: Neon Dynasty
                - `mid` - Innistrad: Midnight Hunt

                **Common use cases:**
                - Display set header when browsing cards
                - Show set info in collection view
                - Validate set selection
                """
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Set found"
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Set not found"
            )
    })
    public ResponseEntity<com.urza.common.response.ApiResponse<MagicSetDto>> getSetByCode(
            @Parameter(
                    description = "Set code (case-insensitive)",
                    example = "mkm",
                    required = true
            )
            @PathVariable String setCode
    ) {
        log.info("GET /api/sets/{}", setCode);

        MagicSetDto set = magicSetService.getSetByCode(setCode);

        log.debug("Set found: code={}, name={}", set.getCode(), set.getName());
        return ResponseEntity.ok(com.urza.common.response.ApiResponse.success(set));
    }

    /**
     * Build Pageable with default sort if none provided.
     */
    private Pageable buildPageable(int page, int size, String[] sortParams, String defaultSortField) {
        List<Sort.Order> orders = new ArrayList<>();

        if (sortParams != null && sortParams.length > 0) {
            for (String sortParam : sortParams) {
                String[] parts = sortParam.split(",");
                String property = parts[0].trim();
                Sort.Direction direction = parts.length > 1 && parts[1].trim().equalsIgnoreCase("asc")
                        ? Sort.Direction.ASC
                        : Sort.Direction.DESC;
                orders.add(new Sort.Order(direction, property));
            }
        } else {
            // Default sort: newest releases first
            orders.add(new Sort.Order(Sort.Direction.DESC, defaultSortField));
        }

        return PageRequest.of(page, size, Sort.by(orders));
    }
}
