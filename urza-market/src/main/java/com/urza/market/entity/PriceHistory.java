package com.urza.market.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Time-series price history for cards with monthly partitioning.
 * Tall table format: Each price type is a separate row.
 *
 * Benefits:
 * - Easily adapt to new price types without schema changes
 * - Efficient storage for sparse price data
 * - Monthly partitioning for query performance (data back to 2022)
 *
 * Example rows for a single price update:
 * | printing_id | price_type  | price | price_date |
 * |-------------|-------------|-------|------------|
 * | abc-123     | usd         | 1.50  | 2025-12-24 |
 * | abc-123     | usd_foil    | 3.00  | 2025-12-24 |
 * | abc-123     | eur         | 1.40  | 2025-12-24 |
 */
@Entity
@Table(name = "price_history",
       indexes = {
           @Index(name = "idx_price_history_scryfall_type",
                  columnList = "printing_id, price_type, price_date"),
           @Index(name = "idx_price_history_date",
                  columnList = "price_date"),
           @Index(name = "idx_price_history_type",
                  columnList = "price_type")
       })
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "printing_id", nullable = false, columnDefinition = "UUID")
    private UUID printingId;

    /**
     * Price type identifier.
     * Common values: 'usd', 'usd_foil', 'usd_etched', 'eur', 'eur_foil', 'tix'
     * Future Scryfall price types can be added without schema changes.
     */
    @Column(name = "price_type", nullable = false, length = 50)
    private String priceType;

    /**
     * Price value in the currency/format specified by priceType.
     */
    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    /**
     * Timestamp from Scryfall bulk data file.
     * Used for partitioning (monthly) and duplicate detection.
     */
    @Column(name = "price_date", nullable = false)
    private LocalDateTime priceDate;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
