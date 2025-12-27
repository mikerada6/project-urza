package com.urza.common.enums.card;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum CardType implements ScryfallEnum {
    CREATURE("Creature", "Creature type"),
    ARTIFACT("Artifact", "Artifact type"),
    ENCHANTMENT("Enchantment", "Enchantment type"),
    LAND("Land", "Land type"),
    PLANESWALKER("Planeswalker", "Planeswalker type"),
    INSTANT("Instant", "Instant spell"),
    SORCERY("Sorcery", "Sorcery spell"),
    TRIBAL("Tribal", "Tribal type (deprecated)"),
    BATTLE("Battle", "Battle type"),
    PLANE("Plane", "Plane card"),
    PHENOMENON("Phenomenon", "Phenomenon card"),
    SCHEME("Scheme", "Scheme card"),
    VANGUARD("Vanguard", "Vanguard card"),
    CONSPIRACY("Conspiracy", "Conspiracy card"),
    DUNGEON("Dungeon", "Dungeon card"),
    UNKNOWN("Unknown", "Unrecognized card type from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    CardType(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
