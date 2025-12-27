package com.urza.market.repository;

import com.urza.market.entity.PriceHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface PriceHistoryRepository extends JpaRepository<PriceHistory, Long> {

    /**
     * Find all price history for a card and price type.
     */
    List<PriceHistory> findByPrintingIdAndPriceTypeOrderByPriceDateDesc(UUID printingId, String priceType);

    /**
     * Find price history for a card and price type within a date range.
     */
    @Query("SELECT ph FROM PriceHistory ph WHERE ph.printingId = :printingId " +
           "AND ph.priceType = :priceType " +
           "AND ph.priceDate BETWEEN :startDate AND :endDate ORDER BY ph.priceDate DESC")
    List<PriceHistory> findPriceHistoryInRange(
            @Param("printingId") UUID printingId,
            @Param("priceType") String priceType,
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);

    /**
     * Check if price already exists for this card, price type, and timestamp (deduplication).
     * Tall table format: Must check all three fields.
     */
    boolean existsByPrintingIdAndPriceTypeAndPriceDate(
            UUID printingId,
            String priceType,
            LocalDateTime priceDate);

    /**
     * Find all distinct (printing_id, price_type) combinations.
     * Used for rebuilding latest_prices table.
     */
    @Query("SELECT DISTINCT ph.printingId, ph.priceType FROM PriceHistory ph")
    List<Object[]> findDistinctCardPriceTypeCombinations();

    /**
     * Get latest 2 prices for each (printing_id, price_type) combination.
     * Uses window function ROW_NUMBER() for optimal performance.
     *
     * Returns: printing_id, price_type, price, price_date, rank
     * Where rank = 1 is latest, rank = 2 is previous
     *
     * This query processes 300k+ combinations in ~2-5 seconds instead of 54+ hours.
     */
    @Query(value = """
        WITH ranked_prices AS (
            SELECT
                printing_id,
                price_type,
                price,
                price_date,
                ROW_NUMBER() OVER (
                    PARTITION BY printing_id, price_type
                    ORDER BY price_date DESC
                ) as rn
            FROM price_history
        )
        SELECT
            printing_id,
            price_type,
            price,
            price_date,
            rn
        FROM ranked_prices
        WHERE rn <= 2
        ORDER BY printing_id, price_type, rn
        """, nativeQuery = true)
    List<Object[]> findLatestTwoPricesForAllCombinations();
}
