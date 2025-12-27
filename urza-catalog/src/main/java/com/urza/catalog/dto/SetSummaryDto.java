package com.urza.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Summary DTO for Magic sets in dropdown lists.
 * Provides essential set information for UI selection.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Magic set summary for dropdown selection")
public class SetSummaryDto {

    @Schema(description = "Set code (unique identifier)", example = "lea")
    private String setCode;

    @Schema(description = "Full set name", example = "Limited Edition Alpha")
    private String setName;

    @Schema(description = "URL to fetch the set symbol SVG", example = "/api/sets/lea/symbol")
    private String symbolUrl;

    @Schema(description = "Number of printings of this card in this set", example = "1")
    private Integer printingCount;
}
