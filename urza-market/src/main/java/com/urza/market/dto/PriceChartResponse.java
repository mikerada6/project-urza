package com.urza.market.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Optimized response for charting - aggregates multiple price types per day.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceChartResponse {

    private UUID printingId;
    private String cardName; // From card_registry
    private LocalDate startDate;
    private LocalDate endDate;
    private List<ChartDataPoint> dataPoints;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChartDataPoint {
        private LocalDate date;
        private BigDecimal usd;
        private BigDecimal usdFoil;
        private BigDecimal eur;
        private BigDecimal eurFoil;
        private BigDecimal tix;
    }
}
