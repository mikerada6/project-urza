package com.urza.catalog.converter;

import com.urza.common.enums.printing.BorderColor;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class BorderColorConverter extends PostgresEnumConverter<BorderColor> {
    public BorderColorConverter() {
        super(BorderColor.class);
    }
}
