package com.urza.common.enums.card;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Layout implements ScryfallEnum {
    NORMAL("Normal", "Standard single-faced card"),
    SPLIT("Split", "Split card with two halves"),
    FLIP("Flip", "Card that flips upside down"),
    TRANSFORM("Transform", "Double-faced card that transforms"),
    MODAL_DFC("Modal DFC", "Modal double-faced card"),
    MELD("Meld", "Card that melds with another"),
    LEVELER("Leveler", "Leveler card"),
    CLASS("Class", "Class enchantment card"),
    SAGA("Saga", "Saga enchantment card"),
    ADVENTURE("Adventure", "Creature with adventure"),
    MUTATE("Mutate", "Mutate creature card"),
    PROTOTYPE("Prototype", "Prototype artifact creature"),
    BATTLE("Battle", "Battle card"),
    PLANAR("Planar", "Planar card"),
    SCHEME("Scheme", "Scheme card"),
    VANGUARD("Vanguard", "Vanguard card"),
    TOKEN("Token", "Token card"),
    DOUBLE_FACED_TOKEN("Double-Faced Token", "Token with two faces"),
    EMBLEM("Emblem", "Emblem card"),
    AUGMENT("Augment", "Augment card"),
    HOST("Host", "Host card"),
    ART_SERIES("Art Series", "Art series card"),
    REVERSIBLE_CARD("Reversible Card", "Card that can be played either direction"),
    CASE("Case", "Case card"),
    UNKNOWN("Unknown", "Unrecognized layout from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Layout(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
