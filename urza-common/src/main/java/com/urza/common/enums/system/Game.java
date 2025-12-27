package com.urza.common.enums.system;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Game implements ScryfallEnum {
    PAPER("Paper", "Physical paper Magic"),
    MTGO("MTGO", "Magic: The Gathering Online"),
    ARENA("Arena", "MTG Arena"),
    ASTRAL("Astral", "MTG Astral (deprecated)"),
    SEGA("Sega", "Sega Dreamcast game"),
    UNKNOWN("Unknown", "Unrecognized game platform from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Game(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
