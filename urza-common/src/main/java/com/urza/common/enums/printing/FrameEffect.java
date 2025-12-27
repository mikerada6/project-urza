package com.urza.common.enums.printing;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum FrameEffect implements ScryfallEnum {
    LEGENDARY("Legendary", "Legendary crown frame"),
    MIRACLE("Miracle", "Miracle frame"),
    NYXTOUCHED("Nyxtouched", "Theros constellation frame"),
    DRAFT("Draft", "Conspiracy draft matters"),
    DEVOID("Devoid", "Colorless Eldrazi frame"),
    TOMBSTONE("Tombstone", "Graveyard matters icon"),
    COLORSHIFTED("Colorshifted", "Planar Chaos shifted"),
    INVERTED("Inverted", "Eventide hybrid inverted"),
    SUNMOONDFC("Sun Moon DFC", "Innistrad transform"),
    COMPASSLANDDFC("Compass Land DFC", "Ixalan transform"),
    ORIGINPWDFC("Origin PW DFC", "Magic Origins planeswalker"),
    MOONELDRAZIDFC("Moon Eldrazi DFC", "Eldritch Moon transform"),
    WAXINGANDWANINGMOONDFC("Waxing Waning Moon DFC", "Innistrad: Midnight Hunt"),
    SHOWCASE("Showcase", "Special showcase frame"),
    EXTENDEDART("Extended Art", "Extended art border"),
    COMPANION("Companion", "Companion frame"),
    ETCHED("Etched", "Etched foil treatment"),
    SNOW("Snow", "Snow frame"),
    LESSON("Lesson", "Lesson frame"),
    SHATTEREDGLASS("Shattered Glass", "Shattered glass effect"),
    CONVERTDFC("Convert DFC", "Kamigawa convert mechanic"),
    FANDFC("Fan DFC", "Fan-shaped DFC"),
    CONVERGENT("Convergent", "Convergent frame effect"),
    GALAXYFOIL("Galaxy Foil", "Galaxy foil treatment"),
    SURGEFOIL("Surge Foil", "Surge foil treatment"),
    TEXTURED("Textured", "Textured foil treatment"),
    UNKNOWN("Unknown", "Unrecognized frame effect from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    FrameEffect(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
