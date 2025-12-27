package com.urza.market.controller;

import com.urza.common.response.ApiResponse;
import com.urza.market.service.PriceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Admin endpoints for Market service operations.
 */
@Slf4j
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final PriceService priceService;

    /**
     * Enable/disable latest_prices updates.
     * Disable during bulk historical loads, then re-enable after completion.
     *
     * POST /api/admin/latest-prices/enable
     * POST /api/admin/latest-prices/disable
     */
    @PostMapping("/latest-prices/disable")
    public ResponseEntity<ApiResponse<String>> disableLatestPriceUpdates() {
        log.warn("ADMIN: Disabling latest_prices updates (bulk load mode)");
        priceService.setSkipLatestPriceUpdates(true);
        return ResponseEntity.ok(ApiResponse.success(
                "Latest price updates DISABLED. Only price_history will be updated."));
    }

    @PostMapping("/latest-prices/enable")
    public ResponseEntity<ApiResponse<String>> enableLatestPriceUpdates() {
        log.warn("ADMIN: Enabling latest_prices updates");
        priceService.setSkipLatestPriceUpdates(false);
        return ResponseEntity.ok(ApiResponse.success(
                "Latest price updates ENABLED. Both price_history and latest_prices will be updated."));
    }

    @GetMapping("/latest-prices/status")
    public ResponseEntity<ApiResponse<LatestPricesStatus>> getLatestPricesStatus() {
        boolean isSkipping = priceService.isSkippingLatestPriceUpdates();
        return ResponseEntity.ok(ApiResponse.success(
                new LatestPricesStatus(
                        !isSkipping,
                        isSkipping ? "BULK_LOAD_MODE" : "NORMAL"
                )
        ));
    }

    public record LatestPricesStatus(boolean enabled, String mode) {
    }

    /**
     * Rebuild the latest_prices table from price_history.
     * Use this after bulk historical uploads to recalculate current prices.
     *
     * POST /api/admin/latest-prices/rebuild
     */
    @PostMapping("/latest-prices/rebuild")
    public ResponseEntity<ApiResponse<RebuildResult>> rebuildLatestPrices() {
        log.warn("ADMIN: Starting latest_prices table rebuild");
        long startTime = System.currentTimeMillis();

        RebuildResult result = priceService.rebuildLatestPricesTable();

        long duration = System.currentTimeMillis() - startTime;
        log.warn("ADMIN: Latest_prices rebuild complete in {}ms - {} records processed, {} inserted",
                duration, result.recordsProcessed(), result.recordsInserted());

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    public record RebuildResult(
            int recordsProcessed,
            int recordsInserted,
            long durationMs,
            String status
    ) {
    }
}
