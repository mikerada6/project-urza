package com.urza.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Message DTO for image discovery and download events.
 * Used in image.found and image.downloaded workflows.
 *
 * NOTE: Format fields are sent as raw strings from Scryfall.
 * Consumers should use EnumLookupService to convert to enums.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImageMessage implements Serializable {

    private String printingId;
    private String imageUrl;
    private String imageFormat;  // e.g., "png", "large", "art_crop"
    private Integer faceIndex;   // For multi-face cards (0, 1, etc.)
    private String localFilePath;  // For image.downloaded events
}
