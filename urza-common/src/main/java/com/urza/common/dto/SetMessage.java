package com.urza.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Message DTO for broadcasting set data.
 * Sent by Ingestor from Scryfall /sets API.
 * Consumed by Catalog to populate magic_sets table.
 *
 * NOTE: All enum fields are sent as raw strings from Scryfall.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SetMessage implements Serializable {

    // Observability Metadata - for job correlation and latency tracking
    private String jobId;                 // UUID of the ingestion job (for correlation)
    private LocalDateTime publishedAt;    // Timestamp when message was published (for latency tracking)

    private String id;  // UUID as string
    private String code;
    private String mtgoCode;
    private String arenaCode;
    private Integer tcgplayerId;
    private String name;
    private String setType;
    private LocalDate releasedAt;
    private String blockCode;
    private String blockName;
    private String parentSetCode;
    private Integer cardCount;
    private Integer printedSize;
    private Boolean digital;
    private Boolean foilOnly;
    private Boolean nonfoilOnly;
    private String scryfallUri;
    private String uri;
    private String iconSvgUri;
    private String searchUri;
}
