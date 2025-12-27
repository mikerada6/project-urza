package com.urza.ingestor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.urza.common.dto.CardMessage;
import com.urza.common.dto.CardMessage.*;
import com.urza.common.dto.PriceUpdateMessage;
import com.urza.ingestor.publisher.IngestionPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Processes individual card JSON nodes from Scryfall and builds normalized CardMessage.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CardProcessor {

    private final IngestionPublisher publisher;

    /**
     * Processes a single card JsonNode and publishes normalized messages.
     * @param cardNode The Scryfall card JSON
     * @param fileTimestamp Timestamp extracted from source file name (for staleness checking)
     * @param pricesOnly If true, only publishes price data (skips card message)
     */
    public ProcessingResult processCard(JsonNode cardNode, LocalDateTime fileTimestamp, boolean pricesOnly, String jobId) {
        ProcessingResult result = new ProcessingResult();

        try {
            String printingId = getText(cardNode, "id");
            if (printingId == null || printingId.isEmpty()) {
                result.failed = true;
                result.error = "Missing scryfall ID";
                return result;
            }

            if (pricesOnly) {
                // Prices-only mode: ONLY publish price updates
                if (hasPrices(cardNode)) {
                    PriceUpdateMessage priceMessage = buildPriceMessage(cardNode, fileTimestamp);
                    publisher.publishPriceUpdate(priceMessage);
                    result.pricesPublished++;
                }
            } else {
                // Normal mode: publish card data and prices
                // 1. Build and publish normalized card message
                CardMessage cardMessage = buildCardMessage(cardNode, fileTimestamp, jobId);
                publisher.publishCard(cardMessage);
                result.cardsPublished++;

                // 2. Publish separate price update if prices exist
                if (hasPrices(cardNode)) {
                    PriceUpdateMessage priceMessage = buildPriceMessage(cardNode, fileTimestamp);
                    publisher.publishPriceUpdate(priceMessage);
                    result.pricesPublished++;
                }
            }

            result.success = true;

        } catch (Exception e) {
            log.error("Error processing card: {}", e.getMessage(), e);
            result.failed = true;
            result.error = e.getMessage();
        }

        return result;
    }

    /**
     * Builds normalized CardMessage from Scryfall JSON.
     * @param cardNode The Scryfall card JSON
     * @param fileTimestamp Timestamp extracted from source file name
     * @param jobId The ingestion job UUID for correlation
     */
    private CardMessage buildCardMessage(JsonNode cardNode, LocalDateTime fileTimestamp, String jobId) {
        // Extract oracle_id - try top level first, then check card_faces
        String oracleId = extractOracleId(cardNode);

        // Extract name - handle duplicate face names
        String name = extractCardName(cardNode);

        return CardMessage.builder()
                // File metadata
                .fileTimestamp(fileTimestamp)

                // Observability metadata
                .jobId(jobId)
                .publishedAt(LocalDateTime.now())

                // Core card data
                .oracleId(oracleId)
                .name(name)
                .layout(getText(cardNode, "layout"))
                .category(deriveCategory(cardNode))
                .manaValue(getDouble(cardNode, "cmc"))
                .colorIdentity(getTextArray(cardNode, "color_identity"))
                .colorIndicator(getTextArray(cardNode, "color_indicator"))
                .reserved(getBoolean(cardNode, "reserved"))

                // Card faces
                .faces(buildCardFaces(cardNode))

                // Printing data
                .printing(buildPrintingData(cardNode))

                // Images
                .images(buildImageData(cardNode))

                // Legalities
                .legalities(buildLegalities(cardNode))

                .build();
    }

    /**
     * Extracts oracle_id from card JSON.
     * For some cards (like reversible cards), oracle_id is in card_faces, not at top level.
     */
    private String extractOracleId(JsonNode cardNode) {
        // Try top level first
        String oracleId = getText(cardNode, "oracle_id");

        // If missing, check first card face
        if (oracleId == null || oracleId.isEmpty()) {
            JsonNode cardFaces = cardNode.path("card_faces");
            if (cardFaces.isArray() && cardFaces.size() > 0) {
                oracleId = getText(cardFaces.get(0), "oracle_id");
                if (oracleId != null && !oracleId.isEmpty()) {
                    log.debug("Oracle ID found in card_faces for card: {}", getText(cardNode, "name"));
                }
            }
        }

        return oracleId;
    }

    /**
     * Extracts card name, handling cases where both faces have the same name.
     * Example: "Jinnie Fay // Jinnie Fay" should become "Jinnie Fay"
     */
    private String extractCardName(JsonNode cardNode) {
        String name = getText(cardNode, "name");

        if (name != null && name.contains(" // ")) {
            String[] parts = name.split(" // ");
            // If both parts are identical, use just one
            if (parts.length == 2 && parts[0].trim().equals(parts[1].trim())) {
                return parts[0].trim();
            }
        }

        return name;
    }

    /**
     * Builds card face data for multi-face cards.
     */
    private List<CardFaceData> buildCardFaces(JsonNode cardNode) {
        List<CardFaceData> faces = new ArrayList<>();

        JsonNode cardFaces = cardNode.path("card_faces");
        if (cardFaces.isArray() && cardFaces.size() > 0) {
            // Multi-face card
            int faceIndex = 0;
            for (JsonNode face : cardFaces) {
                faces.add(buildFaceData(face, faceIndex++));
            }
        } else {
            // Single-face card - use main card data
            faces.add(buildFaceDataFromMainCard(cardNode, 0));
        }

        return faces;
    }

    private CardFaceData buildFaceData(JsonNode faceNode, int faceIndex) {
        return CardFaceData.builder()
                .faceIndex(faceIndex)
                .name(getText(faceNode, "name"))
                .manaCost(getText(faceNode, "mana_cost"))
                .typeLine(getText(faceNode, "type_line"))
                .oracleText(getText(faceNode, "oracle_text"))
                .flavorText(getText(faceNode, "flavor_text"))
                .watermark(getText(faceNode, "watermark"))
                .artist(getText(faceNode, "artist"))
                .illustrationId(getText(faceNode, "illustration_id"))
                .power(getText(faceNode, "power"))
                .toughness(getText(faceNode, "toughness"))
                .loyalty(getText(faceNode, "loyalty"))
                .defense(getText(faceNode, "defense"))
                .colors(getTextArray(faceNode, "colors"))
                .keywords(getTextArray(faceNode, "keywords"))
                .supertypes(extractSupertypes(getText(faceNode, "type_line")))
                .types(extractTypes(getText(faceNode, "type_line")))
                .subtypes(extractSubtypes(getText(faceNode, "type_line")))
                .build();
    }

    private CardFaceData buildFaceDataFromMainCard(JsonNode cardNode, int faceIndex) {
        return CardFaceData.builder()
                .faceIndex(faceIndex)
                .name(getText(cardNode, "name"))
                .manaCost(getText(cardNode, "mana_cost"))
                .typeLine(getText(cardNode, "type_line"))
                .oracleText(getText(cardNode, "oracle_text"))
                .flavorText(getText(cardNode, "flavor_text"))
                .watermark(getText(cardNode, "watermark"))
                .artist(getText(cardNode, "artist"))
                .illustrationId(getText(cardNode, "illustration_id"))
                .power(getText(cardNode, "power"))
                .toughness(getText(cardNode, "toughness"))
                .loyalty(getText(cardNode, "loyalty"))
                .defense(getText(cardNode, "defense"))
                .colors(getTextArray(cardNode, "colors"))
                .keywords(getTextArray(cardNode, "keywords"))
                .supertypes(extractSupertypes(getText(cardNode, "type_line")))
                .types(extractTypes(getText(cardNode, "type_line")))
                .subtypes(extractSubtypes(getText(cardNode, "type_line")))
                .build();
    }

    /**
     * Builds printing-specific data.
     */
    private CardPrintingData buildPrintingData(JsonNode cardNode) {
        return CardPrintingData.builder()
                .printingId(getText(cardNode, "id"))
                .setCode(getText(cardNode, "set"))
                .collectorNumber(getText(cardNode, "collector_number"))
                .rarity(getText(cardNode, "rarity"))
                .flavorName(getText(cardNode, "flavor_name"))
                .lang(getText(cardNode, "lang"))
                .borderColor(getText(cardNode, "border_color"))
                .frame(getText(cardNode, "frame"))
                .securityStamp(getText(cardNode, "security_stamp"))
                .finishes(getTextArray(cardNode, "finishes"))
                .games(getTextArray(cardNode, "games"))
                .promoTypes(getTextArray(cardNode, "promo_types"))
                .frameEffects(getTextArray(cardNode, "frame_effects"))
                .attractionLights(getIntArray(cardNode, "attraction_lights"))
                .variationOf(getText(cardNode, "variation_of"))
                .fullArt(getBoolean(cardNode, "full_art"))
                .textless(getBoolean(cardNode, "textless"))
                .promo(getBoolean(cardNode, "promo"))
                .reprint(getBoolean(cardNode, "reprint"))
                .oversized(getBoolean(cardNode, "oversized"))
                .build();
    }

    /**
     * Builds image data from card.
     */
    private List<CardImageData> buildImageData(JsonNode cardNode) {
        List<CardImageData> images = new ArrayList<>();
        String printingId = getText(cardNode, "id");

        // Single-face card images
        JsonNode imageUris = cardNode.path("image_uris");
        if (!imageUris.isMissingNode()) {
            images.addAll(extractImageFormats(imageUris, 0));
        }

        // Multi-face card images
        JsonNode cardFaces = cardNode.path("card_faces");
        if (cardFaces.isArray()) {
            int faceIndex = 0;
            for (JsonNode face : cardFaces) {
                JsonNode faceImages = face.path("image_uris");
                if (!faceImages.isMissingNode()) {
                    images.addAll(extractImageFormats(faceImages, faceIndex));
                }
                faceIndex++;
            }
        }

        return images;
    }

    private List<CardImageData> extractImageFormats(JsonNode imageUris, int faceIndex) {
        List<CardImageData> images = new ArrayList<>();
        List<String> formats = List.of("png", "border_crop", "art_crop", "large", "normal", "small");

        for (String format : formats) {
            JsonNode urlNode = imageUris.path(format);
            if (!urlNode.isMissingNode() && !urlNode.isNull()) {
                images.add(CardImageData.builder()
                        .faceIndex(faceIndex)
                        .imageFormat(format)
                        .imageUrl(urlNode.asText())
                        .build());
            }
        }

        return images;
    }

    /**
     * Builds legality data.
     */
    private List<CardLegalityData> buildLegalities(JsonNode cardNode) {
        List<CardLegalityData> legalities = new ArrayList<>();
        JsonNode legalitiesNode = cardNode.path("legalities");

        if (!legalitiesNode.isMissingNode()) {
            legalitiesNode.fields().forEachRemaining(entry -> {
                legalities.add(CardLegalityData.builder()
                        .format(entry.getKey())
                        .status(entry.getValue().asText())
                        .build());
            });
        }

        return legalities;
    }

    /**
     * Builds price update message.
     * Dynamically extracts all price fields to support future Scryfall price formats.
     * Includes fallback data for opportunistic registration (handles race condition).
     */
    private PriceUpdateMessage buildPriceMessage(JsonNode cardNode, LocalDateTime fileTimestamp) {
        JsonNode pricesNode = cardNode.path("prices");

        // Extract all prices dynamically (future-proof for new price formats)
        Map<String, String> prices = new HashMap<>();
        if (!pricesNode.isMissingNode() && pricesNode.isObject()) {
            pricesNode.fields().forEachRemaining(entry -> {
                String key = entry.getKey();
                String value = entry.getValue().isNull() ? null : entry.getValue().asText();
                if (value != null && !value.isBlank()) {
                    prices.put(key, value);
                }
            });
        }

        // Extract oracle_id - try top level first, then check card_faces
        String oracleId = extractOracleId(cardNode);

        // Extract name - handle duplicate face names
        String name = extractCardName(cardNode);

        return PriceUpdateMessage.builder()
                .printingId(getText(cardNode, "id"))
                .prices(prices)
                .timestamp(fileTimestamp)
                .publishedAt(LocalDateTime.now())  // Track when message was published
                // Fallback data for opportunistic registration
                .oracleId(oracleId)
                .cardName(name)
                .setCode(getText(cardNode, "set"))
                .collectorNumber(getText(cardNode, "collector_number"))
                .build();
    }

    // Helper methods

    private boolean hasPrices(JsonNode cardNode) {
        JsonNode prices = cardNode.path("prices");
        if (prices.isMissingNode()) {
            return false;
        }

        return !prices.path("usd").isNull() ||
                !prices.path("usd_foil").isNull() ||
                !prices.path("usd_etched").isNull() ||
                !prices.path("eur").isNull() ||
                !prices.path("eur_foil").isNull() ||
                !prices.path("tix").isNull();
    }

    private String deriveCategory(JsonNode cardNode) {
        // Simple category derivation - can be enhanced
        String layout = getText(cardNode, "layout");
        String typeLine = getText(cardNode, "type_line");

        if (typeLine == null) return "unknown";

        if (typeLine.toLowerCase().contains("basic") && typeLine.toLowerCase().contains("land")) {
            return "basic_land";
        } else if (typeLine.toLowerCase().contains("land")) {
            return "non_basic_land";
        }

        return "functional";
    }

    private List<String> extractSupertypes(String typeLine) {
        if (typeLine == null) return List.of();

        List<String> supertypes = new ArrayList<>();
        String[] words = typeLine.split("\\s+");

        for (String word : words) {
            String lower = word.toLowerCase();
            if (lower.equals("legendary") || lower.equals("basic") || lower.equals("snow") ||
                lower.equals("world") || lower.equals("ongoing")) {
                supertypes.add(word);
            }
        }

        return supertypes;
    }

    private List<String> extractTypes(String typeLine) {
        if (typeLine == null) return List.of();

        // Split on " — " to separate types from subtypes
        String[] parts = typeLine.split(" — ");
        if (parts.length == 0) return List.of();

        String typesPart = parts[0];
        List<String> types = new ArrayList<>();
        String[] words = typesPart.split("\\s+");

        // Filter out supertypes
        for (String word : words) {
            String lower = word.toLowerCase();
            if (!lower.equals("legendary") && !lower.equals("basic") && !lower.equals("snow") &&
                !lower.equals("world") && !lower.equals("ongoing")) {
                types.add(word);
            }
        }

        return types;
    }

    private List<String> extractSubtypes(String typeLine) {
        if (typeLine == null) return List.of();

        // Split on " — " to get subtypes
        String[] parts = typeLine.split(" — ");
        if (parts.length < 2) return List.of();

        String subtypesPart = parts[1];
        return List.of(subtypesPart.trim().split("\\s+"));
    }

    private String getText(JsonNode node, String fieldName) {
        JsonNode field = node.path(fieldName);
        return (field.isMissingNode() || field.isNull()) ? null : field.asText();
    }

    private Double getDouble(JsonNode node, String fieldName) {
        JsonNode field = node.path(fieldName);
        return (field.isMissingNode() || field.isNull()) ? null : field.asDouble();
    }

    private Boolean getBoolean(JsonNode node, String fieldName) {
        JsonNode field = node.path(fieldName);
        return (field.isMissingNode() || field.isNull()) ? null : field.asBoolean();
    }

    private List<String> getTextArray(JsonNode node, String fieldName) {
        JsonNode arrayNode = node.path(fieldName);
        if (arrayNode.isMissingNode() || !arrayNode.isArray()) {
            return List.of();
        }

        List<String> result = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            if (!item.isNull()) {
                result.add(item.asText());
            }
        }
        return result;
    }

    private List<Integer> getIntArray(JsonNode node, String fieldName) {
        JsonNode arrayNode = node.path(fieldName);
        if (arrayNode.isMissingNode() || !arrayNode.isArray()) {
            return List.of();
        }

        List<Integer> result = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            if (!item.isNull()) {
                result.add(item.asInt());
            }
        }
        return result;
    }

    /**
     * Result of processing a single card.
     */
    public static class ProcessingResult {
        public boolean success = false;
        public boolean failed = false;
        public String error;
        public int cardsPublished = 0;
        public int pricesPublished = 0;
    }
}
