package com.urza.catalog.repository;

import com.urza.catalog.entity.CardPrinting;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CardPrintingRepository extends JpaRepository<CardPrinting, UUID> {

    @Query("SELECT cp.contentHash FROM CardPrinting cp WHERE cp.id = :id")
    Optional<String> findContentHashById(@Param("id") UUID id);

    @Query("SELECT cp.dataTimestamp FROM CardPrinting cp WHERE cp.id = :id")
    Optional<java.time.LocalDateTime> findDataTimestampById(@Param("id") UUID id);

    boolean existsById(UUID id);

    Optional<CardPrinting> findBySetCodeAndCollectorNumber(String setCode, String collectorNumber);

    /**
     * Find all printings for a card by Oracle ID with pagination.
     * Eagerly fetches card and images to avoid N+1 queries and enable sorting by card fields.
     * Sorting handled by Pageable.
     */
    @Query(value = "SELECT DISTINCT cp FROM CardPrinting cp LEFT JOIN FETCH cp.card LEFT JOIN FETCH cp.images WHERE cp.card.oracleId = :oracleId",
            countQuery = "SELECT COUNT(cp) FROM CardPrinting cp WHERE cp.card.oracleId = :oracleId")
    Page<CardPrinting> findByOracleIdWithImages(@Param("oracleId") UUID oracleId, Pageable pageable);

    /**
     * Find a specific printing by ID with images eagerly fetched.
     */
    @Query("SELECT cp FROM CardPrinting cp LEFT JOIN FETCH cp.images WHERE cp.id = :printingId")
    Optional<CardPrinting> findByIdWithImages(@Param("printingId") UUID printingId);

    /**
     * Find all printings in a specific set with pagination.
     * Eagerly fetches card and images to avoid N+1 queries and enable sorting by card fields.
     * Sorting handled by Pageable.
     */
    @Query(value = "SELECT DISTINCT cp FROM CardPrinting cp LEFT JOIN FETCH cp.card LEFT JOIN FETCH cp.images WHERE LOWER(cp.setCode) = LOWER(:setCode)",
            countQuery = "SELECT COUNT(cp) FROM CardPrinting cp WHERE LOWER(cp.setCode) = LOWER(:setCode)")
    Page<CardPrinting> findBySetCodeWithImages(@Param("setCode") String setCode, Pageable pageable);

    /**
     * Get distinct sets for a card, with printing count per set.
     * Returns set_code and set_name for each unique set this card appears in.
     */
    @Query(value = """
        SELECT cp.set_code as setCode,
               ms.name as setName,
               COUNT(cp.id) as printingCount
        FROM card_printings cp
        JOIN magic_sets ms ON cp.set_code = ms.code
        WHERE cp.oracle_id = :oracleId
        GROUP BY cp.set_code, ms.name, ms.released_at
        ORDER BY ms.released_at DESC
        """, nativeQuery = true)
    List<SetProjection> findDistinctSetsByOracleId(@Param("oracleId") UUID oracleId);

    /**
     * Projection interface for set summary results.
     */
    interface SetProjection {
        String getSetCode();
        String getSetName();
        Integer getPrintingCount();
    }
}
