package com.urza.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

/**
 * DTO for Magic set information.
 * Used for set browsing, filtering, and display.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Magic: The Gathering set information")
public class MagicSetDto {

    @Schema(description = "Set UUID", example = "116bf656-64ca-497b-a7fa-d5fe9566d623")
    private UUID id;

    @Schema(description = "Set code (unique identifier)", example = "mkm")
    private String code;

    @Schema(description = "Full set name", example = "Murders at Karlov Manor")
    private String name;

    @Schema(description = "Set type", example = "EXPANSION")
    private String setType;

    @Schema(description = "Release date", example = "2024-02-09")
    private LocalDate releasedAt;

    @Schema(description = "Parent set code (for special releases)", example = "mkm")
    private String parentSetCode;

    @Schema(description = "Total number of cards in the set", example = "286")
    private Integer cardCount;

    @Schema(description = "Printed size (may differ from cardCount)", example = "286")
    private Integer printedSize;

    @Schema(description = "Digital-only set (MTG Arena, MTGO)", example = "false")
    private Boolean isDigital;

    @Schema(description = "Foil-only set", example = "false")
    private Boolean isFoilOnly;

    @Schema(description = "Non-foil only set", example = "true")
    private Boolean isNonfoilOnly;

    @Schema(description = "URL to fetch the set symbol SVG", example = "/api/sets/mkm/symbol")
    private String iconSvgUrl;

    @Schema(description = "Block code (for sets in blocks)", example = "rav")
    private String blockCode;

    @Schema(description = "Block name", example = "Ravnica")
    private String blockName;
}
