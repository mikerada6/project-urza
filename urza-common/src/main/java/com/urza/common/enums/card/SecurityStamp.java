package com.urza.common.enums.card;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum SecurityStamp implements ScryfallEnum {
    OVAL("Oval", "Standard holographic oval stamp"),
    TRIANGLE("Triangle", "Triangle security stamp"),
    ACORN("Acorn", "Acorn stamp for Un-set eternal legality"),
    ARENA("Arena", "Arena-specific stamp"),
    HEART("Heart", "My Little Pony heart stamp"),
    CIRCLE("Circle", "Circle security stamp"),
    UNKNOWN("Unknown", "Unrecognized security stamp from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    SecurityStamp(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
