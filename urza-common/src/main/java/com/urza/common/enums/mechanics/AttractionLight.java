package com.urza.common.enums.mechanics;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum AttractionLight implements ScryfallEnum {
    ONE("1", "Attraction light number 1"),
    TWO("2", "Attraction light number 2"),
    THREE("3", "Attraction light number 3"),
    FOUR("4", "Attraction light number 4"),
    FIVE("5", "Attraction light number 5"),
    SIX("6", "Attraction light number 6"),
    UNKNOWN("Unknown", "Unrecognized attraction light from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    AttractionLight(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
