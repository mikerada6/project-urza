package com.urza.catalog.controller;

import com.urza.catalog.service.ImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST API for serving card images.
 * Supports download-on-demand from Scryfall.
 */
@Slf4j
@RestController
@RequestMapping("/api/images")
@RequiredArgsConstructor
@Tag(name = "Card Images", description = "API for retrieving card images with download-on-demand support")
public class ImageController {

    private final ImageService imageService;

    /**
     * Get card image by printing ID, face index, and image format.
     *
     * @param printingId Scryfall ID (UUID) of the card printing
     * @param faceIndex Face index (0 for single-face, 0/1 for double-faced)
     * @param imageFormat Image format (png, large, normal, small, art_crop, border_crop)
     * @return Image bytes with PNG content type
     *
     * Examples:
     * GET /api/images/550e8400-e29b-41d4-a716-446655440000/0/png
     * GET /api/images/550e8400-e29b-41d4-a716-446655440000/1/normal
     */
    @Operation(
            summary = "Get card image",
            description = "Retrieves a card image by printing ID, face index, and format. " +
                         "Downloads from Scryfall on-demand if not already cached locally."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Image successfully retrieved",
                    content = @Content(mediaType = "image/png")
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid parameters (bad UUID, invalid face index, or invalid format)",
                    content = @Content(mediaType = "application/json")
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Image not found in database",
                    content = @Content(mediaType = "application/json")
            ),
            @ApiResponse(
                    responseCode = "503",
                    description = "Failed to download image from Scryfall",
                    content = @Content(mediaType = "application/json")
            )
    })
    @GetMapping("/{printingId}/{faceIndex}/{imageFormat}")
    public ResponseEntity<byte[]> getImage(
            @Parameter(
                    name = "printingId",
                    description = "Scryfall ID (UUID) of the card printing",
                    example = "b0faa7f2-b547-42c4-a810-839da50dadfe",
                    required = true
            )
            @PathVariable("printingId") String printingId,

            @Parameter(
                    name = "faceIndex",
                    description = "Face index: 0 for single-face cards or front face, 1 for back face of double-faced cards",
                    example = "0",
                    required = true,
                    schema = @Schema(type = "integer", minimum = "0", maximum = "1")
            )
            @PathVariable("faceIndex") Integer faceIndex,

            @Parameter(
                    name = "imageFormat",
                    description = "Image format/size",
                    example = "normal",
                    required = true,
                    schema = @Schema(
                            type = "string",
                            allowableValues = {"png", "large", "normal", "small", "art_crop", "border_crop"}
                    )
            )
            @PathVariable("imageFormat") String imageFormat
    ) {
        log.info("GET /api/images/{}/{}/{}", printingId, faceIndex, imageFormat);

        // Delegate all validation and business logic to service
        byte[] imageBytes = imageService.getImage(printingId, String.valueOf(faceIndex), imageFormat);

        log.debug("Image served: size={}KB, format={}", imageBytes.length / 1024, imageFormat);

        // Return image with appropriate content type
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .contentLength(imageBytes.length)
                .body(imageBytes);
    }

    /**
     * Health check endpoint.
     */
    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Image API is running");
    }
}
