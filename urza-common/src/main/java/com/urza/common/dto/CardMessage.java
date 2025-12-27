package com.urza.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Normalized card message containing all card data in structured format.
 * Sent by Ingestor after parsing Scryfall JSON.
 * Consumed by Catalog for storage and deduplication.
 *
 * NOTE: All enum fields are sent as raw strings from Scryfall.
 * Consumers should use EnumLookupService to convert to enums.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CardMessage implements Serializable {

    // File Metadata - for staleness checking
    private LocalDateTime fileTimestamp;  // Extracted from filename (e.g., 20220224221448)

    // Observability Metadata - for job correlation and latency tracking
    private String jobId;                 // UUID of the ingestion job (for correlation)
    private LocalDateTime publishedAt;    // Timestamp when message was published (for latency tracking)

    // Card Core Data
    private String oracleId;
    private String name;
    private String layout;
    private String category;  // Derived from card attributes
    private Double manaValue;
    private List<String> colorIdentity;
    private List<String> colorIndicator;
    private Boolean reserved;

    // Card Faces (for multi-face cards)
    private List<CardFaceData> faces;

    // Printing Data
    private CardPrintingData printing;

    // Images
    private List<CardImageData> images;

    // Legalities
    private List<CardLegalityData> legalities;

    /**
     * Card face data for modal/transform/split cards.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CardFaceData implements Serializable {
        private Integer faceIndex;
        private String name;
        private String manaCost;
        private String typeLine;
        private String oracleText;
        private String flavorText;
        private String watermark;
        private String artist;
        private String illustrationId;
        private String power;
        private String toughness;
        private String loyalty;
        private String defense;
        private List<String> colors;
        private List<String> keywords;
        private List<String> supertypes;
        private List<String> types;
        private List<String> subtypes;
    }

    /**
     * Card printing specific data.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CardPrintingData implements Serializable {
        private String printingId;
        private String setCode;
        private String collectorNumber;
        private String rarity;
        private String flavorName;
        private String lang;
        private String borderColor;
        private String frame;
        private String securityStamp;
        private List<String> finishes;
        private List<String> games;
        private List<String> promoTypes;
        private List<String> frameEffects;
        private List<Integer> attractionLights;
        private String variationOf;  // UUID as string
        private Boolean fullArt;
        private Boolean textless;
        private Boolean promo;
        private Boolean reprint;
        private Boolean oversized;
    }

    /**
     * Image data for a card.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CardImageData implements Serializable {
        private Integer faceIndex;
        private String imageFormat;  // png, large, normal, small, art_crop, border_crop
        private String imageUrl;
    }

    /**
     * Legality data for a format.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CardLegalityData implements Serializable {
        private String format;
        private String status;  // legal, not_legal, restricted, banned
    }
}
