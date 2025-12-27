package com.urza.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * Message DTO for broadcasting card registration events.
 * Sent by Catalog service when a new card is registered.
 *
 * NOTE: All enum fields are sent as raw strings.
 * Consumers should use EnumLookupService to convert to enums.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CardDefinitionMessage implements Serializable {

    private String printingId;
    private String oracleId;
    private String cardName;
    private String setCode;
    private String setName;
    private String collectorNumber;
    private String rarity;
    private List<String> finishes;
    private List<String> colors;
    private List<String> colorIdentity;
    private String manaCost;
    private Double manaValue;
    private String typeLine;
    private String layout;
}
