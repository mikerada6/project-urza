package com.urza.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO for card face information.
 * Represents one face of a card (relevant for double-faced, split, flip cards, etc.)
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Information about one face of a card")
public class CardFaceDto {

    @Schema(description = "Face index (0 for front, 1 for back)", example = "0")
    private Integer faceIndex;

    @Schema(description = "Face name", example = "Delver of Secrets")
    private String name;

    @Schema(description = "Mana cost", example = "{U}", nullable = true)
    private String manaCost;

    @Schema(description = "Type line", example = "Creature — Human Wizard")
    private String typeLine;

    @Schema(description = "Oracle text", nullable = true)
    private String oracleText;

    @Schema(description = "Power", example = "1", nullable = true)
    private String power;

    @Schema(description = "Toughness", example = "1", nullable = true)
    private String toughness;

    @Schema(description = "Loyalty", example = "3", nullable = true)
    private String loyalty;

    @Schema(description = "Defense", nullable = true)
    private String defense;

    @Schema(description = "Colors of this face", example = "[\"U\"]")
    private List<String> colors;

    @Schema(description = "Keywords on this face", example = "[\"Flying\", \"Haste\"]")
    private List<String> keywords;

    @Schema(description = "Supertypes", example = "[\"Legendary\"]")
    private List<String> supertypes;

    @Schema(description = "Types", example = "[\"Creature\"]")
    private List<String> types;

    @Schema(description = "Subtypes", example = "[\"Human\", \"Wizard\"]")
    private List<String> subtypes;
}
