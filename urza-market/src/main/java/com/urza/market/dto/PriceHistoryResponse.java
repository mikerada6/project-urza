package com.urza.market.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Response DTO for a single price history data point.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceHistoryResponse {

    private UUID printingId;
    private String priceType;
    private BigDecimal price;
    private LocalDateTime priceDate;

    /**
     * Optional: price change from previous data point (for charting)
     */
    private BigDecimal priceChange;
    private BigDecimal priceChangePct;
}
