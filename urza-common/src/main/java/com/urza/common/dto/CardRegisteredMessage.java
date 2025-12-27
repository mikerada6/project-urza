package com.urza.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Message published by Catalog when a new card printing is registered.
 * Consumed by Market and Collection to populate their local reference caches.
 * Contains comprehensive card information for denormalized caching.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CardRegisteredMessage implements Serializable {

    // Printing ID (primary key in catalog)
    private String printingId;

    // Oracle ID (card abstract ID)
    private String oracleId;

    // Reference data for denormalized lookups
    private String cardName;
    private String setCode;
    private String setName;
    private String collectorNumber;
    private String rarity;
}
