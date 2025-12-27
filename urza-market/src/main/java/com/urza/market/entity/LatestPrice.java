package com.urza.market.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Latest price snapshot for each card and price type combination.
 * Tall table format: Each price type is a separate row.
 * Updated with each price.update event.
 *
 * Benefits:
 * - Fast lookups for current prices
 * - Easily adapt to new price types
 * - Tracks price changes with percentage calculation
 *
 * Example rows:
 * | printing_id | price_type | price | previous_price | price_change_pct |
 * |-------------|------------|-------|----------------|------------------|
 * | abc-123     | usd        | 1.50  | 1.45           | +3.45            |
 * | abc-123     | usd_foil   | 3.00  | 2.80           | +7.14            |
 */
@Entity
@Table(name = "latest_prices",
       indexes = {
           @Index(name = "idx_latest_prices_type",
                  columnList = "price_type"),
           @Index(name = "idx_latest_prices_date",
                  columnList = "price_date"),
           @Index(name = "idx_latest_prices_change",
                  columnList = "price_change_pct")
       })
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LatestPrice {

    @EmbeddedId
    private LatestPriceId id;

    /**
     * Current price value.
     */
    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    /**
     * Previous price (before this update) for change calculation.
     */
    @Column(name = "previous_price", precision = 10, scale = 2)
    private BigDecimal previousPrice;

    /**
     * Percentage change from previous price.
     * Positive = price increased, Negative = price decreased
     */
    @Column(name = "price_change_pct", precision = 6, scale = 2)
    private BigDecimal priceChangePct;

    @Column(name = "price_date", nullable = false)
    private LocalDateTime priceDate;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /**
     * Composite primary key for (printing_id, price_type).
     * Uses @Embeddable for cleaner JPA handling.
     */
    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LatestPriceId implements Serializable {

        @Column(name = "printing_id", columnDefinition = "UUID")
        private UUID printingId;

        @Column(name = "price_type", length = 50)
        private String priceType;
    }
}
