package com.urza.common.enums.card;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum CardCategory implements ScryfallEnum {
    ART("Art", "Art cards and similar"),
    SUPPLEMENTAL("Supplemental", "Supplemental cards (tokens, emblems, planes)"),
    INFO("Info", "Informational cards"),
    BASIC_LAND("Basic Land", "Basic land cards"),
    NON_BASIC_LAND("Non-Basic Land", "Non-basic land cards"),
    FUNCTIONAL("Functional", "Playable functional cards"),
    UNKNOWN("Unknown", "Unrecognized category from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    CardCategory(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
