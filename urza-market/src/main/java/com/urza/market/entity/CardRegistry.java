package com.urza.market.entity;

import com.urza.common.enums.card.Rarity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Denormalized card registry for quick lookups.
 * Populated from card.registered events from Catalog.
 *
 * Supports opportunistic registration:
 * - When price updates arrive before card.registered events
 * - Minimal data saved initially (some fields nullable)
 * - Full data updated when card.registered event arrives
 */
@Entity
@Table(name = "card_registry")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CardRegistry {

    @Id
    @Column(name = "printing_id", columnDefinition = "UUID")
    private UUID printingId;

    /**
     * Oracle ID - nullable for opportunistic registration.
     * Will be populated when card.registered event arrives.
     */
    @Column(name = "oracle_id", columnDefinition = "UUID")
    private UUID oracleId;

    /**
     * Card name - nullable for opportunistic registration.
     * Populated from PriceUpdateMessage fallback data if available.
     */
    @Column(name = "card_name")
    private String cardName;

    /**
     * Set code - nullable for opportunistic registration.
     * Populated from PriceUpdateMessage fallback data if available.
     */
    @Column(name = "set_code", length = 20)
    private String setCode;

    /**
     * Set name - always populated (defaults to "Unknown" for opportunistic registration).
     * Will be updated when card.registered event arrives.
     */
    @Column(name = "set_name", nullable = false)
    private String setName;

    /**
     * Collector number - nullable for opportunistic registration.
     * Populated from PriceUpdateMessage fallback data if available.
     */
    @Column(name = "collector_number", length = 30)
    private String collectorNumber;

    /**
     * Rarity - always populated (defaults to UNKNOWN for opportunistic registration).
     * Will be updated when card.registered event arrives.
     * Uses JdbcTypeCode to properly handle PostgreSQL mtg_rarity enum type.
     */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "rarity", nullable = false, columnDefinition = "mtg_rarity")
    private Rarity rarity;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
