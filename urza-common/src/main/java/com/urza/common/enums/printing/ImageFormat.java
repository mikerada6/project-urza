package com.urza.common.enums.printing;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum ImageFormat implements ScryfallEnum {
    PNG("PNG", "PNG image format"),
    BORDER_CROP("Border Crop", "Full card with border crop"),
    ART_CROP("Art Crop", "Cropped artwork only"),
    LARGE("Large", "Large resolution image"),
    NORMAL("Normal", "Normal resolution image"),
    SMALL("Small", "Small thumbnail image"),
    UNKNOWN("Unknown", "Unrecognized image format from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    ImageFormat(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
