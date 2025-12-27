package com.urza.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for card image information.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Image URL for a card printing")
public class CardImageDto {

    @Schema(description = "Face index (0 for front, 1 for back)", example = "0")
    private Integer faceIndex;

    @Schema(description = "Image size category", example = "NORMAL")
    private String imageSize;

    @Schema(description = "Image URL", example = "https://cards.scryfall.io/normal/front/...")
    private String imageUrl;

    @Schema(description = "Download status", example = "DOWNLOADED")
    private String status;
}
