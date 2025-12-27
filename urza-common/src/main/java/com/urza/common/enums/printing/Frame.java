package com.urza.common.enums.printing;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Frame implements ScryfallEnum {
    FRAME_1993("1993", "Original Alpha frame"),
    FRAME_1997("1997", "Fifth Edition update"),
    FRAME_2003("2003", "Modern frame (8th Edition)"),
    FRAME_2015("2015", "M15 frame update"),
    FUTURE("Future", "Future Sight frame"),
    UNKNOWN("Unknown", "Unrecognized frame from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Frame(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
