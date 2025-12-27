package com.urza.ingestor.service;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.urza.common.util.FileTimestampUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

/**
 * Streaming JSON parser for large Scryfall bulk data files.
 * Processes card-by-card to avoid loading entire file into memory.
 */
@Slf4j
@Service
public class ScryfallJsonParser {

    private final ObjectMapper objectMapper;
    private final JsonFactory jsonFactory;

    public ScryfallJsonParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.jsonFactory = new JsonFactory();
    }

    /**
     * Streams a Scryfall bulk JSON file and processes each card object.
     *
     * @param filePath Path to the JSON file
     * @param cardConsumer Consumer that processes each card JsonNode
     * @return Total number of cards processed
     */
    public int streamJsonFile(String filePath, Consumer<JsonNode> cardConsumer) throws IOException {
        File file = new File(filePath);

        if (!file.exists()) {
            throw new IOException("File not found: " + filePath);
        }

        if (!file.canRead()) {
            throw new IOException("Cannot read file: " + filePath);
        }

        // Extract and format timestamp for human-readable logging
        LocalDateTime timestamp = FileTimestampUtil.extractTimestamp(file.getName());
        String timestampStr = timestamp != null
                ? " [" + timestamp.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) + "]"
                : "";

        double fileSizeMB = file.length() / (1024.0 * 1024.0);
        log.info("Starting to stream JSON file: {} ({} MB){}",
                file.getName(),
                String.format("%.1f", fileSizeMB),
                timestampStr);

        int processedCount = 0;

        try (JsonParser parser = jsonFactory.createParser(file)) {

            // Verify we start with an array
            if (parser.nextToken() != JsonToken.START_ARRAY) {
                throw new IOException("Expected JSON array at root");
            }

            // Stream each object in the array
            while (parser.nextToken() == JsonToken.START_OBJECT) {
                JsonNode cardNode = objectMapper.readTree(parser);

                try {
                    cardConsumer.accept(cardNode);
                    processedCount++;

                    if (processedCount % 1000 == 0) {
                        log.debug("Processed {} cards...", processedCount);
                    }
                } catch (Exception e) {
                    log.error("Error processing card at index {}: {}", processedCount, e.getMessage());
                    // Continue processing other cards
                }
            }

            log.info("Completed streaming. Total cards processed: {}", processedCount);
        }

        return processedCount;
    }

    /**
     * Quick file validation - checks if file exists and is readable JSON array.
     */
    public boolean validateJsonFile(String filePath) {
        try {
            File file = new File(filePath);
            if (!file.exists() || !file.canRead()) {
                return false;
            }

            try (JsonParser parser = jsonFactory.createParser(file)) {
                return parser.nextToken() == JsonToken.START_ARRAY;
            }
        } catch (Exception e) {
            log.error("File validation failed for {}: {}", filePath, e.getMessage());
            return false;
        }
    }

    /**
     * Gets file size in bytes.
     */
    public long getFileSize(String filePath) {
        return new File(filePath).length();
    }
}
