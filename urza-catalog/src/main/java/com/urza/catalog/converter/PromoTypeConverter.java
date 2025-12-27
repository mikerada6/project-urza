package com.urza.catalog.converter;

import com.urza.common.enums.printing.PromoType;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class PromoTypeConverter extends PostgresEnumConverter<PromoType> {
    public PromoTypeConverter() {
        super(PromoType.class);
    }
}
