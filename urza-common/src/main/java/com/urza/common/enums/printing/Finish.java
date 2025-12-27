package com.urza.common.enums.printing;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Finish implements ScryfallEnum {
    NONFOIL("Non-foil", "Standard non-foil finish"),
    FOIL("Foil", "Traditional foil finish"),
    ETCHED("Etched", "Etched foil finish"),
    GLOSSY("Glossy", "Glossy finish"),
    UNKNOWN("Unknown", "Unrecognized finish from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Finish(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
