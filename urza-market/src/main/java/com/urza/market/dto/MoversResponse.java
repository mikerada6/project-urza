package com.urza.market.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Response DTO for market movers (top gainers/losers).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MoversResponse {

    private String period; // "24h", "7d", "30d"
    private String direction; // "gainers" or "losers"
    private int totalResults;
    private List<MoverCard> cards;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MoverCard {
        private UUID printingId;
        private String cardName;
        private String priceType;
        private BigDecimal currentPrice;
        private BigDecimal previousPrice;
        private BigDecimal priceChange;
        private BigDecimal priceChangePct;
        private LocalDateTime priceDate;
    }
}
