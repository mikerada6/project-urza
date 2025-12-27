package com.urza.catalog.converter;

import com.urza.common.enums.system.Language;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class LanguageConverter extends PostgresEnumConverter<Language> {
    public LanguageConverter() {
        super(Language.class);
    }
}
