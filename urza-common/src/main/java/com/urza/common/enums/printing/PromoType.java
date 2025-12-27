package com.urza.common.enums.printing;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum PromoType implements ScryfallEnum {
    BOOSTERFUN("Booster Fun", "Showcase/alternate art from boosters"),
    THICK("Thick Stock", "Thick card stock treatment"),
    TEXTURED("Textured", "Textured card treatment"),
    STEPANDCOMPLEAT("Step and Compleat", "Phyrexian step and compleat promo"),
    REPRINT("Reprint", "Promotional reprint"),
    PRERELEASE("Prerelease", "Prerelease stamped promo"),
    JUDGEGIFT("Judge Gift", "Judge promotional card"),
    BUYABOX("Buy-a-Box", "Buy-a-Box promotional"),
    BUNDLE("Bundle", "Bundle promotional"),
    DATESTAMPED("Datestamped", "Prerelease with date stamp"),
    EVENT("Event", "Event promotional"),
    INSTORE("In-Store", "In-store promotional"),
    UNKNOWN("Unknown", "Unrecognized promo type from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    PromoType(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
