package com.urza.market.controller;

import com.urza.common.response.ApiResponse;
import com.urza.market.dto.*;
import com.urza.market.service.PriceQueryService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Public API endpoints for price data queries.
 */
@Slf4j
@RestController
@RequestMapping("/api/prices")
@RequiredArgsConstructor
@Tag(name = "Price History", description = "Query historical and current card prices")
public class PriceController {

    private final PriceQueryService priceQueryService;

    /**
     * GET /api/prices/history/{printingId}
     * Get price history for a specific card.
     *
     * Query params:
     * - startDate: Filter from this date (optional)
     * - endDate: Filter to this date (optional)
     * - priceType: Filter by price type (usd, usd_foil, eur, etc.) - defaults to 'usd'
     */
    @GetMapping("/history/{printingId}")
    @Operation(summary = "Get price history for a card",
               description = "Returns time-series price data for the specified card and price type")
    public ResponseEntity<ApiResponse<List<PriceHistoryResponse>>> getPriceHistory(
            @Parameter(description = "Printing ID (UUID) of the card", example = "b0faa7f2-b547-42c4-a810-839da50dadfe")
            @PathVariable UUID printingId,

            @Parameter(description = "Price type (usd, usd_foil, eur, eur_foil, tix)")
            @RequestParam(defaultValue = "usd") String priceType,

            @Parameter(description = "Start date (inclusive) in YYYY-MM-DD format")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,

            @Parameter(description = "End date (inclusive) in YYYY-MM-DD format")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        log.info("GET /api/prices/history/{} - priceType={}, startDate={}, endDate={}",
                printingId, priceType, startDate, endDate);

        List<PriceHistoryResponse> history = priceQueryService.getPriceHistory(
                printingId, priceType, startDate, endDate);

        return ResponseEntity.ok(ApiResponse.success(history));
    }

    /**
     * GET /api/prices/history/{printingId}/chart
     * Get price history optimized for charting (daily aggregates, multiple price types).
     *
     * Query params:
     * - startDate: Filter from this date (optional, defaults to 90 days ago)
     * - endDate: Filter to this date (optional, defaults to today)
     */
    @GetMapping("/history/{printingId}/chart")
    @Operation(summary = "Get price history for charting",
               description = "Returns daily aggregated price data across all price types, optimized for chart display")
    public ResponseEntity<ApiResponse<PriceChartResponse>> getPriceHistoryForChart(
            @Parameter(description = "Printing ID (UUID) of the card", example = "b0faa7f2-b547-42c4-a810-839da50dadfe")
            @PathVariable UUID printingId,

            @Parameter(description = "Start date (inclusive) in YYYY-MM-DD format. Defaults to 90 days ago.")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,

            @Parameter(description = "End date (inclusive) in YYYY-MM-DD format. Defaults to today.")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        log.info("GET /api/prices/history/{}/chart - startDate={}, endDate={}",
                printingId, startDate, endDate);

        // Default to last 90 days if not specified
        LocalDate effectiveStartDate = startDate != null ? startDate : LocalDate.now().minusDays(90);
        LocalDate effectiveEndDate = endDate != null ? endDate : LocalDate.now();

        PriceChartResponse chartData = priceQueryService.getPriceChartData(
                printingId, effectiveStartDate, effectiveEndDate);

        return ResponseEntity.ok(ApiResponse.success(chartData));
    }

    /**
     * GET /api/prices/latest/{printingId}
     * Get current prices for a specific card (all price types).
     */
    @GetMapping("/latest/{printingId}")
    @Operation(summary = "Get latest prices for a card",
               description = "Returns current prices across all price types with change percentages")
    public ResponseEntity<ApiResponse<LatestPriceResponse>> getLatestPrices(
            @Parameter(description = "Printing ID (UUID) of the card", example = "b0faa7f2-b547-42c4-a810-839da50dadfe")
            @PathVariable UUID printingId) {

        log.info("GET /api/prices/latest/{}", printingId);

        LatestPriceResponse latestPrices = priceQueryService.getLatestPrices(printingId);

        return ResponseEntity.ok(ApiResponse.success(latestPrices));
    }

    /**
     * POST /api/prices/latest/bulk
     * Get latest prices for multiple cards (batch query).
     */
    @PostMapping("/latest/bulk")
    @Operation(summary = "Get latest prices for multiple cards",
               description = "Batch query for current prices across multiple cards (max 100 per request)")
    public ResponseEntity<ApiResponse<List<LatestPriceResponse>>> getBulkLatestPrices(
            @Parameter(description = "List of Scryfall UUIDs (max 100)")
            @Valid @RequestBody BulkPriceRequest request) {

        log.info("POST /api/prices/latest/bulk - {} cards", request.getPrintingIds().size());

        List<LatestPriceResponse> bulkPrices = priceQueryService.getBulkLatestPrices(
                request.getPrintingIds());

        return ResponseEntity.ok(ApiResponse.success(bulkPrices));
    }

    /**
     * GET /api/prices/movers
     * Get top price gainers or losers.
     */
    @GetMapping("/movers")
    @Operation(summary = "Get market movers",
               description = "Returns cards with the biggest price changes (gainers or losers)")
    public ResponseEntity<ApiResponse<MoversResponse>> getMovers(
            @Parameter(description = "Time period: 24h, 7d, 30d, 90d")
            @RequestParam(defaultValue = "7d") String period,

            @Parameter(description = "Direction: gainers or losers")
            @RequestParam(defaultValue = "gainers") String direction,

            @Parameter(description = "Price type filter (optional)")
            @RequestParam(required = false, defaultValue = "usd") String priceType,

            @Parameter(description = "Maximum results to return")
            @RequestParam(defaultValue = "20") int limit) {

        log.info("GET /api/prices/movers - period={}, direction={}, priceType={}, limit={}",
                period, direction, priceType, limit);

        MoversResponse movers = priceQueryService.getMovers(period, direction, priceType, limit);

        return ResponseEntity.ok(ApiResponse.success(movers));
    }

    /**
     * GET /api/prices/trends/{printingId}
     * Get price trend analysis for a card.
     */
    @GetMapping("/trends/{printingId}")
    @Operation(summary = "Get price trend analysis",
               description = "Returns statistical analysis and trend direction for a card's price history")
    public ResponseEntity<ApiResponse<TrendAnalysisResponse>> getTrendAnalysis(
            @Parameter(description = "Printing ID (UUID) of the card", example = "b0faa7f2-b547-42c4-a810-839da50dadfe")
            @PathVariable UUID printingId,

            @Parameter(description = "Time period: 7d, 30d, 90d, 1y")
            @RequestParam(defaultValue = "30d") String period,

            @Parameter(description = "Price type to analyze")
            @RequestParam(defaultValue = "usd") String priceType) {

        log.info("GET /api/prices/trends/{} - period={}, priceType={}",
                printingId, period, priceType);

        TrendAnalysisResponse trend = priceQueryService.getTrendAnalysis(
                printingId, period, priceType);

        return ResponseEntity.ok(ApiResponse.success(trend));
    }
}
