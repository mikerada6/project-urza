package com.urza.common.util;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utility for extracting timestamps from Scryfall bulk file names.
 * Example: "unique-artwork-20220224221448.json" -> 2022-02-24 22:14:48
 */
public final class FileTimestampUtil {

    private FileTimestampUtil() {
        throw new UnsupportedOperationException("Utility class");
    }

    // Pattern: matches 14 digits at end of filename before .json
    // Example: default-cards-20251222100856.json
    private static final Pattern TIMESTAMP_PATTERN = Pattern.compile("(\\d{14})\\.json$");
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /**
     * Extracts timestamp from Scryfall bulk file name.
     *
     * @param fileName File name (with or without path)
     * @return LocalDateTime of when file was generated, or null if no timestamp found
     */
    public static LocalDateTime extractTimestamp(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return null;
        }

        // Extract just the filename if full path provided
        String name = fileName.contains("/")
                ? fileName.substring(fileName.lastIndexOf('/') + 1)
                : fileName.contains("\\")
                ? fileName.substring(fileName.lastIndexOf('\\') + 1)
                : fileName;

        Matcher matcher = TIMESTAMP_PATTERN.matcher(name);
        if (!matcher.find()) {
            return null;
        }

        String timestampStr = matcher.group(1);
        try {
            return LocalDateTime.parse(timestampStr, FORMATTER);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Checks if file has a valid timestamp in its name.
     */
    public static boolean hasTimestamp(String fileName) {
        return extractTimestamp(fileName) != null;
    }
}
