package com.urza.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * Complete card information including all faces and metadata.
 * Use this for detailed card views after user selects from autocomplete.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Complete card information with all faces and metadata")
public class CardDetailDto {

    @Schema(description = "Unique Oracle ID for this card", example = "5089ec1a-f881-4d55-af14-5d996171203b")
    private UUID oracleId;

    @Schema(description = "Card name", example = "Black Lotus")
    private String name;

    @Schema(description = "Card layout type", example = "NORMAL")
    private String layout;

    @Schema(description = "Card category", example = "SPELL")
    private String category;

    @Schema(description = "Converted mana cost / mana value", example = "1.0", nullable = true)
    private Double manaValue;

    @Schema(description = "Color identity", example = "[\"R\"]")
    private List<String> colorIdentity;

    @Schema(description = "Color indicator", nullable = true)
    private List<String> colorIndicator;

    @Schema(description = "Whether this card is on the Reserved List", example = "false")
    private Boolean isReserved;

    @Schema(description = "All faces of this card (1 for normal cards, 2+ for double-faced, split, etc.)")
    private List<CardFaceDto> faces;

    @Schema(description = "Total number of printings across all sets", example = "47")
    private Integer totalPrintings;
}
