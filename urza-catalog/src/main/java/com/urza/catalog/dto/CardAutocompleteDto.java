package com.urza.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Minimal DTO for fast autocomplete/typeahead responses.
 * Returns only oracle ID and name for optimal performance.
 * Use the card detail endpoint to fetch additional information after selection.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Minimal card information for autocomplete suggestions")
public class CardAutocompleteDto {

    @Schema(description = "Unique Oracle ID for this card", example = "5089ec1a-f881-4d55-af14-5d996171203b")
    private UUID oracleId;

    @Schema(description = "Card name", example = "Black Lotus")
    private String name;
}
