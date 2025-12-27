package com.urza.common.enums.printing;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum BorderColor implements ScryfallEnum {
    BLACK("Black", "Standard black border"),
    WHITE("White", "White border (core sets, reprints)"),
    BORDERLESS("Borderless", "No border"),
    SILVER("Silver", "Silver border (Un-sets)"),
    GOLD("Gold", "Gold border (World Championship decks)"),
    YELLOW("Yellow", "Yellow border"),
    UNKNOWN("Unknown", "Unrecognized border color from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    BorderColor(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
