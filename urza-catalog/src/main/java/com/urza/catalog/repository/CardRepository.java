package com.urza.catalog.repository;

import com.urza.catalog.dto.CardAutocompleteDto;
import com.urza.catalog.entity.Card;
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
public interface CardRepository extends JpaRepository<Card, UUID> {

    @Query("SELECT c.contentHash FROM Card c WHERE c.oracleId = :oracleId")
    Optional<String> findContentHashByOracleId(@Param("oracleId") UUID oracleId);

    @Query("SELECT c.dataTimestamp FROM Card c WHERE c.oracleId = :oracleId")
    Optional<java.time.LocalDateTime> findDataTimestampByOracleId(@Param("oracleId") UUID oracleId);

    boolean existsByOracleId(UUID oracleId);

    /**
     * Autocomplete search for cards by name (case-insensitive partial match).
     * Returns minimal info for fast typeahead suggestions.
     *
     * Uses native query with single join to card_printings for popularity ranking.
     * Ordered by: prefix matches first, then by popularity (printing count), then by name length, then alphabetically.
     */
    @Query(value = """
        SELECT
            c.oracle_id AS oracleId,
            c.name AS name
        FROM cards c
        LEFT JOIN card_printings cp ON c.oracle_id = cp.oracle_id
        WHERE LOWER(c.name) LIKE LOWER('%' || CAST(:query AS TEXT) || '%')
        GROUP BY c.oracle_id, c.name
        ORDER BY
            CASE
                WHEN LOWER(c.name) LIKE LOWER(CAST(:query AS TEXT) || '%') THEN 0
                ELSE 1
            END,
            COUNT(cp.id) DESC,
            LENGTH(c.name),
            c.name
        LIMIT :limit
        """, nativeQuery = true)
    List<CardAutocompleteProjection> findByNameContainingIgnoreCase(
            @Param("query") String query,
            @Param("limit") int limit
    );

    /**
     * Projection interface for autocomplete results.
     * Spring Data JPA will map native query results to this interface.
     */
    interface CardAutocompleteProjection {
        UUID getOracleId();
        String getName();
    }

    /**
     * Find card by oracle ID with faces eagerly fetched.
     * Use this for card detail views to avoid N+1 queries.
     */
    @Query("SELECT c FROM Card c LEFT JOIN FETCH c.faces WHERE c.oracleId = :oracleId")
    Optional<Card> findByIdWithFaces(@Param("oracleId") UUID oracleId);

    /**
     * Search cards by name with pagination.
     * Case-insensitive partial match. Sorting handled by Pageable.
     */
    @Query("SELECT c FROM Card c WHERE LOWER(c.name) LIKE LOWER(CONCAT('%', :query, '%'))")
    Page<Card> searchByName(@Param("query") String query, Pageable pageable);

    /**
     * Get all cards with pagination. Sorting handled by Pageable.
     */
    @Query("SELECT c FROM Card c")
    Page<Card> findAllOrdered(Pageable pageable);

    /**
     * Count total printings for a card.
     */
    @Query("SELECT COUNT(cp) FROM CardPrinting cp WHERE cp.card.oracleId = :oracleId")
    int countPrintingsByOracleId(@Param("oracleId") UUID oracleId);

    /**
     * Get all cards with names of 2 or fewer characters.
     * Used for short card name autocomplete optimization.
     * Returns oracle ID and name for frontend caching.
     */
    @Query("SELECT c.oracleId AS oracleId, c.name AS name FROM Card c WHERE LENGTH(c.name) <= 2 ORDER BY c.name")
    List<CardAutocompleteProjection> findShortCards();
}
