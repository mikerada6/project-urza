package com.urza.market.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

/**
 * Request DTO for bulk price queries.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BulkPriceRequest {

    @NotEmpty(message = "Card IDs list cannot be empty")
    @Size(max = 100, message = "Maximum 100 cards per request")
    private List<UUID> printingIds;
}
