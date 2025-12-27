package com.urza.common.enums.jobs;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum JobType implements ScryfallEnum {
    CATALOG_SYNC("Catalog Sync", "Synchronize card catalog from Scryfall"),
    MARKET_SYNC("Market Sync", "Synchronize market prices"),
    IMAGE_SYNC("Image Sync", "Download and process card images"),
    BULK_IMPORT("Bulk Import", "Bulk data import operation"),
    CACHE_REFRESH("Cache Refresh", "Refresh reference caches"),
    DATA_CLEANUP("Data Cleanup", "Clean up stale or orphaned data"),
    UNKNOWN("Unknown", "Unrecognized job type - requires code update");

    private final String displayName;
    private final String description;

    JobType(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
