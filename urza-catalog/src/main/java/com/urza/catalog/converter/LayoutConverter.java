package com.urza.catalog.converter;

import com.urza.common.enums.card.Layout;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class LayoutConverter extends PostgresEnumConverter<Layout> {
    public LayoutConverter() {
        super(Layout.class);
    }
}
