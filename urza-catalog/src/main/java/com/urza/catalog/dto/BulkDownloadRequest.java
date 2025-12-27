package com.urza.catalog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for bulk image download operations.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Bulk image download request with filtering options")
public class BulkDownloadRequest {

    @Schema(
            description = "Specific image format to download. If not specified, all formats will be downloaded.",
            example = "normal",
            allowableValues = {"png", "large", "normal", "small", "art_crop", "border_crop"}
    )
    private String imageFormat;

    @Schema(
            description = "Set code to limit downloads to a specific set (e.g., 'mkm', 'ltr'). If not specified, all sets included.",
            example = "mkm"
    )
    private String setCode;

    @Schema(
            description = "Maximum number of images to download in this batch. Useful for testing or incremental downloads.",
            example = "100",
            minimum = "1",
            maximum = "10000"
    )
    private Integer limit;

    @Schema(
            description = "Only download images that need downloading (PENDING or MISSING with URL). Defaults to true.",
            example = "true",
            defaultValue = "true"
    )
    private Boolean onlyPending = true;
}
