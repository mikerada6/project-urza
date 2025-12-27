package com.urza.catalog.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.urza.common.dto.CardMessage;
import com.urza.common.dto.SetMessage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/**
 * Utility for calculating content hashes for deduplication.
 *
 * Debug mode: Set system property -Durza.hash.debug=true to log full hash inputs
 */
public class HashUtil {

    private static final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    private static final boolean DEBUG_HASH = Boolean.getBoolean("urza.hash.debug");
    private static int debugCardCount = 0;
    private static final int MAX_DEBUG_CARDS = 5;  // Only log first 5 cards to avoid spam

    /**
     * Calculates SHA-256 hash of SetMessage for deduplication.
     */
    public static String calculateSetHash(SetMessage message) {
        try {
            String json = objectMapper.writeValueAsString(message);
            return sha256(json);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize SetMessage", e);
        }
    }

    /**
     * Calculates SHA-256 hash of CARD CORE data only (oracle_id, name, layout, faces, etc.).
     * Excludes printing-specific data (flavor text, artist, watermark, illustration_id).
     */
    public static String calculateCardHash(CardMessage message) {
        try {
            // Extract only oracle face data (exclude printing-specific fields)
            final List<OracleFaceData> oracleFaces = message.getFaces() != null
                    ? message.getFaces().stream()
                            .map(face -> new OracleFaceData(
                                    face.getFaceIndex(),
                                    face.getName(),
                                    face.getManaCost(),
                                    face.getTypeLine(),
                                    face.getOracleText(),
                                    face.getPower(),
                                    face.getToughness(),
                                    face.getLoyalty(),
                                    face.getDefense(),
                                    face.getColors(),
                                    face.getKeywords(),
                                    face.getSupertypes(),
                                    face.getTypes(),
                                    face.getSubtypes()
                            ))
                            .toList()
                    : null;

            // Build a hash-only object with card core fields
            // NOTE: legalities are excluded because they change frequently (bans, format changes, etc.)
            // and are metadata about tournament status, not the actual card oracle data
            var cardData = new Object() {
                public final String oracleId = message.getOracleId();
                public final String name = message.getName();
                public final String layout = message.getLayout();
                public final String category = message.getCategory();
                public final Double manaValue = message.getManaValue();
                public final List<String> colorIdentity = message.getColorIdentity();
                public final List<String> colorIndicator = message.getColorIndicator();
                public final Boolean reserved = message.getReserved();
                public final List<OracleFaceData> faces = oracleFaces;
                // legalities intentionally excluded - they are tournament metadata, not oracle data
            };

            String json = objectMapper.writeValueAsString(cardData);

            // Debug logging to understand hash changes (enable with -Durza.hash.debug=true)
            if (DEBUG_HASH && debugCardCount < MAX_DEBUG_CARDS) {
                synchronized (HashUtil.class) {
                    if (debugCardCount < MAX_DEBUG_CARDS) {
                        debugCardCount++;
                        System.out.println("=== CARD HASH DEBUG #" + debugCardCount + " ===");
                        System.out.println("Card: " + message.getName() + " (" + message.getOracleId() + ")");
                        System.out.println("Hash input JSON: " + json);
                        System.out.println("Hash: " + sha256(json));
                        System.out.println("=====================================");
                    }
                }
            }

            return sha256(json);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize Card core data", e);
        }
    }

    /**
     * Oracle-only face data (excludes printing-specific fields like artist, flavor text).
     */
    private record OracleFaceData(
            Integer faceIndex,
            String name,
            String manaCost,
            String typeLine,
            String oracleText,
            String power,
            String toughness,
            String loyalty,
            String defense,
            List<String> colors,
            List<String> keywords,
            List<String> supertypes,
            List<String> types,
            List<String> subtypes
    ) {}

    /**
     * Calculates SHA-256 hash of PRINTING data only (set, rarity, finishes, images, etc.).
     * Includes printing-specific face data (flavor text, artist, watermark).
     * Excludes card oracle data.
     */
    public static String calculatePrintingHash(CardMessage message) {
        try {
            // Extract only printing-specific face data (exclude oracle fields)
            final List<PrintingFaceData> printingFacesList = message.getFaces() != null
                    ? message.getFaces().stream()
                            .map(face -> new PrintingFaceData(
                                    face.getFaceIndex(),
                                    face.getFlavorText(),
                                    face.getWatermark(),
                                    face.getArtist(),
                                    face.getIllustrationId()
                            ))
                            .toList()
                    : null;

            // Build a hash-only object with printing fields
            var printingData = new Object() {
                public final CardMessage.CardPrintingData printing = message.getPrinting();
                public final List<CardMessage.CardImageData> images = message.getImages();
                public final List<PrintingFaceData> printingFaces = printingFacesList;
            };

            String json = objectMapper.writeValueAsString(printingData);
            return sha256(json);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize Printing data", e);
        }
    }

    /**
     * Printing-only face data (excludes oracle fields like oracle text, power/toughness).
     */
    private record PrintingFaceData(
            Integer faceIndex,
            String flavorText,
            String watermark,
            String artist,
            String illustrationId
    ) {}

    /**
     * Calculates SHA-256 hash of string content.
     */
    private static String sha256(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    /**
     * Converts byte array to hex string.
     */
    private static String bytesToHex(byte[] bytes) {
        StringBuilder result = new StringBuilder();
        for (byte b : bytes) {
            result.append(String.format("%02x", b));
        }
        return result.toString();
    }
}
