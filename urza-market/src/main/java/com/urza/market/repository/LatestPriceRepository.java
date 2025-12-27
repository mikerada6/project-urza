package com.urza.market.repository;

import com.urza.market.entity.LatestPrice;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Repository for latest price snapshots.
 * Uses composite key (printing_id, price_type).
 */
@Repository
public interface LatestPriceRepository extends JpaRepository<LatestPrice, LatestPrice.LatestPriceId> {

    /**
     * Find all latest prices for a specific card (all price types).
     */
    @Query("SELECT lp FROM LatestPrice lp WHERE lp.id.printingId = :printingId")
    List<LatestPrice> findAllByPrintingId(@Param("printingId") UUID printingId);

    /**
     * Find all latest prices for multiple cards (bulk query).
     */
    @Query("SELECT lp FROM LatestPrice lp WHERE lp.id.printingId IN :printingIds")
    List<LatestPrice> findAllByPrintingIdIn(@Param("printingIds") List<UUID> printingIds);

    /**
     * Find top price gainers (positive price change percentage).
     * Filters by price type and sorts by price_change_pct descending.
     */
    @Query("SELECT lp FROM LatestPrice lp " +
           "WHERE lp.id.priceType = :priceType " +
           "AND lp.priceChangePct > 0 " +
           "AND lp.previousPrice IS NOT NULL " +
           "ORDER BY lp.priceChangePct DESC")
    List<LatestPrice> findTopGainers(@Param("priceType") String priceType, Pageable pageable);

    /**
     * Find top price losers (negative price change percentage).
     * Filters by price type and sorts by price_change_pct ascending.
     */
    @Query("SELECT lp FROM LatestPrice lp " +
           "WHERE lp.id.priceType = :priceType " +
           "AND lp.priceChangePct < 0 " +
           "AND lp.previousPrice IS NOT NULL " +
           "ORDER BY lp.priceChangePct ASC")
    List<LatestPrice> findTopLosers(@Param("priceType") String priceType, Pageable pageable);
}
