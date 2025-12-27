package com.urza.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Message DTO for raw Scryfall card data.
 * Sent by Ingestor with unparsed JSON from Scryfall.
 * Consumed by Catalog for deduplication and storage.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RawCardMessage implements Serializable {

    private String printingId;
    private String rawJson;
}
