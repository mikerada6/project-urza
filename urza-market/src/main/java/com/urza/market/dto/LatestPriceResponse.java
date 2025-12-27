package com.urza.market.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Response DTO for latest prices of a card (all price types).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LatestPriceResponse {

    private UUID printingId;
    private String cardName; // From card_registry
    private LocalDateTime lastUpdated;

    /**
     * Map of price type to price data.
     * Example: {"usd": {...}, "usd_foil": {...}, "eur": {...}}
     */
    private Map<String, PriceData> prices;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PriceData {
        private BigDecimal price;
        private BigDecimal previousPrice;
        private BigDecimal priceChange;
        private BigDecimal priceChangePct;
        private LocalDateTime priceDate;
    }
}
