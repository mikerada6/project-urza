package com.urza.catalog.converter;

import com.urza.common.enums.mechanics.Legality;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class LegalityConverter extends PostgresEnumConverter<Legality> {
    public LegalityConverter() {
        super(Legality.class);
    }
}
