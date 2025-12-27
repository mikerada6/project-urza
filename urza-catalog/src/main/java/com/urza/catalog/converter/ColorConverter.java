package com.urza.catalog.converter;

import com.urza.common.enums.card.Color;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class ColorConverter extends PostgresEnumConverter<Color> {
    public ColorConverter() {
        super(Color.class);
    }
}
