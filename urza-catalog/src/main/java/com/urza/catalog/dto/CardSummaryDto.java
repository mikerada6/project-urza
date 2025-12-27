package com.urza.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * Summary card information for search results and list views.
 * Includes basic info from the first face plus aggregate data.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Summary card information for search results")
public class CardSummaryDto {

    @Schema(description = "Unique Oracle ID for this card", example = "5089ec1a-f881-4d55-af14-5d996171203b")
    private UUID oracleId;

    @Schema(description = "Card name", example = "Black Lotus")
    private String name;

    @Schema(description = "Type line from first face", example = "Instant")
    private String typeLine;

    @Schema(description = "Mana cost from first face", example = "{R}", nullable = true)
    private String manaCost;

    @Schema(description = "Converted mana cost / mana value", example = "1.0", nullable = true)
    private Double manaValue;

    @Schema(description = "Color identity", example = "[\"R\"]")
    private List<String> colorIdentity;

    @Schema(description = "Card layout type", example = "NORMAL")
    private String layout;

    @Schema(description = "Oracle text from first face", nullable = true)
    private String oracleText;

    @Schema(description = "Total number of printings across all sets", example = "47")
    private Integer totalPrintings;

    @Schema(description = "URL to image from most recent printing", nullable = true)
    private String imageUrl;
}
