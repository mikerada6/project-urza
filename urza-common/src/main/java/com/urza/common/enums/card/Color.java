package com.urza.common.enums.card;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Color implements ScryfallEnum {
    W("White", "White mana"),
    U("Blue", "Blue mana"),
    B("Black", "Black mana"),
    R("Red", "Red mana"),
    G("Green", "Green mana"),
    C("Colorless", "Colorless mana"),
    UNKNOWN("Unknown", "Unrecognized color from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Color(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
