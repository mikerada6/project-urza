package com.urza.common.enums.system;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Component implements ScryfallEnum {
    PRIMARY("Primary", "Primary card face"),
    TOKEN("Token", "Token component"),
    MELD_PART("Meld Part", "Part of a meld pair"),
    MELD_RESULT("Meld Result", "Melded result card"),
    COMBO_PIECE("Combo Piece", "Part of a multi-card combination"),
    UNKNOWN("Unknown", "Unrecognized component from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Component(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
