package com.urza.catalog.controller;

import com.urza.catalog.service.SetSymbolService;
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
 * REST API for serving Magic set symbols.
 * Supports download-on-demand from Scryfall.
 */
@Slf4j
@RestController
@RequestMapping("/api/sets")
@RequiredArgsConstructor
@Tag(name = "Set Symbols", description = "API for retrieving Magic set symbol SVGs with download-on-demand support")
public class SetSymbolController {

    private final SetSymbolService setSymbolService;

    /**
     * Get set symbol SVG by set code.
     * Downloads on-demand from Scryfall if not already cached.
     *
     * @param setCode Magic set code (e.g., "isd", "lea")
     * @return SVG bytes
     *
     * Examples:
     * GET /api/sets/isd/symbol
     * GET /api/sets/lea/symbol
     */
    @Operation(
            summary = "Get set symbol",
            description = """
                Retrieves a Magic set symbol as SVG by set code.
                Downloads from Scryfall on-demand if not already cached locally.

                Set codes are case-insensitive.

                Examples:
                - "isd" - Innistrad
                - "lea" - Limited Edition Alpha
                - "neo" - Kamigawa: Neon Dynasty
                """
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Symbol successfully retrieved",
                    content = @Content(mediaType = "image/svg+xml")
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Set not found or set has no symbol",
                    content = @Content(mediaType = "application/json")
            ),
            @ApiResponse(
                    responseCode = "503",
                    description = "Failed to download symbol from Scryfall",
                    content = @Content(mediaType = "application/json")
            )
    })
    @GetMapping("/{setCode}/symbol")
    public ResponseEntity<byte[]> getSetSymbol(
            @Parameter(
                    name = "setCode",
                    description = "Magic set code (case-insensitive)",
                    example = "isd",
                    required = true
            )
            @PathVariable("setCode") String setCode
    ) {
        log.info("GET /api/sets/{}/symbol", setCode.toUpperCase());

        byte[] symbolBytes = setSymbolService.getSetSymbol(setCode);

        log.debug("Set symbol served: setCode={}, size={}KB",
                setCode.toUpperCase(), symbolBytes.length / 1024);

        // Return SVG with appropriate content type
        return ResponseEntity.ok()
                .contentType(MediaType.valueOf("image/svg+xml"))
                .contentLength(symbolBytes.length)
                .body(symbolBytes);
    }

    /**
     * Bulk download all set symbols.
     * Downloads all set symbols from Scryfall that aren't already cached.
     *
     * @return Download summary
     */
    @Operation(
            summary = "Bulk download set symbols",
            description = """
                Downloads all Magic set symbols from Scryfall that aren't already cached locally.

                This is useful for:
                - Initial setup (downloading all symbols at once)
                - Updating cache after new sets are released
                - Recovering from cache deletion

                The operation is rate-limited by ScryfallHttpClient to avoid overwhelming Scryfall's servers.
                For ~500 sets, this may take several minutes.

                Returns a summary showing:
                - Total sets in database
                - Newly downloaded symbols
                - Already cached symbols
                - Failed downloads
                - Sets without symbol URIs
                """
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Bulk download completed",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = SetSymbolService.BulkDownloadResult.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "Bulk download failed",
                    content = @Content(mediaType = "application/json")
            )
    })
    @PostMapping("/symbols/bulk-download")
    public ResponseEntity<SetSymbolService.BulkDownloadResult> bulkDownloadSymbols() {
        log.info("POST /api/sets/symbols/bulk-download - Starting bulk download");

        SetSymbolService.BulkDownloadResult result = setSymbolService.bulkDownloadSymbols();

        log.info("Bulk download complete: {}", result);
        return ResponseEntity.ok(result);
    }
}
