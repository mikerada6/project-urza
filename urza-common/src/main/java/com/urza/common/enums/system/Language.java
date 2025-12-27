package com.urza.common.enums.system;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum Language implements ScryfallEnum {
    EN("English", "English language"),
    ES("Spanish", "Spanish language"),
    FR("French", "French language"),
    DE("German", "German language"),
    IT("Italian", "Italian language"),
    PT("Portuguese", "Portuguese language"),
    JA("Japanese", "Japanese language"),
    KO("Korean", "Korean language"),
    RU("Russian", "Russian language"),
    ZHS("Simplified Chinese", "Simplified Chinese language"),
    ZHT("Traditional Chinese", "Traditional Chinese language"),
    HE("Hebrew", "Hebrew language"),
    LA("Latin", "Latin language"),
    GRC("Ancient Greek", "Ancient Greek language"),
    AR("Arabic", "Arabic language"),
    SA("Sanskrit", "Sanskrit language"),
    PH("Phyrexian", "Phyrexian language"),
    QYA("Quenya", "Quenya language (Elvish)"),
    UNKNOWN("Unknown", "Unrecognized language from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    Language(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
