package com.urza.common.enums.card;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Rarity implements ScryfallEnum {
    COMMON("Common", "Standard common card"),
    UNCOMMON("Uncommon", "Standard uncommon card"),
    RARE("Rare", "Standard rare card"),
    MYTHIC("Mythic Rare", "Mythic rare card"),
    SPECIAL("Special", "Special rarity (e.g., timeshifted)"),
    BONUS("Bonus", "Bonus sheet cards"),
    UNKNOWN("Unknown", "Unrecognized rarity from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Rarity(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
