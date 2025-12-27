package com.urza.catalog.util;

import com.urza.common.enums.card.CardCategory;

import java.util.Arrays;
import java.util.List;

/**
 * Utility for computing WUBRG color sort order for Magic cards.
 *
 * Standard Magic set collation order:
 * 1. White (W)
 * 2. Blue (U)
 * 3. Black (B)
 * 4. Red (R)
 * 5. Green (G)
 * 6. Colorless/Artifacts
 * 7. Multicolor
 * 8. Non-Basic Lands
 * 9. Basic Lands
 * 10. Tokens/Emblems/Supplemental
 * 11. Art/Info Cards
 * 12. Unknown
 */
public class ColorSortUtil {

    private static final int WHITE = 1;
    private static final int BLUE = 2;
    private static final int BLACK = 3;
    private static final int RED = 4;
    private static final int GREEN = 5;
    private static final int COLORLESS = 6;
    private static final int MULTICOLOR = 7;
    private static final int NON_BASIC_LAND = 8;
    private static final int BASIC_LAND = 9;
    private static final int SUPPLEMENTAL = 10;  // Tokens, emblems, planes, dungeons
    private static final int NON_PLAYABLE = 11;   // Art cards, info cards
    private static final int UNKNOWN = 12;        // Unknown category

    /**
     * Compute the color sort order for a card based on its color identity and category.
     *
     * @param colorIdentity The card's color identity array (e.g., ["W"], ["U", "B"], [])
     * @param category The card category (BASIC_LAND, NON_BASIC_LAND, FUNCTIONAL, etc.)
     * @return Integer sort order (1-12 for complete ordering)
     */
    public static int computeColorSortOrder(String[] colorIdentity, CardCategory category) {
        // Handle non-playable cards first (these go at the end regardless of color)
        if (category == CardCategory.UNKNOWN) {
            return UNKNOWN;
        }

        if (category == CardCategory.ART || category == CardCategory.INFO) {
            return NON_PLAYABLE;
        }

        if (category == CardCategory.SUPPLEMENTAL) {
            return SUPPLEMENTAL;
        }

        // Non-basic lands (more important/interesting)
        if (category == CardCategory.NON_BASIC_LAND) {
            return NON_BASIC_LAND;
        }

        // Basic lands
        if (category == CardCategory.BASIC_LAND) {
            return BASIC_LAND;
        }

        // FUNCTIONAL cards - sort by color identity (WUBRG order)
        // Colorless (no color identity)
        if (colorIdentity == null || colorIdentity.length == 0) {
            return COLORLESS;
        }

        // Multicolor (2+ colors)
        if (colorIdentity.length > 1) {
            return MULTICOLOR;
        }

        // Monocolor - check which color (WUBRG order)
        String color = colorIdentity[0];
        return switch (color) {
            case "W" -> WHITE;
            case "U" -> BLUE;
            case "B" -> BLACK;
            case "R" -> RED;
            case "G" -> GREEN;
            default -> COLORLESS;
        };
    }

    /**
     * Compute the color sort order from a List of colors.
     */
    public static int computeColorSortOrder(List<String> colorIdentity, CardCategory category) {
        if (colorIdentity == null) {
            return computeColorSortOrder((String[]) null, category);
        }
        return computeColorSortOrder(colorIdentity.toArray(new String[0]), category);
    }

    /**
     * Get a human-readable description of the color category.
     */
    public static String getColorCategoryName(int colorSortOrder) {
        return switch (colorSortOrder) {
            case WHITE -> "White";
            case BLUE -> "Blue";
            case BLACK -> "Black";
            case RED -> "Red";
            case GREEN -> "Green";
            case COLORLESS -> "Colorless";
            case MULTICOLOR -> "Multicolor";
            case NON_BASIC_LAND -> "Non-Basic Land";
            case BASIC_LAND -> "Basic Land";
            case SUPPLEMENTAL -> "Tokens/Emblems";
            case NON_PLAYABLE -> "Art/Info";
            case UNKNOWN -> "Unknown";
            default -> "Unrecognized";
        };
    }
}
