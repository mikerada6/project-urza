package com.urza.common.enums.printing;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum ImageStatus implements ScryfallEnum {
    // Download tracking statuses
    PENDING("Pending", "Image registered but not yet downloaded"),
    DOWNLOADING("Downloading", "Image download in progress"),
    DOWNLOADED("Downloaded", "Image successfully downloaded and stored locally"),
    DOWNLOAD_FAILED("Download Failed", "Image download failed"),

    // Scryfall quality statuses
    MISSING("Missing", "No image available from Scryfall"),
    PLACEHOLDER("Placeholder", "Temporary placeholder image"),
    LOWRES("Low Resolution", "Low resolution scan"),
    HIGHRES_SCAN("High Resolution Scan", "High quality scanned image"),

    UNKNOWN("Unknown", "Unrecognized image status from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    ImageStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
