package com.urza.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Message DTO for broadcasting price updates.
 * Sent by Ingestor when price data changes.
 * Consumed by Market (for history) and Collection (for valuation cache).
 *
 * Hybrid architecture (optimized for speed + resilient to race conditions):
 * - Primary: printingId lookup in CardRegistry (fast, 99% of cases)
 * - Fallback: Opportunistic registration if card not yet in registry (handles race condition)
 *
 * With 100k+ cards taking 15+ minutes to process, there's a race condition where
 * price updates arrive before card.registered events are processed.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceUpdateMessage implements Serializable {

    // Primary key - used for CardRegistry lookup
    private String printingId;

    // All prices from Scryfall as key-value pairs (e.g., "usd" -> "1.50", "eur_foil" -> "3.00")
    // This map captures all price formats, including future ones Scryfall might add
    @Builder.Default
    private Map<String, String> prices = new HashMap<>();

    // File timestamp (from Scryfall bulk data filename) for staleness checking
    private LocalDateTime timestamp;

    // Observability: Timestamp when message was published (for end-to-end latency tracking)
    private LocalDateTime publishedAt;

    // Fallback data - used for opportunistic registration if card.registered event hasn't arrived yet
    // (Race condition: price message arrives before card is in registry)
    private String oracleId;
    private String cardName;
    private String setCode;
    private String collectorNumber;
}
