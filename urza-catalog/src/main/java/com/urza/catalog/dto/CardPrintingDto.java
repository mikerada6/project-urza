package com.urza.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * DTO for card printing information.
 * Represents a specific printing of a card in a particular set.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Information about a specific printing of a card")
public class CardPrintingDto {

    // Primary identifiers
    @Schema(description = "Unique Scryfall ID for this printing", example = "b0faa7f2-b547-42c4-a810-839da50dadfe")
    private UUID id;

    @Schema(description = "Oracle ID (unique card identity)", example = "5089ec1a-f881-4d55-af14-5d996171203b")
    private UUID oracleId;

    @Schema(description = "Card name", example = "Black Lotus")
    private String name;

    @Schema(description = "Set code", example = "lea")
    private String setCode;

    @Schema(description = "Collector number", example = "232")
    private String collectorNumber;

    @Schema(description = "Rarity", example = "RARE")
    private String rarity;

    @Schema(description = "Type line", example = "Artifact")
    private String typeLine;

    // Card details
    @Schema(description = "Mana cost", example = "{0}")
    private String manaCost;

    @Schema(description = "Mana value (converted mana cost)", example = "0.0")
    private Double manaValue;

    @Schema(description = "Color sort order (1=W, 2=U, 3=B, 4=R, 5=G, 6=Colorless, 7=Multi, 8=Lands)", example = "6")
    private Integer colorSortOrder;

    // Visual information
    @Schema(description = "Primary image URL (Urza internal endpoint)", example = "/api/images/b0faa7f2-b547-42c4-a810-839da50dadfe/0/normal")
    private String imageUrl;

    @Schema(description = "Language code", example = "en")
    private String lang;

    @Schema(description = "Border color", example = "BLACK")
    private String borderColor;

    @Schema(description = "Frame version", example = "1993")
    private String frame;

    @Schema(description = "Available finishes", example = "[\"nonfoil\", \"foil\"]")
    private List<String> finishes;

    // Printing attributes
    @Schema(description = "Is full art printing")
    private Boolean isFullArt;

    @Schema(description = "Is promotional printing")
    private Boolean isPromo;

    @Schema(description = "Is a reprint (not first printing)")
    private Boolean isReprint;

    @Schema(description = "Flavor name (alternate card name)", nullable = true)
    private String flavorName;
}
