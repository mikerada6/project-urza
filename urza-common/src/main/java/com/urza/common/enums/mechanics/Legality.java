package com.urza.common.enums.mechanics;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Legality implements ScryfallEnum {
    LEGAL("Legal", "Card is legal in this format"),
    NOT_LEGAL("Not Legal", "Card is not legal in this format"),
    RESTRICTED("Restricted", "Limited to one copy per deck"),
    BANNED("Banned", "Card is banned in this format"),
    UNKNOWN("Unknown", "Unrecognized legality from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Legality(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
