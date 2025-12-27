package com.urza.common.enums.base;

/**
 * Base interface for all Scryfall-compatible enums in the system.
 * Provides standardized methods for display, description, and lookup.
 */
public interface ScryfallEnum {

    /**
     * Returns the enum constant name (e.g., "ART_CROP").
     * Used as the key for Scryfall API mapping.
     */
    String name();

    /**
     * Returns a human-readable display name for UI rendering.
     * Example: "Art Crop" for ImageFormat.ART_CROP
     */
    String getDisplayName();

    /**
     * Returns a detailed description for tooltips, documentation, or help text.
     * Example: "A cropped image showing only the card's artwork"
     */
    String getDescription();
}
