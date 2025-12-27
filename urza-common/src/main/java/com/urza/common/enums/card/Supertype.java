package com.urza.common.enums.card;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Supertype implements ScryfallEnum {
    LEGENDARY("Legendary", "Legendary supertype"),
    BASIC("Basic", "Basic land supertype"),
    SNOW("Snow", "Snow supertype"),
    WORLD("World", "World supertype"),
    ONGOING("Ongoing", "Ongoing scheme supertype"),
    ELITE("Elite", "Elite class supertype"),
    HOST("Host", "Host creature supertype"),
    UNKNOWN("Unknown", "Unrecognized supertype from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Supertype(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
