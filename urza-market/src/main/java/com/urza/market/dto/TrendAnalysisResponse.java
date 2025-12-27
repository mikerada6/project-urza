package com.urza.market.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Response DTO for price trend analysis.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrendAnalysisResponse {

    private UUID printingId;
    private String cardName;
    private String priceType;
    private String period; // "7d", "30d", "90d", "1y"
    private LocalDate startDate;
    private LocalDate endDate;

    // Statistical metrics
    private BigDecimal currentPrice;
    private BigDecimal averagePrice;
    private BigDecimal medianPrice;
    private BigDecimal highPrice;
    private BigDecimal lowPrice;
    private LocalDate highPriceDate;
    private LocalDate lowPriceDate;

    // Trend analysis
    private BigDecimal priceChange;
    private BigDecimal priceChangePct;
    private BigDecimal volatility; // Standard deviation as percentage
    private String trend; // "RISING", "FALLING", "STABLE"
    private Integer dataPoints; // Number of price records analyzed
}
